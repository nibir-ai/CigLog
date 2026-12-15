package dev.nibir.ciglog

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlin.math.atan2
import kotlin.math.PI
import kotlinx.coroutines.delay

@Composable
fun TodayScreen(
    week: Insights, total: Int, last: Entry?, now: Long, military: Boolean, top: Dp, wide: Boolean,
    settings: () -> Unit, details: () -> Unit, log: () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(top = top)) {
        val scale = LocalDensity.current.fontScale
        val w = if (wide) maxWidth * .5f else maxWidth
        val spacing = if (maxHeight < 650.dp) 6.dp else 13.dp
        val size = minOf(w - 26.dp, 395.dp, maxOf(236.dp, maxHeight -
            (if (wide) 210.dp else 398.dp) - 120.dp * (scale - 1f).coerceAtLeast(0f)))
        val main: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(start = gutter, end = 18.dp, top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Today", style = type.headlineLarge)
                        Text(week.today.format(format("EEEE, MMMM d")), style = type.bodyMedium, color = palette.onSurfaceVariant)
                    }
                    MarkButton(Mark.Gear, "Settings", true, settings)
                }
                Spacer(Modifier.height(spacing))
                ClockFace(week, last, now, size, military)
                Spacer(Modifier.height(spacing))
                LogControl(total, log)
                Spacer(Modifier.height(spacing + 6.dp))
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) { main() }
                Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) { WeekSummary(week, military, details) }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                main()
                Spacer(Modifier.weight(1f))
                WeekSummary(week, military, details)
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun ClockFace(week: Insights, last: Entry?, now: Long, diameter: Dp, military: Boolean) {
    val times = remember(week) { week.byDate[week.today].orEmpty().map { it.hourPosition() } }
    val dial = remember { DayDial() }
    val phase = remember { Animatable(1f) }
    val entrance = remember { Animatable(0f) }
    var previousCount by remember { mutableIntStateOf(times.size) }
    LaunchedEffect(Unit) { entrance.animateTo(1f, tween(700, easing = LinearEasing)) }
    var selected by remember(week) { mutableStateOf<Int?>(null) }
    val night = isNight
    val selectedHour = selected
    LaunchedEffect(times) {
        val added = times.size > previousCount
        previousCount = times.size
        if (added) {
            phase.snapTo(0f)
            phase.animateTo(1f, tween(680, easing = FastOutSlowInEasing))
        } else phase.snapTo(1f)
    }
    LaunchedEffect(selected) {
        if (selected != null) { delay(3500); selected = null }
    }
    val scale = LocalDensity.current.fontScale
    val count = if (selectedHour == null) times.size else times.count { it.toInt() == selectedHour }
    val time = if (selectedHour == null) lastLabel(last, now) else hourRange(selectedHour, military)
    val label = if (selectedHour == null) cigarettes(count) else if (count == 1) "entry" else "entries"
    fun select(offset: Offset, bounds: IntSize) {
        val dx = offset.x - bounds.width / 2
        val dy = offset.y - bounds.height / 2
        selected = if (dx * dx + dy * dy < bounds.width * bounds.width * .075f) null else
            (atan2(dx, -dy) * 12 / PI + 24).toInt() % 24
    }
    Box(Modifier.size(diameter).pointerInput(week) {
        detectTapGestures { select(it, size) }
    }.pointerInput(week) {
        detectDragGestures { change, _ -> change.consume(); select(change.position, size) }
    }.clearAndSetSemantics {
        liveRegion = LiveRegionMode.Polite
        contentDescription = "$count $label, $time. The dial shows logged times clockwise from midnight."
    }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            dial.draw(drawContext.canvas.nativeCanvas, size.width, center.x, center.y, times, phase.value,
                night, selectedHour?.plus(.5f), entrance.value)
        }
        val numberSize = diameter.value * (if (count < 100) .258f else .202f) / scale
        val labelStyle = type.titleLarge.copy(fontSize = (diameter.value * .06f / scale).sp,
            lineHeight = (diameter.value * .077f / scale).sp)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedContent(count, transitionSpec = {
                val sign = if (targetState > initialState) 1 else -1
                (slideInVertically(tween(310, easing = LinearOutSlowInEasing)) { it * sign / 3 } +
                    fadeIn(tween(230))) togetherWith
                    (slideOutVertically(tween(145)) { -it * sign / 3 } + fadeOut(tween(120)))
            }, label = "Count") {
                Box(Modifier.height(diameter * .28f).wrapContentHeight(unbounded = true)) {
                    Text(it.toString(), style = type.headlineLarge.copy(fontFamily = type.titleMedium.fontFamily, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        fontSize = numberSize.sp, lineHeight = numberSize.sp, letterSpacing = (-.038f * numberSize).sp))
                }
            }
            Text(label, style = labelStyle)
            Spacer(Modifier.height(9.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Glyph(Mark.Clock, 14.dp, palette.onSurfaceVariant)
                Text(time, style = type.bodySmall.copy(fontSize = (13 / scale).sp,
                    lineHeight = (17 / scale).sp), color = palette.onSurfaceVariant)
            }
        }
        val labels = if (military) listOf("00", "06", "12", "18") else listOf("12a", "6a", "12p", "6p")
        labels.forEachIndexed { i, text ->
            val d = diameter * .277f
            Text(text, Modifier.offset(x = when (i) { 1 -> d; 3 -> -d; else -> 0.dp },
                y = when (i) { 0 -> -d; 2 -> d; else -> 0.dp }),
                style = type.labelSmall.copy(fontSize = (10.5f / scale).sp, lineHeight = (13 / scale).sp),
                color = palette.onSurfaceVariant)
        }
    }
}

