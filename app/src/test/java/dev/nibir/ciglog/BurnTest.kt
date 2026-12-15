package dev.nibir.ciglog

import org.junit.Assert.*
import org.junit.Test

class BurnTest {
    @Test fun paperBurnsOnlyForwardToTheFilter() {
        assertTrue(Burn.PAPER_END in 15f..20f)
        assertEquals(0f, Burn.consumed(-1f), .00001f)
        var previous = 0f
        for (frame in 0..2200) {
            val amount = Burn.consumed(frame / 100f)
            assertTrue(amount >= previous)
            assertTrue(amount in 0f..1f)
            previous = amount
        }
        assertEquals(1f, Burn.consumed(Burn.PAPER_END), .00001f)
        assertEquals(1f, previous, .00001f)
    }

    @Test fun everyLogRefillsButOnlyEveryTenthCompletesAPack() {
        for (count in 1..55) {
            val burn = Burn(count.toLong(), 0L, count)
            assertEquals(if (count % 10 == 0) count / 10 else 0, burn.pack)
            assertTrue(burn.refillAt > Burn.PAPER_END)
            assertTrue(burn.refillAt < burn.closeAt)
            assertTrue(burn.closeAt < burn.finishAt)
            assertTrue(burn.finishAt < Burn.LAST_FRAME)
        }
    }

    @Test fun boxDepletesThenRefillsFromANewTen() {
        val expected = listOf(9, 8, 7, 6, 5, 4, 3, 2, 1, 10)
        assertEquals(expected, (1..10).map { Burn(it.toLong(), 0, it).packs.availableForRefill })
        assertEquals(2, PackTally(29).completed)
        assertEquals(1, PackTally(29).availableForRefill)
        assertEquals(3, PackTally(30).completed)
        assertEquals(10, PackTally(30).availableForRefill)
        assertEquals(0, PackTally(0).justCompleted)
    }

    @Test fun returningToTheJournalResumesAtElapsedTime() {
        val burn = Burn(9, 43500L, 9)
        assertEquals(0f, burn.seconds(39000), .001f)
        assertEquals(11.35f, burn.seconds(54850), .001f)
        assertEquals(burn.finishAt, burn.seconds(75000), .001f)
    }

    @Test fun widgetBurnUsesCurrentJournalSizeAfterAnOlderEntryIsRemoved() {
        val entries = (30L downTo 1L).map { Entry(it, it * 1000) }
        fun resume(rows: List<Entry>) = Burn.resume(rows, 30, 5000, 6000, 31000)
        assertEquals(3, resume(entries)?.pack)
        val corrected = requireNotNull(resume(entries.dropLast(1)))
        assertEquals(0, corrected.pack)
        assertEquals(2, corrected.packs.completed)
        assertEquals(1, corrected.packs.availableForRefill)
        assertEquals(1f, corrected.seconds(6000), .001f)
        assertNull(resume(entries.drop(1)))
    }

    @Test fun expiredEditedAndPreRebootEntriesCannotRestartABurn() {
        val entries = listOf(Entry(9, 30000))
        assertNull(Burn.resume(entries, 9, 5000, 25000, 50000))
        assertNull(Burn.resume(entries, 9, 5000, 6000, 91000))
        assertNull(Burn.resume(entries, 9, 5000, 4000, 31000))
        assertNull(Burn.resume(emptyList(), 9, 5000, 6000, 31000))
    }
}
