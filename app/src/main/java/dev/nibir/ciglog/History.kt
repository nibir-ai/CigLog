package dev.nibir.ciglog

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.*
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.*
import java.time.*
import java.time.temporal.ChronoUnit

@Composable
fun HistoryScreen(logs: List<Log>, today: LocalDate, military: Boolean, top: Dp, tools: TrackTools, edit: (Long) -> Unit) {
    val groups = remember(logs, tools.tracking.confirmed) {
        logs.groupBy { it.date }.toMutableMap().apply {
            tools.tracking.confirmed.forEach { putIfAbsent(it, emptyList()) }
        }.toSortedMap(reverseOrder())
    }
    val time = format(if (military) "HH:mm" else "h:mm a")
    val listState = rememberLazyListState()
    var month by rememberSaveable { mutableStateOf(YearMonth.from(today)) }
    Box(Modifier.fillMaxSize().padding(top = top), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 620.dp).fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = gutter, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("History", Modifier.weight(1f), style = type.headlineLarge)
                FilledTonalButton({ edit(0L) }, modifier = Modifier.heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp)) {
                    Glyph(Mark.Plus, 18.dp, width = 2.5f)
                    Spacer(Modifier.width(6.dp))
                    Text("Add", style = type.titleSmall)
                }
            }

            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton({ tools.open(Panel.Confirm) }) { Text("Confirm days") }
                TextButton({ tools.open(Panel.Sessions) }) { Text("Pause history") }
            }
            if (tools.tracking.clock.start != 0) Box(Modifier.padding(horizontal = gutter)) {
                Note("Days start at ${tools.time(tools.tracking.clock.start)}")
            }
            LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
                item("calendar") {
                    AnimatedContent(month, transitionSpec = {
                        val way = if (targetState > initialState) 1 else -1
                        (slideInHorizontally(tween(300)) { way * it / 3 } + fadeIn(tween(210))) togetherWith
                            (slideOutHorizontally(tween(210)) { -way * it / 3 } + fadeOut(tween(155)))
                    }, label = "Browse months") { shown ->
                        CalendarPanel(tools.tracking, shown, today, { month = it }, tools.showDay)
                    }
                }
                item("stories") {
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        TextButton({ tools.open(Panel.Timeline) }) { Text("Explore timeline") }
                        if (LocalStories.current.enabled) TextButton({ tools.open(Panel.Memories) }) { Text("Memories") }
                    }
                }
                item("legend") {
                    Box(Modifier.padding(horizontal = gutter)) {
                        Note("Tap a day to review it.  – Unknown    0 Smoke-free    ✓ Complete")
                    }
                }
                groups.forEach { (date, day) ->
                    item(key = date.toString()) {
                        Row(Modifier.fillMaxWidth().clickable { tools.showDay(date) }
                            .padding(horizontal = gutter).padding(top = 18.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(when (date) {
                                today -> "Today"
                                today.minusDays(1) -> "Yesterday"
                                else -> date.format(format(if (date.year == today.year) "EEE, MMM d" else "MMM d, yyyy"))
                            }, style = type.headlineSmall, modifier = Modifier.weight(1f))
                            val count = if (day.isEmpty()) "Smoke-free" else "${day.size} ${cigarettes(day.size)}"
                            Text((if (date in tools.tracking.confirmed) "✓ " else "") + count,
                                style = type.labelMedium, color = palette.onSurfaceVariant)
                        }
                    }
                    itemsIndexed(day, key = { _, item -> item.entry.id }) { index, item ->
                        Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Edit entry") { edit(item.entry.id) }
                            .padding(horizontal = gutter, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                            DayIcon(part(item.time.hour), 26.dp)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(item.time.format(time), style = type.titleMedium)
                                item.entry.tag?.let { Note(it) }
                                if (item.time.toLocalDate() != date) Note(item.time.format(format("MMM d")))
                            }
                            val previous = day.getOrNull(index + 1)
                            val detail = if (previous == null) "First of day" else {
                                val elapsed = (item.entry.millis - previous.entry.millis) / 60_000
                                "${duration(elapsed)} later"
                            }
                            Text(detail, style = type.bodySmall, color = palette.onSurfaceVariant,
                                modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                            Spacer(Modifier.width(8.dp))
                            Glyph(Mark.Next, 18.dp, palette.onSurfaceVariant)
                        }
                        if (index != day.lastIndex) HorizontalDivider(Modifier.padding(start = 72.dp), color = palette.outlineVariant)
                    }
                }
            }
        }
    }
}

val LocalSheetSnackbar = staticCompositionLocalOf<SnackbarHostState?> { null }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(close: () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.surface
    ) {
        Box {
            Column(Modifier.fillMaxWidth().warmLight().verticalScroll(rememberScrollState()).padding(horizontal = gutter)
                .padding(bottom = 28.dp), content = body)
            LocalSheetSnackbar.current?.let { SnackbarHost(it, Modifier.align(Alignment.BottomCenter)) }
        }
    }
}

