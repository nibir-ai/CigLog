package dev.nibir.ciglog

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.SystemClock
import android.util.Log as AndroidLog
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class CigLog : Application() {
    internal var hasOpened = false
    val journal by lazy { Journal(this) }
    val feedback by lazy { Feedback(this) }
    val tasks = CoroutineScope(Dispatchers.IO + SupervisorJob())
}

internal const val JOURNAL_FILE = "journal.db"

private class Database(context: Context) : SQLiteOpenHelper(context, JOURNAL_FILE, null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE entries(id INTEGER PRIMARY KEY AUTOINCREMENT, time_ms INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX entries_by_time ON entries(time_ms)")
    }
    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) = Unit
}

// The app and widget live in one process. Serialize writes and publication
// together so a slower query can never publish an older count.
class Journal(private val app: CigLog) {
    private val db = Database(app)
    private val mutex = Mutex()
    private val prefs = app.getSharedPreferences("preferences", Context.MODE_PRIVATE)

    // A widget can start the burn before an activity exists. Keep only an ID
    // and animation metadata, so the journal remains the source of truth.
    internal fun burnFor(latest: Entry?): Burn? {
        if (latest == null || latest.id != prefs.getLong("burn_id", -1L)) return null
        val burn = Burn(latest.id, prefs.getLong("burn_start", 0L), prefs.getInt("burn_pack", 0))
        val elapsed = SystemClock.elapsedRealtime() - burn.startMs
        if (elapsed < 0 || elapsed >= burn.finishAt * 1000) return null
        // Reject a stale elapsed-time reading after a reboot or timestamp edit.
        if (kotlin.math.abs(System.currentTimeMillis() - latest.millis - elapsed) > 2000) return null
        return burn
    }

    private val snapshot = MutableStateFlow<List<Entry>?>(null)
    val entries = snapshot.asStateFlow()

    private fun readAll() = db.readableDatabase.rawQuery(
        "SELECT id, time_ms FROM entries ORDER BY time_ms DESC, id DESC", null
    ).use { cursor ->
        buildList { while (cursor.moveToNext()) add(Entry(cursor.getLong(0), cursor.getLong(1))) }
    }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        mutex.withLock {
            snapshot.value = readAll()
            updateWidgets(animate = false)
        }
    }

    private fun updateWidgets(animate: Boolean) {
        // A launcher problem must never make a successful log look like a failed write.
        runCatching { CounterWidget.update(app, animate) }
            .onFailure { AndroidLog.w("CigLog", "Widget refresh failed", it) }
    }

    private suspend fun <T> change(
        onCommit: (T, Int) -> Unit = { _, _ -> },
        block: SQLiteDatabase.() -> T
    ): T = withContext(Dispatchers.IO) {
        mutex.withLock {
            val database = db.writableDatabase
            database.beginTransaction()
            val result: T
            val updated: List<Entry>
            try {
                result = database.block()
                updated = readAll()
                database.setTransactionSuccessful()
            } finally {
                database.endTransaction()
            }
            onCommit(result, updated.size)
            snapshot.value = updated
            updateWidgets(animate = true)
            result
        }
    }

    suspend fun add(at: Long, live: Boolean = false): Entry = change(onCommit = { added, count ->
        if (live) {
            val burn = Burn.start(added.id, SystemClock.elapsedRealtime(), count)
            prefs.edit {
                putLong("burn_id", burn.entryId)
                putLong("burn_start", burn.startMs)
                putInt("burn_pack", burn.pack)
            }
        }
    }) {
        val id = insertOrThrow("entries", null, ContentValues().apply { put("time_ms", at) })
        Entry(id, at)
    }

    suspend fun edit(entry: Entry, at: Long) = change {
        check(update("entries", ContentValues().apply { put("time_ms", at) },
            "id=?", arrayOf(entry.id.toString())) == 1)
    }

    suspend fun remove(entry: Entry) = change {
        check(delete("entries", "id=?", arrayOf(entry.id.toString())) == 1)
    }

    suspend fun restore(entry: Entry) = change {
        insertOrThrow("entries", null, ContentValues().apply {
            put("id", entry.id)
            put("time_ms", entry.millis)
        })
    }

    fun perform(action: suspend Journal.() -> Unit, done: (Boolean) -> Unit) {
        app.tasks.launch {
            val saved = runCatching { action() }
                .onFailure { AndroidLog.e("CigLog", "Journal write failed", it) }.isSuccess
            withContext(Dispatchers.Main) { done(saved) }
        }
    }
}
