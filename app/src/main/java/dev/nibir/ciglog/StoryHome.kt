package dev.nibir.ciglog

import android.animation.ValueAnimator
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.*
import androidx.core.content.edit
import java.time.*

internal class StoryPrefs(private val prefs: SharedPreferences) {
    var enabled by mutableStateOf(prefs.getBoolean("enabled",true))
    var tips by mutableStateOf(prefs.getBoolean("tips",true))
    var motion by mutableStateOf(prefs.getBoolean("motion",true))
    var cat by mutableStateOf(prefs.getBoolean("cat",true))
    var revision by mutableIntStateOf(0)
    fun save() = prefs.edit {
        putBoolean("enabled",enabled)
        putBoolean("tips",tips)
        putBoolean("motion",motion)
        putBoolean("cat",cat)
    }
    fun animate(t: Tracking) = motion && !t.quiet && ValueAnimator.areAnimatorsEnabled()
    fun reset() {
        prefs.edit { clear() }
        save()
        revision++
    }
    fun vote(key: String, today: LocalDate, useful: Boolean) {
        val score = (weight(key) + if (useful) 1 else -2).coerceIn(-3,3)
        prefs.edit {
            putInt("vote.$key", score)
            putLong("hide.$key", today.plusDays(if (useful) 2 else 28).toEpochDay())
            putLong("done",today.toEpochDay())
        }
        revision++
    }
    fun hidden(key: String, today: LocalDate) = prefs.getLong("hide.$key", Long.MIN_VALUE) > today.toEpochDay()
    fun select(list: List<Chapter>, today: LocalDate): Chapter? {
        val day = today.toEpochDay()
        if (prefs.getLong("done",Long.MIN_VALUE) == day) return null
        val available = list.filterNot { hidden(it.topic(), today) }
        return available.find { prefs.getString("picked",null)==it.key && prefs.getLong("seen.${it.key}",Long.MIN_VALUE) == day }
            ?: available.filter { c ->
                val seen = prefs.getLong("seen.${c.topic()}", Long.MIN_VALUE)
                seen < day - 1 && (prefs.getInt("last.${c.topic()}",0) != c.body.hashCode() || seen < day - 6)
            }.maxByOrNull { c ->
                val seen = prefs.getLong("seen.${c.topic()}",day-14)
                weight(c.topic()) + (day-seen).coerceIn(0,14).toInt()/4 +
                    when (c.key) {
                        "experiment" -> 5
                        "segment","association","trend","activity" -> 3
                        "today" -> 2
                        else -> 0
                    }
            }
    }
    fun seen(c: Chapter, day: LocalDate) = prefs.edit {
        putString("picked",c.key)
        putLong("seen.${c.key}", day.toEpochDay())
        putLong("seen.${c.topic()}",day.toEpochDay())
        putInt("last.${c.topic()}",c.body.hashCode())
    }
    fun weight(key: String) = prefs.getInt("vote.$key",0)
    fun rating(key: String, today: LocalDate) = prefs.getString("rating.$today.$key",null)
    fun rate(c: Chapter,today: LocalDate,answer: String) {
        if (rating(c.key,today)!=null) return
        prefs.edit {
            putString("rating.$today.${c.key}",answer)
            for (k in prefs.all.keys.filter { it.startsWith("rating.") })
                if (k.substringAfter("rating.").substringBefore('.') < today.minusDays(89).toString()) remove(k)
        }
        vote(c.topic(),today,answer=="Helpful")
    }
    fun ratings(today: LocalDate) = prefs.all.filterKeys { key ->
        key.startsWith("rating.") && key.substringAfter("rating.").substringBefore('.') in
            today.minusDays(89).toString()..today.toString()
    }.values.groupingBy { it }.eachCount()

}

internal val LocalStories = staticCompositionLocalOf<StoryPrefs> { error("Missing story preferences") }

@Composable
internal fun rememberStoryPrefs(): StoryPrefs {
    val context = LocalContext.current
    return remember { StoryPrefs(context.getSharedPreferences("stories",Context.MODE_PRIVATE)) }
}

@Composable
internal fun StorySettings() {
    val p = LocalStories.current
    Text("Stories and privacy",style=type.headlineMedium)
    Note("CigLog uses your journal on this device. No story is sent anywhere automatically.")
    Option("Personal stories and memories",p.enabled) { p.enabled=it; p.save() }
    if (p.enabled) Option("Show observations on Today",p.tips) { p.tips=it; p.save() }
    Option("Cat companion motion",p.cat) { p.cat=it; p.save() }
    Option("Animate stories and replay",p.motion) { p.motion=it; p.save() }
    Note("Quiet logging and Android’s reduced motion settings also stop these animations. Disabling stories keeps your experiment history.")
    Note("Useful topics get priority. Hidden topics rest for four weeks. These choices stay on this device.")
    var reset by remember { mutableStateOf(false) }
    TextButton({ p.reset(); reset=true }) { Text(if(reset) "Feedback cleared" else "Reset story feedback") }
}

