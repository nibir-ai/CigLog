package dev.nibir.ciglog

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate

internal class Database(context: Context, name: String = JOURNAL_FILE) : SQLiteOpenHelper(context, name, null, 3) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE entries(id INTEGER PRIMARY KEY AUTOINCREMENT, time_ms INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX entries_by_time ON entries(time_ms)")
        onUpgrade(db, 1, 3)
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE entries ADD COLUMN tag TEXT")
            db.execSQL("""CREATE TABLE plans(day TEXT PRIMARY KEY, focus TEXT NOT NULL, target INTEGER,
                end_minute INTEGER, review TEXT, quiet INTEGER, paused INTEGER, quit_date TEXT, reason TEXT)""")
            db.execSQL("CREATE TABLE confirmations(day TEXT PRIMARY KEY, stamp TEXT NOT NULL)")
            db.execSQL("""CREATE TABLE pauses(id INTEGER PRIMARY KEY AUTOINCREMENT, started INTEGER, deadline INTEGER,
                length INTEGER, activity TEXT, outcome TEXT, entry_id INTEGER)""")
            db.execSQL("CREATE UNIQUE INDEX one_pause ON pauses(outcome) WHERE outcome='Open'")
            db.execSQL("CREATE TABLE prices(day TEXT PRIMARY KEY, amount TEXT, currency TEXT, size INTEGER)")
            db.execSQL("CREATE TABLE tracking(id INTEGER PRIMARY KEY, start INTEGER, length INTEGER)")
        }
        if (oldVersion < 3 && newVersion >= 3) db.execSQL(
            "CREATE TABLE experiments(day TEXT PRIMARY KEY, trial TEXT NOT NULL, minute INTEGER NOT NULL)")
    }
}

private fun <T> SQLiteDatabase.rows(sql: String, row: Cursor.() -> T) = rawQuery(sql, null).use { c ->
    buildList { while (c.moveToNext()) add(c.row()) }
}

internal fun SQLiteDatabase.snapshot() = JournalState(
    entries = rows("SELECT id,time_ms,tag FROM entries ORDER BY time_ms DESC,id DESC") {
        Entry(getLong(0), getLong(1), getString(2))
    },
    plans = rows("SELECT * FROM plans ORDER BY day DESC") {
        Plan(LocalDate.parse(getString(0)), Focus.valueOf(getString(1)), getInt(2), getInt(3),
            getString(4)?.let(LocalDate::parse), getInt(5) != 0, getInt(6) != 0,
            getString(7)?.let(LocalDate::parse), getString(8))
    },
    checks = rows("SELECT day,stamp FROM confirmations") { LocalDate.parse(getString(0)) to getString(1) }.toMap(),
    pauses = rows("SELECT * FROM pauses ORDER BY id DESC") {
        Pause(getLong(0), getLong(1), getLong(2), getInt(3), ActivityChoice.valueOf(getString(4)),
            Outcome.valueOf(getString(5)), if (isNull(6)) null else getLong(6))
    },
    prices = rows("SELECT * FROM prices ORDER BY day DESC") {
        Price(LocalDate.parse(getString(0)), getString(1).toBigDecimal(), getString(2), getInt(3))
    },
    experiments = rows("SELECT day,trial,minute FROM experiments ORDER BY day DESC") {
        Experiment(LocalDate.parse(getString(0)), Trial.valueOf(getString(1)), getInt(2))
    },
    options = rows("SELECT start,length FROM tracking") { TrackingOptions(getInt(0), getInt(1)) }
        .firstOrNull() ?: TrackingOptions()
)

internal fun SQLiteDatabase.putPlan(p: Plan) {
    execSQL("INSERT OR REPLACE INTO plans VALUES(?,?,?,?,?,?,?,?,?)", arrayOf<Any?>(
        p.from.toString(), p.focus.name, p.value, p.end, p.review?.toString(), p.quiet, p.paused, p.quit?.toString(), p.reason))
    if (!p.active) execSQL("UPDATE pauses SET outcome='Closed' WHERE outcome='Open'")
}

internal fun SQLiteDatabase.putExperiment(item: Experiment) = execSQL(
    "INSERT INTO experiments VALUES(?,?,?)", arrayOf<Any>(item.start.toString(), item.trial.name, item.minute))

internal fun SQLiteDatabase.putPrice(p: Price) = execSQL("INSERT OR REPLACE INTO prices VALUES(?,?,?,?)",
    arrayOf<Any?>(p.from.toString(), p.amount.toPlainString(), p.currency, p.size))

internal fun SQLiteDatabase.putOptions(options: TrackingOptions) =
    execSQL("INSERT OR REPLACE INTO tracking VALUES(1,?,?)", arrayOf<Any?>(options.start, options.length))

internal fun SQLiteDatabase.replaceJournal(data: JournalState) {
    // The caller owns a transaction covering validation, replacement and reread.
    for (table in listOf("entries", "plans", "confirmations", "pauses", "prices", "tracking", "experiments")) {
        delete(table, null, null)
    }
    data.entries.forEach { execSQL("INSERT INTO entries(id,time_ms,tag) VALUES(?,?,?)", arrayOf<Any?>(it.id, it.millis, it.tag)) }
    data.plans.forEach(::putPlan)
    data.checks.forEach { (date, stamp) ->
        execSQL("INSERT INTO confirmations VALUES(?,?)", arrayOf<Any?>(date.toString(), stamp))
    }
    data.pauses.forEach { p ->
        execSQL("INSERT INTO pauses VALUES(?,?,?,?,?,?,?)",
            arrayOf<Any?>(p.id, p.start, p.deadline, p.length, p.activity.name, p.outcome.name, p.entryId))
    }
    data.experiments.forEach(::putExperiment)
    data.prices.forEach(::putPrice)
    putOptions(data.options)
}

// Run inside the same transaction as the write, including for cold widget taps.
internal fun SQLiteDatabase.validateTime(at: Long, original: Entry? = null) {
    if (at == original?.millis) return
    if (at > System.currentTimeMillis()) throw LogRejected(FUTURE_HINT)
    val conflict = rawQuery(
        "SELECT 1 FROM entries WHERE time_ms > ? AND time_ms < ? AND id != ? LIMIT 1",
        arrayOf((at - LOG_GAP_MS).toString(), (at + LOG_GAP_MS).toString(), (original?.id ?: -1).toString())
    ).use { it.moveToFirst() }
    if (conflict) throw LogRejected(GAP_HINT)
}

internal fun SQLiteDatabase.recordEntry(
    at: Long, live: Boolean, tag: String? = null, respondingTo: Long? = null
): Entry {
    validateTime(at)
    val id = insertOrThrow("entries", null, ContentValues().apply { put("time_ms", at); put("tag", tag) })
    if (respondingTo != null) {
        // An explicit answer on the timer is valid even after the countdown ends.
        check(update("pauses", ContentValues().apply { put("outcome", "Logged"); put("entry_id", id) },
            "id=? AND outcome='Open'", arrayOf(respondingTo.toString())) == 1)
    } else if (live) {
        // A later widget tap must not infer an answer to an old, expired pause.
        execSQL("UPDATE pauses SET outcome='Closed' WHERE outcome='Open' AND deadline<=?", arrayOf(at))
        execSQL("UPDATE pauses SET outcome='Logged',entry_id=? WHERE outcome='Open' AND started<=?",
            arrayOf(id, at))
    }
    return Entry(id, at, tag)
}
