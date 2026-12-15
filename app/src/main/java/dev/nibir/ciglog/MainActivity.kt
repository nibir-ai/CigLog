package dev.nibir.ciglog

import androidx.core.content.edit
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.format.DateFormat
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.*
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

internal const val OPEN_TODAY = "dev.nibir.ciglog.OPEN_TODAY"

class MainActivity : ComponentActivity() {
    private var widgetOpens by mutableIntStateOf(0)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == OPEN_TODAY) widgetOpens++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.AppTheme)
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("preferences", Context.MODE_PRIVATE)
        // Previous releases and people who started via a widget already have a
        // journal. A fresh launch creates the journal only after setup finishes.
        val needsSetup = !prefs.getBoolean("setup_finished", false) && !getDatabasePath(JOURNAL_FILE).exists()
        val app = application as CigLog
        app.feedback
        val cold = !app.hasOpened && savedInstanceState == null && intent.action != OPEN_TODAY &&
            android.animation.ValueAnimator.areAnimatorsEnabled()
        app.hasOpened = true
        setContent {
            var opening by remember { mutableStateOf(cold) }
            var firstRun by remember { mutableStateOf(needsSetup) }
            var appearance by remember { mutableIntStateOf(prefs.getInt("appearance", 2)) }
            var haptics by remember { mutableStateOf(prefs.getBoolean("haptics", true)) }
            val night = when (appearance) {
                1 -> false
                2 -> true
                else -> isSystemInDarkTheme()
            }
            LaunchedEffect(night) {
                val style = SystemBarStyle.auto(0, 0) { night }
                enableEdgeToEdge(style, style)
            }
            CigLogTheme(night) {
                val changeAppearance: (Int) -> Unit = {
                    appearance = it
                    prefs.edit { putInt("appearance", it) }
                }
                if (firstRun) {
                    Box(Modifier.fillMaxSize()) {
                        FirstRun(appearance, changeAppearance, opening) {
                            prefs.edit { putBoolean("setup_finished", true) }
                            firstRun = false
                        }
                        if (opening) Opening(ready = true, animate = true) { opening = false }
                    }
                } else CigLogApp(app.journal, appearance, haptics, widgetOpens, opening, { opening = false }, changeAppearance, {
                    haptics = it
                    prefs.edit { putBoolean("haptics", it) }
                })
            }
        }
    }
}

private enum class Page(val label: String, val mark: Mark) {
    Today("Today", Mark.Today), Stats("Stats", Mark.Chart), History("History", Mark.History)
}

internal fun format(pattern: String): DateTimeFormatter = DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH)

