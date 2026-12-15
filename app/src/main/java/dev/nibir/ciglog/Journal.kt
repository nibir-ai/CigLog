package dev.nibir.ciglog

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.time.LocalDate
import java.time.ZoneId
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

// The app and widget live in one process. Serialize writes and publication
// together so a slower query can never publish an older count.
class Journal(private val app: CigLog) {
    private val db = Database(app)
    private val mutex = Mutex()
    private val prefs = app.getSharedPreferences("preferences", Context.MODE_PRIVATE)

    // A widget can start the burn before an activity exists. Keep only an ID
    // and animation metadata, so the journal remains the source of truth.
    internal fun burnFor(entries: List<Entry>) = Burn.resume(
        entries, prefs.getLong("burn_id", -1L), prefs.getLong("burn_start", 0L),
        SystemClock.elapsedRealtime(), System.currentTimeMillis()
    )

    private val snapshot = MutableStateFlow<JournalState?>(null)
    val state = snapshot.asStateFlow()

    suspend fun refresh() = withContext(Dispatchers.IO) {
        mutex.withLock {
            snapshot.value = db.readableDatabase.snapshot()
            updateWidgets(animate = false)
        }
    }

    private fun updateWidgets(animate: Boolean) {
        // A launcher problem must never make a successful log look like a failed write.
        runCatching { CounterWidget.update(app, animate) }
            .onFailure { AndroidLog.w("CigLog", "Widget refresh failed", it) }
    }

    private suspend fun <T> change(
        animate: Boolean = false,
        onCommit: (T) -> Unit = {},
        block: SQLiteDatabase.() -> T
    ): T = withContext(Dispatchers.IO) {
        mutex.withLock {
            val database = db.writableDatabase
            database.beginTransaction()
            val result: T
            val updated: JournalState
            try {
                result = database.block()
                updated = database.snapshot()
                database.setTransactionSuccessful()
            } finally {
                database.endTransaction()
            }
            onCommit(result)
            snapshot.value = updated
            updateWidgets(animate && updated.plan(DayClock(ZoneId.systemDefault(), updated.options.start)
                .day(System.currentTimeMillis()))?.quietLogging != true)
            result
        }
    }

    suspend fun add(
        at: Long, live: Boolean = false, tag: String? = null, respondingTo: Long? = null
    ): Entry = change(animate = true, onCommit = { added ->
        if (live) {
            prefs.edit {
                putLong("burn_id", added.id)
                putLong("burn_start", SystemClock.elapsedRealtime())
            }
        }
    }) {
        recordEntry(at, live, tag, respondingTo)
    }

    suspend fun edit(entry: Entry, at: Long, tag: String? = entry.tag) = change {
        validateTime(at, entry)
        check(update("entries", ContentValues().apply { put("time_ms", at); put("tag", tag) },
            "id=? AND time_ms=? AND COALESCE(tag,'')=?",
            arrayOf(entry.id.toString(), entry.millis.toString(), entry.tag.orEmpty())) == 1)
    }

    suspend fun remove(entry: Entry) = change(animate = true) {
        check(delete("entries", "id=? AND time_ms=? AND COALESCE(tag,'')=?",
            arrayOf(entry.id.toString(), entry.millis.toString(), entry.tag.orEmpty())) == 1)
        execSQL("UPDATE pauses SET outcome='Closed' WHERE entry_id=? AND outcome='Logged'", arrayOf(entry.id))
    }

    suspend fun restore(entry: Entry, before: List<Entry>) = change {
        // Preserve legacy duplicates, but never restore over a new widget tap.
        val prior = before.filter { it.id != entry.id && it.near(entry.millis) }
        check(snapshot().entries.filter { it.near(entry.millis) } == prior)
        insertOrThrow("entries", null, ContentValues().apply {
            put("id", entry.id)
            put("time_ms", entry.millis)
            put("tag", entry.tag)
        })
        execSQL("UPDATE pauses SET outcome='Logged' WHERE entry_id=? AND outcome='Closed'", arrayOf(entry.id))
    }

    suspend fun startExperiment(item: Experiment) = change {
        val state = snapshot()
        check(item.start == DayClock(ZoneId.systemDefault(), state.options.start).day(System.currentTimeMillis()))
        check(state.experiments.none { it.end >= item.start })
        putExperiment(item)
    }

