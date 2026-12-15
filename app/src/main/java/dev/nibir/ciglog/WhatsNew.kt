package dev.nibir.ciglog

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

@Composable
internal fun WhatsNew(close: () -> Unit, stories: Boolean, explore: () -> Unit) {
    Sheet(close) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text("What’s new",Modifier.weight(1f),style=type.headlineMedium)
            MarkButton(Mark.Close,"Close changelog",true,close)
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().background(Brush.linearGradient(
            listOf(Color(0xff6a301f),Color(0xff281e25))),panel)) {
            Canvas(Modifier.matchParentSize()) {
                val heights=listOf(.17f,.32f,.23f,.56f,.42f,.70f,.46f)
                heights.forEachIndexed { i,h ->
                    val x=size.width*(.63f+.05f*i)
                    drawLine(Color(0x43ffaf72),Offset(x,size.height*.85f),
                        Offset(x,size.height*(.85f-h)),8.dp.toPx(),StrokeCap.Round)
                }
            }
            Row(Modifier.padding(18.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("CIGLOG    /    ${BuildConfig.VERSION_NAME}",style=type.labelMedium,color=Color(0xffffbc8e))
                    Spacer(Modifier.height(6.dp))
                    Text("Your journal,\nin stories",style=type.headlineSmall,color=Color.White)
                }
                Image(painterResource(R.drawable.cat),null,Modifier.size(72.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        ChangeRow(Mark.Chart,"See what changed","Compare weeks, spot recurring routines and check the dates behind each insight.")
        ChangeRow(Mark.Heartbeat,"Try one small change","Take a pause or try a seven-day experiment. Review what happened in Stats.")
        ChangeRow(Mark.Lock,"Keep it yours","Back up your journal or preview a story PDF. Analysis runs on your phone.")
        ChangeRow(Mark.Widget,"Smoother widget corners","Both home screen widgets now use the same rounded outline for the background and tap highlight.")
        PrimaryAction(if(stories) "Explore my week" else "Got it") { if(stories) explore() else close() }
    }
}

@Composable
private fun ChangeRow(icon: Mark, title: String, detail: String) {
    Row(Modifier.fillMaxWidth().padding(vertical=9.dp)) {
        Box(Modifier.size(40.dp).background(palette.primary.copy(.12f), CircleShape),contentAlignment=Alignment.Center) {
            Glyph(icon,21.dp,palette.primary)
        }
        Column(Modifier.weight(1f).padding(start=14.dp)) {
            Text(title,style=type.titleMedium)
            Text(detail,style=type.bodyMedium,color=palette.onSurfaceVariant)
        }
    }
}