@Composable
internal fun CompanionCat(t: Tracking, now: Long, size: Dp) {
    val prefs = LocalStories.current
    val hour = Instant.ofEpochMilli(now).atZone(t.clock.zone).hour
    val pause = t.data.openPause != null
    val returning = t.logs.firstOrNull()?.date?.isBefore(t.today.minusDays(2)) == true
    val special = remember(t,prefs.enabled) {
        prefs.enabled && (t.recent.all { it.confirmed } && t.today.minusDays(8) !in t.confirmed ||
            t.data.experiments.any { it.end == t.today.minusDays(1) })
    }
    val pose = remember { Animatable(0f) }
    val animate = prefs.cat && prefs.animate(t)
    LaunchedEffect(animate,pause,hour,returning,special) {
        pose.snapTo(0f)
        if (animate) {
            repeat(if (pause) 4 else 1) {
                pose.animateTo(1f, tween(if (pause) 2200 else 900))
                pose.animateTo(0f, tween(if (pause) 2600 else 1050))
            }
        }
    }
    Image(painterResource(R.drawable.cat),null,Modifier.size(size).graphicsLayer {
        val v = pose.value
        transformOrigin = TransformOrigin(.5f,1f)
        when {
            pause -> { scaleX=1f+.04f*v; scaleY=1f+.07f*v }
            special || returning -> { rotationZ=-10*v; translationY=-6.dp.toPx()*v }
            hour in 5..10 -> { scaleY=1f+.12f*v; scaleX=1f-.06f*v }
            hour in 11..18 -> rotationZ=9*v
            else -> { rotationZ=-5*v; scaleY=1f-.1f*v }
        }
    })
}

@Composable
internal fun TodayStory(tools: TrackTools) {
    val t = tools.tracking
    val prefs = LocalStories.current
    val item = t.data.experiments.firstOrNull()
    if (item != null && t.today in item.start..item.end.plusDays(1)) {
        TextButton({ tools.open(Panel.Experiments) },Modifier.fillMaxWidth()) {
            Text(if(t.today > item.end) "Review your experiment" else "Day ${t.today.toEpochDay()-item.start.toEpochDay()+1} · ${item.trial.title}")
        }
    }
    if (!prefs.enabled || !prefs.tips || t.data.openPause != null) return
    val now = System.currentTimeMillis()
    val selected = remember(t,prefs.revision,now/300_000L) { prefs.select(t.observations(now),t.today) } ?: return
    LaunchedEffect(selected.key,t.today) { prefs.seen(selected,t.today) }
    var more by rememberSaveable(selected.key) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=6.dp)
        .background(palette.surfaceContainer,panel).padding(horizontal=18.dp,vertical=12.dp)) {
        Text(selected.title,style=type.titleMedium,color=palette.tertiary)
        Text(selected.body,style=type.bodyMedium,modifier=Modifier.padding(top=6.dp))
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween) {
            TextButton({ more=!more }) { Text(if(more) "Less" else "Why this?") }
            TextButton({ prefs.vote(selected.topic(),t.today,true) }) { Text("Useful") }
            TextButton({ prefs.vote(selected.topic(),t.today,false) }) { Text("Hide") }
        }
        if (more) {
            Note(selected.why)
            EvidenceDates(tools,selected)
        }
    }
}

@Composable
internal fun StoryLinks(tools: TrackTools) {
    if (LocalStories.current.enabled) {
        Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xff49251e),Color(0xff231d22))),panel)
            .clickable { tools.open(Panel.Stories) }.padding(18.dp)) {
            Text("YOUR STORY   /   07 DAYS",style=type.labelMedium,color=Color(0xffffb386))
            Text("Your week, chapter by chapter",style=type.headlineSmall,color=Color.White)
            Text("Read the story  →",style=type.titleSmall,color=Color(0xffffcfaf),modifier=Modifier.padding(top=10.dp))
        }
        SettingRow(Mark.Chart,"What changed together") { tools.open(Panel.Connections) }
        SettingRow(Mark.Date,"Monthly stories") { tools.open(Panel.Month) }
    }
    SettingRow(Mark.Clock,"Explore your timeline") { tools.open(Panel.Timeline) }
    SettingRow(Mark.Heartbeat,"Seven-day experiments") { tools.open(Panel.Experiments) }
}

@Composable
internal fun Memories(tools: TrackTools) {
    val t = tools.tracking
    Text("Memories",style=type.headlineMedium)
    Note("Based on your current journal. Daytime gaps use 6 am to 10 pm on the same calendar day.")
    val rows = remember(t) { t.memories() }
    if(rows.isEmpty()) Note("As you confirm days and finish experiments, moments from your journal will appear here.")
    rows.forEach { (date,title) ->
        Row(Modifier.fillMaxWidth().padding(vertical=6.dp).background(palette.surfaceContainer,panel)
            .clickable { tools.showDay(date) }.padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
            Image(painterResource(R.drawable.cat),null, Modifier.size(44.dp))
            Column(Modifier.padding(start=12.dp)) {
                Text(date.shortDate(),style=type.labelMedium,color=palette.tertiary)
                Text(title,style=type.titleMedium)
            }
        }
    }
}

