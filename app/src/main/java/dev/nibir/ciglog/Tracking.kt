package dev.nibir.ciglog

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.*
import java.util.Currency
import java.security.MessageDigest
import java.util.Base64

/** Keep real clock times in the journal. Only the grouping boundary changes. */
data class DayClock(val zone: ZoneId, val start: Int = 0) {
    init { require(start in 0..1439) }
    fun boundary(date: LocalDate): Long {
        val local = date.atTime(minuteTime(start))
        val transition = zone.rules.getTransition(local)
        // A missing boundary starts at the first real instant after the gap.
        return (if (transition?.isGap == true) transition.instant else local.atZone(zone).toInstant()).toEpochMilli()
    }
    fun day(millis: Long): LocalDate {
        val date = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
        return if (millis < boundary(date)) date.minusDays(1) else date
    }
    fun atDay(date: LocalDate, time: LocalTime): LocalDateTime {
        val local = date.atTime(time)
        return if (local.atZone(zone).toInstant().toEpochMilli() < boundary(date)) local.plusDays(1) else local
    }
    fun position(minute: Int) = Math.floorMod(minute - start, 1440)
    fun logs(entries: List<Entry>) = entries.map { Log(it, it.local(zone), day(it.millis)) }
}

fun minuteTime(value: Int): LocalTime = LocalTime.of(value / 60, value % 60)
fun LocalTime.minutes() = hour * 60 + minute

enum class Focus(val title: String) {
    Journal("Just track"), First("Start later"), Limit("Daily maximum"), Gap("Longer gaps"),
    Window("Smoke-free routine"), Pauses("Just use pauses"), Quit("Quit smoking")
}

data class Plan(
    val from: LocalDate, val focus: Focus, val value: Int = 0, val end: Int = 0,
    val review: LocalDate? = null, val quiet: Boolean = true, val paused: Boolean = false,
    val quit: LocalDate? = null, val reason: String = ""
) {
    val active get() = focus != Focus.Journal && !paused
    val quietLogging get() = focus != Focus.Journal && quiet
    init {
        require(reason.length <= 240 && value in 0..1439 && end in 0..1439)
        when (focus) {
            Focus.Gap -> require(value > 0)
            Focus.Window -> require(value != end)
            Focus.Quit -> require(quit != null)
            else -> Unit
        }
    }

    /** Null means this day can't be scored for this goal. */
    fun met(day: DayRecord, clock: DayClock): Boolean? {
        if (!day.confirmed || !active) return null
        return when (focus) {
            Focus.First -> day.first?.let { clock.position(it) >= clock.position(value) }
            Focus.Limit -> day.logs.size <= value
            Focus.Window -> day.logs.none { log ->
                val minute = log.time.toLocalTime().minutes()
                if (end > value) minute in value until end else minute >= value || minute < end
            }
            Focus.Quit -> if (day.date >= requireNotNull(quit)) day.logs.isEmpty() else null
            Focus.Gap -> if (day.gaps.isEmpty()) null else day.gaps.all { it >= value }
            else -> null
        }
    }
}

enum class ActivityChoice(val label: String) {
    None("No activity"), Water("Get water"), Walk("Take a walk"), Routine("Change routine"), Breathe("Breathe slowly")
}
enum class Outcome(val label: String) {
    Open("Unanswered"), Passed("Urge passed"), Logged("Cigarette logged"), Closed("Unanswered")
}

val pauseLengths = listOf(2, 5, 10)
val contexts = listOf("After meals", "Coffee", "Stress", "Social", "Break", "Boredom", "Other")

data class Pause(
    val id: Long, val start: Long, val deadline: Long, val length: Int, val activity: ActivityChoice,
    val outcome: Outcome = Outcome.Open, val entryId: Long? = null
) {
    init { require(length in pauseLengths && deadline >= start && id > 0) }
    fun remaining(now: Long) = ((deadline - now).coerceIn(0, length * 60_000L) + 999) / 1000
}

data class Price(val from: LocalDate, val amount: BigDecimal, val currency: String, val size: Int) {
    init {
        require(size in 1..1000 && amount.signum() > 0 && amount.scale() in 0..4 && amount.precision() <= 12)
        Currency.getInstance(currency)
    }
}
data class CostLine(val price: Price, val count: Int) {
    val estimated: BigDecimal get() = price.amount.multiply(count.toBigDecimal())
        .divide(price.size.toBigDecimal(), 8, RoundingMode.HALF_UP)
}

data class WeeklyCosts(val currency: String, val current: BigDecimal, val previous: BigDecimal)

data class TrackingOptions(val start: Int = 0, val length: Int = 5) {
    init { require(start in 0..1439 && length in pauseLengths) }
}

data class JournalState(
    val entries: List<Entry> = emptyList(),
    val plans: List<Plan> = emptyList(),
    val checks: Map<LocalDate, String> = emptyMap(),
    val pauses: List<Pause> = emptyList(),
    val prices: List<Price> = emptyList(),
    val options: TrackingOptions = TrackingOptions(),
    val experiments: List<Experiment> = emptyList()
) {
    fun plan(date: LocalDate) = plans.firstOrNull { it.from <= date }
    val openPause get() = pauses.firstOrNull { it.outcome == Outcome.Open }
    fun costs(logs: List<Log>): List<CostLine> = logs.groupingBy { log ->
        prices.firstOrNull { it.from <= log.date }
    }.eachCount().mapNotNull { (price, count) -> price?.let { CostLine(it, count) } }
}