@Composable
fun DaySymbol(times: List<Float>, diameter: Dp) {
    val outline = palette.outlineVariant
    val scale = LocalDensity.current.fontScale
    Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = size.width * .104f, cap = StrokeCap.Round)
            val inset = stroke.width / 2
            val area = androidx.compose.ui.geometry.Size(size.width - stroke.width, size.height - stroke.width)
            if (times.isEmpty()) {
                drawCircle(outline, size.width * .44f, style = androidx.compose.ui.graphics.drawscope.Stroke(width = size.width * .065f))
            } else {
                val sorted = times.sorted()
                val angle = 360f / sorted.size
                sorted.forEachIndexed { i, hour ->
                    val gap = if (times.size == 1) 0f else minOf(22f, angle * .41f)
                    val tint = spectrum(hour)
                    drawArc(Brush.linearGradient(listOf(lerp(tint, Color.White, .35f), tint)),
                        -90 + i * angle + gap / 2, angle - gap, false, Offset(inset, inset), area, style = stroke)
                }
            }
        }
        Text(times.size.toString(), style = type.titleSmall.copy(fontSize = (diameter.value * .39f / scale).sp),
            color = if (times.isEmpty()) palette.onSurfaceVariant else palette.onSurface)
    }
}

private val cardInk: Color @Composable get() = if (isNight) palette.onSurface else Color(0xff19171E)