@Composable
internal fun Experiments(tools: TrackTools) {
    val t = tools.tracking
    val prefs = LocalStories.current
    val history = t.data.experiments
    val recent = history.firstOrNull()
    val active = recent?.takeIf { it.end >= t.today }
    Text("Seven-day experiments",style=type.headlineMedium)
    Note("Try one small change alongside your plan. Only you decide what to keep.")
    fun describe(e: Experiment) = e.trial.title + when(e.trial) {
        Trial.Later -> " · from ${tools.time(e.minute)}"
        Trial.Routine -> " · ${tools.time(e.minute)} to ${tools.time((e.minute+60)%1440)}"
        else -> ""
    }
    if (recent != null) {
        Text(if(active == null) "Your last experiment" else "In progress",style=type.titleMedium)
        Text(describe(recent),style=type.titleSmall)
        Note("${recent.start.shortDate()} – ${recent.end.shortDate()}")
        Note(recent.summary(t))
        if (prefs.enabled && active == null) {
            val result = remember(t,recent) { t.evaluateExperiment(recent) }
            if (result != null) ConnectionCard(result,tools,false)
            else Note("No consistent change to report. We need at least four comparable weekdays after day one, with three quarters moving together.")
        }
    }
    if (active != null) {
        if (active.trial in listOf(Trial.Pause,Trial.Walk)) {
            Note(if(active.trial==Trial.Walk) "Select Take a walk on your pause timer to include it." else "Record how you feel when the pause ends.")
            PrimaryAction("Open pause timer",action=tools.pause)
        }
        SettingRow(Mark.Date,"Review days") { tools.open(Panel.Confirm) }
        var confirm by remember { mutableStateOf(false) }
        TextButton({ confirm=true }) { Text("Stop experiment") }
        if (confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("Remove this experiment?")},
            text={Text("All entries and pauses will stay in your journal.")},
            confirmButton={TextButton({ tools.save("Experiment stopped") { stopExperiment(active) } }) { Text("Remove") }},
            dismissButton={TextButton({ confirm=false }) { Text("Keep") }})
    } else {
        val prior = remember(t,prefs.enabled) { if(prefs.enabled) t.baseline() else emptyList() }
        val first = prior.mapNotNull { it.first?.let(t.clock::position) }
        val hour = remember(prior) { patterns(prior).find { it.key=="hour" }?.values?.let { it.indexOf(it.max()) } }
        val suggestion = remember(t,prefs.enabled,prefs.revision) {
            if (prefs.enabled) t.suggestion(prefs::weight) { prefs.hidden(it,t.today) } else null
        }
        val suggested = suggestion?.trial ?: Trial.Context
        if (suggestion != null) {
            Text("Suggested · ${suggested.title}",style=type.titleMedium)
            Note(suggestion.reason)
            if(suggestion.dates.isNotEmpty()) {
                var explain by rememberSaveable { mutableStateOf(false) }
                TextButton({ explain=!explain }) { Text(if(explain) "Hide dates" else "Check dates") }
                if(explain) EvidenceDates(tools,Chapter("suggestion","","","",suggestion.dates))
            }
        }
        var choice by rememberSaveable { mutableStateOf(suggested) }
        var minute by rememberSaveable(choice) { mutableIntStateOf(when {
            choice==Trial.Routine && hour!=null -> hour*60
            choice==Trial.Later && first.size>=7 -> (t.clock.start+(first.middle().toInt()+10).coerceAtMost(1439))%1440
            else -> if(choice==Trial.Routine) 780 else 540
        }) }
        if (recent != null) TextButton({ tools.save("Experiment started") { startExperiment(recent.copy(start=t.today)) } }) { Text("Repeat for another week") }
        Chips(Trial.entries.map { it.title }, choice.title) { name -> choice=Trial.entries.first { it.title==name } }
        Note(when(choice) {
            Trial.Later -> if(first.size>=7) "The suggested start is ten minutes after your typical first log on ${first.size} confirmed days, within your tracking day." else "Choose a time that feels manageable. Only confirmed days with entries count."
            Trial.Routine -> if(hour!=null) "You logged during the hour starting at ${tools.time(hour*60)} on ${prior.count { day -> day.logs.any { it.time.hour==hour } }} of ${prior.size} recent confirmed days." else "Choose an hour to try a different routine."
            Trial.Pause -> "Try a pause during a familiar routine, such as after coffee. Review your answers after a week."
            Trial.Walk -> "Try a walk when you pause. Choose Take a walk on the timer."
            Trial.Context -> "Tag entries to see which situations recur."
        })
        if(choice==Trial.Later || choice==Trial.Routine) TimeRow("Start time",minute,tools) { minute=it }
        Note("Includes today through ${t.today.plusDays(6).shortDate()}. Unconfirmed days stay unknown.")
        PrimaryAction("Start experiment") { tools.save("Experiment started") { startExperiment(Experiment(t.today,choice,minute)) } }
    }
    history.drop(1).forEach { e ->
        HorizontalDivider(Modifier.padding(vertical=10.dp))
        Text(describe(e),style=type.titleSmall)
        Note("${e.start.shortDate()} – ${e.end.shortDate()} · ${e.summary(t)}")
    }
}
