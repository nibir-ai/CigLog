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
            val burn = Burn.start(count.toLong(), 0L, count)
            assertEquals(if (count % 10 == 0) count / 10 else 0, burn.pack)
            assertTrue(burn.refillAt > Burn.PAPER_END)
            assertTrue(burn.refillAt < burn.closeAt)
            assertTrue(burn.closeAt < burn.finishAt)
            assertTrue(burn.finishAt < Burn.LAST_FRAME)
        }
    }

    @Test fun returningToTheJournalResumesAtElapsedTime() {
        val burn = Burn.start(9, 43500L, 9)
        assertEquals(0f, burn.seconds(39000), .001f)
        assertEquals(11.35f, burn.seconds(54850), .001f)
        assertEquals(burn.finishAt, burn.seconds(75000), .001f)
    }
}
