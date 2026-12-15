package dev.nibir.ciglog

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale

data class Entry(val id: Long, val millis: Long, val tag: String? = null) {
    fun local(zone: ZoneId): LocalDateTime = Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime()
}

data class Log(val entry: Entry, val time: LocalDateTime, val date: LocalDate = time.toLocalDate())

enum class Period(val title: String, val days: Long?) {
    Week("7 days", 7), Month("30 days", 30), All("All time", null)
}

fun List<Entry>.localLogs(zone: ZoneId) = map { Log(it, it.local(zone)) }

// Input is newest first, from the database. Every boundary is a local calendar
// date, including days of 23 or 25 hours. Gaps use elapsed time instead.
class Insights(history: List<Log>, val today: LocalDate, period: Period, confirmed: Set<LocalDate> = emptySet()) {
    private val start = period.days?.let { today.minusDays(it - 1) }
    private val first = minOf(history.lastOrNull()?.date ?: today, confirmed.minOrNull() ?: today, today)
    val since: LocalDate = start?.coerceAtLeast(first) ?: first
    val logs = history.filter { it.date >= since && it.date <= today }
    val byDate = logs.groupBy { it.date }
    val total = logs.size
    internal val lifetimePacks = PackTally(history.size)
    val days = if (history.isEmpty() && confirmed.isEmpty()) 0 else ChronoUnit.DAYS.between(since, today).toInt() + 1
    val reviewed = confirmed.filterTo(mutableSetOf()) { it >= since && it < today }
    val completedDays = period.days?.minus(1)?.toInt() ?: (days - 1).coerceAtLeast(0)
    val unknownDays = completedDays - (reviewed + byDate.keys.filter { it < today }).size
    val partialDays = byDate.keys.count { it < today && it !in reviewed }
    val averageDays = if (reviewed.isEmpty()) byDate.keys else reviewed
    val dailyAverage = if (averageDays.isEmpty()) 0.0 else averageDays.map { byDate[it]?.size ?: 0 }.average()
    val averageLabel = if (reviewed.isEmpty()) "Per logged day" else "Per confirmed day"
    val hours = IntArray(24).apply { logs.forEach { this[it.time.hour]++ } }
    val peakHours = hours.maxOrNull()?.takeIf { it > 0 }?.let { max ->
        hours.indices.filter { hours[it] == max }
    }.orEmpty()
    val weekdays = DayOfWeek.values().map { day -> logs.count { it.date.dayOfWeek == day } }
    val previousTotal: Int? = if (start != null && period.days != null &&
        !first.isAfter(start.minusDays(period.days))) {
        val previousStart = start.minusDays(period.days)
        history.count { it.date >= previousStart && it.date < start }
    } else null
    val averageGapMinutes: Long? = byDate.values.map { it.size - 1 }.sum().takeIf { it > 0 }?.let { gaps ->
        byDate.values.sumOf { it.first().entry.millis - it.last().entry.millis } / gaps / 60000
    }
    val busiestDay = byDate.maxByOrNull { it.value.size }
    val todayCount = byDate[today]?.size ?: 0
    val week = (6L downTo 0L).map { today.minusDays(it) }.map { it to (byDate[it]?.size ?: 0) }
}

fun Double.oneDecimal() = String.format(Locale.ENGLISH, "%.1f", this)
fun cigarettes(count: Int) = if (count == 1) "cigarette" else "cigarettes"

fun duration(minutes: Long): String = when {
    minutes < 1 -> "<1 min"
    minutes < 60 -> "${minutes}m"
    minutes < 1440 -> "${minutes / 60}h" + if (minutes % 60 == 0L) "" else " ${minutes % 60}m"
    else -> "${minutes / 1440}d" + if (minutes % 1440 < 60) "" else " ${minutes % 1440 / 60}h"
}

fun lastLabel(latest: Entry?, now: Long): String {
    if (latest == null) return "No entries yet"
    val minutes = (now - latest.millis) / 60000
    return if (minutes < 1) "Just now" else "Last ${duration(minutes)} ago"
}

fun hourRange(hour: Int, military: Boolean): String {
    val end = (hour + 1) % 24
    fun number(h: Int) = if (military) h.toString().padStart(2, '0') + ":00" else ((h + 11) % 12 + 1).toString()
    fun suffix(h: Int) = if (military) "" else if (h < 12) " AM" else " PM"
    val startSuffix = if (suffix(hour) == suffix(end)) "" else suffix(hour)
    return number(hour) + startSuffix + "–" + number(end) + suffix(end)
}

fun Insights.peakLabel(military: Boolean): String = when (peakHours.size) {
    0 -> "No logs yet"
    1 -> hourRange(peakHours.single(), military)
    else -> "${peakHours.size} hours tied"
}

/** Boxes are counted from entries, so edits and undo never leave a stale counter. */
internal class PackTally(total: Int) {
    val completed = total / SIZE
    val loose = total % SIZE
    val justCompleted = if (loose == 0) completed else 0
    val availableForRefill = SIZE - loose

    companion object { const val SIZE = 10 }
}

fun packLabel(total: Int): String {
    val packs = PackTally(total)
    val label = if (packs.completed == 1) "1 pack" else "${packs.completed} packs"
    return if (packs.loose == 0) label else "$label + ${packs.loose} loose"
}

// Resolve a twelve-hour clock angle into the nearest minute of a 24-hour day.
internal fun dialMinute(previous: Int, x: Float, y: Float): Int {
    val angle = kotlin.math.atan2(x.toDouble(), -y.toDouble())
    val minute = Math.round(angle * 360 / Math.PI).toInt()
    val delta = Math.floorMod(minute - previous + 360, 720) - 360
    return Math.floorMod(previous + delta, 1440)
}
