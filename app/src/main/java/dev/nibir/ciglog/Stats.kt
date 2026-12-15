package dev.nibir.ciglog

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ChoiceRow(labels: List<String>, selected: Int, choose: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(panel).background(palette.surfaceVariant)
        .padding(4.dp).selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
        labels.forEachIndexed { index, label ->
            val active = selected == index
            val background by animateColorAsState(if (active) palette.primary else palette.surfaceVariant,
                label = "Selected range")
            Box(Modifier.weight(1f).clip(chip).background(background)
                .selectable(active, role = Role.Tab) { choose(index) }
                .heightIn(min = 48.dp).padding(vertical = 5.dp), contentAlignment = Alignment.Center) {
                Text(label, style = type.labelMedium, textAlign = TextAlign.Center,
                    color = if (active) palette.onPrimary else palette.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun StatsScreen(stats: Insights, period: Period, military: Boolean, top: Dp, tools: TrackTools, choose: (Period) -> Unit) {
    Box(Modifier.fillMaxSize().padding(top = top), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 620.dp).fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = gutter, vertical = 20.dp)) {
            Text("Stats", style = type.headlineLarge)
            Spacer(Modifier.height(16.dp))
            StoryLinks(tools)
            WeeklyCard(tools)
            Spacer(Modifier.height(16.dp))
            ChoiceRow(Period.entries.map { it.title }, period.ordinal) { choose(Period.entries[it]) }
            Spacer(Modifier.height(24.dp))
            val range = if (period == Period.All) "All time" else "${period.title} including today"
            Text(range, style = type.titleMedium)
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stats.total.toString(), style = type.displayMedium)
                    Text("Logged", style = type.bodyMedium)
                }
                Column(Modifier.weight(1f)) {
                    if (stats.reviewed.size >= 2) {
                        Text(stats.dailyAverage.oneDecimal(), style = type.displayMedium)
                        Text("Per confirmed day · ${stats.reviewed.size} days", style = type.bodyMedium)
                    } else {
                        Text(stats.todayCount.toString(), style = type.displayMedium)
                        Text("Today so far", style = type.bodyMedium)
                    }
                }
            }
            stats.reviewed.singleOrNull()?.let { date ->
                val count = stats.byDate[date]?.size ?: 0
                val name = if (date == stats.today.minusDays(1)) "Yesterday" else date.shortDate()
                TextButton({ tools.showDay(date) }) {
                    Text(if (count == 0) "$name · Confirmed smoke-free" else "$name · $count logged · Complete")
                }
            }
            if (stats.reviewed.isEmpty()) Note("Confirm complete days to see a daily average.")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${stats.unknownDays} unknown · ${stats.partialDays} partial",
                    Modifier.weight(1f), style = type.bodySmall, color = palette.onSurfaceVariant)
                TextButton({ tools.open(Panel.Confirm) }) { Text("Review days") }
            }
            if (stats.total > 0) Note(packLabel(stats.total) + "  ·  ${PackTally.SIZE} per illustrated pack")
            ContextAndCost(stats, tools)
            Spacer(Modifier.height(20.dp))
            HourChart(stats, military)
            if (stats.days == 0) {
                Spacer(Modifier.height(18.dp))
                Text("Log a cigarette on Today or add an earlier entry in History to see your patterns here.",
                    style = type.bodyLarge, color = palette.onSurfaceVariant)
            } else {
                Spacer(Modifier.height(24.dp))
                Text("Through the day", style = type.headlineSmall)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth()) {
                    parts.forEachIndexed { i, name ->
                        val n = stats.hours.indices.filter { part(it) == i }.sumOf { stats.hours[it] }
                        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {},
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            DayIcon(i, 35.dp)
                            Spacer(Modifier.height(6.dp))
                            Text(name, style = type.labelSmall, color = palette.onSurfaceVariant)
                            Text(n.toString(), style = type.titleLarge)
                        }
                    }
                }
                val counts = stats.logs.groupingBy { part(it.time.hour) }.eachCount()
                val most = counts.values.maxOrNull()
                counts.entries.singleOrNull { it.value == most }?.let {
                    Note("${parts[it.key]} accounted for ${it.value} of ${stats.total} logs in this period.")
                }
                Spacer(Modifier.height(26.dp))
                Text("By weekday", style = type.headlineSmall)
                Spacer(Modifier.height(10.dp))
                val max = stats.weekdays.maxOrNull()?.coerceAtLeast(1) ?: 1
                stats.weekdays.forEachIndexed { i, count ->
                    val day = DayOfWeek.of(i + 1)
                    val progress by animateFloatAsState(count.toFloat() / max, label = "Weekday count")
                    Row(Modifier.fillMaxWidth().heightIn(min = 35.dp).semantics(mergeDescendants = true) {},
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(day.getDisplayName(TextStyle.SHORT, Locale.ENGLISH), style = type.labelMedium,
                            modifier = Modifier.widthIn(min = 60.dp))
                        Box(Modifier.weight(1f).height(11.dp).background(palette.surfaceVariant)) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth(progress)
                                .background(if (count == max) palette.primary else palette.secondary))
                        }
                        Text(count.toString(), style = type.labelMedium,
                            modifier = Modifier.padding(start = 12.dp).widthIn(min = 28.dp), textAlign = TextAlign.End)
                    }
                }
                Spacer(Modifier.height(24.dp))
                Text("Patterns", style = type.headlineSmall)
                Spacer(Modifier.height(6.dp))
                Fact("Days with logs", "${stats.byDate.size} of ${stats.days}")
                Fact("Confirmed smoke-free", stats.reviewed.count { it !in stats.byDate }.toString())
                Fact("Unknown days", stats.unknownDays.toString())
                Fact("Partial days before today", stats.partialDays.toString())
                Fact("Average gap within a day", stats.averageGapMinutes?.let(::duration) ?: "—")
                val busiest = stats.busiestDay
                if (busiest != null) {
                    val ties = stats.byDate.values.count { it.size == busiest.value.size }
                    val date = if (ties > 1) "$ties days tied" else busiest.key.format(format("MMM d, yyyy"))
                    Fact("Highest count", "${busiest.value.size} · $date")
                }
                val time = format(if (military) "HH:mm" else "h:mm a")
                stats.logs.minByOrNull { it.time.toLocalTime() }?.let { Fact("Earliest time", it.time.format(time)) }
                stats.logs.maxByOrNull { it.time.toLocalTime() }?.let { Fact("Latest time", it.time.format(time)) }
                Spacer(Modifier.height(15.dp))
                Text("Days start at ${tools.time(tools.tracking.clock.start)} in your phone’s current time zone.",
                    style = type.bodySmall, color = palette.onSurfaceVariant)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = type.bodyMedium, color = palette.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = type.titleSmall, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
    HorizontalDivider(color = palette.outlineVariant)
}

