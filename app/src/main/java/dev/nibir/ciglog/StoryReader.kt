package dev.nibir.ciglog

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.text.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.io.OutputStream
import java.time.*
import kotlin.math.sin

@Composable
internal fun EvidenceDates(tools: TrackTools,c: Chapter) {
    if(c.key=="pause" || c.key=="activity") SettingRow(Mark.Clock,"Pause history") { tools.open(Panel.Sessions) }
    FlowRow(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
        c.dates.forEach { date ->
            TextButton({ tools.showDay(date) }) {
                Text(date.format(format("MMM d"))+" · "+tools.tracking.day(date).symbol(tools.tracking.today))
            }
        }
    }
}

@Composable
private fun Illustration(c: Chapter,tools: TrackTools) {
    val motion=LocalStories.current.animate(tools.tracking)
    val progress=remember(c,motion) { Animatable(if(motion) 0f else 1f) }
    LaunchedEffect(c,motion) { if(motion) progress.animateTo(1f,tween(if(c.key=="pause") 3800 else 950)) }
    if(c.key in setOf("experiment","segment","trend","association","activity")) {
        ConnectionPlot(c,tools)
        return
    }
    val clocks=remember(c.key) { if(c.key=="first") List(2) { PixelClock() } else emptyList() }
    val values=c.values
    if (c.key=="count" && values.all { it<0 }) return
    Canvas(Modifier.fillMaxWidth().height(128.dp)) {
        val p=progress.value
        val sun=Color(0xffffa875)
        val sand=Color(0xffffe1bd)
        when(c.key) {
            "first" -> values.forEachIndexed { i,v ->
                clocks[i].draw(drawContext.canvas.nativeCanvas,minOf(size.height*.8f,size.width*.42f),
                    size.width*(if(i==0) .25f else .75f),center.y, (if(i==0) v else values[0]+(v-values[0])*p)/60f)
            }
            "pause" -> repeat(4) {
                drawCircle(sun.copy(alpha=.12f),size.minDimension*(.12f+it*.065f+.14f*sin(p*3.14159f)))
            }
            "gap","cost" -> values.forEachIndexed { i,v ->
                val y=size.height*(if(i==0) .35f else .65f)
                val x=size.width*(.05f+.88f*p*v/values.max().coerceAtLeast(.01f))
                drawLine(if(i==0) sand else sun,Offset(size.width*.05f,y),Offset(x,y),8.dp.toPx(),StrokeCap.Round)
            }
            else -> if(values.isNotEmpty()) {
                val w=size.width/values.size
                val max=values.max().coerceAtLeast(1f)
                values.forEachIndexed { i,v ->
                    val x=(i+.5f)*w
                    val y=size.height*.88f
                    if(v<0) drawLine(sand.copy(.5f),Offset(x-w*.25f,y),Offset(x+w*.25f,y),2.dp.toPx())
                    else {
                        val rise=(p*2-i.toFloat()/values.size).coerceIn(0f,1f)
                        drawLine(if(v==0f) sand else sun,Offset(x,y),Offset(x,y-size.height*.73f*v*rise/max),
                            minOf(w*.54f,16.dp.toPx()),StrokeCap.Round)
                    }
                }
            }
        }
    }
    if(c.key=="count" && values.size==7) {
        Row(Modifier.fillMaxWidth()) {
            c.dates.take(7).forEachIndexed { i,date ->
                Text(date.dayOfWeek.name.take(1)+" "+(if(values[i]<0) "–" else values[i].toInt().toString()),
                    style=type.labelSmall, color=Color.White, modifier=Modifier.weight(1f),
                    textAlign=androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
    if(c.key=="gap") Text(values.joinToString("   →   ") { duration(it.toLong()) },color=Color.White,style=type.titleMedium)
    if(c.key=="first") Text(values.joinToString("   →   ") { tools.time(it.toInt()) },color=Color.White,style=type.titleMedium)
}

@Composable
internal fun StoryReader(tools: TrackTools, monthly: Boolean) {
    val t=tools.tracking
    val latest=YearMonth.from(t.today).minusMonths(1)
    var month by rememberSaveable { mutableStateOf(latest) }
    val selected=if(monthly) month else null
    val chapters=remember(t,selected) { t.story(selected) }
    val label=selected?.format(format("MMMM yyyy")) ?: "${t.recent.last().date.shortDate()} – ${t.recent.first().date.shortDate()}"
    var page by rememberSaveable(label) { mutableIntStateOf(0) }
    val index=page.coerceIn(0,chapters.size)
    val c=chapters.getOrNull(index)
    Text(if(monthly) "Monthly stories" else "Your week",style=type.headlineMedium)
    Note(label)
    if(monthly) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
        TextButton({month=month.minusMonths(1)},enabled=month.year>1) { Text("Earlier") }
        TextButton({month=month.plusMonths(1)},enabled=month<latest) { Text("Later") }
    }
    Row(Modifier.fillMaxWidth().padding(vertical=10.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        repeat(chapters.size+1) { i -> Spacer(Modifier.weight(1f).height(4.dp)
            .background(if(i<=index) palette.primary else palette.outlineVariant,chip)) }
    }
    if(c!=null) {
        Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xff562b20),Color(0xff231c22))),panel).padding(20.dp)) {
            Text("CHAPTER ${index+1}   /   ${chapters.size+1}",style=type.labelMedium,color=Color(0xffffbb94))
            Illustration(c,tools)
            Text(c.title,style=type.headlineSmall,color=Color.White,modifier=Modifier.padding(vertical=8.dp))
            Text(c.body,style=type.bodyLarge,color=Color(0xffffdfc8))
        }
    } else {
        Text("What feels worth trying?",style=type.headlineSmall)
        Note(chapters.reflection())
        val plan=t.active
        if(plan!=null) {
            Note(tools.label(plan))
            PrimaryAction("Keep for another week") {
                tools.save("Review scheduled") { savePlan(plan.copy(from=t.today,review=t.today.plusWeeks(1))) }
            }
        }
        SettingRow(Mark.Heartbeat,"Try an experiment") { tools.open(Panel.Experiments) }
        SettingRow(Mark.Date,"Review days") { tools.open(Panel.Confirm) }
        TextButton({ tools.open(null) }) { Text("Just track") }
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
        TextButton({ page=index-1 },enabled=index>0) { Text("Back") }
        TextButton({ page=if(c==null) 0 else chapters.size }) { Text(if(c==null) "Replay" else "Skip") }
        Button({ if(c==null) tools.open(null) else page=index+1 },colors=actionColors()) { Text(if(c==null) "Done" else "Next") }
    }
    if(c!=null) {
        if(c.key=="count" && c.values.all {it<0}) {
            TextButton({ tools.open(Panel.Confirm) }) { Text("Review days") }
        }
        var show by rememberSaveable(c.key,label) { mutableStateOf(false) }
        TextButton({show=!show}) { Text(if(show) "Hide evidence" else "Why am I seeing this?") }
        if(show) {
            Note(c.why)
            EvidenceDates(tools,c)
        }
    }
    StoryExport(label,chapters,tools)
}

