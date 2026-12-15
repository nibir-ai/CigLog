package dev.nibir.ciglog

import org.junit.Assert.assertEquals
import org.junit.Test

class ClockTest {
    @Test fun clockFollowsFingerAcrossNoonAndMidnight() {
        assertEquals(720, dialMinute(715, 0f, -1f))
        assertEquals(0, dialMinute(1430, 0f, -1f))
        assertEquals(1350, dialMinute(0, -1f, -1f))
        assertEquals(900, dialMinute(720, 1f, 0f))
        assertEquals(360, dialMinute(480, 0f, 1f))
    }
}
