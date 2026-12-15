package dev.nibir.ciglog

import android.animation.ValueAnimator
import android.graphics.BitmapFactory
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import android.content.Context
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.ZoneId
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt

@Composable
internal fun TodayScreen(
    week: Insights, burn: Burn?, last: Entry?, now: Long, military: Boolean, top: Dp, wide: Boolean, tools: TrackTools, saving: Boolean,
    settings: () -> Unit, details: () -> Unit, log: () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(top = top)) {
        val compact = maxHeight < 682.dp
        val spacing = if (compact) 9.dp else 12.dp
        val main: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(start = 19.dp, end = 18.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    CompanionCat(tools.tracking, now, if (compact) 52.dp else 63.dp)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("CigLog", style = display(26, 29))
                        val start = tools.tracking.clock.start
                        val dayLabel = if (start == 0) week.today.format(format("EEEE, MMMM d"))
                            else "${week.today.format(format("EEE, MMM d"))} · from ${tools.time(start)}"
                        Text(dayLabel, style = type.bodySmall, color = palette.onSurfaceVariant)
                    }
                    MarkButton(Mark.Gear, "Settings", true, settings)
                }
                Spacer(Modifier.height(spacing))
                val t = tools.tracking
                val pause = t.data.openPause
                val tooClose = last?.near(now) == true ||
                    (last != null && last.millis > now && t.data.entries.any { it.near(now) })
                val enabled = !saving && !tooClose
                val label = when {
                    tooClose -> "Logged"
                    saving -> "Saving…"
                    else -> "Log cigarette"
                }
                if (pause != null) {
                    PauseClock(pause, tools, label, enabled, log)
                } else {
                    DailyView(week, last, now, compact, military, t.quiet)
                    if (t.active != null) {
                        PlanLine(tools)
                        Spacer(Modifier.height(8.dp))
                        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = gutter)) {
                            val stacked = maxWidth < 296.dp * LocalDensity.current.fontScale
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                maxItemsInEachRow = if (stacked) 1 else 2, modifier = Modifier.fillMaxWidth()) {
                                val button = Modifier.weight(1f).heightIn(min = 50.dp)
                                Button(tools.pause, button, colors = actionColors()) {
                                    Text("Pause ${t.data.options.length} min")
                                }
                                FilledTonalButton(log, button, enabled = enabled) { Text(label) }
                            }
                        }
                    }
                    if (!t.quiet) LogControl(burn, log, label, enabled, showButton = t.active == null)
                    else if (t.active == null) Box(Modifier.padding(horizontal = gutter)) {
                        PrimaryAction(label, enabled, log)
                    }
                }
                if (tooClose) Note(GAP_HINT)
                if (pause == null && last != null) {
                    val recent = now - last.millis in 0..QUICK_UNDO_MS
                    if (week.todayCount > 0 || recent) RecentActions(last, tools, recent)
                }
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) { main() }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { WeekSummary(week, military, details, tools) }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
                Column(Modifier.widthIn(max = 520.dp)) { main() }
                Spacer(Modifier.height(spacing))
                Column(Modifier.widthIn(max = 520.dp)) { WeekSummary(week, military, details, tools) }
                Spacer(Modifier.height(3.dp))
            }
        }
    }
}

