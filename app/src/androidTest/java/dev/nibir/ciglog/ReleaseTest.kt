package dev.nibir.ciglog

import org.junit.Assert.*
import org.junit.Test
import org.json.JSONObject
import java.time.LocalDate
import androidx.test.platform.app.InstrumentationRegistry
import android.content.Context
import java.util.UUID

class ReleaseTest {
    private val sample = """{"tag_name":"v1.5.0","draft":false,"prerelease":false,
        "body":"## New\n- **Stories** for your week\n- Experiments\n- Quick logging\n- Extra",
        "assets":[{"name":"CigLog.apk","state":"uploaded","size":2801234,
        "digest":"sha256:${"a".repeat(64)}",
        "browser_download_url":"https://github.com/nibir-ai/CigLog/releases/download/v1.5.0/CigLog.apk"}]}"""

    @Test fun metadataFromStableReleasesOnly() {
        val update = requireNotNull(parseUpdate(sample,"1.2.1"))
        assertEquals("1.5.0",update.version)
        assertEquals(listOf("Stories for your week","Experiments","Quick logging"),update.highlights)
        assertNull(parseUpdate(sample,"1.5.0"))
        for(flag in listOf("draft","prerelease")) {
            assertNull(parseUpdate(JSONObject(sample).put(flag,true).toString(),"1.2.1"))
        }
        for(bad in listOf(sample.replace("https://github.com","https://example.org"),
            sample.replace("sha256:","sha1:"),sample.replace("uploaded","pending"))) {
            assertThrows(Exception::class.java) { parseUpdate(bad,"1.2.1") }
        }
    }

    @Test fun ratingsPersistWithoutDuplicatingAndHideRelatedTopics() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = UUID.randomUUID().toString()
        val local = context.getSharedPreferences(name,Context.MODE_PRIVATE)
        val day = LocalDate.of(2026,12,15)
        val c = Chapter("association","A pattern","Sample","Evidence",listOf(day))
        try {
            val p=StoryPrefs(local)
            p.rate(c,day,"Inaccurate")
            p.rate(c,day,"Helpful")
            val reopened=StoryPrefs(local)
            assertEquals("Inaccurate",reopened.rating(c.key,day))
            assertTrue(reopened.hidden("context",day.plusDays(27)))
            assertNull(reopened.select(listOf(c.copy(key="context")),day.plusWeeks(1)))
            assertEquals(1,reopened.ratings(day)["Inaccurate"])
            assertTrue(reopened.ratings(day.plusDays(90)).isEmpty())
            reopened.reset()
            assertTrue(reopened.ratings(day).isEmpty())
        } finally { context.deleteSharedPreferences(name) }
    }
}
