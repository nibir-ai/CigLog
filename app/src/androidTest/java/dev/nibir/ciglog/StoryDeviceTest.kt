package dev.nibir.ciglog

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class StoryDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val today = LocalDate.of(2026, 12, 15)

    @Test fun migrationFromVersionTwoPreservesJournalAndPersistsExperiment() {
        val name = "v2-${UUID.randomUUID()}.db"
        val old = JournalState(entries = listOf(Entry(8, 1000000, "Coffee")),
            plans = listOf(Plan(today, Focus.Gap, 30)), checks = mapOf(today.minusDays(1) to ""),
            options = TrackingOptions(240, 10))
        val item = Experiment(today, Trial.Routine, 600)
        try {
            Database(context, name).use {
                val db = it.writableDatabase
                db.replaceJournal(old)
                db.execSQL("DROP TABLE experiments")
                db.version = 2
            }
            Database(context, name).use {
                val db = it.writableDatabase
                assertEquals(old, db.snapshot())
                db.putExperiment(item)
            }
            Database(context, name).use {
                val db = it.writableDatabase
                val updated = old.copy(experiments=listOf(item))
                assertEquals(updated, db.snapshot())
                db.replaceJournal(old)
                assertEquals(old, db.snapshot())
                db.replaceJournal(updated)
                assertEquals(updated, db.snapshot())
            }
        } finally { context.deleteDatabase(name) }
    }

    @Test fun previewExportsOneReadablePagePerChapter() {
        val file = File.createTempFile("story", ".pdf", context.cacheDir)
        val rows = listOf("An earlier start", "A familiar hour", "What the logs cost").map {
            Chapter("test", it, "You recorded 23 entries. Estimated cost was INR 230.00.",
                "Only confirmed matching days count.", listOf(today))
        }
        try {
            file.outputStream().use { writePdf(it, "December 2026", rows) }
            val pdf = PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY))
            try {
                assertEquals(rows.size, pdf.pageCount)
                repeat(rows.size) { i ->
                    val page = pdf.openPage(i)
                    try { assertEquals(540, page.width) } finally { page.close() }
                }
            } finally { pdf.close() }
        } finally { file.delete() }
    }

    @Test fun feedbackSurvivesReopeningAndDismissalExpires() {
        val name = UUID.randomUUID().toString()
        val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
        val topic = Chapter("gap", "Gaps", "Text", "Evidence", listOf(today))
        try {
            StoryPrefs(prefs).vote(topic.key, today, false)
            val reopened = StoryPrefs(prefs)
            assertNull(reopened.select(listOf(topic),today.plusDays(27)))
            assertEquals(topic,reopened.select(listOf(topic),today.plusDays(28)))
            reopened.reset()
            assertEquals(topic,reopened.select(listOf(topic),today))
            reopened.seen(topic,today)
            assertNull(reopened.select(listOf(topic),today.plusDays(1)))
        } finally { context.deleteSharedPreferences(name) }
    }
}
