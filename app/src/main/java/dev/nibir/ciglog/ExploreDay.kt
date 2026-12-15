package dev.nibir.ciglog

import android.app.DatePickerDialog
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import java.time.*
import kotlin.math.abs
import kotlinx.coroutines.launch

@Composable
internal fun ExploreDay(tools: TrackTools) {
    val t=tools.tracking
    val context=LocalContext.current
    val theme=if(isNight) R.style.DarkPicker else R.style.LightPicker
    var date by rememberSaveable { mutableStateOf(t.today) }
    var compare by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var selected by rememberSaveable { mutableStateOf("All") }
    fun pick(from: LocalDate,save:(LocalDate)->Unit) {
        DatePickerDialog(context,theme,{_,y,m,d ->
            val value=LocalDate.of(y,m+1,d)
            if(value<=t.today) save(value)
        },from.year,from.monthValue-1,from.dayOfMonth).apply {
            datePicker.maxDate=t.clock.boundary(t.today.plusDays(1))-1
            show()
        }
    }
    Text("Explore your timeline",style=type.headlineMedium)
    SettingRow(Mark.Date,date.shortDate()) { pick(date) {date=it} }
    SettingRow(Mark.Chart,compare?.let { "Compare with ${it.shortDate()}" } ?: "Compare another day") {
        pick(compare ?: date.minusDays(1)) {compare=it}
    }
    if(compare!=null) TextButton({compare=null}) { Text("Remove comparison") }
    Chips(listOf("All")+parts,selected) { selected=it }
    val prefs=LocalStories.current
    val prior=remember(t,date,prefs.enabled) {
        if(prefs.enabled) (1L..28L).map { t.day(date.minusDays(it)) }.filter { it.confirmed } else emptyList()
    }
    fun filtered(d: DayRecord) = d.logs.asReversed().filter { selected=="All" || parts[part(it.time.hour)]==selected }
    val typical=remember(prior,selected) {
        if(prior.size>=7) prior.map { filtered(it).size }.middle() else null
    }
    val hours=remember(prior,selected) {
        if(prior.size<7) emptySet() else (0..23).filter { hour ->
            (selected=="All" || parts[part(hour)]==selected) &&
                prior.count { d -> d.logs.any { it.time.hour==hour } }*2>=prior.size
        }.toSet()
    }
    val gap=remember(prior) { prior.flatMap { it.gaps }.takeIf { it.size>=8 }?.map { it.toInt() }?.middle() }
    if(typical!=null) Note("Typical count · ${typical.oneDecimal()} for this selection. Shaded hours had logs on at least half of the ${prior.size} confirmed days in the preceding four weeks.")
    val motion=prefs.animate(t)
    val replay=remember(date,selected,t,motion) { Animatable(1f) }
    val scope=rememberCoroutineScope()
    var chosen by remember(date,compare,selected,t) { mutableStateOf<Log?>(null) }
    val ink=palette.tertiary
    val line=palette.outlineVariant
    val start=t.clock.start
    fun position(log: Log) = t.clock.position(log.time.toLocalTime().minutes())/1440f
    fun stamp(log: Log) = tools.time(log.time.toLocalTime().minutes())
    listOfNotNull(date,compare).forEachIndexed { index,d ->
        val day=t.day(d)
        val entries=filtered(day)
        val status=if(d==t.today) "So far" else day.status
        Text("${d.shortDate()} · $status",style=type.titleMedium)
        if(day.logs.isNotEmpty() || day.confirmed) Note("${entries.size} logged in this selection")
        Canvas(Modifier.fillMaxWidth().height(72.dp).semantics { contentDescription="${d.shortDate()} timeline, ${entries.size} recorded entries" }
            .pointerInput(entries,start) {
                detectTapGestures { point ->
                    val x=point.x/size.width
                    chosen=entries.minByOrNull { abs(position(it)-x) }
                }
            }) {
            val p=if(index==0) replay.value else 1f
            for(h in hours) {
                val x=size.width*t.clock.position(h*60)/1440f
                drawRect(ink.copy(.14f),Offset(x,0f),Size(size.width/24,size.height))
                if(x+size.width/24>size.width) drawRect(ink.copy(.14f),Offset(x-size.width,0f),Size(size.width/24,size.height))
            }
            drawLine(line,Offset(0f,center.y),Offset(size.width,center.y),2.dp.toPx())
            entries.forEach { log ->
                val x=position(log)
                if(x<=p) drawLine(if(log==chosen) orange else ink,Offset(x*size.width,size.height*.25f),
                    Offset(x*size.width,size.height*.75f),4.dp.toPx(),StrokeCap.Round)
            }
            if(p<1) drawLine(orange,Offset(size.width*p,0f),Offset(size.width*p,size.height),2.dp.toPx())
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            (0..3).forEach { Note(tools.time((start+it*480)%1440)) }
        }
        if(index==0 && date<t.today && entries.isNotEmpty() && motion)
            TextButton({scope.launch { replay.snapTo(0f); replay.animateTo(1f,tween(5500,easing=LinearEasing)) }}) { Text("Replay day") }
        if(gap!=null && selected=="All") {
            val long=entries.zipWithNext().maxByOrNull { (a,b) -> b.entry.millis-a.entry.millis }
            if(long!=null) {
                val minutes=(long.second.entry.millis-long.first.entry.millis)/60000
                if(minutes>gap*1.5) Note("Long gap · ${stamp(long.first)} to ${stamp(long.second)} · ${duration(minutes)}. Typical gap ${duration(gap.toLong())}.")
            }
        }
        FlowRow {
            entries.forEach { log -> TextButton({chosen=log}) { Text(stamp(log)) } }
        }
        if(chosen?.date==d) chosen?.let { log ->
            SettingRow(Mark.Clock,"${stamp(log)} · ${log.entry.tag ?: "No tag"}") { tools.edit(log.entry.id) }
        }
        HorizontalDivider(Modifier.padding(vertical=10.dp))
    }
}
