package dev.nibir.ciglog

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.sign

/** A repeatable observation, with the records and the counterexamples behind it. */
internal data class Finding(
    val chapter: Chapter,
    val direction: Int,
    val segment: Int? = null,
    val trial: Trial? = null,
    val supporting: Int,
    val eligible: Int
)

private fun DayRecord.countIn(slot: Int) = logs.count { part(it.time.hour) == slot }
private fun List<Pair<DayRecord, DayRecord>>.evidence() =
    flatMap { (a, b) -> listOf(a.date, b.date) }.distinct()

private fun List<Int>.agreement(direction: Int) = count { it.sign == direction }

/** Compare the same weekdays. A single very large change cannot win a vote. */
internal fun Tracking.segmentShift(): Finding? {
    if (matched.size < 5) return null
    val changes = parts.indices.map { slot ->
        matched.map { (later, earlier) -> later.countIn(slot) - earlier.countIn(slot) }
    }
    val candidates = changes.indices.filter { slot ->
        val d = changes[slot]
        val direction = d.middle().sign.toInt()
        // Searching four slots can surface chance runs. Do not allow an opposite
        // pair. With a longer journal, also check against older weekday medians.
        if (direction == 0 || d.any { it*direction < 0 } ||
            d.agreement(direction) < (if (d.size==7) 6 else d.size)) return@filter false
        val older = matched.mapNotNull { (now, _) ->
            val history = (2L..5L).map { day(now.date.minusWeeks(it)) }
                .filter { it.confirmed }.map { it.countIn(slot) }
            if (history.size < 3) null else (now.countIn(slot)-history.middle()) * direction
        }
        if (older.size >= 5) older.count { it >= 1 } >= older.size-1
        else d.map { abs(it-d.middle()) }.sorted()[d.size/2] <= .5
    }
    val slot = candidates.singleOrNull() ?: return null
    val d = changes[slot]
    val direction = d.middle().sign.toInt()
    val support = d.agreement(direction)
    val total = matched.sumOf { it.first.logs.size - it.second.logs.size }
    val rest = total - d.sum()
    val contrast = when {
        rest == 0 -> "Across the other hours combined, the total stayed the same."
        rest.sign != direction -> "The other hours moved the opposite way, with ${abs(rest)} ${if(rest>0) "more" else "fewer"} in total."
        else -> "The remaining hours accounted for ${abs(rest)} of the ${abs(total)}-entry change."
    }
    val label = parts[slot]
    val wording = if (direction > 0) "more" else "fewer"
    val span = listOf("5–11 am","11 am–4 pm","4–9 pm","9 pm–5 am")[slot]
    val exceptions = d.indices.filter { d[it].sign != direction }.joinToString { matched[it].first.date.shortDate() }
    val older = matched.map { (now,_) ->
        (2L..5L).map { day(now.date.minusWeeks(it)) }.filter { it.confirmed }
    }.filter { it.size >= 3 }
    val crossCheck = older.size >= 5
    val extra = if (crossCheck) " Also checked against earlier weekday medians from weeks three to six." else ""
    return Finding(Chapter("segment", "$label was different",
        "You logged $wording entries ($span) on $support of ${d.size} matched days. $contrast",
        "Compared the last seven completed days with the same weekdays one week earlier. " +
            "The median difference was ${abs(d.middle()).oneDecimal()} entries in this time range. " +
            (if (exceptions.isEmpty()) "Every pair agreed." else "Exceptions include $exceptions.") + extra,
        matched.evidence() + (if (crossCheck) older.flatten().map { it.date } else emptyList()), changes.map { it.sum().toFloat() }), direction, slot,
        if (direction > 0) Trial.Routine else null, support, d.size)
}