internal fun writePdf(out: OutputStream,label: String,rows: List<Chapter>) {
    val pdf = PdfDocument()
    try {
        rows.forEachIndexed { index,c ->
            val page=pdf.startPage(PdfDocument.PageInfo.Builder(540,700,index+1).create())
            val canvas=page.canvas
            canvas.drawColor(0xff291f20.toInt())
            fun text(s: String,y: Int,size: Float,color: Int): Int {
                val paint=TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize=size; this.color=color }
                val layout=StaticLayout.Builder.obtain(s,0,s.length,paint,450).build()
                canvas.save()
                canvas.translate(45f,y.toFloat())
                layout.draw(canvas)
                canvas.restore()
                return y+layout.height
            }
            val accent=0xffffae7d.toInt()
            text("CigLog   /   $label",48,16f,accent)
            val y=text(c.title,152,34f,-1)
            val bottom=text(c.body,y+28,23f,-1)
            text(c.why,bottom+28,16f,0xffe8cbbf.toInt())
            text("${index+1}   /   ${rows.size}",630,15f,accent)
            pdf.finishPage(page)
        }
        pdf.writeTo(out)
    } finally { pdf.close() }
}

@Composable
private fun StoryExport(label: String,rows: List<Chapter>,tools: TrackTools) {
    val resolver=LocalContext.current.contentResolver
    val scope=rememberCoroutineScope()
    var preview by rememberSaveable(label) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var approved by remember { mutableStateOf<Pair<String,List<Chapter>>?>(null) }
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val snapshot = approved
        approved = null
        if(uri!=null && snapshot==null) tools.notify("Reopen the preview before saving.")
        if(uri!=null && snapshot!=null) scope.launch {
            busy=true
            try {
                withContext(Dispatchers.IO) {
                    requireNotNull(resolver.openOutputStream(uri,"wt")).use { writePdf(it,snapshot.first,snapshot.second) }
                }
                tools.notify("Story saved")
            } catch (_: Exception) { tools.notify("Couldn’t save. Try a different location.") }
            finally { busy=false }
        }
    }
    HorizontalDivider()
    TextButton({preview=!preview}) { Text(if(preview) "Close preview" else "Preview private PDF") }
    if(preview) {
        Note("Includes the period and every summary below, including any costs or tags. The PDF is unencrypted. Choose a private location.")
        Text(label,style=type.titleMedium)
        rows.forEach { Text(it.title,style=type.titleSmall); Note(it.body); Note(it.why) }
        PrimaryAction("Choose where to save",!busy) {
            approved=label to rows
            save.launch("CigLog-story.pdf")
        }
    }
}
