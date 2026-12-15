package dev.nibir.ciglog

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.*
import java.math.RoundingMode
import java.util.Currency
import kotlin.math.abs

private fun Tracking.pauseSummary(): String {
    val passed = pauses.count { it.outcome == Outcome.Passed }
    val logged = pauses.count { it.outcome == Outcome.Logged }
    if (pauses.isEmpty()) return "No pauses recorded"
    return "$passed marked urge passed · $logged logged · ${pauses.size - passed - logged} unanswered"
}

private fun Tracking.trend(): String {
    val delta = averageChange ?: return "${matched.size} of 4 matching weekdays confirmed. " +
        if (matched.size == 3) "Review one more pair to compare." else "Review dates you remember."
    return when {
        delta == 0.0 -> "The same average on ${matched.size} matched days"
        else -> "${abs(delta).oneDecimal()} ${if (delta > 0) "more" else "fewer"} per day across ${matched.size} matched weekdays"
    }
}

@Composable
fun WeeklyCard(tools: TrackTools) {
    val t = tools.tracking
    Column(Modifier.fillMaxWidth().background(palette.surfaceContainer, panel)
        .clickable { tools.open(Panel.Review) }.padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Weekly review", Modifier.weight(1f), style = type.titleMedium)
            Glyph(Mark.Arrow, 20.dp)
        }
        Note("Last 7 completed days · ${t.recent.last().date.format(format("MMM d"))} – ${t.recent.first().date.format(format("MMM d"))}")
        t.active?.let { plan ->
            Text(tools.label(plan), style = type.titleSmall)
            t.scores[plan.focus]?.let { scores ->
                Note("Goal met on ${scores.count { it }} of ${scores.size} eligible days, using each day’s target.")
            }
        }
        Note(t.trend())
        if (t.pauses.isNotEmpty()) Note(t.pauseSummary())
        Text("${t.recent.count { it.confirmed }} of 7 days confirmed", style = type.labelMedium, color = palette.tertiary)
    }
}

@Composable
private fun Evidence(
    tools: TrackTools, title: String, description: String, rows: List<DayRecord>,
    expandedByDefault: Boolean = false
) {
    var expanded by rememberSaveable { mutableStateOf(expandedByDefault) }
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)
        .background(palette.surfaceContainer, panel).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = type.titleSmall)
                Note(description)
            }
            Text(if (expanded) "Hide" else "Dates", color = palette.tertiary, style = type.labelMedium)
        }
        if (expanded) rows.forEach { day ->
            HorizontalDivider(color = palette.outlineVariant)
            Column(Modifier.fillMaxWidth().clickable { tools.showDay(day.date) }.padding(vertical = 9.dp)) {
                val formatted = day.date.format(format("EEE, MMM d"))
                Text("$formatted · ${day.status}", style = type.titleSmall)
                if (day.logs.isNotEmpty()) {
                    val first = day.first?.let { " · First ${tools.time(it)}" }.orEmpty()
                    val gap = if (day.gaps.isEmpty()) "" else " · Mean gap ${duration(day.gaps.average().toLong())}"
                    Note("${day.logs.size} logged$first$gap")
                }
                day.plan?.takeIf { it.active }?.let { plan ->
                    val score = when (plan.met(day, tools.tracking.clock)) {
                        true -> " · Met"
                        false -> " · Outside goal"
                        null -> ""
                    }
                    Note(tools.label(plan) + score)
                }
                tools.tracking.data.costs(day.logs).forEach { row ->
                    Note("${row.count} × ${row.price.currency} ${row.price.amount.toPlainString()} / ${row.price.size}")
                }
            }
        }
    }
}

private fun List<Pair<DayRecord, DayRecord>>.dates() = flatMap { listOf(it.first, it.second) }

