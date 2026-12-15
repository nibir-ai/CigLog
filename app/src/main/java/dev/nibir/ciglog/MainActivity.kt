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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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

internal const val PAUSE_SHORTCUT = "dev.nibir.ciglog.PauseShortcut"
internal const val OPEN_PAUSE = "dev.nibir.ciglog.OPEN_PAUSE"

class MainActivity : ComponentActivity() {
    private var widgetOpens by mutableIntStateOf(0)

    private var pauseShortcut by mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pauseShortcut = intent.action == OPEN_PAUSE && intent.component?.className == PAUSE_SHORTCUT
        if (intent.action == OPEN_TODAY || pauseShortcut) widgetOpens++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.AppTheme)
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("preferences", Context.MODE_PRIVATE)
        // Previous releases and people who started via a widget already have a
        // journal. A fresh launch creates the journal only after setup finishes.
        val needsSetup = !prefs.getBoolean("setup_finished", false) && !getDatabasePath(JOURNAL_FILE).exists()
        val app = application as CigLog
        val releaseKey = "seen_release"
        if (needsSetup) prefs.edit { putInt(releaseKey, BuildConfig.VERSION_CODE) }
        val upgraded = !needsSetup && prefs.getInt(releaseKey,0) < BuildConfig.VERSION_CODE &&
            intent.action != OPEN_TODAY && intent.action != OPEN_PAUSE
        app.feedback
        Reminders.restoreIfMissing(this)
        pauseShortcut = savedInstanceState == null && intent.action == OPEN_PAUSE && intent.component?.className == PAUSE_SHORTCUT
        val cold = !pauseShortcut && !app.hasOpened && savedInstanceState == null && intent.action != OPEN_TODAY &&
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
                } else CigLogApp(app.journal, appearance, haptics, widgetOpens, pauseShortcut, upgraded, opening, { opening = false }, changeAppearance, {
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
    journal: Journal, appearance: Int, haptics: Boolean, widgetOpens: Int, pauseShortcut: Boolean, upgraded: Boolean, opening: Boolean, opened: () -> Unit,
    changeAppearance: (Int) -> Unit, changeHaptics: (Boolean) -> Unit
) {
    val data by journal.state.collectAsStateWithLifecycle()
    val entries = data?.entries
    var sheets by rememberSaveable(widgetOpens) { mutableStateOf(listOf<Panel>()) }
    val sheetState = rememberSaveableStateHolder()
    val pageState = rememberSaveableStateHolder()
    var selectedDate by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var quickId by rememberSaveable { mutableLongStateOf(0) }
    var addingFor by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var starting by rememberSaveable(widgetOpens) { mutableStateOf(pauseShortcut) }
    var saveError by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var zone by remember { mutableStateOf(ZoneId.systemDefault()) }
    var page by rememberSaveable(widgetOpens) { mutableStateOf(Page.Today) }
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

    // Wake at the exact end of duplicate protection, without a visible countdown.
    val lastTime = entries?.firstOrNull()?.millis
    LaunchedEffect(lastTime, lifecycle) {
        if (lastTime == null) return@LaunchedEffect
        lifecycle.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val remaining = lastTime + LOG_GAP_MS - System.currentTimeMillis()
            if (remaining in 1..LOG_GAP_MS) {
                delay(remaining)
                now = System.currentTimeMillis()
            }
        }
    }
    val clock = DayClock(zone, data?.options?.start ?: 0)
    val today = clock.day(now)
    val tracking = remember(data, clock, today) { Tracking(data ?: JournalState(), clock, today) }
    val logs = tracking.logs

    fun message(text: String, undo: (suspend Journal.() -> Unit)? = null) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val answer = snackbar.showSnackbar(text, if (undo == null) null else "Undo",
                duration = SnackbarDuration.Short)
            if (answer == SnackbarResult.ActionPerformed && undo != null) {
                if (!tracking.quiet) feedback.undo()
                journal.perform(undo) { if (!it) message("Couldn’t undo. Check History.") }
            }
        }
    }

    fun open(target: Panel?) {
        if (target == null) {
            sheets.lastOrNull()?.let { sheetState.removeState(it.name) }
            sheets = sheets.dropLast(1)
        } else if (target !in sheets) {
            sheetState.removeState(target.name)
            sheets = sheets + target
        }
    }

    fun start(fromWidget: Boolean = false) {
        sheets.forEach { sheetState.removeState(it.name) }
        sheets = emptyList()
        page = Page.Today
        journal.perform({ startPause(fromWidget) }) { if (!it) message("Couldn’t start the pause. Please retry.") }
    }
    LaunchedEffect(starting, entries != null) {
        if (starting && entries != null) {
            starting = false
            start(fromWidget = true)
        }
    }
    fun save(original: Entry?, at: Long?, live: Boolean = false, tag: String? = null) {
        if (saving) return
        saving = true
        saveError = false
        val quick = sheets.lastOrNull()?.takeIf { it == Panel.Tag || it == Panel.Time }
        var added: Entry? = null
        journal.perform({
            when {
                at == null -> remove(requireNotNull(original))
                original == null -> added = add(at, live, tag, if (live) tracking.data.openPause?.id else null)
                else -> edit(original, at, tag)
            }
        }, rejected = { reason ->
            saving = false
            message(reason)
        }) { ok ->
            saving = false
            if (!ok) {
                if (!live && editing != null) saveError = true
                else message("Couldn’t save. Please try again.")
            } else {
                now = System.currentTimeMillis()
                if (live) {
                    if (!tracking.quiet) feedback.light()
                    if (haptics) view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                }
                if (!live) {
                    editing = null
                    if (quick != null && sheets.lastOrNull() == quick) open(null)
                }
                when {
                    original == null -> {
                        val stamp = requireNotNull(added).local(zone)
                        val label = stamp.format(format(if (military) "HH:mm" else "h:mm a"))
                        message("Logged at $label") { remove(requireNotNull(added)) }
                    }
                    at == null -> message("Entry deleted") { restore(original, tracking.data.entries) }
                    else -> message(if (tag != original.tag && at == original.millis) "Context updated" else "Entry updated") {
                        edit(original.copy(millis = at, tag = tag), original.millis, original.tag)
                    }
                }
            }
        }
    }

    val tools = TrackTools(tracking, military, journal, ::open, { message(it) }, ::message,
        edit = { id ->
            addingFor = if (id == 0L && sheets.lastOrNull() == Panel.Day) selectedDate else null
            saveError = false
            editing = id
        },
        quick = { id, target -> quickId = id; open(target) },
        remove = { save(it, null) },
        showDay = { date -> selectedDate = date; open(Panel.Day) },
        pause = { start() })
    val burn = remember(entries) { journal.burnFor(entries.orEmpty()) }
    val week = remember(tracking) { Insights(logs, today, Period.Week, tracking.confirmed) }
    val stats = remember(tracking, period) {
        if (period == Period.Week) week else Insights(logs, today, period, tracking.confirmed)
    }
    BackHandler(enabled = page != Page.Today) { page = Page.Today }

    val storyPrefs = rememberStoryPrefs()
    val context = LocalContext.current
    var pendingNotes by rememberSaveable { mutableStateOf(upgraded) }
    LaunchedEffect(pendingNotes,opening,data != null,widgetOpens) {
        if (pendingNotes && !opening && data != null && widgetOpens==0 && sheets.isEmpty() &&
            editing==null && data?.openPause==null && !failed) {
            open(Panel.WhatsNew)
            pendingNotes=false
        }
    }
    CompositionLocalProvider(LocalStories provides storyPrefs) {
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
                                pageState.SaveableStateProvider(current.name) {
                                when (current) {
                                    Page.Today -> TodayScreen(week, burn, logs.firstOrNull()?.entry, now, military,
                                        insetTop, wide, tools, saving, { open(Panel.Settings) }, { page = Page.Stats }) {
                                        save(null, System.currentTimeMillis(), live = true)
                                    }
                                    Page.Stats -> StatsScreen(stats, period, military, insetTop, tools) { period = it }
                                    Page.History -> HistoryScreen(logs, today, military, insetTop, tools, tools.edit)
                                }
                                }
                            }
                        }
                        if (sheets.isEmpty() && editing == null) SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).widthIn(max = 440.dp)) { data ->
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
    CompositionLocalProvider(LocalSheetSnackbar provides snackbar) {
        val selected = sheets.lastOrNull()
        if (updates.visible) UpdateSheet(updates)
        else if (data != null && editing == null && selected != null) {
            sheetState.SaveableStateProvider(selected.name) {
                when (selected) {
                    Panel.WhatsNew -> {
                        fun dismissNotes() {
                            context.getSharedPreferences("preferences",Context.MODE_PRIVATE).edit {
                                putInt("seen_release",BuildConfig.VERSION_CODE)
                            }
                            open(null)
                        }
                        WhatsNew(::dismissNotes,storyPrefs.enabled) {
                            dismissNotes()
                            open(Panel.Stories)
                        }
                    }
                    Panel.Settings -> SettingsSheet(appearance, haptics, logs, zone, changeAppearance, changeHaptics,
                        { open(null) }, { message(it) }, { updates.visible = true }, tools)
                    Panel.Day -> DaySheet(tools, selectedDate ?: today)
                    Panel.Tag, Panel.Time -> {
                        val original = logs.find { it.entry.id == quickId }
                        if (original == null) LaunchedEffect(quickId) { open(null) }
                        else QuickSheet(tools, original, selected, saving) { at, tag -> save(original.entry, at, tag = tag) }
                    }
                    else -> TrackingSheet(selected, tools)
                }
            }
        }
        editing?.let { id ->
            val original = logs.find { it.entry.id == id }
            if (data != null && id != 0L && original == null) LaunchedEffect(id) {
                editing = null
                if (!saving) message("This entry is no longer in History.")
            }
            else if (id == 0L || original != null) EntrySheet(original, zone, military, addingFor,
                tracking, saving, saveError, { editing = null }) { at, tag ->
                save(original?.entry, at, tag = tag)
            }
        }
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