@Composable
private fun WeekSummary(week: Insights, military: Boolean, details: () -> Unit) {
    val scale = LocalDensity.current.fontScale
    val chartIntro = remember { Animatable(0f) }
    LaunchedEffect(Unit) { chartIntro.animateTo(1f, tween(650, delayMillis = 90, easing = LinearEasing)) }
    val peak = week.peakHours.singleOrNull()
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp)
    val night = isNight
    val weekFill = if (night) Color(0xff24232E) else Color(0xffDFDAFF)
    val detail = if (night) Color(0xffC4BDD7) else Color(0xff4B4363)
    val hue = peak?.let { spectrum(it.toFloat()) } ?: Color(0xffFFCD65)
    val fill = when {
        night -> lerp(palette.surfaceContainer, hue, .105f)
        peak == null -> Color(0xffFFE1A2)
        else -> lerp(hue, Color.White, .38f)
    }
    val height = 181.dp + 55.dp * (scale - 1f).coerceAtLeast(0f)
    Row(Modifier.padding(horizontal = 18.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1.48f).height(height).clip(shape).background(weekFill)
            .clickable(onClickLabel = "See stats", onClick = details)
            .padding(horizontal = 14.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Last 7 days", Modifier.weight(1f), style = type.titleSmall, color = cardInk)
                Glyph(Mark.Arrow, 18.dp, cardInk)
            }
            Text("${week.dailyAverage.oneDecimal()} per day", style = type.bodySmall, color = detail)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.Bottom) {
                val max = week.week.maxOf { it.second }.coerceAtLeast(1)
                week.week.forEachIndexed { i, (date, count) ->
                    val targetRatio by animateFloatAsState(count.toFloat() / max, tween(410), label = "Weekday")
                    val ratio = targetRatio * LinearOutSlowInEasing.transform(
                        ((chartIntro.value - .06f * i) / .64f).coerceIn(0f, 1f))
                    Column(Modifier.weight(1f).fillMaxHeight().clearAndSetSemantics {
                        contentDescription = date.format(format("EEEE, MMMM d")) + ", $count " + cigarettes(count)
                    }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                        Spacer(Modifier.weight(1.01f - ratio))
                        Text(count.toString(), style = type.labelSmall, color = cardInk, maxLines = 1)
                        Spacer(Modifier.height(4.dp))
                        CigaretteBar(count, Modifier.weight(.035f + ratio).width(13.dp))
                        Spacer(Modifier.height(5.dp))
                        Text(date.dayOfWeek.name.take(1), style = type.labelSmall, color = cardInk)
                    }
                }
            }
        }
        Box(Modifier.weight(1f).height(height).clip(shape).background(fill)
            .clickable(onClickLabel = "See hourly stats", onClick = details)) {
            Bloom(peak?.let(::part) ?: 1, 110.dp, Modifier.align(Alignment.BottomEnd).offset(14.dp, 29.dp)
                .graphicsLayer { alpha = if (night) .52f else 1f })
            Column(Modifier.padding(15.dp)) {
                Text("Peak hour", style = type.titleSmall, color = cardInk)
                Spacer(Modifier.height(7.dp))
                val label = week.peakLabel(military)
                Text(label,
                    style = if (label.length > 8 || scale > 1.15f) type.titleMedium else type.headlineSmall,
                    color = cardInk)
            }
        }
    }
}

@Composable
fun CigaretteBar(count: Int, modifier: Modifier) {
    val baseline = cardInk.copy(.22f)
    Canvas(modifier) {
        if (count == 0) {
            drawRoundRect(baseline, cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f))
        } else {
            val filterHeight = minOf(size.height * .44f, 14.dp.toPx())
            val paperHeight = size.height - filterHeight
            drawRect(Brush.horizontalGradient(listOf(InkShadow, Color.White, Color(0xffF9F7F1), Color(0xffC6C1BE))),
                size = size.copy(height = paperHeight))
            drawRect(Brush.horizontalGradient(listOf(Color(0xffAF6028), Color(0xffFAB762), Color(0xffED9E48), Color(0xffA35926))),
                topLeft = Offset(0f, paperHeight), size = size.copy(height = filterHeight))
            repeat(16) { j ->
                drawCircle(Color.White.copy(.48f), .47.dp.toPx(),
                    Offset(size.width * ((j * 7 + 1) % 17) / 17f, size.height - filterHeight * ((j * 11 + 1) % 17) / 17f))
            }
            drawLine(Color(0xffBC8C47), Offset(0f, paperHeight * .89f), Offset(size.width, paperHeight * .89f), 1.dp.toPx())
            drawLine(Color(0xff8C806F), Offset.Zero, Offset(size.width, 0f), 1.dp.toPx())
        }
    }
}

private val InkShadow = Color(0xffAEAAA7)