@Composable
private fun HourChart(stats: Insights, military: Boolean) {
    var selected by remember(stats) { mutableStateOf<Int?>(null) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    fun hourAt(x: Float, width: Int): Int {
        val column = (x * 24 / width).toInt().coerceIn(0, 23)
        return if (rtl) 23 - column else column
    }
    val max = stats.hours.maxOrNull()?.coerceAtLeast(1) ?: 1
    val focus = selected ?: stats.peakHours.firstOrNull() ?: 0
    val caption = if (selected == null) stats.peakLabel(military) else hourRange(focus, military)
    val secondary = Color(0xffcfcfcf)
    CompositionLocalProvider(LocalContentColor provides Color(0xfffafafa)) {
    Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xff49281c), Color(0xff1d1716), Color(0xff271d1a))), panel)
        .padding(horizontal = 18.dp, vertical = 17.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (selected == null) "Peak hour" else "Selected hour",
                    style = type.labelMedium, color = secondary)
                Text(caption, style = type.headlineSmall)
            }
            if (selected != null) TextButton({ selected = null }) { Text("Reset", color = Color.White) }
        }
        val amount = stats.hours[focus]
        Text(when {
            stats.total == 0 -> "Your busiest hour will appear here."
            selected == null && stats.peakHours.size > 1 -> "$max ${cigarettes(max)} in each peak hour"
            selected == null -> "You logged $amount of ${stats.total} here, more than in any other hour."
            else -> "$amount of ${stats.total} · ${(100.0 * amount / stats.total).roundToInt()}% of logs"
        }, style = type.bodyMedium, color = secondary)
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth().height(95.dp)
            .pointerInput(stats, rtl) {
                detectTapGestures { selected = hourAt(it.x, size.width) }
            }.pointerInput(stats, rtl) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    selected = hourAt(change.position.x, size.width)
                }
            }.semantics {
                contentDescription = "Cigarettes by hour"
                stateDescription = "${hourRange(focus, military)}, $amount"
                progressBarRangeInfo = ProgressBarRangeInfo(focus.toFloat(), 0f..23f, 22)
                setProgress { selected = it.roundToInt().coerceIn(0, 23); true }
            }, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            stats.hours.forEachIndexed { hour, count ->
                val highlighted = selected?.let { hour == it } ?: (hour in stats.peakHours)
                val ratio by animateFloatAsState(count.toFloat() / max, label = "Hourly count")
                val color = when {
                    count == 0 && !highlighted -> Color(0xff66544c)
                    selected != null && !highlighted -> Color(0xff90776b)
                    highlighted -> orange
                    else -> Color(0xffb99f90)
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (highlighted) {
                        Box(Modifier.size(5.dp).background(Color(0xffff8442), CircleShape))
                        Spacer(Modifier.height(4.dp))
                    }
                    Box(Modifier.fillMaxWidth().height(maxOf(5.dp, 85.dp * ratio))
                        .clip(CircleShape).background(Brush.verticalGradient(listOf(color, color.copy(.35f)))))
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Row(Modifier.fillMaxWidth()) {
            val labels = if (military) listOf("00", "06", "12", "18") else listOf("12 am", "6 am", "12 pm", "6 pm")
            labels.forEach { Text(it, style = type.labelSmall, modifier = Modifier.weight(1f), color = secondary) }
        }
        if (stats.total > 0) {
            Spacer(Modifier.height(13.dp))
            Text("Tap or slide across the chart for hourly counts.", style = type.bodySmall, color = secondary)
        }
    }
    }
}
