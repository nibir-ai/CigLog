package dev.nibir.ciglog

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.time.*
import java.util.Locale

enum class Panel { WhatsNew, Connections, Stories, Month, Experiments, Timeline, StorySettings, Memories, Settings, Day, Tag, Time, Plan, QuitPlan, Length, Review, Confirm, Sessions, Prices, Preferences, Backup, Help }

class TrackTools(
    val tracking: Tracking, val military: Boolean, val journal: Journal,
    val open: (Panel?) -> Unit, val notify: (String) -> Unit,
    val feedback: (String, (suspend Journal.() -> Unit)?) -> Unit,
    val edit: (Long) -> Unit, val quick: (Long, Panel) -> Unit, val remove: (Entry) -> Unit,
    val showDay: (LocalDate) -> Unit, val pause: () -> Unit
) {
    fun save(message: String, undo: (suspend Journal.() -> Unit)? = null,
             action: suspend Journal.() -> Unit) {
        journal.perform(action) { success ->
            if (success) {
                open(null)
                feedback(message, undo)
            } else notify("Couldn’t save. Please try again.")
        }
    }
    fun time(minute: Int) = minuteTime(minute).format(format(if (military) "HH:mm" else "h:mm a"))
    fun label(p: Plan): String = when (p.focus) {
        Focus.First -> "Trying a later start · ${time(p.value)}"
        Focus.Limit -> "Daily maximum · ${p.value}"
        Focus.Gap -> "Aim for ${duration(p.value.toLong())} between logs"
        Focus.Window -> "Smoke-free · ${time(p.value)} – ${time(p.end)}"
        Focus.Quit -> "Quit date · ${p.quit?.shortDate()}"
        else -> p.focus.title
    }
}

fun LocalDate.shortDate() = format(format("MMM d, yyyy"))

@Composable
fun Note(text: String) {
    Text(text, style = type.bodySmall, color = palette.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 5.dp))
}

@Composable
fun PrimaryAction(title: String, enabled: Boolean = true, action: () -> Unit) {
    Button(action, Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 52.dp),
        enabled = enabled, colors = actionColors()) { Text(title, style = type.titleSmall) }
}

@Composable
fun Option(title: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).toggleable(checked, role = Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).padding(end = 8.dp), style = type.titleMedium)
        Switch(checked, null, colors = SwitchDefaults.colors(checkedTrackColor = orange,
            checkedThumbColor = androidx.compose.ui.graphics.Color.Black))
    }
}

@Composable
fun TimeRow(title: String, minute: Int, tools: TrackTools, change: (Int) -> Unit) {
    val context = LocalContext.current
    val theme = if (isNight) R.style.DarkPicker else R.style.LightPicker
    SettingRow(Mark.Clock, "$title  ·  ${tools.time(minute)}") {
        TimePickerDialog(context, theme, { _, h, m -> change(h * 60 + m) },
            minute / 60, minute % 60, tools.military).show()
    }
}

@Composable
fun DateRow(title: String, date: LocalDate, change: (LocalDate) -> Unit) {
    val context = LocalContext.current
    val theme = if (isNight) R.style.DarkPicker else R.style.LightPicker
    SettingRow(Mark.Date, "$title  ·  ${date.shortDate()}") {
        DatePickerDialog(context, theme, { _, y, m, d -> change(LocalDate.of(y, m + 1, d)) },
            date.year, date.monthValue - 1, date.dayOfMonth).show()
    }
}

@Composable
fun Chips(labels: List<String>, chosen: String?, choose: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEach { label ->
            FilterChip(selected = label == chosen, onClick = { choose(label) }, label = { Text(label) })
        }
    }
}

@Composable
fun TrackingSheet(panel: Panel, tools: TrackTools) {
    Sheet({ tools.open(null) }) {
        when (panel) {
            Panel.Connections -> ConnectionSheet(tools)
            Panel.Stories, Panel.Month -> StoryReader(tools, panel == Panel.Month)
            Panel.Experiments -> Experiments(tools)
            Panel.Timeline -> ExploreDay(tools)
            Panel.StorySettings -> StorySettings()
            Panel.Memories -> Memories(tools)
            Panel.Plan -> PlanEditor(tools)
            Panel.QuitPlan -> PlanEditor(tools, Focus.Quit)
            Panel.Length -> PauseLength(tools)
            Panel.WhatsNew, Panel.Settings, Panel.Day, Panel.Tag, Panel.Time -> error("Handled by the host")
            Panel.Confirm -> ConfirmDays(tools)
            Panel.Review -> ReviewDetails(tools)
            Panel.Sessions -> Sessions(tools)
            Panel.Prices -> PriceSheet(tools)
            Panel.Preferences -> TrackingPreferences(tools)
            Panel.Backup -> BackupSheet(tools)
            Panel.Help -> QuitSupport(tools)
        }
    }
}

