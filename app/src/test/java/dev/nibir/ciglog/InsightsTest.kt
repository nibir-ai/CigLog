package dev.nibir.ciglog

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class InsightsTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 12, 14)
    private fun log(daysAgo: Long, hour: Int, minute: Int = 0): Entry {
        val time = today.minusDays(daysAgo).atTime(hour, minute).atZone(zone)
        return Entry(time.toEpochSecond(), time.toInstant().toEpochMilli())
    }

    private fun week(vararg entries: Entry) =
        Insights(entries.sortedByDescending { it.millis }.localLogs(zone), today, Period.Week)

    @Test fun emptyHasNoInventedPeakOrAverageGap() {
        val data = week()
        assertEquals(0, data.total)
        assertNull(data.averageGapMinutes)
        assertTrue(data.peakHours.isEmpty())
        assertEquals(0, data.days)
        assertEquals(7, data.week.size)
        assertEquals(0.0, data.dailyAverage, 0.0)
    }

    @Test fun localMidnightStartsNewDay() {
        val data = week(log(0, 0), log(1, 23, 59))
        assertEquals(1, data.todayCount)
        assertEquals(listOf(0, 23), data.peakHours)
        assertEquals(1, data.weekdays[0])
        assertEquals(1, data.weekdays[6])
        assertNull(data.averageGapMinutes)
    }

    @Test fun weekIsRollingInclusiveAndTiesStayVisible() {
        val data = week(log(0, 9), log(6, 9), log(7, 15), log(1, 15), log(3, 15))
        assertEquals(4, data.total)
        assertEquals(7, data.days)
        assertEquals(today.minusDays(6), data.week.first().first)
        assertEquals(listOf(9, 15), data.peakHours)
        assertNull(data.previousTotal)
        assertEquals("2 hours tied", data.peakLabel(true))
    }

    @Test fun averageStartsOnFirstEntryAndIncludesZeroDays() {
        val data = week(log(2, 20), log(2, 20, 15), log(0, 10))
        assertEquals(3, data.days)
        assertEquals(1.0, data.dailyAverage, 0.0)
        assertEquals(listOf(20), data.peakHours)
        assertEquals(15L, data.averageGapMinutes)
    }

    @Test fun monthAndAllTimeUseDifferentBounds() {
        val logs = listOf(log(0, 7), log(29, 8), log(30, 10), log(59, 7), log(60, 1)).localLogs(zone)
        val month = Insights(logs, today, Period.Month)
        val all = Insights(logs, today, Period.All)
        assertEquals(30, month.days)
        assertEquals(2, month.total)
        assertEquals(2, month.previousTotal)
        assertEquals(61, all.days)
        assertEquals(5, all.total)
        assertNull(all.previousTotal)
    }

    @Test fun zeroWeekAfterPreviousActivity() {
        val data = week(log(13, 4), log(7, 14))
        assertEquals(7, data.days)
        assertEquals(2, data.previousTotal)
        assertEquals(0, data.total)
        assertTrue(data.peakHours.isEmpty())
    }

    @Test fun sameHourDuringFallBackCountsBothAndMeasuresActualTime() {
        val ny = ZoneId.of("America/New_York")
        val first = LocalDateTime.of(2026, 11, 1, 1, 15).atZone(ny)
        val second = first.withLaterOffsetAtOverlap()
        val entries = listOf(second, first).mapIndexed { i, t -> Entry(i.toLong(), t.toInstant().toEpochMilli()) }
        val data = Insights(entries.localLogs(ny), first.toLocalDate(), Period.Week)
        assertEquals(2, data.hours[1])
        assertEquals(60L, data.averageGapMinutes)
        assertEquals(2, data.todayCount)
    }

    @Test fun clockFormatsMidnightAndNoon() {
        assertEquals("11 PM–12 AM", hourRange(23, false))
        assertEquals("11 AM–12 PM", hourRange(11, false))
        assertEquals("12–1 PM", hourRange(12, false))
        assertEquals("23:00–00:00", hourRange(23, true))
        assertEquals("12–1 AM", hourRange(0, false))
    }

    @Test fun packBoundariesAndUndo() {
        assertEquals("0 packs + 9 loose", packLabel(9))
        assertEquals("1 pack", packLabel(10))
        assertEquals("1 pack + 1 loose", packLabel(11))
        assertEquals("2 packs", packLabel(20))
        assertEquals("1 pack + 9 loose", packLabel(19))
    }

    @Test fun completedBoxesSurviveDayAndWeekBoundariesAndFollowUndo() {
        val earlier = List(9) { log(10, it, 0) }
        val ten = week(log(0, 12, 0), *earlier.toTypedArray())
        assertEquals(1, ten.todayCount)
        assertEquals(1, ten.total)
        assertEquals(1, ten.lifetimePacks.completed)
        assertEquals(0, week(*earlier.toTypedArray()).lifetimePacks.completed)
    }

    @Test fun repeatedTimestampsAreSeparateEntries() {
        val data = week(log(0, 11), log(0, 11))
        assertEquals(2, data.total)
        assertEquals(2, data.hours[11])
        assertEquals(0L, data.averageGapMinutes)
    }
}
