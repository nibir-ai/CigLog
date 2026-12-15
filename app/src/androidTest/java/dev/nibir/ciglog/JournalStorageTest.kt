package dev.nibir.ciglog

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class JournalStorageTest {
    @Test fun rejectedWritesLeaveTheCountAndRunningPauseAlone() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "guard-test-${UUID.randomUUID()}.db"
        try {
            Database(context, name).use { helper ->
                val db = helper.writableDatabase
                val pause = Pause(1, 300_000, 600_000, 5, ActivityChoice.Walk)
                val prior = Entry(1, 295_000)
                val state = JournalState(entries = listOf(prior), pauses = listOf(pause))
                db.replaceJournal(state)
                for (at in listOf(175_001L, 295_000L, 414_999L, System.currentTimeMillis() + 60_000)) {
                    for (live in listOf(false, true)) {
                        assertThrows(LogRejected::class.java) { db.recordEntry(at, live) }
                        assertEquals(state, db.snapshot())
                    }
                }
                val next = db.recordEntry(415_000, true)
                assertEquals(next.id, db.snapshot().pauses.single().entryId)
                db.validateTime(next.millis + 1, next)
                assertThrows(LogRejected::class.java) { db.validateTime(next.millis - 1, next) }
                assertEquals(2, db.snapshot().entries.size)
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test fun onlyLiveActionsDuringAPauseOrExplicitAnswersLinkToEntries() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "timer-test-${UUID.randomUUID()}.db"
        try {
            Database(context, name).use { helper ->
                val db = helper.writableDatabase
                val pause = Pause(1, 1000, 301000, 5, ActivityChoice.Water)
                val state = JournalState(pauses = listOf(pause))
                db.replaceJournal(state)
                db.recordEntry(1100, live = false)
                assertEquals(pause, db.snapshot().openPause)
                val logged = db.recordEntry(121100, live = true)
                assertEquals(2, db.snapshot().entries.size)
                assertEquals(pause.copy(outcome = Outcome.Logged, entryId = logged.id), db.snapshot().pauses.single())
                db.replaceJournal(state)
                db.recordEntry(pause.deadline + 1000, live = true)
                assertEquals(Outcome.Closed, db.snapshot().pauses.single().outcome)
                db.replaceJournal(state)
                db.recordEntry(pause.deadline + 1000, live = true, respondingTo = pause.id)
                assertEquals(Outcome.Logged, db.snapshot().pauses.single().outcome)
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test fun upgradeVersionOneAndRestoreTwiceWithoutMergingOrLosingDuplicateTimes() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "migration-test-${UUID.randomUUID()}.db"
        try {
            context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { old ->
                old.execSQL("CREATE TABLE entries(id INTEGER PRIMARY KEY AUTOINCREMENT, time_ms INTEGER NOT NULL)")
                old.execSQL("CREATE INDEX entries_by_time ON entries(time_ms)")
                old.execSQL("INSERT INTO entries VALUES(4,12345),(7,12345)")
                old.version = 1
            }
            Database(context, name).use { helper ->
                val db = helper.writableDatabase
                val initial = db.snapshot()
                assertEquals(JournalState(entries = listOf(Entry(7, 12345), Entry(4, 12345))), initial)
                val date = LocalDate.of(2026, 12, 14)
                val state = initial.copy(
                    plans = listOf(Plan(date, Focus.Quit, quit = date, reason = "Test"),
                        Plan(date.minusDays(1), Focus.First, 510, quiet = false, paused = true)),
                    checks = mapOf(date.minusDays(1) to ""),
                    options = TrackingOptions(240, 2),
                    prices = listOf(Price(date, "175.00".toBigDecimal(), "INR", 20)),
                    pauses = listOf(Pause(2, 12345, 132345, 2, ActivityChoice.Walk))
                )
                val bytes = ByteArrayOutputStream().also { JournalBackup.write(state, it) }.toByteArray()
                repeat(2) {
                    db.beginTransaction()
                    try {
                        db.replaceJournal(JournalBackup.read(bytes.inputStream()))
                        db.setTransactionSuccessful()
                    } finally { db.endTransaction() }
                    assertEquals(state, db.snapshot())
                }
                db.beginTransaction()
                try {
                    db.replaceJournal(state.copy(entries = initial.entries + initial.entries))
                    fail("Duplicate IDs must roll back")
                } catch (_: SQLiteConstraintException) {
                    // The previous state must survive a failed transaction.
                } finally { db.endTransaction() }
                assertEquals(state, db.snapshot())
                db.execSQL("INSERT INTO entries(time_ms) VALUES(12345)")
                assertEquals(8L, db.snapshot().entries.first().id)
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
