package dev.nibir.ciglog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.abs

@Composable
internal fun ConnectionPlot(c: Chapter, tools: TrackTools) {
    val values = c.values
    if (values.isEmpty()) return
    val labels = when (c.key) {
        "segment" -> parts
        "trend" -> values.indices.map { "Week ${it + 1}" }
        "association" -> listOf("Inside period", "Outside")
        "activity" -> listOf("Higher share", "Other days")
        else -> return
    }
    val peak = values.maxOf { abs(it) }.coerceAtLeast(1f)
    val low = if (c.key=="trend") (values.min() - 15).coerceAtLeast(0f) else 0f
    val start = tools.tracking.clock.start
    Column(Modifier.fillMaxWidth().padding(vertical=12.dp)) {
        if (c.key=="segment") Text("Change in entries by time of day",style=type.labelMedium,color=Color.White)
        values.forEachIndexed { i,value ->
            Row(Modifier.fillMaxWidth().padding(vertical=3.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(labels[i],Modifier.weight(1f),style=type.labelMedium,color=Color.White)
                Box(Modifier.weight(1f).height(6.dp).background(Color.White.copy(.14f),chip)) {
                    Spacer(Modifier.fillMaxHeight().fillMaxWidth(((abs(value)-low)/(peak-low).coerceAtLeast(1f)).coerceIn(0f,1f))
                        .background(if(value<0) Color(0xff96dcce) else Color(0xffffac79),chip))
                }
                val text = when {
                    c.key=="trend" -> tools.time((start+value.toInt())%1440)
                    c.key=="segment" && value>0 -> "+${value.toInt()}"
                    else -> value.toInt().toString()
                }
                Text(text,Modifier.padding(start=12.dp),style=type.labelMedium,color=Color.White)
            }
        }
    }
}

@Composable
internal fun ConnectionCard(f: Finding, tools: TrackTools, feedback: Boolean = true) {
    val c=f.chapter
    val p=LocalStories.current
    val today=tools.tracking.today
    var expanded by rememberSaveable(c.key) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical=8.dp).background(Color(0xff342326),panel).padding(18.dp)) {
        Text(c.title,style=type.titleLarge,color=Color(0xffffbc96))
        Text(c.body,Modifier.padding(top=8.dp),style=type.bodyLarge,color=Color.White)
        ConnectionPlot(c,tools)
        if (expanded) Text(c.why,style=type.bodyMedium,color=Color(0xfff6dfd6))
        TextButton({ expanded=!expanded }, colors=ButtonDefaults.textButtonColors(contentColor=Color(0xffffbc96))) {
            Text(if(expanded) "Hide details" else "How was this checked?")
        }
    }
    if(expanded) EvidenceDates(tools,c)
    if(feedback) {
        val rated = remember(c.key,p.revision,today) { p.rating(c.key,today) }
        if(rated==null) {
            Note("Is this accurate and useful to you?")
            FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                listOf("Helpful","Not useful","Inaccurate").forEach { answer ->
                    OutlinedButton({ p.rate(c,today,answer) }) { Text(answer) }
                }
            }
        } else Note("Your feedback · $rated")
    }
}

@Composable
internal fun ConnectionSheet(tools: TrackTools) {
    val t=tools.tracking
    val prefs=LocalStories.current
    Text("What changed together",style=type.headlineMedium)
    Note("We compare similar dates and look for changes that repeat. Even a repeated pattern can have several explanations.")
    if(t.links.isEmpty()) {
        Text("No clear pattern yet",style=type.titleMedium)
        Note("You have ${t.matched.size} of 7 matching weekdays confirmed. Time-of-day comparisons need five pairs and a consistent difference.")
        Note("Longer comparisons use up to eight weeks. Unknown days and unanswered pauses stay separate.")
        SettingRow(Mark.Date,"Review days you remember") { tools.open(Panel.Confirm) }
    }
    t.links.forEach { f -> key(f.chapter.key) { ConnectionCard(f,tools) } }
    SettingRow(Mark.Heartbeat,"Explore a seven-day experiment") { tools.open(Panel.Experiments) }
    HorizontalDivider()
    Text("Your feedback",Modifier.padding(top=12.dp),style=type.titleMedium)
    val ratings=remember(t.today,prefs.revision) { prefs.ratings(t.today) }
    Note("Last 90 days · ${ratings["Helpful"] ?: 0} helpful · ${ratings["Not useful"] ?: 0} not useful · ${ratings["Inaccurate"] ?: 0} inaccurate")
    Note("Responses stay on this device. Negative feedback hides that topic on Today for four weeks. Reset feedback in Stories and privacy.")
}