@Composable
fun EntrySheet(
    original: Log?, zone: ZoneId, military: Boolean, date: LocalDate?, tracking: Tracking,
    submitting: Boolean, failed: Boolean, close: () -> Unit, commit: (Long?, String?) -> Unit
) {
    val context = LocalContext.current
    val pickerTheme = if (isNight) R.style.DarkPicker else R.style.LightPicker
    val initial = rememberSaveable {
        val now = LocalDateTime.now(zone)
        val initialTime = when {
            original != null -> original.time
            date == null -> now
            else -> tracking.clock.atDay(date, now.toLocalTime())
        }
        initialTime.truncatedTo(ChronoUnit.MINUTES)
    }
    var chosen by rememberSaveable { mutableStateOf(initial) }
    var tag by rememberSaveable { mutableStateOf(original?.entry?.tag) }
    val at = if (chosen == initial && original != null) original.entry.millis
        else chosen.atZone(zone).toInstant().toEpochMilli()
    val invalid = when {
        zone.rules.getValidOffsets(chosen).isEmpty() -> "This time doesn’t exist on that date."
        else -> tracking.data.entries.logProblem(at, original?.entry, System.currentTimeMillis())
    }
    fun submit(value: Long?) {
        if (submitting) return
        commit(value, tag)
    }
    Sheet(close) {
        Text(if (original == null) "Add entry" else "Edit entry", style = type.headlineMedium)
        Spacer(Modifier.height(20.dp))
        SettingRow(Mark.Date, chosen.format(format("EEE, MMM d, yyyy"))) {
            DatePickerDialog(context, pickerTheme, { _, y, m, d ->
                chosen = LocalDateTime.of(LocalDate.of(y, m + 1, d), chosen.toLocalTime())
            }, chosen.year, chosen.monthValue - 1, chosen.dayOfMonth).apply {
                datePicker.maxDate = System.currentTimeMillis()
                show()
            }
        }
        HorizontalDivider(color = palette.outlineVariant)
        SettingRow(Mark.Clock, chosen.format(format(if (military) "HH:mm" else "h:mm a"))) {
            TimePickerDialog(context, pickerTheme, { _, h, m ->
                chosen = chosen.withHour(h).withMinute(m)
            }, chosen.hour, chosen.minute, military).show()
        }
        Text("Context · optional", style = type.titleSmall)
        Chips(contexts, tag) { tag = if (it == tag) null else it }
        if (invalid != null) Text(invalid, style = type.bodyMedium, color = palette.error)
        else {
            if (tracking.clock.day(at) != chosen.toLocalDate()) Note("Counts toward ${tracking.clock.day(at).shortDate()}")
            if (original?.entry?.millis != at) tracking.correctionNote(original?.entry?.millis, at)?.let { Note(it) }
        }
        if (failed) Text("Couldn’t save. Your changes are still here.", color = palette.error)
        Spacer(Modifier.height(20.dp))
        Button({ submit(at) }, enabled = !submitting && invalid == null && (original == null || initial != chosen || tag != original.entry.tag),
            colors = actionColors(), modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            if (submitting) Working("Saving…") else Text(if (failed) "Retry" else if (original == null) "Add cigarette" else "Save changes")
        }
        if (original != null) {
            Spacer(Modifier.height(6.dp))
            TextButton({ submit(null) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = palette.error)) {
                Glyph(Mark.Bin, 19.dp)
                Spacer(Modifier.width(8.dp))
                Text("Delete entry")
            }
        }
    }
}

@Composable
private fun CalendarPanel(tracking: Tracking, month: YearMonth, today: LocalDate,
                          setMonth: (YearMonth) -> Unit, jump: (LocalDate) -> Unit) {
    val first = month.atDay(1)
    val offset = first.dayOfWeek.value - 1
    val earliest = YearMonth.of(1, 1)
    Column(Modifier.padding(horizontal = 16.dp).clip(panel)
        .background(palette.surfaceContainer).padding(horizontal = 8.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (month > earliest) MarkButton(Mark.Back, "Previous month") { setMonth(month.minusMonths(1)) }
            else Spacer(Modifier.width(48.dp))
            Text(first.format(format("MMMM yyyy")), Modifier.weight(1f),
                style = type.titleLarge, textAlign = TextAlign.Center)
            if (month < YearMonth.from(today)) MarkButton(Mark.Arrow, "Next month") { setMonth(month.plusMonths(1)) }
            else Spacer(Modifier.width(48.dp))
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            DayOfWeek.values().forEach {
                Text(it.name.take(1), Modifier.weight(1f), style = type.labelSmall,
                    color = palette.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
        repeat((offset + month.lengthOfMonth() + 6) / 7) { row ->
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { col ->
                    val date = first.plusDays((row * 7 + col - offset).toLong())
                    val day = tracking.day(date)
                    val valid = month == YearMonth.from(date)
                    val enabled = valid && date <= today
                    Box(Modifier.weight(1f).heightIn(min = 54.dp).clip(chip)
                        .then(if (date == today) Modifier.background(palette.surface) else Modifier)
                        .then(if (enabled) Modifier.clickable { jump(date) } else Modifier)
                        .clearAndSetSemantics {
                            if (enabled) {
                                contentDescription = day.spoken(today)
                                onClick("Review day") { jump(date); true }
                            }
                        }, contentAlignment = Alignment.Center) {
                        if (valid) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(date.dayOfMonth.toString(), style = type.labelMedium,
                                color = if (enabled) palette.onSurface else palette.outline)
                            if (enabled) Text(day.symbol(today), style = type.labelSmall,
                                color = if (day.confirmed || day.logs.isNotEmpty()) palette.tertiary else palette.outline)
                        }
                    }
                }
            }
        }
    }
}
