package dev.nibir.ciglog

import android.animation.ValueAnimator
import androidx.core.graphics.withTranslation
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/** The first frame continues the platform splash. The database opens in
 * parallel and a slow read keeps only the breathing part of the animation. */
@Composable
internal fun Opening(ready: Boolean, animate: Boolean, finished: () -> Unit) {
    val currentReady by rememberUpdatedState(ready)
    val complete by rememberUpdatedState(finished)
    val elapsed = remember { Animatable(0f) }
    val exit = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (animate) elapsed.animateTo(.56f, tween(280, easing = LinearEasing))
        while (isActive && !currentReady) {
            if (!ValueAnimator.areAnimatorsEnabled()) delay(60)
            else elapsed.animateTo(elapsed.value + .08f, tween(80, easing = LinearEasing))
        }
        if (animate || elapsed.value > .22f) exit.animateTo(1f, tween(105, easing = FastOutLinearInEasing))
        complete()
    }
    val smoke = remember { Smoke(true) }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - exit.value }
        .background(Color(0xff171313))
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent().changes.forEach { it.consume() }
                    if (currentReady) complete()
                }
            }
        }
        .clearAndSetSemantics {
            contentDescription = "Opening CigLog"
            progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
        }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(174.dp).graphicsLayer {
            val beat = sin(PI * elapsed.value / .56).toFloat()
            val swell = if (elapsed.value < .56f) .072f * beat else .023f * beat
            scaleX = 1 + swell - .13f * exit.value
            scaleY = scaleX
            rotationZ = -4f * beat
            translationY = -10.dp.toPx() * exit.value
        }) {
            Image(painterResource(R.drawable.cat), null, Modifier.matchParentSize())
            Canvas(Modifier.matchParentSize()) {
                val t = elapsed.value
                val pulse = t.ease(.02f, .2f) * (.75f + .24f * sin(8 * t))
                val tip = Offset(size.width * .63f, size.height * .836f)
                val radius = size.width * .21f
                drawCircle(Brush.radialGradient(listOf(orange.copy(pulse), Color.Transparent), tip, radius), radius, tip)
                val canvas = drawContext.canvas.nativeCanvas
                val scale = size.width / 155f
                canvas.withTranslation(tip.x, tip.y) {
                    canvas.rotate(24f)
                    canvas.scale(scale, scale)
                    smoke.draw(canvas, t * 1.65f, stationary = true)
                }
            }
        }
        if (!ready && elapsed.value > .6f) {
            Text("Opening your journal…", Modifier.offset(y = 120.dp), style = type.bodySmall,
                color = Color.White)
        }
    }
}

@Composable
internal fun Working(label: String) {
    Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.tertiary)
        Text(label, style = type.titleSmall)
    }
}
