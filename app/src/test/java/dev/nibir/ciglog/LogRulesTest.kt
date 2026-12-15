package dev.nibir.ciglog

import org.junit.Assert.*
import org.junit.Test

class LogRulesTest {
    private val midnight = 86_400_000L
    private val last = Entry(1, midnight - 10_000)
    private val logs = listOf(last)

    @Test fun rapidTapsAcrossMidnightAndExactBoundary() {
        for (delta in listOf(0L, 1L, 10_001L, 119_999L)) {
            assertEquals(GAP_HINT, logs.logProblem(last.millis + delta, null, midnight * 2))
        }
        assertNull(logs.logProblem(last.millis + 120_000, null, last.millis + 120_000))
    }

    @Test fun missedEntriesCheckBothNeighborsAndTheFuture() {
        val earlier = Entry(2, last.millis - 240_000)
        val both = logs + earlier
        assertEquals(GAP_HINT, both.logProblem(last.millis - 119_999, null, midnight))
        assertEquals(GAP_HINT, both.logProblem(earlier.millis + 119_999, null, midnight))
        assertNull(both.logProblem(last.millis - 120_000, null, midnight))
        assertEquals(FUTURE_HINT, emptyList<Entry>().logProblem(midnight + 1, null, midnight))
    }

    @Test fun correctionsExcludeOnlyTheEditedEntryAndAllowLegacyTagChanges() {
        assertNull(logs.logProblem(last.millis - 1, last, midnight))
        val legacy = logs + last.copy(id = 2)
        assertNull(legacy.logProblem(last.millis, last, midnight))
        assertEquals(GAP_HINT, legacy.logProblem(last.millis - 1, last, midnight))
        assertEquals(GAP_HINT, legacy.logProblem(last.millis, null, midnight))
    }
}
