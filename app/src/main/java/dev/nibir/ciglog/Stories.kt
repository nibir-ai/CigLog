package dev.nibir.ciglog

import java.time.*
import java.util.Currency
import java.math.RoundingMode
import kotlin.math.abs

enum class Trial(val title: String) {
    Later("Try a later first log"), Pause("Try a pause"), Walk("Walk during a pause"),
    Routine("Try a smoke-free hour"), Context("Notice your routines")
}

data class Experiment(val start: LocalDate, val trial: Trial, val minute: Int = 0) {
    init { require(minute in 0..1439) }
    val end get() = start.plusDays(6)
    fun summary(t: Tracking): String {
        val days = (0L..6L).map { t.day(start.plusDays(it)) }.filter { it.date < t.today && it.confirmed }
        val sessions = t.data.pauses.filter {
            t.clock.day(it.start) in start..minOf(end, t.today) &&
                (trial != Trial.Walk || it.activity == ActivityChoice.Walk)
        }
        return when (trial) {
            Trial.Pause, Trial.Walk -> pauseText(sessions)
            Trial.Context -> {
                val logs = days.flatMap { it.logs }
                "${logs.count { it.entry.tag != null }} of ${logs.size} entries tagged across ${days.size} confirmed days."
            }
            else -> {
                val eligible = days.filter { trial == Trial.Routine || it.first != null }
                val met = eligible.count { day ->
                    if (trial == Trial.Later) t.clock.position(day.first!!) >= t.clock.position(minute)
                    else day.logs.none { Math.floorMod(it.time.toLocalTime().minutes() - minute, 1440) < 60 }
                }
                if (eligible.isEmpty()) "No eligible confirmed days yet."
                else "You met your target on $met of ${eligible.size} eligible confirmed days."
            }
        }
    }
}

internal fun pauseText(rows: List<Pause>): String {
    val passed = rows.count { it.outcome == Outcome.Passed }
    val answered = passed + rows.count { it.outcome == Outcome.Logged }
    return if (answered == 0) "No answered pauses. ${rows.size} unanswered."
    else "You marked the urge as passed in $passed of $answered answered pauses. ${rows.size - answered} unanswered."
}

internal data class Chapter(
    val key: String, val title: String, val body: String, val why: String,
    val dates: List<LocalDate>, val values: List<Float> = emptyList()
)

internal fun List<Int>.middle(): Double {
    val s = sorted()
    return (s[(size - 1) / 2] + s[size / 2]) / 2.0
}

private fun List<DayRecord>.dates() = map { it.date }.distinct()
private fun List<DayRecord>.firstPosition(clock: DayClock) = mapNotNull { it.first?.let(clock::position) }.middle()
private fun Double.brief() = oneDecimal().removeSuffix(".0")

private fun shift(delta: Double, up: String, down: String) =
    if (abs(delta) < .05) "unchanged" else "${abs(delta).brief()} minutes ${if (delta > 0) up else down}"

internal fun patterns(days: List<DayRecord>): List<Chapter> = buildList {
    val checked = days.filter { it.confirmed }
    if (checked.size < 4) return@buildList
    val logs = checked.flatMap { it.logs }
    val tagged = logs.filter { it.entry.tag != null }
    val tags = tagged.groupBy { it.entry.tag!! }.entries.sortedByDescending { it.value.size }
    tags.firstOrNull()?.let { (tag, hits) ->
        if (tagged.size >= 5 && hits.map { it.date }.distinct().size >= 3 && hits.size > (tags.getOrNull(1)?.value?.size ?: 0))
            add(Chapter("context", "A familiar moment", "“$tag” appeared on ${hits.size} of ${tagged.size} tagged entries.",
                "Your most frequent tag across ${checked.size} confirmed days. Untagged logs tell us nothing about context.",
                checked.dates(), tags.map { it.value.size.toFloat() }))
    }
    val counts = (0..23).map { h -> checked.count { d -> d.logs.any { it.time.hour == h } } }
    val peak = counts.max()
    if (peak >= 3 && counts.count { it == peak } == 1) {
        val hour = counts.indexOf(peak)
        add(Chapter("hour", "A familiar hour", "You logged between ${hour}:00 and ${hour + 1}:00 on $peak of ${checked.size} confirmed days.",
            "The hour that appeared on the most days. Several logs in one hour count once per day.", checked.dates(), counts.map(Int::toFloat)))
    }
    val (weekend, weekdays) = checked.partition { it.date.dayOfWeek.value >= 6 }
    if (weekend.size >= 4 && weekdays.size >= 8) {
        fun avg(rows: List<DayRecord>) = rows.map { it.logs.size }.average()
        if (abs(avg(weekend) - avg(weekdays)) >= .5)
            add(Chapter("weekend", "A different weekend rhythm",
                "You averaged ${avg(weekend).oneDecimal()} logs on weekends and ${avg(weekdays).oneDecimal()} on weekdays.",
                "Compared ${weekend.size} confirmed weekend days with ${weekdays.size} confirmed weekdays, including smoke-free days.",
                checked.dates(), listOf(avg(weekend).toFloat(), avg(weekdays).toFloat())))
    }
}