@Composable
fun ReviewDetails(tools: TrackTools) {
    val t = tools.tracking
    val start = t.recent.last().date
    val end = t.recent.first().date
    val pairs = t.recent.zip(t.previous)
    Text("Weekly review", style = type.headlineMedium)
    Note("Last 7 completed days · ${start.shortDate()} – ${end.shortDate()} compared with ${start.minusWeeks(1).shortDate()} – ${end.minusWeeks(1).shortDate()}")
    val focus = t.active?.focus
    t.scores.entries.sortedByDescending { it.key == focus }.forEach { (goal, scores) ->
        val days = t.recent.filter { it.plan?.focus == goal && it.plan.met(it, t.clock) != null }
        key(goal) {
            Evidence(tools, goal.title, "${scores.count { it }} of ${scores.size} eligible days met the goal in effect.", days)
        }
    }
    if (focus == Focus.Pauses || t.pauses.isNotEmpty()) {
        SettingRow(Mark.Clock, "Pauses this period · ${t.pauseSummary()}") { tools.open(Panel.Sessions) }
    }
    Evidence(tools, "Daily count", t.trend(), if (t.averageChange == null)
        pairs.filterNot { it in t.matched }.dates() else t.matched.dates())
    t.firstChange?.let { delta ->
        val shift = if (delta == 0.0) "unchanged" else "${abs(delta).oneDecimal()} min ${if (delta < 0) "earlier" else "later"}"
        Evidence(tools, "Typical first log", "Median $shift across ${t.mornings.size} matched days.", t.mornings.dates())
    }
    t.gapChange?.let { delta ->
        val shift = if (delta == 0.0) "unchanged" else "${abs(delta).oneDecimal()} min ${if (delta < 0) "shorter" else "longer"}"
        Evidence(tools, "Average daily gap", "$shift across ${t.gapDays.size} matched days.", t.gapDays.dates())
    }
    t.weeklyCosts?.let { costs ->
        val digits = Currency.getInstance(costs.currency).defaultFractionDigits.coerceAtLeast(0)
        val current = costs.current.setScale(digits, RoundingMode.HALF_UP)
        val prior = costs.previous.setScale(digits, RoundingMode.HALF_UP)
        Evidence(tools, "Estimated cost", "${costs.currency} $current across ${t.matched.size} matched days, compared with $prior the week before.", t.matched.dates())
    }
    Evidence(tools, "Both weeks", "Tap any date to check your entries. Leave uncertain days unknown.", pairs.dates())
    SettingRow(Mark.Date, "Confirm days") { tools.open(Panel.Confirm) }
    if (focus != Focus.Pauses && t.pauses.isEmpty()) {
        SettingRow(Mark.Clock, "Pause history and activities") { tools.open(Panel.Sessions) }
    }
    val plan = t.active
    if (plan != null) {
        Text("What feels right next?", style = type.titleMedium)
        Note(tools.label(plan))
        PrimaryAction("Keep for another week") {
            tools.save("Review scheduled for next week") { savePlan(plan.copy(from = t.today, review = t.today.plusWeeks(1))) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton({ tools.open(Panel.Plan) }) { Text("Adjust") }
            TextButton({ tools.save("Plan paused") { savePlan(plan.copy(from = t.today, paused = true)) } }) { Text("Pause plan") }
            TextButton({ tools.save("Review skipped") { savePlan(plan.copy(from = t.today, review = null)) } }) { Text("Skip") }
        }
    } else SettingRow(Mark.Gear, "My plan") { tools.open(Panel.Plan) }
}

@Composable
fun ConfirmDays(tools: TrackTools) {
    val tracking = tools.tracking
    var end by rememberSaveable { mutableStateOf(tracking.today.minusDays(1)) }
    val days = (0L..6L).map { tracking.day(end.minusDays(it)) }
    var selected by rememberSaveable(end, tracking.data.checks) {
        mutableStateOf(days.filter { it.confirmed }.map { it.date.toString() })
    }
    val changed = days.filter { it.confirmed != (it.date.toString() in selected) }
    val changes = changed.associate { d -> d.date to if (d.confirmed) null else dayStamp(d.logs) }
    var pending by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    fun switch(target: LocalDate) {
        val next = minOf(target, tracking.today.minusDays(1))
        if (changes.isEmpty() || next == end) end = next else pending = next
    }
    pending?.let { next ->
        AlertDialog(onDismissRequest = { pending = null }, title = { Text("Save these days?") },
            text = { Text("You have ${changed.size} unsaved day selections. Save them before changing weeks?") },
            confirmButton = { TextButton({
                tools.journal.perform({ confirm(changes) }) { ok ->
                    if (ok) end = next else tools.notify("Couldn’t save. Your selections are still here.")
                    pending = null
                }
            }) { Text("Save") } },
            dismissButton = { TextButton({ pending = null; end = next }) { Text("Discard") } })
    }
    Text("Confirm days", style = type.headlineMedium)
    Note("Select a day only if all entries are here. Selecting an empty day confirms it was smoke-free. Leave missing days unchecked.")
    DateRow("Week ending", end, ::switch)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton({ switch(end.minusWeeks(1)) }) { Text("Earlier week") }
        TextButton({ switch(end.plusWeeks(1)) },
            enabled = end < tracking.today.minusDays(1)) { Text("Next week") }
    }
    days.forEach { day ->
        val key = day.date.toString()
        val checked = key in selected
        val label = if (day.logs.isEmpty()) "Smoke-free" else "Complete · ${day.logs.size} logged"
        Row(Modifier.fillMaxWidth().clickable {
            selected = if (checked) selected - key else selected + key
        }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(day.date.format(format("EEE, MMM d")), style = type.titleSmall)
                Note(if (checked) label else if (day.logs.isEmpty()) "Unknown · confirm smoke-free" else "${day.logs.size} logged · confirm complete")
            }
            Checkbox(checked, null)
        }
    }
    if (changes.isNotEmpty()) Note("${changes.size} unsaved day selections")
    PrimaryAction(if (changes.isEmpty()) "Done" else "Save days") {
        val prior = changes.keys.associateWith { tracking.data.checks[it] }
        if (changes.isEmpty()) tools.open(null)
        else tools.save("Day confirmations saved", undo = { confirm(prior) }) { confirm(changes) }
    }
}

