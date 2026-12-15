package dev.nibir.ciglog

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.*

class JournalBackupTest {
    private val day = LocalDate.of(2026, 12, 14)
    private val at = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    private val data = JournalState(
        entries = listOf(Entry(4, at, "Social"), Entry(2, at)),
        plans = listOf(Plan(day, Focus.Quit, review = day.plusWeeks(1), quiet = false, quit = day, reason = "Family ♥"),
            Plan(day.minusDays(2), Focus.First, 510, paused = true)),
        checks = mapOf(day.minusDays(1) to ""),
        pauses = listOf(Pause(2, at, at + 120000, 2, ActivityChoice.Water),
            Pause(1, at - 100000, at + 20000, 2, ActivityChoice.Walk, Outcome.Logged, 4)),
        prices = listOf(Price(day, "250.50".toBigDecimal(), "INR", 20)), options = TrackingOptions(240, 10)
    )

    private fun encode(state: JournalState) =
        ByteArrayOutputStream().also { JournalBackup.write(state, it) }.toByteArray()
    private fun decode(bytes: ByteArray) = JournalBackup.read(bytes.inputStream())

    @Test fun roundTripPreservesAllRecordsAndDuplicateTimes() {
        assertEquals(data, decode(encode(data)))
        assertEquals(JournalState(), decode(encode(JournalState())))
    }

    @Test fun rejectDamagedTruncatedAndTrailingBytes() {
        val file = encode(data)
        assertThrows(Exception::class.java) { decode(file.copyOf(file.size - 9)) }
        assertThrows(Exception::class.java) { decode(file + byteArrayOf(1)) }
        file[file.lastIndex] = (file.last() + 1).toByte()
        assertThrows(Exception::class.java) { decode(file) }
    }

    @Test fun rejectDuplicateIdsOrMultipleOpenTimersEvenWithValidChecksum() {
        val duplicate = data.copy(entries = data.entries + data.entries.last())
        val parallel = data.copy(pauses = data.pauses + data.pauses.first().copy(id = 3))
        listOf(duplicate, parallel, data.copy(entries = emptyList())).forEach {
            assertThrows(IllegalArgumentException::class.java) { decode(encode(it)) }
        }
    }
}
