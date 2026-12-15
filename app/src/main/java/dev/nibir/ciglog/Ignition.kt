package dev.nibir.ciglog

import androidx.core.graphics.withClip
import androidx.core.graphics.withTranslation
import android.graphics.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color as Ink
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.*

@Composable
fun LogControl(total: Int, log: () -> Unit) {
    val resources = LocalResources.current
    val feedback = (LocalContext.current.applicationContext as CigLog).feedback
    val renderer = remember(resources) { Ignition(resources) }
    val progress = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    var packed by remember { mutableIntStateOf(0) }
    LaunchedEffect(total) {
        if (total < packed * 10) {
            progress.snapTo(1f)
            packed = 0
        }
    }
    val large = LocalDensity.current.fontScale > 1.15f
    Button(
        onClick = {
            packed = if ((total + 1) % 10 == 0) (total + 1) / 10 else 0
            scope.launch {
                progress.snapTo(0f)
                var lidSound = packed > 0
                progress.animateTo(1f, tween(if (packed > 0) 4500 else 2450, easing = LinearEasing)) {
                    if (lidSound && value * 4.5f >= 2.76f && value < 1f) {
                        feedback.closePack()
                        lidSound = false
                    }
                }
            }
            log()
        },
        shape = RoundedCornerShape(26.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (isNight) Ink(0xff252429) else Ink(0xff18171A),
            contentColor = Ink(0xffFCFAF6)),
        contentPadding = PaddingValues(start = 19.dp, end = 10.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).heightIn(min = 80.dp)
    ) {
        Glyph(Mark.Plus, 22.dp, width = 2.45f)
        Spacer(Modifier.width(8.dp))
        Text("Log cigarette", style = if (large) type.titleSmall else type.titleMedium,
            modifier = Modifier.weight(if (large) 1.15f else 1f, fill = large))
        Canvas(Modifier.weight(if (large) .73f else 1.15f).height(80.dp).clipToBounds()) {
            val seconds = progress.value * if (packed > 0) 4.5f else 2.45f
            renderer.draw(drawContext.canvas.nativeCanvas, size.width, size.height, seconds, packed)
        }
    }
}

internal fun Float.ease(from: Float, to: Float): Float {
    val x = ((this - from) / (to - from)).coerceIn(0f, 1f)
    return x * x * (3 - 2 * x)
}

private class Ignition(resources: android.content.res.Resources) {
    private val image = BitmapFactory.decodeResource(resources, R.drawable.cigarette)
    private val carton = BitmapFactory.decodeResource(resources, R.drawable.marlboro,
        BitmapFactory.Options().apply { inSampleSize = 2 })
    private val lid = Rect(10, 4, 502, 223)
    private val box = Rect(10, 223, 502, 764)
    private val stick = Rect(315, 262, 2155, 453)
    private val foil = LinearGradient(-22f, 0f, 22f, 0f,
        intArrayOf(0xff82776b.toInt(), 0xfffff2d6.toInt(), 0xffb4a78f.toInt(),
            0xfffcf9f2.toInt(), 0xff968874.toInt()), null, Shader.TileMode.CLAMP)

    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val body = Rect(20, 262, 2155, 453)
    private val paper = Rect(468, 266, 748, 452)
    private val flame = Path()
    private val plume = Path()
    private val haze = LinearGradient(0f, -5f, 0f, -46f, 0xffecebec.toInt(), 0x00d9dfef, Shader.TileMode.CLAMP)