@Composable
private fun CigLogApp(
    journal: Journal, appearance: Int, haptics: Boolean, widgetOpens: Int, opening: Boolean, opened: () -> Unit,
    changeAppearance: (Int) -> Unit, changeHaptics: (Boolean) -> Unit
) {
    val entries by journal.entries.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var zone by remember { mutableStateOf(ZoneId.systemDefault()) }
    var page by rememberSaveable(widgetOpens) { mutableStateOf(Page.Today) }
    var settings by rememberSaveable(widgetOpens) { mutableStateOf(false) }
    var editing by rememberSaveable(widgetOpens) { mutableStateOf<Long?>(null) }
    var period by rememberSaveable { mutableStateOf(Period.Week) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current
    val view = LocalView.current
    val feedback = (LocalContext.current.applicationContext as CigLog).feedback
    val military = DateFormat.is24HourFormat(LocalContext.current)
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(lifecycle, retry) {
        lifecycle.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            failed = false
            now = System.currentTimeMillis()
            zone = ZoneId.systemDefault()
            try {
                journal.refresh()
            } catch (e: android.database.SQLException) {
                failed = true
            }
            while (isActive) {
                now = System.currentTimeMillis()
                zone = ZoneId.systemDefault()
                delay(10_000 - now % 10_000)
            }
        }
    }

    fun message(text: String, undo: (suspend Journal.() -> Unit)? = null) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val answer = snackbar.showSnackbar(text, if (undo == null) null else "Undo",
                duration = SnackbarDuration.Short)
            if (answer == SnackbarResult.ActionPerformed && undo != null) {
                feedback.undo()
                journal.perform(undo) { if (!it) message("Couldn’t undo. Check History.") }
            }
        }
    }

    fun save(original: Entry?, at: Long?, live: Boolean = false) {
        var added: Entry? = null
        journal.perform({
            when {
                at == null -> remove(requireNotNull(original))
                original == null -> added = add(at, live)
                else -> edit(original, at)
            }
        }) { ok ->
            if (!ok) {
                editing = null
                message("Couldn’t save. Please try again.")
            } else {
                now = System.currentTimeMillis()
                editing = null
                when {
                    original == null -> message("Cigarette logged") { remove(requireNotNull(added)) }
                    at == null -> message("Entry deleted") { restore(original) }
                    else -> message("Time updated") { edit(original, original.millis) }
                }
            }
        }
    }

    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val logs = remember(entries, zone) { entries.orEmpty().localLogs(zone) }
    val burn = remember(entries) { journal.burnFor(entries.orEmpty()) }
    val week = remember(logs, today) { Insights(logs, today, Period.Week) }
    val stats = remember(logs, today, period) {
        if (period == Period.Week) week else Insights(logs, today, period)
    }
    BackHandler(enabled = page != Page.Today) { page = Page.Today }

    Surface(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize().warmLight().windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
        )) {
            val wide = maxWidth >= 680.dp
            val insetTop = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
            Row(Modifier.fillMaxSize()) {
                if (wide) NavigationRail(Modifier.padding(top = insetTop)) {
                    Spacer(Modifier.weight(1f))
                    Page.entries.forEach { target ->
                        NavigationRailItem(page == target, { page = target }, { Glyph(target.mark) },
                            label = { Text(target.label) })
                    }
                    Spacer(Modifier.weight(1f))
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
                        when {
                            failed -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Couldn’t open your log.")
                                TextButton(onClick = { retry++ }) { Text("Try again") }
                            }
                            entries != null -> AnimatedContent(page, Modifier.fillMaxSize(), transitionSpec = {
                                val sign = if (targetState.ordinal > initialState.ordinal) 1 else -1
                                (slideInHorizontally(tween(380, easing = LinearOutSlowInEasing)) { sign * it / 7 } +
                                    fadeIn(tween(205, delayMillis = 60))) togetherWith
                                    (fadeOut(tween(120)) + slideOutHorizontally(tween(200)) { -sign * it / 10 })
                            }, label = "Page") { current ->
                                when (current) {
                                    Page.Today -> TodayScreen(week, burn, logs.firstOrNull()?.entry, now, military,
                                        insetTop, wide, { settings = true }, { period = Period.Week; page = Page.Stats }) {
                                        feedback.light()
                                        if (haptics) view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                                        save(null, System.currentTimeMillis(), live = true)
                                    }
                                    Page.Stats -> StatsScreen(stats, period, military, insetTop) { period = it }
                                    Page.History -> HistoryScreen(logs, today, military, insetTop) { editing = it }
                                }
                            }
                        }
                        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).widthIn(max = 440.dp)) { data ->
                            Snackbar(data, shape = chip, containerColor = Color(0xff382a24),
                                actionColor = Color(0xffffa478), contentColor = Color.White)
                        }
                    }
                    if (!wide) TabDock(page) { page = it }
                }
            }
        }
        if (opening || (entries == null && !failed)) {
            Opening(ready = entries != null || failed, animate = opening, finished = opened)
        }
    }
    val updates = viewModel<AppUpdates>()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { updates.checkIfDue() }
    if (settings && !updates.visible) SettingsSheet(appearance, haptics, logs, zone, changeAppearance, changeHaptics,
        { settings = false }, { message(it) }, { updates.visible = true })
    if (updates.visible) UpdateSheet(updates)
    editing?.let { id ->
        val original = logs.find { it.entry.id == id }
        if (id == 0L || original != null) EntrySheet(original, zone, military, { editing = null }) {
            save(original?.entry, it)
        }
    }
}

@Composable
private fun TabDock(page: Page, choose: (Page) -> Unit) {
    val position by animateFloatAsState(page.ordinal.toFloat(),
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 560f, visibilityThreshold = .001f),
        label = "Moving selection")
    val scale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.widthIn(max = 425.dp).fillMaxWidth().padding(horizontal = 25.dp, vertical = 10.dp)
        .clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xff3b302d), Color(0xff211c1b))))
        .border(1.dp, Color.White.copy(.12f), CircleShape).padding(6.dp)) {
        val labels = maxWidth / 3 > 94.dp * scale
        Row(Modifier.fillMaxWidth().selectableGroup().drawBehind {
            val w = size.width / Page.entries.size
            val slot = if (layoutDirection == LayoutDirection.Rtl) Page.entries.lastIndex - position else position
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xfff77533), Color(0xffd64609))),
                Offset(slot * w, 0f), Size(w, size.height), CornerRadius(size.height / 2))
        }, verticalAlignment = Alignment.CenterVertically) {
            Page.entries.forEach { target ->
                val active = page == target
                val onPill = (1 - kotlin.math.abs(position - target.ordinal)).coerceIn(0f, 1f)
                val tint = androidx.compose.ui.graphics.lerp(Color(0xffc7c0bb), Color(0xffffffff),
                    ((onPill - .3f) / .4f).coerceIn(0f, 1f))
                Row(Modifier.weight(1f).clip(CircleShape)
                    .semantics { if (!labels) contentDescription = target.label }
                    .selectable(selected = active, interactionSource = null, indication = null, role = Role.Tab) { choose(target) }
                    .heightIn(min = 48.dp).padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.graphicsLayer {
                        val lift = 1f + .1f * onPill
                        scaleX = lift
                        scaleY = lift
                    }) { Glyph(target.mark, 20.dp, tint, 2.1f) }
                    if (labels) {
                        Spacer(Modifier.width(6.dp))
                        Text(target.label, style = type.labelSmall, color = tint, maxLines = 1)
                    }
                }
            }
        }
    }
}