    suspend fun stopExperiment(item: Experiment) = change {
        check(delete("experiments", "day=? AND trial=? AND minute=?",
            arrayOf(item.start.toString(), item.trial.name, item.minute.toString())) == 1)
    }

    suspend fun savePlan(plan: Plan) = change { putPlan(plan) }

    suspend fun setBoundary(start: Int) = change {
        val current = snapshot()
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val today = DayClock(zone, start).day(now)
        val oldDay = DayClock(zone, current.options.start).day(now)
        // If today's plan would move into the future, anchor it to the new day.
        if (today < oldDay) current.plan(oldDay)?.takeIf { it.from == oldDay }?.let {
            delete("plans", "day=?", arrayOf(oldDay.toString()))
            putPlan(it.copy(from = today))
        }
        putOptions(current.options.copy(start = start))
    }

    suspend fun confirm(days: Map<LocalDate, String?>) = change {
        days.forEach { (date, stamp) ->
            if (stamp == null) delete("confirmations", "day=?", arrayOf(date.toString()))
            else execSQL("INSERT OR REPLACE INTO confirmations VALUES(?,?)", arrayOf(date.toString(), stamp))
        }
    }

    suspend fun savePrice(price: Price, original: Price? = null) = change {
        val history = snapshot().prices
        if (original != null) check(original in history)
        if (original?.from != price.from) {
            check(history.none { it.from == price.from })
            if (original != null) delete("prices", "day=?", arrayOf(original.from.toString()))
        }
        putPrice(price)
    }
    suspend fun removePrice(price: Price) = change {
        check(price in snapshot().prices)
        delete("prices", "day=?", arrayOf(price.from.toString()))
    }

    suspend fun setLength(minutes: Int) = change {
        putOptions(snapshot().options.copy(length = minutes))
    }

    suspend fun setActivity(pause: Pause, choice: ActivityChoice) = change {
        check(update("pauses", ContentValues().apply { put("activity", choice.name) },
            "id=? AND outcome='Open'", arrayOf(pause.id.toString())) == 1)
    }

    suspend fun startPause(fromWidget: Boolean = false) = change {
        val now = System.currentTimeMillis()
        val current = snapshot()
        val day = DayClock(ZoneId.systemDefault(), current.options.start).day(now)
        val length = current.options.length
        if (current.openPause == null && (!fromWidget || current.plan(day)?.active == true)) {
            execSQL("INSERT INTO pauses(started,deadline,length,activity,outcome) VALUES(?,?,?,?,'Open')",
                arrayOf<Any>(now, now + length * 60_000L, length, ActivityChoice.None.name))
        }
    }

    suspend fun extend(pause: Pause) = change {
        val deadline = System.currentTimeMillis().coerceAtLeast(pause.start) + pause.length * 60_000L
        check(update("pauses", ContentValues().apply { put("deadline", deadline) },
            "id=? AND outcome='Open' AND deadline=?", arrayOf(pause.id.toString(), pause.deadline.toString())) == 1)
    }

    suspend fun finish(pause: Pause, outcome: Outcome) = change {
        require(outcome == Outcome.Passed || outcome == Outcome.Closed)
        check(update("pauses", ContentValues().apply { put("outcome", outcome.name) },
            "id=? AND outcome='Open'", arrayOf(pause.id.toString())) == 1)
    }

    suspend fun clearPauses() = change { delete("pauses", null, null) }

    suspend fun replace(data: JournalState, expected: JournalState) = change(onCommit = {
        prefs.edit { remove("burn_id"); remove("burn_start") }
    }) {
        check(snapshot() == expected) { "Journal changed since preview" }
        replaceJournal(data)
    }

    fun perform(action: suspend Journal.() -> Unit, rejected: ((String) -> Unit)? = null, done: (Boolean) -> Unit) {
        app.tasks.launch {
            val failure = runCatching { action() }.exceptionOrNull()
            if (failure != null && failure !is LogRejected) AndroidLog.e("CigLog", "Journal write failed", failure)
            withContext(Dispatchers.Main) {
                if (failure is LogRejected && rejected != null) rejected(failure.reason)
                else done(failure == null)
            }
        }
    }
}
