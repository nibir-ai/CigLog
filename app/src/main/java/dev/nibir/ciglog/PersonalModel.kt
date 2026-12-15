package dev.nibir.ciglog

import java.time.Instant
import java.time.LocalDate
import kotlin.math.abs

/** All history precedes the prediction date. Never forecast when to smoke. */
internal data class Baseline(
    val typical: Double, val lower: Int, val upper: Int, val method: String,
    val training: List<LocalDate>, val validation: List<LocalDate>, val error: Double?, val pooledError: Double?
)

private enum class Grouping(val label: String) {
    All("all days"), WeekPart("weekdays or weekends"), Weekday("same weekday");
    fun matches(a: LocalDate,b: LocalDate) = when(this) {
        All -> true
        WeekPart -> (a.dayOfWeek.value <= 5) == (b.dayOfWeek.value <= 5)
        Weekday -> a.dayOfWeek == b.dayOfWeek
    }
}

internal fun Tracking.personalBaseline(at: Long): Baseline? {
    if (clock.day(at) != today) return null
    val minute = clock.position(Instant.ofEpochMilli(at).atZone(clock.zone).toLocalTime().minutes())
    val counts = (84L downTo 1L).map { today.minusDays(it) }.filter { it in confirmed }.associateWith { date ->
        day(date).logs.count { clock.position(it.time.toLocalTime().minutes()) <= minute }
    }
    if (counts.size < 7) return null
    fun history(d: LocalDate, g: Grouping) = counts.filterKeys {
        it < d && it >= d.minusDays(56) && g.matches(d,it)
    }
    val scores = mutableMapOf<Grouping, Pair<Double, Double>>()
    val holdout = counts.keys.filter { it >= today.minusDays(21) }
    if (holdout.size >= 14) {
        for (g in listOf(Grouping.WeekPart, Grouping.Weekday)) {
            val errors = holdout.mapNotNull { d ->
                val local = history(d,g)
                if (local.size < 4) return@mapNotNull null
                val y = counts.getValue(d)
                abs(local.values.toList().middle()-y) to abs(history(d,Grouping.All).values.toList().middle()-y)
            }
            if (errors.size != holdout.size || history(today,g).size < 5) continue
            val personal = errors.map { it.first }.average()
            val pooled = errors.map { it.second }.average()
            // Require an improvement in both halves so one lucky week cannot choose a model.
            val halves = listOf(errors.take(errors.size/2),errors.drop(errors.size/2))
            if (personal + .25 <= pooled && personal <= pooled*.8 &&
                halves.all { half -> half.sumOf { it.first } < half.sumOf { it.second } })
                scores[g] = personal to pooled
        }
    }
    val method = scores.minByOrNull { it.value.first }?.key ?: Grouping.All
    val rows = history(today,method)
    if (rows.size < (if(method==Grouping.All) 7 else 5)) return null
    val sorted = rows.values.sorted()
    return Baseline(sorted.middle(),sorted[(sorted.size-1)/4],sorted[((sorted.size-1)*3+3)/4],
        method.label, rows.keys.toList(), if(method==Grouping.All) emptyList() else holdout,
        scores[method]?.first,scores[method]?.second)
}

internal fun Tracking.todayDifference(now: Long): Chapter? {
    val current = day(today).logs.filter { it.entry.millis <= now }
    if (current.isEmpty()) return null
    val b = personalBaseline(now) ?: return null
    val count = current.size
    if (abs(count-b.typical) < 2 || count in b.lower..b.upper) return null
    val detail = if (b.error == null) "A narrower comparison hasn’t consistently improved on all days."
        else "Testing ${b.validation.size} past days using only earlier records reduced average absolute error from ${b.pooledError!!.oneDecimal()} to ${b.error.oneDecimal()} entries."
    val typical = if (b.lower == b.upper) "usual count by this time was ${b.lower}" else "usual range by this time was ${b.lower}–${b.upper}"
    return Chapter("today","Today so far",
        "You’ve logged $count so far. Your $typical.",
        "Middle half of ${b.training.size} confirmed days (${b.method}) through this minute. $detail Today is still open.",
        (listOf(today)+b.training+b.validation).distinct())
}

internal fun Chapter.topic() = when(key) {
    "association" -> "context"
    "activity" -> "pause"
    "trend" -> "first"
    "segment" -> "hour"
    else -> key
}

internal fun Trial.topic() = when(this) {
    Trial.Later -> "first"
    Trial.Routine -> "hour"
    Trial.Pause, Trial.Walk -> "pause"
    Trial.Context -> "context"
}

internal data class Suggestion(val trial: Trial, val reason: String, val dates: List<LocalDate>)

internal fun Tracking.suggestion(weight: (String)->Int, hidden: (String)->Boolean): Suggestion? {
    val baseline = baseline()
    val insights = links
    val focus = when(active?.focus) {
        Focus.First -> Trial.Later
        Focus.Pauses, Focus.Gap, Focus.Quit -> Trial.Pause
        Focus.Window, Focus.Limit -> Trial.Routine
        else -> null
    }
    val peak = patterns(baseline).find { it.key=="hour" }
    val trials = data.experiments.filter { it.end < today }.take(6).mapNotNull { evaluateExperiment(it) }
    return Trial.entries.mapNotNull { trial ->
        if (hidden(trial.topic())) return@mapNotNull null
        val past = trials.filter { it.trial == trial }
        val link = insights.firstOrNull { it.trial == trial && it.chapter.key!="experiment" }
        val prior = past.firstOrNull()
        var score = weight(trial.topic())*2 + (if (trial==focus) 5 else 0) +
            past.sumOf { it.direction }.coerceIn(-2,2)*3 + (if (link!=null) 4 else 0)
        if (prior?.direction == -1) return@mapNotNull null
        val source = when {
            prior != null -> prior.chapter.body + " Repeating it would let you check whether the difference returns." to prior.chapter.dates
            link != null -> link.chapter.body to link.chapter.dates
            trial == focus -> "This fits your current goal, “${active?.focus?.title}”." to emptyList()
            trial == Trial.Routine && peak!=null -> {
                score+=2
                peak.body to peak.dates
            }
            trial == Trial.Later && baseline.count { it.first!=null }>=7 -> {
                score++
                "You have enough confirmed first logs to set a personal starting point." to baseline.filter { it.first!=null }.map { it.date }
            }
            trial == Trial.Context -> "Tagging can help distinguish routines that happen at similar times." to emptyList()
            else -> return@mapNotNull null
        }
        score to Suggestion(trial,source.first,source.second)
    }.maxByOrNull { it.first }?.second
}