@Composable
private fun PlanEditor(tools: TrackTools, initial: Focus? = null) {
    val current = tools.tracking.plan
    val today = tools.tracking.today
    var focus by rememberSaveable { mutableStateOf(initial ?: current?.focus ?: Focus.Pauses) }
    var value by rememberSaveable(focus) { mutableIntStateOf(if (current?.focus == focus) current.value else
        when (focus) { Focus.First -> 540; Focus.Window -> 780; else -> 0 }) }
    var target by rememberSaveable(focus) {
        mutableStateOf(if (current?.focus == focus) current.value.toString() else "")
    }
    var end by rememberSaveable { mutableIntStateOf(if (current?.focus == Focus.Window) current.end else 840) }
    var quit by rememberSaveable { mutableStateOf(current?.quit ?: today) }
    var reason by rememberSaveable { mutableStateOf(current?.reason.orEmpty()) }
    var quiet by rememberSaveable { mutableStateOf(current?.quiet ?: true) }
    var review by rememberSaveable { mutableStateOf(current?.review ?: today.plusWeeks(1)) }
    var scheduled by rememberSaveable { mutableStateOf(current == null || current.review != null) }
    Text("At your pace", style = type.headlineMedium)
    Note("Choose one change. You can adjust it, take a break or return to your journal anytime.")
    val goals = listOf(Focus.First, Focus.Limit, Focus.Gap, Focus.Window)
    val modes = listOf("Just track", "Try pauses", "Cut down", "Quit support")
    val mode = when (focus) {
        Focus.Journal -> 0
        Focus.Pauses -> 1
        Focus.Quit -> 3
        else -> 2
    }
    Chips(modes, modes[mode]) { name ->
        focus = when (modes.indexOf(name)) {
            0 -> Focus.Journal
            1 -> Focus.Pauses
            3 -> Focus.Quit
            else -> focus.takeIf { it in goals } ?: current?.focus?.takeIf { it in goals } ?: Focus.First
        }
    }
    if (focus in goals) {
        Text("Choose a focus", style = type.titleSmall)
        Chips(goals.map { it.title }, focus.title) { name -> focus = goals.first { it.title == name } }
    }
    val numeric = focus == Focus.Limit || focus == Focus.Gap
    when (focus) {
        Focus.First -> TimeRow("Try waiting until", value, tools) { value = it }
        Focus.Window -> {
            TimeRow("From", value, tools) { value = it }
            TimeRow("Until", end, tools) { end = it }
            Note(if (value == end) "Choose two different times." else "Choose a regular break, a meal or any stretch of the day.")
        }
        Focus.Limit, Focus.Gap -> {
            OutlinedTextField(target, { if (it.length <= 4 && it.all(Char::isDigit)) target = it },
                label = { Text(if (focus == Focus.Limit) "Daily maximum" else "Minutes between logs") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true,
                modifier = Modifier.fillMaxWidth())
            Note(if (focus == Focus.Gap) "Compare gaps within the same day. Enter 1 to 1,439 minutes."
                else "This goal is advisory. Entries still need to be two minutes apart.")
        }
        Focus.Quit -> {
            DateRow("Quit date", quit) { quit = it }
            OutlinedTextField(reason, { reason = it.take(240) }, Modifier.fillMaxWidth(),
                label = { Text("My reason or coping plan (optional)") }, maxLines = 4)
            Note("An entry never moves your quit date. Saving a quit plan replaces your current goal from today.")
        }
        Focus.Pauses -> Note("Take a short pause when you feel an urge. No numerical goal.")
        Focus.Journal -> Note("Keep one-tap logging and your history. Any open pause will close unanswered.")
    }
    if (focus != Focus.Journal) {
        Option("Quiet logging", quiet) { quiet = it }
        Note("Use a simple save button without lighting, pack animation or ignition sound.")
        Option("Review my plan", scheduled) { scheduled = it }
        if (scheduled) DateRow("Review on", review) { review = it }
    }
    val valid = when (focus) {
        Focus.Gap -> (target.toIntOrNull() ?: 0) in 1..1439
        Focus.Limit -> (target.toIntOrNull() ?: -1) in 0..1439
        Focus.Window -> value != end
        else -> true
    }
    val next = if (valid) Plan(today, focus, if (numeric) target.toInt() else value, end,
            review.takeIf { scheduled && focus != Focus.Journal }, quiet,
            quit = quit.takeIf { focus == Focus.Quit }, reason = if (focus == Focus.Quit) reason.trim() else "") else null
    if (next?.active == true) Note(tools.label(next) +
        (next.review?.let { " · Review ${it.shortDate()}" } ?: " · No review scheduled"))
    PrimaryAction(if (focus == Focus.Journal) "Just track" else "Save my plan", valid) {
        tools.save("Plan saved") { savePlan(requireNotNull(next)) }
    }
    if (current != null && current.focus != Focus.Journal) {
        TextButton({
            tools.save(if (current.paused) "Plan resumed" else "Plan paused") {
                savePlan(current.copy(from = today, paused = !current.paused,
                    review = current.review?.let { today.plusWeeks(1) }))
            }
        }, Modifier.fillMaxWidth()) { Text(if (current.paused) "Resume my plan" else "Pause my plan") }
    }
}

@Composable
fun PlanLine(tools: TrackTools) {
    val t = tools.tracking
    val p = t.active ?: return
    val day = t.day(t.today)
    val caption = when (p.focus) {
        Focus.First -> day.first?.let { "First log at ${tools.time(it)}" }
        Focus.Gap -> day.gaps.firstOrNull()?.let { "Last gap · ${duration(it)}" }
        Focus.Quit -> "View my quit plan"
        else -> null
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = gutter), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).heightIn(min = 48.dp)
            .clickable { tools.open(if (p.focus == Focus.Quit) Panel.Help else Panel.Plan) }
            .padding(vertical = 6.dp), verticalArrangement = Arrangement.Center) {
            Text(tools.label(p), style = type.titleSmall)
            if (caption != null) Note(caption)
        }
        TextButton({ tools.open(Panel.Length) }, Modifier.widthIn(max = 124.dp)) { Text("Pause length") }
    }
    if (p.review?.let { it <= t.today } == true) {
        TextButton({ tools.open(Panel.Review) }) { Text("Your weekly review is ready") }
    }
}