    // A 200-unit local space keeps all ignition effects attached to the paper edge.
    fun draw(c: Canvas, width: Float, height: Float, t: Float, pack: Int) = c.withTranslation(width / 2, height / 2) {
        val factor = min(width / 196, height / 78)
        c.scale(factor, factor)
        val transition = if (pack > 0) t.ease(1.16f, 1.52f) * (1 - t.ease(4.03f, 4.48f)) else 0f
        c.withTranslation(-67f, 4f + 78f * transition) {
            c.rotate(-4f + t.ease(.01f, .20f) * (1 - t.ease(.28f, .66f)) * 3f)
            val burn = t.ease(.1f, .63f) * (1 - t.ease(2.04f, 2.43f))
            val tip = 15.7f * burn
            val heat = t.ease(.0f, .155f) * (1 - t.ease(1.26f, 2.28f))
            p.shader = null
            p.color = Color.WHITE
            c.drawBitmap(image, body, RectF(0f, -7.45f, 158f, 7.45f), p)
            if (burn < 1f) {
                c.withClip(tip, -8f, 21f, 8f) {
                    p.alpha = ((1 - burn.ease(.7f, 1f)) * 255).toInt()
                    c.drawBitmap(image, paper, RectF(0f, -7.5f, 21.5f, 7.5f), p)
                }
            }
            if (heat > 0f) {
                val flicker = heat * (.89f + .08f * sin(t * 64) + .03f * cos(t * 101))
                glow(c, tip, 0f, 30f, 0xffff5408.toInt(), flicker * .51f)
                glow(c, tip, 0f, 12f, 0xffff8a16.toInt(), flicker * .84f)
                p.shader = null
                for (i in 0..27) {
                    val y = i * .49f - 6.5f
                    p.color = if (i % 3 == 0) 0xffffe78a.toInt() else 0xffff6611.toInt()
                    p.alpha = (230 * flicker).toInt()
                    c.drawCircle(tip + 1.1f * sin(i * .61f) + sin(i * 2.4f), y, .59f + .25f * sin(7f * i + 42 * t), p)
                }
                val flare = t.ease(0f, .14f) * (1 - t.ease(.32f, .76f))
                if (flare > 0f) {
                    c.withTranslation(tip - 2f, 3f + (1 - t.ease(0f, .18f)) * 22f) {
                        fire(c, t, flare)
                    }
                }
            }
            if (t in .22f..2.41f) smoke(c, tip, t)
        }
        if (transition > 0f) closePack(c, t, transition, pack)
    }

