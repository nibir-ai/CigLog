package dev.nibir.ciglog

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class TrackingTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val clock = DayClock(zone)
    private val today = LocalDate.of(2026, 12, 15)
    private fun date(ago: Int) = today.minusDays(ago.toLong())
    private fun entry(ago: Int, minutes: Int): Entry {
        val time = date(ago).atStartOfDay(zone).plusMinutes(minutes.toLong()).toInstant().toEpochMilli()
        return Entry(time, time)
    }

    private fun review(entries: List<Entry>, confirmed: List<Int>, plans: List<Plan> = emptyList()): Tracking {
        val ordered = entries.sortedByDescending { it.millis }
        val logs = clock.logs(ordered).groupBy { it.date }
        val checks = confirmed.associate { date(it) to dayStamp(logs[date(it)].orEmpty()) }
        return Tracking(JournalState(ordered, plans, checks), clock, today)
    }

    @Test fun zeroUnknownAndPartialAreDifferent() {
        val t = review(listOf(entry(0, 3), entry(1, 6), entry(2, 7)), listOf(0, 1, 3))
        val stats = Insights(t.logs, today, Period.Week, t.confirmed)
        assertEquals(3, stats.total)
        assertEquals(0.5, stats.dailyAverage, 0.0)
        assertEquals(setOf(date(1), date(3)), stats.averageDays)
        assertEquals("Unconfirmed", t.day(today).status)
        assertEquals("Smoke-free", t.day(date(3)).status)
        assertEquals("Unknown", t.day(date(4)).status)
        assertNull(Plan(today, Focus.First, 60).met(t.day(date(3)), clock))
        assertNull(Plan(today, Focus.Limit, 10).met(t.day(date(2)), clock))
    }

    @Test fun backdateAndUndoRevalidateExactDayWithoutInvalidatingTags() {
        val a = entry(1, 500)
        val b = a.copy(id = a.id + 1)
        val before = review(listOf(b, a), listOf(1, 2))
        fun after(vararg rows: Entry) = Tracking(before.data.copy(entries = rows.toList()), clock, today).confirmed
        val moved = b.copy(millis = entry(2, 600).millis)
        assertTrue(after(a, moved).isEmpty())
        assertEquals(setOf(date(2)), after(a).toSet())
        assertEquals(before.confirmed, after(b, a.copy(tag = "Social")))
        assertEquals(before.confirmed, after(b, a))
    }

    @Test fun requireFourMatchedWeekdaysPerMeasure() {
        val rows = (1..14).map { entry(it, if (it < 8) 540 else 480) }
        val sparse = review(rows, listOf(1, 2, 3, 4, 8, 9, 10, 12))
        assertNull(sparse.averageChange)
        assertNull(sparse.firstChange)
        val mixed = review(rows.drop(1), listOf(1, 2, 3, 4, 8, 9, 10, 11))
        assertEquals(-0.25, mixed.averageChange!!, 0.0)
        assertNull(mixed.firstChange)
        assertNull(mixed.gapChange)
    }

    @Test fun firstLogUsesMedianAndGapsExcludeOvernight() {
        val rows = (1..14).flatMap { ago ->
            val first = when (ago) { 1 -> 1100; 2, 3, 4 -> 492; else -> 480 }
            listOf(entry(ago, first), entry(ago, first + if (ago <= 7) 65 else 60))
        }
        val t = review(rows, listOf(1, 2, 3, 4, 8, 9, 10, 11))
        assertEquals(12.0, t.firstChange!!, 0.0)
        assertEquals(5.0, t.gapChange!!, 0.0)
        assertEquals(0.0, t.averageChange!!, 0.0)
        assertEquals(true, Plan(today, Focus.Gap, 65).met(t.recent.first(), clock))
        assertEquals(false, Plan(today, Focus.Gap, 66).met(t.recent.first(), clock))
    }

    @Test fun activeGoalChangesOnlyFromEffectiveDay() {
        val plans = listOf(Plan(date(1), Focus.Limit, 0, paused = true), Plan(date(2), Focus.First, 480),
            Plan(date(4), Focus.Limit, 0))
        val t = review((1..3).map { entry(it, 480) }, (1..5).toList(), plans)
        assertNull(t.active)
        assertEquals(listOf(true), t.scores[Focus.First])
        assertEquals(listOf(false, true), t.scores[Focus.Limit])
        assertNull(t.day(date(5)).plan)
    }

    @Test fun quitDateAndCrossMidnightRoutine() {
        val t = review(listOf(entry(2, 30), entry(3, 120)), (1..4).toList())
        val quit = Plan(date(4), Focus.Quit, quit = date(2))
        val window = Plan(date(4), Focus.Window, 1320, 120)
        assertNull(quit.met(t.day(date(3)), clock))
        assertEquals(false, quit.met(t.day(date(2)), clock))
        assertEquals(true, quit.met(t.day(date(1)), clock))
        assertEquals(false, window.met(t.day(date(2)), clock))
        assertEquals(true, window.met(t.day(date(3)), clock))
    }

    @Test fun shiftedDayPreservesRealTimesAndRegroupsAfterTravel() {
        val shifted = DayClock(zone, 240)
        val early = entry(0, 239)
        val late = entry(0, 240)
        assertEquals(date(1), shifted.day(early.millis))
        assertEquals(today, shifted.day(late.millis))
        assertEquals(date(1), DayClock(ZoneOffset.UTC).day(late.millis))
        val logs = shifted.logs(listOf(early))
        val day = DayRecord(date(1), logs, true, null)
        assertEquals(true, Plan(date(1), Focus.First, 540).met(day, shifted))
        assertEquals(today, logs.single().time.toLocalDate())
        assertEquals(early, logs.single().entry)
    }

    @Test fun springGapAndRepeatedHourHaveOneBoundary() {
        val ny = ZoneId.of("America/New_York")
        val spring = DayClock(ny, 150)
        val march = LocalDate.of(2026, 3, 8)
        assertEquals(Instant.parse("2026-03-08T07:00:00Z").toEpochMilli(), spring.boundary(march))
        assertEquals(march.minusDays(1), spring.day(spring.boundary(march) - 1))
        val fall = DayClock(ny, 90)
        val nov = LocalDate.of(2026, 11, 1)
        assertEquals(nov, fall.day(Instant.parse("2026-11-01T06:15:00Z").toEpochMilli()))
        assertEquals(25 * 3600000L, fall.boundary(nov.plusDays(1)) - fall.boundary(nov))
    }

    @Test fun costsRespectDatedPricesPackSizeAndCurrency() {
        val prices = listOf(Price(date(1), "2.50".toBigDecimal(), "USD", 20),
            Price(date(2), "120".toBigDecimal(), "INR", 12))
        val logs = clock.logs(listOf(entry(0, 90), entry(1, 120), entry(2, 50), entry(3, 70)))
        val costs = JournalState(prices = prices).costs(logs)
        assertEquals(listOf(2, 1), costs.map { it.count })
        assertEquals(listOf(0.25, 10.0), costs.map { it.estimated.toDouble() })
    }

    @Test fun weeklyCostsNeedMatchedDaysFullCoverageAndOneCurrency() {
        val base = review((1..14).map { entry(it, 600) }, (1..14).toList())
        val first = Price(date(14), "200".toBigDecimal(), "INR", 20)
        val second = first.copy(from = date(7), amount = "240".toBigDecimal())
        fun costs(vararg prices: Price) =
            Tracking(base.data.copy(prices = prices.toList()), clock, today).weeklyCosts
        assertNull(costs(second))
        assertNull(costs(second.copy(currency = "USD"), first))
        val total = requireNotNull(costs(second, first))
        assertEquals(84.0, total.current.toDouble(), 0.0)
        assertEquals(70.0, total.previous.toDouble(), 0.0)
    }

    @Test fun timerExpiryHasNoSideEffectsAndOnlyIncludesCompletedDays() {
        val now = entry(1, 900).millis
        val p = Pause(1, now, now + 120000L, 2, ActivityChoice.Water)
        val t = Tracking(JournalState(pauses = listOf(p, p.copy(id = 2, start = now + 86400000,
            deadline = now + 86520000))), clock, today)
        assertEquals(120L, p.remaining(now - 400))
        assertEquals(1L, p.remaining(now + 119999))
        assertEquals(0L, p.remaining(now + 140000))
        assertTrue(t.logs.isEmpty())
        assertEquals(Outcome.Open, t.pauses.single().outcome)
    }

    @Test fun reminderUsesLocalTimeAndDoesNotRepeatDuringFallBack() {
        val ny = ZoneId.of("America/New_York")
        assertEquals(Instant.parse("2026-11-02T06:30:00Z"),
            nextReminder(Instant.parse("2026-11-01T05:30:00Z"), ny, 90))
        assertEquals(Instant.parse("2026-12-15T14:30:00Z"),
            nextReminder(Instant.parse("2026-12-15T12:00:00Z"), zone, 1200))
    }

    @Test fun fourTodayOneConfirmedYesterdayIsNotAnEmptyWeek() {
        val t = review((1..4).map { entry(0, it * 60) }, listOf(1))
        val week = Insights(t.logs, today, Period.Week, t.confirmed)
        assertEquals(4, week.total)
        assertEquals(4, week.todayCount)
        assertEquals(5, week.unknownDays)
        assertEquals(0, week.partialDays)
        assertEquals("0", t.day(date(1)).symbol(today))
        assertEquals("–", t.day(date(2)).symbol(today))
        assertEquals("4", t.day(today).symbol(today))
    }

    @Test fun confirmedAndPartialDaysRespectSelectedRange() {
        val t = review(listOf(entry(1, 300), entry(2, 350), entry(7, 400)), listOf(1, 7))
        val week = Insights(t.logs, today, Period.Week, t.confirmed)
        val month = Insights(t.logs, today, Period.Month, t.confirmed)
        assertEquals(4, week.unknownDays)
        assertEquals(1, week.partialDays)
        assertEquals(26, month.unknownDays)
        assertEquals("✓1", t.day(date(1)).symbol(today))
        assertEquals("1", t.day(date(2)).symbol(today))
        assertEquals(2, month.reviewed.size)
    }

    @Test fun choosingAnEarlyClockTimeKeepsTheSelectedTrackingDate() {
        val shifted = DayClock(zone, 240)
        assertEquals(today.atTime(2, 0), shifted.atDay(date(1), LocalTime.of(2, 0)))
        assertEquals(date(1).atTime(4, 0), shifted.atDay(date(1), LocalTime.of(4, 0)))
    }

    @Test fun boundaryPreviewAndTimeCorrectionExplainBothReopenedDays() {
        val early = entry(1, 4)
        val t = review(listOf(early), listOf(1, 2, 3))
        val moved = early.millis - 300000
        assertEquals(setOf(date(1), date(2)), t.reopenedBy(240, entry(0, 800).millis))
        assertTrue(t.reopenedBy(0, entry(0, 800).millis).isEmpty())
        val note = requireNotNull(t.correctionNote(early.millis, moved))
        assertTrue(note.contains(date(1).shortDate()))
        assertTrue(note.contains(date(2).shortDate()))
    }

    @Test fun backupDatesIncludeUnloggedDaysAndPlans() {
        assertNull(JournalState().recordRange(zone))
        val data = JournalState(entries = listOf(entry(1, 30)), options = TrackingOptions(240),
            plans = listOf(Plan(date(12), Focus.Pauses)), checks = mapOf(date(6) to ""))
        assertEquals(date(12)..date(2), data.recordRange(zone))
    }

    @Test fun pausingRetainsQuietLoggingAndJournalRestoresTheIllustration() {
        val plan = Plan(today, Focus.First, 540, paused = true)
        val t = review(emptyList(), emptyList(), listOf(plan))
        assertNull(t.active)
        assertTrue(t.quiet)
        assertFalse(plan.copy(focus = Focus.Journal).quietLogging)
    }
}