/** Match by weekday within each half before checking the six-week trajectory. */
internal fun Tracking.firstTrend(): Finding? {
    val weeks = (0..5).map { w ->
        (0..6).map { n -> day(today.minusDays((42 - w*7 - n).toLong())) }
    }
    fun time(d: DayRecord) = d.first?.takeIf { d.confirmed }?.let(clock::position)
    val slots = (0..6).filter { i -> weeks.all { time(it[i]) != null } }
    if (slots.size < 4) return null
    val medians = weeks.map { w -> slots.map { time(w[it])!! }.middle() }
    val steps = medians.zipWithNext { a,b -> b-a }
    val shift = medians.last() - medians.first()
    val direction = shift.sign.toInt()
    // Score all fifteen week pairs. A small plateau is fine, a single jump is not a trend.
    val concordant = medians.indices.sumOf { i ->
        (0 until i).count { j -> (medians[i]-medians[j])*direction > 0 }
    }
    if (abs(shift) < 20 || concordant < 13 || steps.any { it * direction < -8 } ||
        steps.maxOf { abs(it) } > abs(shift)*.65) return null
    val support = slots.count { i ->
        (time(weeks.last()[i])!! - time(weeks.first()[i])!!) * direction >= 15
    }
    if (support * 4 < slots.size * 3) return null
    val dates = weeks.flatMap { w -> slots.map { w[it].date } }
    val label = if (direction > 0) "later" else "earlier"
    val weekdays = slots.filter { weeks.first()[it].date.dayOfWeek.value <= 5 }
    val weekends = slots - weekdays.toSet()
    fun delta(i: Int) = time(weeks.last()[i])!! - time(weeks.first()[i])!!
    val contrast = if (weekends.size == 2 && weekdays.size >= 3 &&
        weekdays.map(::delta).middle() * direction >= 20 && weekends.all { abs(delta(it)) < 10 })
        " Both weekend days changed by less than ten minutes." else ""
    return Finding(Chapter("trend", "Six weeks of first entries",
        "Your typical first log moved ${abs(shift).oneDecimal().removeSuffix(".0")} minutes $label over six weeks.$contrast",
        "Weekly medians since the start of your tracking day, using the same ${slots.size} weekdays each week. " +
            "$support of ${slots.size} shifted at least 15 minutes $label from the first week to the last. " +
            "Only confirmed days with an entry qualify.",
        dates, medians.map { it.toFloat() }), direction, trial = Trial.Later, supporting = support, eligible = slots.size)
}

/** Pick one candidate in the older half and verify it on untouched later dates.
 * Each date has one vote, regardless of how many times an entry was tagged. */
internal fun Tracking.contextLink(): Finding? {
    val days = baseline()
    data class Link(val tag: String, val slot: Int)
    data class Counts(val dates: List<LocalDate>, val hits: Int, val other: Int) {
        val size get() = dates.size
        val passes get() = size >= 6 && hits*4 >= size*3 && (hits-other)*2 >= size
    }
    fun measure(link: Link, rows: List<DayRecord>): Counts {
        var hits = 0
        var other = 0
        val dates = mutableListOf<LocalDate>()
        for (d in rows) {
            val (inside, outside) = d.logs.filter { it.entry.tag != null }.partition { part(it.time.hour) == link.slot }
            if (inside.isEmpty() || outside.isEmpty()) continue
            dates += d.date
            if (inside.any { it.entry.tag == link.tag }) hits++
            if (outside.any { it.entry.tag == link.tag }) other++
        }
        return Counts(dates, hits, other)
    }
    val (newer, older) = days.partition { it.date >= today.minusDays(14) }
    if (minOf(newer.size, older.size) < 6) return null
    val links = older.flatMap { d -> d.logs.mapNotNull { l -> l.entry.tag?.let { Link(it, part(l.time.hour)) } } }.distinct()
    val (link, first) = links.map { it to measure(it, older) }.filter { it.second.passes }
        .maxByOrNull { it.second.hits - it.second.other } ?: return null
    val second = measure(link, newer)
    if (!second.passes) return null
    val n = first.size + second.size
    val hits = first.hits + second.hits
    val slot = parts[link.slot].lowercase()
    return Finding(Chapter("association", "A routine that kept showing up",
        "You tagged “${link.tag}” during the $slot on $hits of $n days, and outside that time on ${first.other + second.other}.",
        "Only confirmed days with tags both inside and outside that time qualify. " +
            "The pattern appeared on ${first.hits}/${first.size} days in the earlier fortnight and ${second.hits}/${second.size} in the next. " +
            "This describes your tags. It cannot explain what prompted a log.",
        first.dates + second.dates, listOf(hits.toFloat(), (first.other + second.other).toFloat())),
        1, link.slot, Trial.Pause, hits, n)
}

private data class PauseContrast(val dates: List<LocalDate>, val ahead: Int, val behind: Int) {
    val qualifies get() = dates.size >= 4 && ahead * 4 >= dates.size * 3 && behind * 4 <= dates.size
}

