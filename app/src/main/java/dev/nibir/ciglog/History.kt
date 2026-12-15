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
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.launch
import java.time.*
import java.time.temporal.ChronoUnit

@Composable
fun HistoryScreen(logs: List<Log>, today: LocalDate, military: Boolean, top: Dp, edit: (Long) -> Unit) {
    val groups = remember(logs) { logs.groupBy { it.date } }
    val time = format(if (military) "HH:mm" else "h:mm a")
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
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

            if (logs.isEmpty()) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(gutter),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Box(Modifier.size(78.dp).background(palette.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                        Glyph(Mark.History, 36.dp, palette.onPrimaryContainer)
                    }
                    Spacer(Modifier.height(20.dp))
                    Text("No entries yet", style = type.headlineSmall)
                    Spacer(Modifier.height(8.dp))
                    Text("Each cigarette you log will appear here. Use Add to record an earlier one.",
                        textAlign = TextAlign.Center, style = type.bodyLarge, color = palette.onSurfaceVariant)
                }
            } else {
                LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
                    item("calendar") {
                        AnimatedContent(month, transitionSpec = {
                            val way = if (targetState > initialState) 1 else -1
                            (slideInHorizontally(tween(300)) { way * it / 3 } + fadeIn(tween(210))) togetherWith
                                (slideOutHorizontally(tween(210)) { -way * it / 3 } + fadeOut(tween(155)))
                        }, label = "Browse months") { shown ->
                        CalendarPanel(groups, shown, today, { month = it }) { date ->
                            val index = groups.entries.takeWhile { it.key != date }.sumOf { 1 + it.value.size }
                            scope.launch { listState.animateScrollToItem(1 + index) }
                        }
                        }
                    }
                    groups.forEach { (date, day) ->
                        item(key = date.toString()) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = gutter).padding(top = 18.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(when (date) {
                                    today -> "Today"
                                    today.minusDays(1) -> "Yesterday"
                                    else -> date.format(format(if (date.year == today.year) "EEE, MMM d" else "MMM d, yyyy"))
                                }, style = type.headlineSmall, modifier = Modifier.weight(1f))
                                Text("${day.size} ${cigarettes(day.size)}", style = type.labelMedium, color = palette.onSurfaceVariant)
                            }
                        }
                        itemsIndexed(day, key = { _, item -> item.entry.id }) { index, item ->
                            Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Edit entry") { edit(item.entry.id) }
                                .padding(horizontal = gutter, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                                DayIcon(part(item.time.hour), 26.dp)
                                Spacer(Modifier.width(14.dp))
                                Text(item.time.format(time), Modifier.weight(1f), style = type.titleMedium)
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(close: () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.surface
    ) {
        Column(Modifier.fillMaxWidth().warmLight().verticalScroll(rememberScrollState()).padding(horizontal = gutter)
            .padding(bottom = 28.dp), content = body)
    }
}

@Composable
fun EntrySheet(original: Log?, zone: ZoneId, military: Boolean, close: () -> Unit, commit: (Long?) -> Unit) {
    val context = LocalContext.current
    val pickerTheme = if (isNight) R.style.DarkPicker else R.style.LightPicker
    val initial = remember { (original?.time ?: LocalDateTime.now(zone)).truncatedTo(ChronoUnit.MINUTES) }
    var chosen by rememberSaveable { mutableStateOf(initial) }
    val at = chosen.atZone(zone).toInstant().toEpochMilli()
    val invalid = when {
        zone.rules.getValidOffsets(chosen).isEmpty() -> "This time doesn’t exist on that date."
        at > System.currentTimeMillis() -> "Choose a time that has already passed."
        else -> null
    }
    var submitting by remember { mutableStateOf(false) }
    fun submit(value: Long?) {
        if (submitting) return
        submitting = true
        commit(value)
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
        if (invalid != null) Text(invalid, style = type.bodyMedium, color = palette.error)
        Spacer(Modifier.height(20.dp))
        Button({ submit(at) }, enabled = !submitting && invalid == null && (original == null || initial != chosen),
            colors = actionColors(), modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            if (submitting) Working("Saving…") else Text(if (original == null) "Add cigarette" else "Save changes")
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
private fun CalendarPanel(groups: Map<LocalDate, List<Log>>, month: YearMonth, today: LocalDate,
                          setMonth: (YearMonth) -> Unit, jump: (LocalDate) -> Unit) {
    val first = month.atDay(1)
    val offset = first.dayOfWeek.value - 1
    val earliest = YearMonth.from(groups.keys.last())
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
                    val logs = groups[date].orEmpty()
                    val valid = month == YearMonth.from(date)
                    Box(Modifier.weight(1f).heightIn(min = 54.dp).clip(chip)
                        .then(if (date == today) Modifier.background(palette.surface) else Modifier)
                        .then(if (valid && logs.isNotEmpty()) Modifier.clickable { jump(date) } else Modifier)
                        .semantics(mergeDescendants = true) {
                            if (valid && logs.isNotEmpty()) contentDescription =
                                date.format(format("MMMM d")) + ", ${logs.size} ${cigarettes(logs.size)}"
                        }, contentAlignment = Alignment.Center) {
                        if (valid && logs.isNotEmpty()) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(date.dayOfMonth.toString(), style = type.labelMedium)
                                Spacer(Modifier.height(2.dp))
                                Box(Modifier.background(palette.tertiary.copy(.12f), CircleShape)
                                    .padding(horizontal = 8.dp, vertical = 1.dp)) {
                                    Text(logs.size.toString(), style = type.labelSmall, color = palette.tertiary)
                                }
                            }
                        } else if (valid) {
                            Text(date.dayOfMonth.toString(), style = type.labelSmall,
                                color = if (date > today) palette.outline else palette.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