@Composable
fun Sessions(tools: TrackTools) {
    val tracking = tools.tracking
    val pauses = tracking.data.pauses
    var deleting by rememberSaveable { mutableStateOf(false) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    Text("Pause history", style = type.headlineMedium)
    Note("Last seven completed days · ${tracking.pauseSummary()}")
    if (pauses.isEmpty()) Note("Your pauses will appear here. Unanswered pauses stay separate from cigarette logs.")
    else {
        Text("Activities · all time", style = type.titleMedium)
        pauses.groupBy { it.activity }.forEach { (activity, rows) ->
            Note("${activity.label} · ${rows.count { it.outcome == Outcome.Passed }} marked urge passed, " +
                "${rows.count { it.outcome == Outcome.Logged }} logged, ${rows.count { it.outcome == Outcome.Open || it.outcome == Outcome.Closed }} unanswered")
        }
        TextButton({ deleting = true }) { Text("Delete pause history", color = palette.error) }
        if (deleting) AlertDialog(onDismissRequest = { deleting = false }, title = { Text("Delete all pauses?") },
            text = { Text("This also closes the current timer. Your cigarette journal will stay intact.") },
            confirmButton = { TextButton({ tools.save("Pause history deleted") { clearPauses() } }) { Text("Delete pauses") } },
            dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } })
        pauses.drop(page * 20).take(20).forEach { p ->
            HorizontalDivider(color = palette.outlineVariant)
            val time = Instant.ofEpochMilli(p.start).atZone(tracking.clock.zone)
            Text("${time.toLocalDate().shortDate()} · ${tools.time(time.toLocalTime().minutes())}",
                Modifier.padding(top = 10.dp), style = type.titleSmall)
            Note("${p.length} min · ${p.activity.label} · ${p.outcome.label}")
        }
        Row {
            if (page > 0) TextButton({ page-- }) { Text("Newer") }
            if (pauses.size > (page + 1) * 20) TextButton({ page++ }) { Text("Older") }
        }
    }
}

@Composable
fun ContextAndCost(stats: Insights, tools: TrackTools) {
    val tags = stats.logs.mapNotNull { it.entry.tag }
    val costs = tools.tracking.data.costs(stats.logs)
    if (tags.isNotEmpty()) {
        Text("Contexts", style = type.titleMedium)
        Note("${tags.size} of ${stats.total} entries tagged")
        tags.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.forEach { (tag, count) ->
            Text("$tag · $count of ${tags.size} tagged", style = type.bodyMedium)
        }
        Spacer(Modifier.height(12.dp))
    }
    if (tools.tracking.data.prices.isNotEmpty()) {
        Text("Estimated cost", style = type.titleMedium)
        costs.groupBy { it.price.currency }.forEach { (code, rows) ->
            val digits = Currency.getInstance(code).defaultFractionDigits.coerceAtLeast(0)
            val sum = rows.sumOf { it.estimated }.setScale(digits, RoundingMode.HALF_UP)
            Text("$code $sum", style = type.titleLarge)
            rows.forEach { Note("${it.count} logged × ${it.price.amount.toPlainString()} / ${it.price.size} per pack") }
        }
        Note("${costs.sumOf { it.count }} of ${stats.total} entries priced. Estimates use your logged consumption.")
    }
}