// A confirmation belongs to the exact set of timestamps the user reviewed.
// Backdating invalidates it. Undo restores the match, including for an empty day.
fun dayStamp(logs: List<Log>): String {
    if (logs.isEmpty()) return ""
    val digest = MessageDigest.getInstance("SHA-256")
    logs.forEach { digest.update("${it.entry.id}@${it.entry.millis},".toByteArray()) }
    return Base64.getEncoder().encodeToString(digest.digest())
}

data class DayRecord(val date: LocalDate, val logs: List<Log>, val confirmed: Boolean, val plan: Plan?) {
    val first = logs.lastOrNull()?.time?.toLocalTime()?.minutes()
    val gaps = logs.zipWithNext { a, b -> (a.entry.millis - b.entry.millis) / 60_000L }
    val status get() = when {
        confirmed && logs.isEmpty() -> "Smoke-free"
        confirmed -> "Complete"
        logs.isEmpty() -> "Unknown"
        else -> "Unconfirmed"
    }
}

class Tracking(val data: JournalState, val clock: DayClock, val today: LocalDate) {
    internal val links by lazy { connections() }
    val logs = clock.logs(data.entries)
    private val grouped = logs.groupBy { it.date }
    val confirmed = data.checks.filter { (date, stamp) ->
        date < today && stamp == dayStamp(grouped[date].orEmpty())
    }.keys
    val plan = data.plan(today)
    val active = plan?.takeIf { it.active }
    val quiet = plan?.quietLogging == true
    fun day(date: LocalDate) = DayRecord(date, grouped[date].orEmpty(), date in confirmed, data.plan(date))
    val recent = (1L..7L).map { day(today.minusDays(it)) }
    val previous = recent.map { day(it.date.minusWeeks(1)) }
    val matched = recent.zip(previous).filter { it.first.confirmed && it.second.confirmed }
    val mornings = matched.filter { it.first.first != null && it.second.first != null }
    val pauses = data.pauses.filter { clock.day(it.start) in today.minusDays(7)..today.minusDays(1) }
    val scores = recent.mapNotNull { day -> day.plan?.met(day, clock)?.let { day.plan.focus to it } }
        .groupBy({ it.first }, { it.second })
    val averageChange = matched.takeIf { it.size >= 4 }?.let { pairs ->
        pairs.sumOf { it.first.logs.size - it.second.logs.size }.toDouble() / pairs.size
    }
    val firstChange = mornings.takeIf { it.size >= 4 }?.let { pairs ->
        median(pairs.map { clock.position(requireNotNull(it.first.first)) }) -
            median(pairs.map { clock.position(requireNotNull(it.second.first)) })
    }
    val gapDays = matched.filter { it.first.gaps.isNotEmpty() && it.second.gaps.isNotEmpty() }
    val gapChange = gapDays.takeIf { it.size >= 4 }?.let { pairs ->
        pairs.map { it.first.gaps.average() - it.second.gaps.average() }.average()
    }
    // Compare the same weekdays and suppress mixed currencies or incomplete pricing.
    val weeklyCosts: WeeklyCosts? by lazy {
        if (matched.size < 4 || data.prices.isEmpty()) return@lazy null
        val recentLogs = matched.flatMap { it.first.logs }
        val priorLogs = matched.flatMap { it.second.logs }
        val current = data.costs(recentLogs)
        val prior = data.costs(priorLogs)
        if (current.sumOf { it.count } != recentLogs.size || prior.sumOf { it.count } != priorLogs.size)
            return@lazy null
        val currency = (current + prior).map { it.price.currency }.distinct().singleOrNull() ?: return@lazy null
        WeeklyCosts(currency, current.sumOf { it.estimated }, prior.sumOf { it.estimated })
    }
    private fun median(values: List<Int>): Double {
        val sorted = values.sorted()
        return (sorted[sorted.size / 2] + sorted[(sorted.size - 1) / 2]) / 2.0
    }
}

fun nextReminder(now: Instant, zone: ZoneId, minute: Int): Instant {
    val local = now.atZone(zone).toLocalDate()
    fun at(day: LocalDate) = day.atTime(minuteTime(minute)).atZone(zone).toInstant()
    return at(local).takeIf { it.isAfter(now) } ?: at(local.plusDays(1))
}

fun DayRecord.symbol(today: LocalDate) = when {
    date == today -> logs.size.toString()
    confirmed && logs.isNotEmpty() -> "✓${logs.size}"
    !confirmed && logs.isEmpty() -> "–"
    else -> logs.size.toString()
}

fun DayRecord.spoken(today: LocalDate) = date.shortDate() + ", " + when {
    date == today -> "${logs.size} logged so far"
    logs.isEmpty() -> status
    else -> "${logs.size} logged, $status"
}

fun Tracking.reopenedBy(newStart: Int, now: Long): Set<LocalDate> {
    val shifted = clock.copy(start = newStart)
    val date = shifted.day(now)
    val grouped = shifted.logs(data.entries).groupBy { it.date }
    return confirmed.filterTo(mutableSetOf()) { it >= date || dayStamp(grouped[it].orEmpty()) != data.checks[it] }
}

fun JournalState.recordRange(zone: ZoneId): ClosedRange<LocalDate>? {
    val clock = DayClock(zone, options.start)
    val dates = buildList {
        entries.minOfOrNull { it.millis }?.let { add(clock.day(it)) }
        entries.maxOfOrNull { it.millis }?.let { add(clock.day(it)) }
        addAll(checks.keys)
        plans.forEach { add(it.from) }
        prices.forEach { add(it.from) }
        pauses.forEach { add(clock.day(it.start)) }
        experiments.forEach { add(it.start) }
    }
    if (dates.isEmpty()) return null
    return dates.min()..dates.max()
}