@Composable
private fun DailyView(week: Insights, last: Entry?, now: Long, compact: Boolean, military: Boolean, quiet: Boolean) {
    val times = remember(week) { week.byDate[week.today].orEmpty().map { it.hourPosition() } }
    var selection by remember(week) { mutableStateOf<Int?>(null) }
    var showLatest by remember(week) { mutableStateOf(false) }
    val latest = last?.local(ZoneId.systemDefault())
    var scrub by remember(week) { mutableStateOf<LocalTime?>(null) }
    val onScrub: (LocalTime?) -> Unit = {
        selection = null
        showLatest = false
        scrub = it
    }
    val hour = scrub?.hour ?: selection
    val count = if (hour == null) times.size else times.count { it.toInt() == hour }
    LaunchedEffect(selection, showLatest) {
        if (selection != null || showLatest) {
            delay(6000)
            selection = null
            showLatest = false
        }
    }
    val scale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 22.dp)) {
        val diameter = minOf(maxWidth * .525f, if (compact) 156.dp else 198.dp)
        val label = if (hour == null) "Today" else hourRange(hour, military)
        val since = when {
            showLatest && latest != null -> {
                val date = if (last?.id == week.byDate[week.today]?.firstOrNull()?.entry?.id) "Last at" else latest.format(format("MMM d"))
                date + " " + latest.format(format(if (military) "HH:mm" else "h:mm a"))
            }
            hour != null -> "of ${times.size} today"
            else -> lastLabel(last, now)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val selectedTime = when {
                scrub != null -> scrub
                showLatest -> latest?.toLocalTime()
                hour != null -> LocalTime.of(hour, 0)
                else -> null
            }
            ClockFace(diameter, selectedTime, latest != null, since, scrub != null, onScrub) {
                if (selectedTime != null) {
                    selection = null
                    showLatest = false
                } else if (latest != null) showLatest = true
            }
            Column(Modifier.weight(1f).padding(start = 10.dp).clearAndSetSemantics {
                liveRegion = LiveRegionMode.Polite
                val completed = week.lifetimePacks.completed
                val boxes = if (completed == 1) "1 complete box" else "$completed complete boxes"
                contentDescription = "$label, $count ${cigarettes(count)}, $since. " +
                    if (quiet) "" else "$boxes all time, ${PackTally.SIZE} cigarettes per box."
            }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, style = type.labelMedium, color = palette.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AnimatedContent(count, transitionSpec = {
                        if (scrub != null) return@AnimatedContent EnterTransition.None togetherWith ExitTransition.None
                        val sign = if (targetState > initialState) 1 else -1
                        (slideInVertically(tween(340, easing = LinearOutSlowInEasing)) { it * sign / 3 } +
                            fadeIn(tween(230))) togetherWith
                            (slideOutVertically(tween(145)) { -it * sign / 3 } + fadeOut(tween(120)))
                    }, label = "Count") {
                        val size = diameter.value * when (it.toString().length) {
                            1 -> .49f
                            2 -> .40f
                            3 -> .29f
                            else -> .21f
                        } / scale
                        Box(Modifier.height(diameter * .56f).wrapContentHeight(unbounded = true)) {
                            Text(it.toString(), style = display(88).copy(fontSize = size.sp, lineHeight = size.sp,
                                letterSpacing = (-.055f * size).sp), maxLines = 1)
                        }
                    }
                    if (!quiet) {
                        Spacer(Modifier.width(diameter * .055f))
                        PackBadge(week.lifetimePacks.completed, diameter * .23f)
                    }
                }
                Text(cigarettes(count), style = type.titleMedium, textAlign = TextAlign.Center)
                Spacer(Modifier.height(7.dp))
                Text(since, style = type.bodySmall, color = palette.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
    }
    Timeline(times, hour, military, compact, onScrub) { showLatest = false; selection = it }
}

@Composable
private fun PackBadge(completed: Int, width: Dp) {
    val resources = LocalResources.current
    val artwork = remember(resources) {
        BitmapFactory.decodeResource(resources, R.drawable.marlboro,
            BitmapFactory.Options().apply { inSampleSize = 4 }).asImageBitmap()
    }
    val scale = LocalDensity.current.fontScale
    val pop = remember { Animatable(0f) }
    var previous by remember { mutableIntStateOf(completed) }
    LaunchedEffect(completed) {
        val changed = completed != previous
        previous = completed
        if (changed) {
            pop.snapTo(1f)
            pop.animateTo(0f, spring(dampingRatio = .55f, stiffness = 260f))
        }
    }
    Box(Modifier.width(width).height(width * 1.77f), contentAlignment = Alignment.TopCenter) {
        Image(artwork, null, Modifier.width(width).height(width * 1.5f).graphicsLayer {
            rotationZ = 6f - pop.value * 13f
            scaleX = 1f + pop.value * .09f
            scaleY = scaleX
        })
        AnimatedContent(completed, modifier = Modifier.align(Alignment.BottomCenter)
            .background(palette.surface, CircleShape).border(1.dp, palette.outlineVariant, CircleShape)
            .padding(horizontal = 5.dp, vertical = 1.dp), label = "Completed boxes") {
            val size = minOf(12f, (width.value - 10) / (.68f * (it.toString().length + 1))) / scale
            Text("×$it", style = type.labelSmall.copy(fontSize = size.sp, lineHeight = (size * 1.25f).sp),
                maxLines = 1)
        }
    }
}

@Composable
private fun ClockFace(
    diameter: Dp, selected: LocalTime?, hasLogs: Boolean, since: String, dragging: Boolean,
    onScrub: (LocalTime?) -> Unit, toggle: () -> Unit
) {
    val renderer = remember { PixelClock() }
    val lifecycle = LocalLifecycleOwner.current
    val time by produceState(LocalTime.now(), selected, lifecycle) {
        lifecycle.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (selected == null) {
                value = LocalTime.now()
                val step = if (ValueAnimator.areAnimatorsEnabled()) 1000L else 60000L
                delay(step - System.currentTimeMillis() % step)
            }
        }
    }
    val local = selected ?: time
    val minutes = local.hour * 60 + local.minute
    // Interpolate each hand independently along its shorter arc.
    val hourHand = remember { Animatable(minutes / 720f - .15f) }
    val minuteHand = remember { Animatable(local.minute / 60f - .25f) }
    suspend fun Animatable<Float, *>.moveTo(turn: Float) {
        if (dragging) { snapTo(turn); return }
        val delta = turn - value
        animateTo(value + delta - delta.roundToInt(), tween(580, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(minutes, dragging) { hourHand.moveTo(minutes / 720f) }
    LaunchedEffect(minutes, dragging) { minuteHand.moveTo(local.minute / 60f) }
    val live = selected == null
    val scrub by rememberUpdatedState(onScrub)
    Box(Modifier.size(diameter).pointerInput(Unit) {
        // Follow the finger around the face. Crossing 12 changes AM/PM.
        var position = 0
        fun seek(point: Offset) {
            val x = point.x - size.width / 2f
            val y = point.y - size.height / 2f
            if (x*x + y*y < size.width * size.width * .012f) return
            position = dialMinute(position, x, y)
            scrub(LocalTime.of(position / 60, position % 60))
        }
        detectDragGestures(
            onDragStart = { position = time.hour * 60 + time.minute; seek(it) },
            onDragEnd = { scrub(null) }, onDragCancel = { scrub(null) }
        ) { change, _ -> change.consume(); seek(change.position) }
    }.semantics {
        contentDescription = if (live) "Current time" else since
    }.then(if (hasLogs || !live) Modifier.clickable(indication = null, interactionSource = null,
        onClickLabel = if (live) "Show last entry time"
        else "Return to current time", role = Role.Button, onClick = toggle) else Modifier)) {
        Canvas(Modifier.matchParentSize()) {
            val seconds = if (live && ValueAnimator.areAnimatorsEnabled()) time.second else null
            renderer.draw(drawContext.canvas.nativeCanvas, size.width, center.x, center.y,
                hourHand.value * 12, seconds, minuteHand.value)
        }
        if (hasLogs || !live) {
            Box(Modifier.align(Alignment.BottomEnd).offset((-7).dp, (-7).dp).size(34.dp)
                .background(if (live) palette.surfaceContainer else orange, CircleShape)
                .border(1.dp, palette.onSurface.copy(.24f), CircleShape), contentAlignment = Alignment.Center) {
                Glyph(if (live) Mark.History else Mark.Clock, 18.dp,
                    if (live) palette.onSurface else Color.Black)
            }
        }
    }
}

@Composable
private fun Timeline(times: List<Float>, hour: Int?, military: Boolean, compact: Boolean,
    onScrub: (LocalTime?) -> Unit, select: (Int) -> Unit
) {
    val scrub by rememberUpdatedState(onScrub)
    val guide = palette.onSurfaceVariant
    val accent = palette.tertiary
    val currentSelect by rememberUpdatedState(select)
    val focus = hour ?: times.firstOrNull()?.toInt() ?: 0
    val labels = if (military) listOf("00", "06", "12", "18", "24") else listOf("12a", "6a", "12p", "6p", "12a")
    val scale = LocalDensity.current.fontScale
    val opacity by animateFloatAsState(if (hour == null) 1f else .38f, label = "Timeline focus")
    Column(Modifier.zIndex(1f).fillMaxWidth().padding(horizontal = gutter).padding(top = if (compact) 3.dp else 7.dp)
        .semantics {
            contentDescription = "Today's log by hour"
            stateDescription = "${hourRange(focus, military)}, ${times.count { it.toInt() == focus }}"
            progressBarRangeInfo = ProgressBarRangeInfo(focus.toFloat(), 0f..23f, 22)
            setProgress { select(it.roundToInt().coerceIn(0, 23)); true }
        }.pointerInput(Unit) {
            detectTapGestures { currentSelect((it.x * 24 / size.width).toInt().coerceIn(0, 23)) }
        }.pointerInput(Unit) {
            fun seek(x: Float) {
                val minute = (x * 1440 / size.width).toInt().coerceIn(0, 1439)
                scrub(LocalTime.of(minute / 60, minute % 60))
            }
            detectHorizontalDragGestures(
                onDragStart = { seek(it.x) },
                onDragEnd = { scrub(null) }, onDragCancel = { scrub(null) }
            ) { change, _ -> change.consume(); seek(change.position.x) }
        }) {
        Canvas(Modifier.fillMaxWidth().height(31.dp)) {
            val w = size.width / 24
            val h = size.height
            if (hour != null) drawRoundRect(accent.copy(.24f), Offset(hour * w, 0f), Size(w, h),
                androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
            for (i in 0..96) {
                val x = i * w / 4
                val major = i % 4 == 0
                val length = when { i % 24 == 0 -> 13.dp; major -> 9.dp; else -> 5.dp }.toPx()
                drawLine(guide.copy(if (major) .7f else .34f), Offset(x, h - length), Offset(x, h), 1.dp.toPx())
            }
            val used = FloatArray(5) { -100f }
            times.asReversed().forEach {
                val x = it * w
                val row = used.indexOfFirst { previous -> x - previous >= 6.dp.toPx() }.coerceAtLeast(0)
                used[row] = x
                val tone = if (it.toInt() == hour) accent else accent.copy(opacity)
                val y = h - (9 + row * 5).dp.toPx()
                drawLine(tone, Offset(x, h), Offset(x, y), 2.dp.toPx())
                drawCircle(tone, 2.7.dp.toPx(), Offset(x, y))
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 3.dp),
            contentAlignment = androidx.compose.ui.AbsoluteAlignment.TopLeft) {
            labels.forEachIndexed { i, label ->
                val offset = (maxWidth * (i / 4f) - 16.dp).coerceIn(0.dp, maxWidth - 32.dp)
                Text(label, Modifier.absoluteOffset(x = offset).width(32.dp), style = type.labelSmall.copy(
                    fontSize = (12 / scale).sp), textAlign = when (i) {
                    0 -> TextAlign.Left; 4 -> TextAlign.Right; else -> TextAlign.Center
                }, color = guide)
            }
        }
    }
}

@Composable
private fun WeekSummary(week: Insights, military: Boolean, details: () -> Unit, tools: TrackTools) {
    TodayStory(tools)
    val scale = LocalDensity.current.fontScale
    val colors = if (isNight) listOf(Color(0x6a513128), Color(0x89231c1a), Color(0x552d2320))
        else listOf(Color.White.copy(.62f), Color.White.copy(.41f))
    Column(Modifier.padding(horizontal = 18.dp).fillMaxWidth().clip(panel)
        .background(Brush.linearGradient(colors)).border(1.dp, palette.onSurface.copy(.09f), panel)
        .clickable(onClickLabel = "See stats", onClick = details).padding(horizontal = 18.dp, vertical = 15.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Last 7 days", Modifier.weight(1f), style = type.titleMedium)
            Glyph(Mark.Arrow, 19.dp, palette.onSurfaceVariant)
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1.32f).height(115.dp + 35.dp * (scale - 1f).coerceAtLeast(0f)),
                verticalAlignment = Alignment.Bottom) {
                val max = week.week.maxOf { it.second }.coerceAtLeast(1)
                week.week.forEachIndexed { i, (date, count) ->
                    var visible by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { visible = true }
                    val ratio by animateFloatAsState(if (visible) count.toFloat() / max else 0f,
                        tween(450, i * 45), label = "Day count")
                    val day = tools.tracking.day(date)
                    Column(Modifier.weight(1f).fillMaxHeight().clearAndSetSemantics {
                        contentDescription = day.spoken(week.today)
                    }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                        Spacer(Modifier.weight(1.01f - ratio))
                        Text(day.symbol(week.today), style = type.labelSmall, maxLines = 1)
                        Spacer(Modifier.height(5.dp))
                        val bar = Modifier.weight(.035f + ratio).width(12.dp)
                        if (tools.tracking.quiet) {
                            val shade = if (count == 0) palette.outlineVariant else palette.tertiary
                            Spacer(bar.background(shade, CircleShape))
                        } else CigaretteBar(count, bar)
                        Spacer(Modifier.height(6.dp))
                        Text(date.dayOfWeek.name.take(1), style = type.labelSmall, color = palette.onSurfaceVariant)
                    }
                }
            }
            VerticalDivider(Modifier.padding(horizontal = 14.dp).height(102.dp))
            Column(Modifier.weight(1f)) {
                Text(if (week.reviewed.size >= 2) "Per confirmed day" else "Total logged",
                    style = type.bodySmall, color = palette.onSurfaceVariant)
                Text(if (week.reviewed.size >= 2) week.dailyAverage.oneDecimal() else week.total.toString(),
                    style = type.titleLarge)
                Spacer(Modifier.height(13.dp))
                Text("Peak hour", style = type.bodySmall, color = palette.onSurfaceVariant)
                Text(week.peakLabel(military), style = type.titleMedium)
            }
        }
        val plan = tools.tracking.plan
        val prefs = LocalContext.current.getSharedPreferences("preferences", Context.MODE_PRIVATE)
        var hidden by remember { mutableStateOf(prefs.getBoolean("hide_invite", false)) }
        when {
            plan?.paused == true -> TextButton({
                tools.save("Plan resumed") { savePlan(plan.copy(from = week.today, paused = false,
                    review = plan.review?.let { week.today.plusWeeks(1) })) }
            }, Modifier.fillMaxWidth()) { Text("Resume plan") }
            plan?.active == true -> TextButton({ tools.open(Panel.Plan) }, Modifier.fillMaxWidth()) { Text("Manage my plan") }
            !hidden -> FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                TextButton({ tools.open(Panel.Plan) }) { Text("Cut down at my pace") }
                TextButton(tools.pause) { Text("Try a pause") }
                TextButton({
                    hidden = true
                    prefs.edit { putBoolean("hide_invite", true) }
                    tools.notify("Find plans in Settings")
                }) { Text("Hide") }
            }
        }
    }
}

@Composable
fun CigaretteBar(count: Int, modifier: Modifier) {
    val baseline = palette.onSurface.copy(.22f)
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