/** Within-day controls reduce bias from comparing activities on very different days. */
internal fun Tracking.activityLink(): Finding? {
    val rows = data.pauses.groupBy { clock.day(it.start) }
        .filterKeys { it >= today.minusDays(56) && it < today }
    val (recent, prior) = rows.keys.partition { it >= today.minusDays(28) }
    fun compare(activity: ActivityChoice, dates: List<LocalDate>): PauseContrast {
        val used = mutableListOf<LocalDate>()
        var ahead = 0
        var behind = 0
        for (date in dates) {
            val answered = rows.getValue(date).filter { it.outcome == Outcome.Passed || it.outcome == Outcome.Logged }
            val (with, without) = answered.partition { it.activity == activity }
            if (with.isEmpty() || without.isEmpty()) continue
            fun rate(s: List<Pause>) = s.count { it.outcome == Outcome.Passed }.toDouble() / s.size
            used += date
            val delta = rate(with)-rate(without)
            if (delta >= .2) ahead++
            if (delta <= -.2) behind++
        }
        return PauseContrast(used, ahead, behind)
    }
    val (activity, a) = ActivityChoice.entries.drop(1).map { it to compare(it, prior) }
        .filter { it.second.qualifies }.maxByOrNull { it.second.ahead - it.second.behind } ?: return null
    val b = compare(activity, recent)
    if (!b.qualifies) return null
    val dates = a.dates + b.dates
    val unanswered = dates.sumOf { d -> rows.getValue(d).count { it.outcome in listOf(Outcome.Open, Outcome.Closed) } }
    val n = a.ahead + b.ahead
    return Finding(Chapter("activity", "During a pause",
        "On $n of ${dates.size} days, a higher share of pauses ended with “Urge passed” when you chose “${activity.label}”.",
        "Compared answered pauses with and without this activity on the same day. " +
            "The difference reached 20 percentage points on ${a.ahead}/${a.dates.size} days in the first four weeks and ${b.ahead}/${b.dates.size} in the next. " +
            "$unanswered unanswered pauses excluded. The situations may have differed.",
        dates, listOf(n.toFloat(), (dates.size-n).toFloat())),
        1, trial = if (activity == ActivityChoice.Walk) Trial.Walk else Trial.Pause, supporting = n, eligible = dates.size)
}

internal fun Tracking.evaluateExperiment(e: Experiment): Finding? {
    if (e.end >= today) return null
    val pauseTrial = e.trial == Trial.Pause || e.trial == Trial.Walk
    val sessions = if (pauseTrial) data.pauses.filter {
        (e.trial == Trial.Pause || it.activity == ActivityChoice.Walk) &&
            (it.outcome == Outcome.Passed || it.outcome == Outcome.Logged)
    }.groupBy { clock.day(it.start) } else emptyMap()
    fun score(d: DayRecord): Double? {
        if (pauseTrial) {
            val rows = sessions[d.date] ?: return null
            return 100.0 * rows.count { it.outcome == Outcome.Passed } / rows.size
        }
        if (!d.confirmed) return null
        return when (e.trial) {
            Trial.Later -> d.first?.let { clock.position(it).toDouble() }
            Trial.Context -> if (d.logs.isEmpty()) null else 100.0 * d.logs.count { it.entry.tag != null } / d.logs.size
            Trial.Routine -> -d.logs.count { Math.floorMod(it.time.toLocalTime().minutes()-e.minute,1440)<60 }.toDouble()
            else -> null
        }
    }
    // Day one may include entries before the user opted in. Exclude it from comparisons.
    val pairs = (1L..6L).map { e.start.plusDays(it) }.map { day(it) to day(it.minusWeeks(1)) }
        .filter { score(it.first) != null && score(it.second) != null }
    if (pairs.size < 4) return null
    val deltas = pairs.map { (now, before) -> score(now)!! - score(before)!! }
    val threshold = when(e.trial) { Trial.Later -> 10.0; Trial.Routine -> 1.0; else -> 20.0 }
    val shift = deltas.sorted().let { (it[it.size/2]+it[(it.size-1)/2])/2 }
    val direction = shift.sign.toInt()
    val n = deltas.count { it*direction >= threshold }
    if (abs(shift) < threshold || n*4 < pairs.size*3) return null
    val amount = abs(shift).oneDecimal().removeSuffix(".0")
    val metric = when(e.trial) {
        Trial.Later -> "the first log was $amount minutes ${if(direction>0) "later" else "earlier"}"
        Trial.Routine -> "you logged $amount ${if(direction>0) "fewer" else "more"} entries during your chosen hour"
        else -> {
            val name = if (pauseTrial) "share of answered pauses marked “Urge passed”" else "share of tagged entries"
            "the $name was $amount percentage points ${if(direction>0) "higher" else "lower"}"
        }
    }
    return Finding(Chapter("experiment","What changed during your experiment",
        "Compared with the previous week, $metric (median change).",
        "${e.trial.title} · ${e.start.shortDate()}. Day one excluded. $n of ${pairs.size} matching weekdays moved in that direction by at least " +
            when(e.trial) { Trial.Later -> "10 minutes."; Trial.Routine -> "one entry."; else -> "20 percentage points." } +
            " Other changes could explain this difference.", pairs.evidence()),
        direction, trial = e.trial, supporting = n, eligible = pairs.size)
}

internal fun Tracking.connections(): List<Finding> = listOfNotNull(
    data.experiments.firstOrNull { it.end < today && it.end >= today.minusDays(28) }?.let(::evaluateExperiment),
    segmentShift(), firstTrend(), contextLink(), activityLink()
)