    private fun glow(c: Canvas, x: Float, y: Float, radius: Float, color: Int, alpha: Float) {
        p.color = Color.WHITE
        p.alpha = (alpha * 255).toInt()
        p.shader = RadialGradient(x, y, radius, color, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawCircle(x, y, radius, p)
        p.shader = null
    }

    private fun fire(c: Canvas, t: Float, scale: Float) {
        c.scale(sqrt(scale), scale)
        glow(c, 0f, -10f, 28f, 0xffff630a.toInt(), .8f)
        for (i in 0..2) {
            val w = (10f - i * 2.8f) * (1 + .085f * cos(63 * t + i))
            val h = 36f - i * 8f + 3.3f * sin(55 * t + i) + 1.7f * cos(91 * t)
            val x = 6f * sin(29 * t + i * .32f)
            flame.rewind()
            flame.moveTo(0f, 7f)
            flame.cubicTo(-w * 1.6f, 4f, -w, -h * .53f, x, -h)
            flame.cubicTo(x - 3f, -h * .69f, w * 2, -6f, w * .54f, 4f)
            flame.quadTo(3f, 7f, 0f, 7f)
            p.color = Color.WHITE
            p.shader = LinearGradient(0f, -h, 0f, 7f, when (i) {
                0 -> intArrayOf(0x22ff4800, 0xe8ff6501.toInt(), 0xffffa412.toInt(), 0x449f7cff)
                1 -> intArrayOf(0x65ff9c05, 0xffffc238.toInt(), 0xfffff593.toInt(), 0x226a95ff)
                else -> intArrayOf(0x00ffffb0, 0xfffffdd9.toInt(), 0xfffaffed.toInt(), 0xaa728aff.toInt())
            }, null, Shader.TileMode.CLAMP)
            c.drawPath(flame, p)
        }
        p.shader = null
        for (i in 1..9) {
            val a = (t * 3f + i * .223f) % 1
            p.color = 0xffffba56.toInt()
            p.alpha = (255 * (1 - a)).toInt()
            c.drawCircle(sin(i * 731f) * a * 24f, -a * (18f + 2 * i), .77f - .5f * a, p)
        }
    }

    private fun smoke(c: Canvas, tip: Float, t: Float) {
        val alpha = t.ease(.22f, .65f) * (1 - t.ease(1.14f, 2.41f))
        p.style = Paint.Style.STROKE
        p.strokeWidth = .6f
        for (i in 0..35) {
            val u = (i - 17.5f) / 17.5f
            plume.rewind()
            for (j in 0..45) {
                val v = j / 45f
                val x = tip + v * (18f + 14f * sin(10 * v - t * 5.4f + u * 1.1f) + u * 8f) +
                    9f * v * v * sin(t * 9f + u * 2.3f)
                val y = -5f - v * 45f
                if (j == 0) plume.moveTo(x, y) else plume.lineTo(x, y)
            }
            p.shader = haze
            p.alpha = (19 * (1 - u*u) * alpha).toInt()
            c.drawPath(plume, p)
        }
        p.shader = null
        p.style = Paint.Style.FILL
    }

    private fun closePack(c: Canvas, t: Float, progress: Float, number: Int) {
        val close = t.ease(2.39f, 2.80f)
        val impact = (t - 2.80f).coerceAtLeast(0f)
        val bounce = 3.8f * sin(impact * 27) * exp(-impact * 12)
        val lift = t.ease(2.20f, 2.8f)
        val zoom = .8f + .2f * lift
        c.translate(-15f * lift, 82f * (1 - progress) + 10f * (1 - lift) + bounce)
        c.rotate(-8f * (1f - t.ease(1.15f, 1.91f)) + bounce * .45f)
        c.scale(zoom, zoom)
        // Only the box is in front of the two rows. The mouth and the
        // exposed foil are occluded by the lid as it swings down.
        if (close < 1f) {
            p.color = 0xff721008.toInt()
            c.drawRoundRect(-22f, -31.5f, 22f, 5f, 1.1f, 1.1f, p)
            p.shader = foil
            c.drawRect(-21.4f, -30.7f, 21.4f, -12f, p)
            p.shader = null
            p.color = 0xff473626.toInt()
            c.drawRect(-20.7f, -29.8f, 20.7f, -12f, p)
            c.withClip(-25f, -130f, 25f, 0f) {
                for (i in 0..9) {
                    val column = i % 5
                    val drop = t.ease(1.28f + i * .083f, 1.65f + i * .083f)
                    val x = (column - 2) * 8.1f
                    val y = (if (i < 5) -30f else -24.5f) - (1 - drop) * 104f
                    c.withTranslation(x + (1 - drop) * x * .24f, y) {
                        c.rotate(-90f + (1f - drop) * (column - 2) * 3f)
                        p.color = Color.WHITE
                        c.drawBitmap(image, stick, RectF(-74f, -4.05f, 0f, 4.05f), p)
                    }
                    p.color = if (i < 5) 0xffebd8ae.toInt() else 0xffffedd5.toInt()
                    c.drawOval(x - 3.8f, y - .65f, x + 3.8f, y + .65f, p)
                }
            }
            p.shader = foil
            c.drawRect(-21f, -17.4f, 21f, -13f, p)
            p.shader = null
        }
        p.color = Color.WHITE
        c.drawBitmap(carton, box, RectF(-22f, -14.45f, 22f, 34f), p)
        // Orthographic projection of a rigid lid around the back hinge.
        val angle = (1 - close) * (PI / 2).toFloat()
        val top = -34f - 16f * sin(angle)
        val seam = top + 19.63f * cos(angle)
        if (close > 0f) {
            c.drawBitmap(carton, lid, RectF(-22f, top, 22f, seam), p)
            if (close < 1f) {
                p.color = 0x560e0502
                p.alpha = ((1 - close) * 110).toInt()
                c.drawRect(-22f, seam, 22f, seam + 1.8f, p)
            }
        }
        c.scale(1 / zoom, 1 / zoom)
        val caption = t.ease(2.74f, 3.04f)
        p.color = 0xfffdfaf4.toInt()
        p.alpha = (255 * caption).toInt()
        p.textAlign = Paint.Align.LEFT
        p.typeface = Typeface.DEFAULT_BOLD
        p.textSize = 14f
        c.drawText("Pack", 36f, -3f + 10 * (1 - caption), p)
        c.drawText("#$number", 36f, 14f + 10 * (1 - caption), p)
    }
}
