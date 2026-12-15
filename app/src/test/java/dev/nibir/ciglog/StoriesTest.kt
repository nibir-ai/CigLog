package dev.nibir.ciglog

import org.junit.Assert.*
import org.junit.Test
import java.time.*
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

class StoriesTest {
    private val clock = DayClock(ZoneOffset.UTC, 240)
    private val today = LocalDate.of(2026,3,1)
    private fun fixture(n: Int): JournalState {
        val entries = (1..n).flatMap { i ->
            val day = today.minusDays(i.toLong())
            val hour = if (i<=7) 6 else 5
            listOf(Entry(i*2L,clock.boundary(day)+hour*3600000L,"Coffee"),
                Entry(i*2L+1,clock.boundary(day)+10*3600000L))
        }.sortedByDescending { it.millis }
        return JournalState(entries=entries,checks=clock.logs(entries).groupBy { it.date }.mapValues { dayStamp(it.value) },
            prices=listOf(Price(today.minusYears(1),"100".toBigDecimal(),"INR",10)))
    }
    private fun JournalState.analyze()=Tracking(this,clock,today)
    @Test fun sparseAndPartialDaysNeverBecomeComparisons() {
        assertEquals(listOf("count"),fixture(14).copy(checks=emptyMap()).analyze().story().map { it.key })
        assertFalse(fixture(10).analyze().story().any { it.key in listOf("first","gap","cost") })
        val d=fixture(11)
        assertTrue(d.analyze().story().any { it.key=="first" })
        assertFalse(d.copy(entries=d.entries.drop(1)).analyze().story().any { it.key=="first" })
    }
    @Test fun correctHoursAndGapDirectionWithShiftedDays() {
        val chapters=fixture(14).analyze().story().associateBy { it.key }
        assertEquals(listOf(540f,600f),chapters.getValue("first").values)
        assertTrue(chapters.getValue("first").body.contains("60 minutes later"))
        assertTrue(chapters.getValue("gap").body.contains("60 minutes shorter"))
        assertEquals(listOf(140f,140f),chapters.getValue("cost").values)
        assertEquals(14,chapters.getValue("gap").dates.size)
        assertTrue(chapters.getValue("context").body.contains("7 of 7"))
    }
    @Test fun noCostWhenMixedOrIncomplete() {
        val d=fixture(14)
        val price=Price(today.minusWeeks(1),"50".toBigDecimal(),"USD",10)
        listOf(listOf(price),listOf(price)+d.prices).forEach {
            assertFalse(d.copy(prices=it).analyze().story().any { c->c.key=="cost" })
        }
    }
    @Test fun monthBoundariesAndMemoryDates() {
        val t=fixture(35).analyze()
        val month=t.story(YearMonth.of(2026,2))
        assertEquals(28,month.first().values.size)
        assertTrue(month.flatMap { it.dates }.all { it.month==Month.FEBRUARY })
        assertTrue(t.memories().any { it.second.contains("full week") })
        assertFalse(t.memories().any { it.second.contains("smoke-free") })
    }
    @Test fun onlyExplicitAnswersCountAndWalkFiltersActivity() {
        val trial=Experiment(today.minusDays(6),Trial.Walk)
        val rows=Outcome.entries.mapIndexed { i,o -> Pause(i+1L,clock.boundary(today),clock.boundary(today)+120000,2,
            if(o==Outcome.Logged) ActivityChoice.None else ActivityChoice.Walk,o) }
        assertEquals("You marked the urge as passed in 1 of 1 answered pauses. 2 unanswered.",
            trial.summary(JournalState(pauses=rows).analyze()))
        assertFalse(fixture(0).analyze().memories().isNotEmpty())
    }
    @Test fun trialStopsAfterSevenDaysAndUnknownDoesNotCount() {
        val trial=Experiment(today.minusDays(10),Trial.Later,600)
        assertEquals("You met your target on 4 of 7 eligible confirmed days.",trial.summary(fixture(14).analyze()))
        assertEquals("No eligible confirmed days yet.",trial.summary(fixture(0).analyze()))
    }
    @Test fun backupsReadOldFormatAndPreserveTrials() {
        fun encode(d: JournalState)=ByteArrayOutputStream().also { JournalBackup.write(d,it) }.toByteArray()
        val old=fixture(3)
        val body=encode(old).dropLast(36).toByteArray()
        body[11]=1
        assertEquals(old,JournalBackup.read((body+MessageDigest.getInstance("SHA-256").digest(body)).inputStream()))
        val trial=Experiment(today,Trial.Later,600)
        val current=old.copy(experiments=listOf(trial))
        assertEquals(current,JournalBackup.read(encode(current).inputStream()))
        assertThrows(IllegalArgumentException::class.java) {
            JournalBackup.read(encode(old.copy(experiments=listOf(trial,trial))).inputStream())
        }
    }
}
