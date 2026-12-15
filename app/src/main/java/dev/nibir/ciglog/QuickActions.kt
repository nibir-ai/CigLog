package dev.nibir.ciglog

import android.app.TimePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.*

@Composable
fun RecentActions(last: Entry, tools: TrackTools, recent: Boolean) {
    val time = tools.time(last.local(tools.tracking.clock.zone).toLocalTime().minutes())
    Column(Modifier.fillMaxWidth().padding(horizontal = gutter)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically) {
            Text("Last · $time", style = type.labelMedium, color = palette.onSurfaceVariant)
            TextButton({ tools.quick(last.id, Panel.Tag) }) { Text(last.tag ?: "Tag") }
            TextButton({ tools.quick(last.id, Panel.Time) }) { Text("Edit time") }
        }
        if (recent) TextButton({ tools.remove(last) }, Modifier.align(Alignment.CenterHorizontally)) {
            Text("Undo last log", style = type.labelMedium)
        }
    }
}

fun Tracking.correctionNote(old: Long?, new: Long?): String? {
    val from = old?.let(clock::day)
    val to = new?.let(clock::day)
    val reopened = listOfNotNull(from, to).distinct().filter { it in confirmed }
    val parts = mutableListOf<String>()
    if (from != null && to != null && from != to)
        parts += "Moves from ${from.shortDate()} to ${to.shortDate()}."
    if (reopened.isNotEmpty()) parts += "Reopens ${reopened.joinToString { it.shortDate() }} for review."
    return parts.joinToString(" ").ifBlank { null }
}

@Composable
fun QuickSheet(tools: TrackTools, log: Log, panel: Panel, saving: Boolean, save: (Long, String?) -> Unit) {
    val item = log.entry
    val context = LocalContext.current
    val theme = if (isNight) R.style.DarkPicker else R.style.LightPicker
    val t = tools.tracking
    val zone = t.clock.zone
    val time = log.time.toLocalTime()
    var custom by remember { mutableStateOf<LocalDateTime?>(null) }
    fun stamp(ms: Long): String {
        val local = Instant.ofEpochMilli(ms).atZone(zone)
        return "${local.toLocalDate().shortDate()} · ${tools.time(local.toLocalTime().minutes())}"
    }
    Sheet({ tools.open(null) }) {
        if (panel == Panel.Tag) {
            Text("Tag this log", style = type.headlineMedium)
            Note(stamp(item.millis))
            Chips(contexts, item.tag) { tag -> if (!saving) save(item.millis, tag) }
            if (item.tag != null) TextButton({ save(item.millis, null) }) { Text("Remove tag") }
        } else {
            Text("Edit time", style = type.headlineMedium)
            Note("Logged ${stamp(item.millis)}")
            listOf(5, 15).forEach { minutes ->
                val at = item.millis - minutes * 60_000L
                val problem = t.data.entries.logProblem(at, item, System.currentTimeMillis())
                HorizontalDivider(color = palette.outlineVariant)
                TextButton({ save(at, item.tag) }, enabled = !saving && problem == null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)) {
                    Column(Modifier.fillMaxWidth()) {
                        Text("$minutes min earlier", style = type.titleMedium)
                        Note(stamp(at))
                        (problem ?: t.correctionNote(item.millis, at))?.let { Note(it) }
                    }
                }
            }
            HorizontalDivider(color = palette.outlineVariant)
            SettingRow(Mark.Clock, "Choose time") {
                TimePickerDialog(context, theme, { _, h, m ->
                    val chosen = log.time.toLocalDate().atTime(h, m)
                    val at = chosen.atZone(zone).toInstant().toEpochMilli()
                    custom = chosen
                    if (zone.rules.getValidOffsets(chosen).isNotEmpty() && t.data.entries.logProblem(at, item, System.currentTimeMillis()) == null &&
                        t.correctionNote(item.millis, at) == null && chosen.toLocalTime().minutes() != time.minutes())
                        save(at, item.tag)
                }, time.hour, time.minute, tools.military).show()
            }
            custom?.let { chosen ->
                val at = chosen.atZone(zone).toInstant().toEpochMilli()
                val problem = t.data.entries.logProblem(at, item, System.currentTimeMillis())
                when {
                    zone.rules.getValidOffsets(chosen).isEmpty() -> Note("Choose a time that exists on this date.")
                    chosen.toLocalTime().minutes() == time.minutes() -> Note("This is the current log time.")
                    problem != null -> Note(problem)
                    else -> {
                        t.correctionNote(item.millis, at)?.let { Note(it) }
                        PrimaryAction("Save ${stamp(at)}", !saving) { save(at, item.tag) }
                    }
                }
            }
        }
    }
}

@Composable
fun DaySheet(tools: TrackTools, date: LocalDate) {
    val t = tools.tracking
    val d = t.day(date)
    Sheet({ tools.open(null) }) {
        Text(date.shortDate(), style = type.headlineMedium)
        Note(if (date == t.today) "Today · ${d.logs.size} so far" else "${d.status} · ${d.logs.size} logged")
        if (date < t.today) {
            val label = when {
                d.confirmed -> "Remove confirmation"
                d.logs.isEmpty() -> "Confirm smoke-free"
                else -> "Mark complete"
            }
            val prior = t.data.checks[date]
            if (!d.confirmed) Note("Confirm only if you remember the whole day.")
            PrimaryAction(label) {
                val stamp = if (d.confirmed) null else dayStamp(d.logs)
                tools.save(if (stamp == null) "Confirmation removed" else "Day confirmed",
                    undo = { confirm(mapOf(date to prior)) }) { confirm(mapOf(date to stamp)) }
            }
        }
        if (date <= t.today) SettingRow(Mark.Plus, "Add a missed entry") { tools.edit(0L) }
        if (d.logs.isEmpty() && !d.confirmed && date < t.today) {
            TextButton({ tools.open(null) }, Modifier.fillMaxWidth()) { Text("Leave unknown") }
        }
        d.logs.forEach { log ->
            val realDay = log.time.toLocalDate()
            val label = tools.time(log.time.toLocalTime().minutes()) +
                (if (realDay == date) "" else " · ${realDay.shortDate()}") +
                (log.entry.tag?.let { " · $it" } ?: "")
            HorizontalDivider(color = palette.outlineVariant)
            SettingRow(Mark.Clock, label) { tools.edit(log.entry.id) }
        }
    }
}