// Weekly comparisons use the same weekday. A monthly story compares the first
// and last two weeks within the selected month, with no overlap.
internal fun Tracking.story(month: YearMonth? = null): List<Chapter> = buildList {
    val days = month?.let { m -> (1..m.lengthOfMonth()).map { day(m.atDay(it)) } } ?: recent.reversed()
    val valid = days.filter { it.confirmed }
    val dates = days.dates()
    val label = if (month == null) "week" else "month"
    val pairs = if (month == null) matched else days.takeLast(14).zip(days.take(14)).filter { it.first.confirmed && it.second.confirmed }
    val comparison = if (month == null) "the same weekdays one week earlier" else "the last 14 days with the first 14, paired in order"
    val reference = if (month == null) "the same weekdays a week earlier" else "the first two weeks"
    val delta = pairs.sumOf { it.first.logs.size - it.second.logs.size }
    val change = if (pairs.size < 4) "" else when {
        delta == 0 -> " The total stayed the same on ${pairs.size} comparable days."
        else -> " On ${pairs.size} comparable days, you logged ${abs(delta)} ${if (delta > 0) "more" else "fewer"} than on $reference."
    }
    add(Chapter("count", "Your $label in entries",
        if (valid.isEmpty()) "No confirmed days yet. Review only days you remember."
        else "You confirmed ${valid.size} of ${days.size} days with ${valid.sumOf { it.logs.size }} entries.$change",
        "Only confirmed days count. A dash means unconfirmed." + if (pairs.size >= 4) " Comparing $comparison." else " Comparisons need four confirmed pairs.",
        (dates + pairs.map { it.second.date }).distinct(), days.map { if (it.confirmed) it.logs.size.toFloat() else -1f }))

    val mornings = pairs.filter { it.first.first != null && it.second.first != null }
    if (mornings.size >= 4) {
        val old = mornings.map { it.second }.firstPosition(clock)
        val new = mornings.map { it.first }.firstPosition(clock)
        add(Chapter("first", "The start of your day", "Your typical first log was ${shift(new-old,"later","earlier")}.",
            "Median time since your day started across ${mornings.size} pairs, comparing $comparison. Smoke-free days are excluded.",
            mornings.flatMap { listOf(it.first.date, it.second.date) }, listOf(old,new).map { ((it + clock.start) % 1440).toFloat() }))
    }
    val gaps = pairs.filter { it.first.gaps.isNotEmpty() && it.second.gaps.isNotEmpty() }
    if (gaps.size >= 4) {
        val old = gaps.map { it.second.gaps.average() }.average()
        val new = gaps.map { it.first.gaps.average() }.average()
        add(Chapter("gap", "The spaces in between", "Your average gap was ${shift(new-old,"longer","shorter")}.",
            "Each day has equal weight. Only within-day gaps on ${gaps.size} pairs, comparing $comparison.",
            gaps.flatMap { listOf(it.first.date,it.second.date) }, listOf(old.toFloat(),new.toFloat())))
    }
    val sessions = data.pauses.filter { clock.day(it.start) in dates.first()..dates.last() }
    if (sessions.isNotEmpty()) add(Chapter("pause","A moment to pause",pauseText(sessions),
        "Based on pause start dates. Expired or closed timers without an answer are separate.",
        sessions.map { clock.day(it.start) }.distinct()))
    if (pairs.size >= 4 && data.prices.isNotEmpty()) {
        val logs = listOf(pairs.flatMap { it.second.logs }, pairs.flatMap { it.first.logs })
        val priced = logs.map(data::costs)
        val currency = priced.flatten().map { it.price.currency }.distinct().singleOrNull()
        if (currency != null && priced.indices.all { i -> priced[i].sumOf { it.count } == logs[i].size }) {
            val costs = priced.map { rows -> rows.sumOf { it.estimated }.setScale(
                Currency.getInstance(currency).defaultFractionDigits.coerceAtLeast(0), RoundingMode.HALF_UP) }
            add(Chapter("cost","What the logs cost","Estimated cost went from $currency ${costs[0]} to $currency ${costs[1]}.",
                "Dated pack price divided by pack size for every log in ${pairs.size} pairs, comparing $comparison.",
                pairs.flatMap { listOf(it.first.date,it.second.date) }, costs.map { it.toFloat() }))
        }
    }
    addAll(patterns(days))
    if (month == null) links.firstOrNull()?.let { add(it.chapter) }
    val goalDays = valid.filter { it.plan?.met(it,clock) != null }
    if (goalDays.isNotEmpty()) {
        val met = goalDays.count { it.plan?.met(it,clock) == true }
        add(Chapter("goal", "The plan you chose",
            "You met your goal on $met of ${goalDays.size} days we could review.",
            "Each confirmed day uses the goal in place then. Days without enough entries for that goal are excluded.",
            goalDays.dates(),goalDays.map { if(it.plan?.met(it,clock)==true) 1f else 0f }))
    }
}