@Composable
private fun PauseLength(tools: TrackTools) {
    val current = tools.tracking.data.options.length
    Text("Pause length", style = type.headlineMedium)
    Note("Choose the duration for your next pause. You can change it anytime.")
    ChoiceRow(pauseLengths.map { "$it min" }, pauseLengths.indexOf(current)) {
        val length = pauseLengths[it]
        tools.save("Pauses set to $length minutes") { setLength(length) }
    }
}

@Composable
fun PauseClock(pause: Pause, tools: TrackTools, label: String, enabled: Boolean, log: () -> Unit) {
    val owner = LocalLifecycleOwner.current
    val remaining by produceState(pause.remaining(System.currentTimeMillis()), pause, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = pause.remaining(System.currentTimeMillis())
                if (value == 0L) break
                delay(500)
            }
        }
    }
    val renderer = remember { PixelClock() }
    Row(Modifier.padding(horizontal = gutter, vertical = 14.dp).fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(142.dp)) {
                renderer.draw(drawContext.canvas.nativeCanvas, size.minDimension, center.x, center.y,
                    0f, (remaining % 60).toInt(), remaining / 3600f)
            }
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (remaining > 0) "Taking a pause" else "How do you feel?", style = type.titleSmall)
            Text(String.format(Locale.ROOT, "%d:%02d", remaining / 60, remaining % 60), style = display(36))
            Note("${tools.tracking.day(tools.tracking.today).logs.size} logged today")
        }
    }
    Column(Modifier.padding(horizontal = gutter)) {
        Text("Something to try", style = type.titleSmall)
        val choices = ActivityChoice.entries.drop(1)
        Chips(choices.map { it.label }, pause.activity.label) { label ->
            val selection = choices.first { it.label == label }
            tools.journal.perform({
                setActivity(pause, if (pause.activity == selection) ActivityChoice.None else selection)
            }) { if (!it) tools.notify("Couldn’t save activity. Check the timer.") }
        }
        PrimaryAction("Urge passed") { tools.save("Pause recorded") { finish(pause, Outcome.Passed) } }
        OutlinedButton({ tools.save("Timer restarted") { extend(pause) } }, Modifier.fillMaxWidth()) {
            Text("Keep waiting · ${pause.length} min")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton(log, enabled = enabled) { Text(label) }
            TextButton({ tools.save("Pause closed") { finish(pause, Outcome.Closed) } }) { Text("Close") }
        }
    }
}

@Composable
private fun QuitSupport(tools: TrackTools) {
    val context = LocalContext.current
    val plan = tools.tracking.active
    Text("Your quit plan", style = type.headlineMedium)
    if (plan?.focus == Focus.Quit) {
        val date = requireNotNull(plan.quit)
        Note(tools.label(plan))
        if (plan.reason.isNotBlank()) {
            var show by remember { mutableStateOf(false) }
            TextButton({ show = !show }) { Text(if (show) "Hide my reason" else "Show my reason") }
            if (show) Text(plan.reason, style = type.titleMedium)
        }
        val days = tools.tracking.confirmed.count { it >= date && tools.tracking.day(it).logs.isEmpty() }
        if (date > tools.tracking.today) Note("You can use pauses and keep track as you prepare.")
        else Note("$days confirmed smoke-free ${if (days == 1) "day" else "days"} since your quit date. You can continue after a difficult day.")
        SettingRow(Mark.Date, "Review smoke-free days") { tools.open(Panel.Confirm) }
    }
    Note("Try a short walk, get some water or contact someone you trust. You can also talk to a healthcare professional about support.")
    if (plan != null && tools.tracking.data.openPause == null) {
        PrimaryAction("Pause ${tools.tracking.data.options.length} min", action = tools.pause)
    }
    SettingRow(Mark.Heartbeat, "Smokefree.gov · open in browser") {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, "https://smokefree.gov/build-your-quit-plan".toUri())) }
            .onFailure { tools.open(null); tools.notify("No browser available") }
    }
    SettingRow(Mark.Gear, if (plan?.focus == Focus.Quit) "Adjust my plan" else "Set a quit date") {
        tools.open(if (plan?.focus == Focus.Quit) Panel.Plan else Panel.QuitPlan)
    }
}