internal fun List<Chapter>.reflection(): String {
    val connection = find { it.key in setOf("experiment","segment","trend","association","activity") }
    if (connection != null) return connection.body + when(connection.key) {
        "activity" -> " Which pauses felt most helpful?"
        "experiment" -> " Would you like to repeat the experiment to see if that difference returns?"
        "segment" -> " What was different about that part of your day?"
        "trend" -> " What changed about the way you started your days?"
        else -> " Is that a routine you’d like to explore?"
    }
    val first = find { it.key=="first" }
    val gap = find { it.key=="gap" }
    return when {
        first != null && gap != null -> "${first.body} ${gap.body} Which part of your day would you like to understand better?"
        any { it.key=="pause" } -> "Think back to the pauses you recorded. Was there an activity you’d like to try again?"
        any { it.key=="context" } -> "You’ve noticed a recurring context. What changes when that routine is different?"
        any { it.key=="hour" } -> "One hour stood out. Would you like to try a different routine around it?"
        else -> "Keep journaling at your own pace, or choose one small change to explore."
    }
}

internal fun Tracking.baseline() = (1L..28L).map { day(today.minusDays(it)) }.filter { it.confirmed }

internal fun Tracking.observations(now: Long): List<Chapter> = buildList {
    val prior = baseline()
    val current = day(today)
    todayDifference(now)?.let(::add)
    addAll(links.map { it.chapter })
    addAll(story().filter { row ->
        when (row.key) {
            "first","gap","cost" -> row.values.first() != row.values.last()
            "pause" -> pauses.size >= 3
            else -> false
        }
    })
    addAll(patterns(prior))
    if (current.gaps.size >= 2) add(Chapter("space","Between entries",
        "Your longest gap between logs today was ${duration(current.gaps.max())}.",
        "Measured between consecutive entries in this tracking day.",listOf(today)))
    if (recent.first().confirmed) add(Chapter("yesterday","Yesterday’s page",
        if (recent.first().logs.isEmpty()) "You confirmed a smoke-free day yesterday." else "Yesterday you confirmed ${recent.first().logs.size} entries.",
        "From your confirmation in History.",listOf(today.minusDays(1))))
}

internal fun Tracking.memories(): List<Pair<LocalDate,String>> = buildList {
    val days = confirmed.sorted().map(::day)
    days.firstOrNull { it.logs.isEmpty() }?.let { add(it.date to "First confirmed smoke-free day") }
    days.asSequence().windowed(7).firstOrNull { it.first().date.plusDays(6) == it.last().date }?.let {
        add(it.last().date to "First full week of confirmed days")
    }
    days.groupBy { YearMonth.from(it.date) }.values.firstOrNull { it.size >= 14 }?.let {
        add(it[13].date to "First month with 14 confirmed days")
    }
    data.experiments.filter { it.end < today }.minByOrNull { it.start }?.let { add(it.end to "First seven-day experiment finished") }
    days.mapNotNull { d -> d.logs.zipWithNext().filter { (a,b) -> a.time.hour in 6..21 && b.time.hour in 6..21 &&
        a.time.toLocalDate() == b.time.toLocalDate() }.maxOfOrNull { (a,b) -> (a.entry.millis-b.entry.millis)/60000 }?.let { d.date to it } }
        .maxByOrNull { it.second }?.takeIf { it.second > 0 }?.let { add(it.first to "Longest confirmed daytime gap · ${duration(it.second)}") }
    days.asSequence().windowed(21).firstOrNull { window ->
        val totals = window.chunked(7).map { week -> week.sumOf { it.logs.size } }
        window.first().date.plusDays(20) == window.last().date && totals.zipWithNext().all { it.first > it.second }
    }?.let { add(it.last().date to "Two consecutive weekly decreases across 21 confirmed days") }
    val start = (listOfNotNull(logs.lastOrNull()?.date, days.firstOrNull()?.date)).minOrNull()
    if (start != null) {
        val years = today.year - start.year - if (start.withYear(today.year) > today) 1 else 0
        if (years > 0) add(start.plusYears(years.toLong()) to
            "$years ${if (years==1) "year" else "years"} since your earliest journal day")
    }
}.sortedByDescending { it.first }
