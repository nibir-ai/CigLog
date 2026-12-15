package dev.nibir.ciglog

import androidx.core.graphics.withTranslation
import android.content.Context
import android.graphics.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlinx.coroutines.delay
import kotlin.math.*

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

@Composable
internal fun SetupArtwork(modifier: Modifier, position: () -> Float, wide: Boolean, opening: Boolean) {
    val context = LocalContext.current
    val dark = isNight
    val art = remember(context, dark) { JournalScene(context, dark) }
    val smoke = remember { Animatable(0f) }
    LaunchedEffect(opening) { if (!opening) smoke.animateTo(19.6f, tween(19600, easing = LinearEasing)) }
    val arrive = remember { Animatable(0f) }
    val width by animateFloatAsState(if (wide) 1f else 0f,
        spring(dampingRatio = .8f, stiffness = 210f), label = "Widget dimensions")
    val time by produceState(java.time.LocalTime.now(), context) {
        while (true) {
            val now = System.currentTimeMillis()
            value = java.time.LocalTime.now()
            delay(1000 - now % 1000)
        }
    }
    LaunchedEffect(opening) { if (!opening) arrive.animateTo(1f, tween(1460, easing = LinearEasing)) }
    Box(modifier.clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            art.draw(drawContext.canvas.nativeCanvas, size.width, size.height, position(),
                arrive.value, width, time, if (position() < 1f) smoke.value else 0f)
        }
    }
}

private class JournalScene(context: Context, dark: Boolean) {
    private val smoke = Smoke(dark)
    private val whiteSmoke = Smoke(true)
    private val ember = RadialGradient(0f, 0f, 32f, 0xfffd762c.toInt(), 0x00fd762c, Shader.TileMode.CLAMP)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val paper = BitmapFactory.decodeResource(context.resources, R.drawable.cigarette,
        BitmapFactory.Options().apply { inSampleSize = 2 })
    private val crop = Rect(159, 131, 1077, 226)
    private val wordmark = context.resources.getFont(R.font.jersey)
    private val dial = PixelClock()
    private val cat = BitmapFactory.decodeResource(context.resources, R.drawable.cat)
    private val widgetSkin = LinearGradient(-138f, 0f, 138f, 0f,
        intArrayOf(0xff502616.toInt(), 0xff271a16.toInt(), 0xff151112.toInt()), null, Shader.TileMode.CLAMP)
    private val cover = LinearGradient(-97f, -118f, 86f, 123f,
        intArrayOf(0xff47443D.toInt(), 0xff23221F.toInt(), 0xff141412.toInt()), null, Shader.TileMode.CLAMP)
    private val binding = LinearGradient(-104f, 0f, -82f, 0f, intArrayOf(0xff827965.toInt(),
        0xffffe7bb.toInt(), 0xffac9171.toInt(), 0xfffff8e7.toInt(), 0xff97816d.toInt()),
        null, Shader.TileMode.CLAMP)
    private val band = LinearGradient(63f, 0f, 76f, 0f,
        intArrayOf(0xff84331a.toInt(), 0xffd75a1e.toInt(), 0xffa43b14.toInt()), null, Shader.TileMode.CLAMP)

    fun draw(c: Canvas, w: Float, h: Float, page: Float, entrance: Float,
             wide: Float, clock: java.time.LocalTime, elapsed: Float) = c.withTranslation(w/2, h/2) {
        val unit = min(w, h) / 360f
        c.scale(unit, unit)
        val enter = entrance.ease(0f,.58f)
        val turn = page.ease(.03f,.85f)
        val fold = page.ease(1.02f,1.95f)
        val roll = sin(PI * turn).toFloat()
        val intro = .73f + .27f * enter + .077f * sin(enter * PI).toFloat()
        c.translate(0f, 64f * (1 - enter))
        c.scale(intro, intro)
        val angle = -11f - 16f * (1 - enter) - 6 * sin(PI * entrance).toFloat()
        if (turn < 1f) {
            c.withTranslation(-325f * turn, -41f * roll) {
                c.rotate(angle - 22f * turn)
                book(c, entrance, turn, elapsed)
            }
        }
        val resize = mix(215f, 316f, wide)
        if (fold > 0f) {
            c.withTranslation(-370f * (1 - fold), 0f) {
                c.rotate(8f * (1 - fold))
                widget(c, resize, wide)
            }
        }
        // The cat gives way to the clock, which folds into the widget's tap target.
        val ring = mix(mix(98f, 292f, turn), mix(34f, 45f, wide), fold) + 15 * roll
        val dx = mix(-9f, 0f, turn) + mix(70f, 112f, wide) * fold
        val dy = mix(-48f, 0f, turn) - 29 * roll - 34 * sin(fold * PI).toFloat() - mix(22f, 35f, wide) * fold
        c.translate(dx, dy)
        c.rotate((1 - turn) * angle + 42 * roll + 23 * sin(fold * PI).toFloat())
        val reveal = entrance.ease(.19f, .85f)
        val detail = turn.ease(.12f, .65f)
        if (detail < 1f) {
            val half = ring * reveal / 2
            p.color = Color.WHITE
            p.alpha = ((1 - detail) * 255).toInt()
            c.drawBitmap(cat, null, RectF(-half, -half, half, half), p)
            p.alpha = 255
        }
        val a = fold.ease(.57f, 1f)
        if (detail > 0f && a < 1f) {
            val time = clock.hour + clock.minute / 60f
            dial.draw(c, ring * detail * (1 - a), 0f, 0f, time - 3 * (1 - turn), clock.second)
        }
        if (a > 0f) {
            val r = mix(16f, 21f, wide)
            c.scale(a,a)
            c.rotate(-90f * (1 - a))
            p.color = 0xffff6d29.toInt()
            c.drawCircle(0f, 0f, r, p)
            p.color = Color.WHITE
            p.strokeCap = Paint.Cap.ROUND
            p.strokeWidth = r * .12f
            c.drawLine(-r*.41f,0f,r*.41f,0f,p)
            c.drawLine(0f,-r*.41f,0f,r*.41f,p)
        }
    }

    private fun book(c: Canvas, entrance: Float, turn: Float, elapsed: Float) {
        val ink = 0xff171614.toInt()
        shadow(c, 94f, 119f, 15f)
        p.color = ink
        c.drawRoundRect(-94f, -116f, 95f, 120f, 15f, 15f, p)
        for (i in 0..6) {
            p.color = if (i % 2 == 0) 0xfffaf2de.toInt() else 0xffc3b8a1.toInt()
            c.drawRoundRect(-92f, -119f, 93f - i * .35f, 117f - i, 12f, 12f, p)
        }
        p.shader = cover
        c.drawRoundRect(-95f, -124f, 92f, 113f, 14f, 14f, p)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = .72f
        p.color = 0x36ffffff
        c.drawRoundRect(-94f, -123f, 91f, 112f, 14f, 14f, p)
        p.style = Paint.Style.FILL
        repeat(12) { i ->
            val y = -100f + i * 17f
            p.color = 0xff0a0907.toInt()
            c.drawCircle(-84f, y, 4.2f, p)
            c.drawRoundRect(-103f, y - 1f, -83f, y + 4f, 3f, 3f, p)
            p.shader = binding
            c.drawRoundRect(-104f, y - 3f, -83f, y + 2f, 3f, 3f, p)
            p.shader = null
        }
        label(c, "CigLog", -7f, 27f, 39f, 0xfffcf7e9.toInt(), wordmark)
        c.withTranslation(6f + 300f * (1 - entrance.ease(.28f,.79f)) + 80 * turn, 68f) {
            c.rotate(7f + 10 * (1 - entrance))
            p.color = 0x6c000000
            c.drawRoundRect(-107f, -7f, 106f, 15f, 4f, 4f, p)
            p.color = Color.WHITE
            c.drawBitmap(paper, crop, RectF(-108f,-11f,108f,11f), p)
            if (elapsed > .95f && elapsed < 19.6f) c.withTranslation(-108f, 0f) {
                p.shader = ember
                p.alpha = (210 * elapsed.ease(.95f, 1.24f) * (1 - elapsed.ease(17.35f, 18f))).toInt()
                c.drawCircle(0f, 0f, 32f, p)
                p.shader = null
                c.scale(1.48f, 1.55f)
                smoke.draw(c, elapsed - .95f, stationary = true)
            }
        }
        p.color = 0x55000000
        c.drawRoundRect(62f, -122f, 79f, 116f, 2f, 2f, p)
        p.color = Color.WHITE
        p.shader = band
        c.drawRoundRect(63f, -124f, 76f, 114f, 2f, 2f, p)
        p.shader = null
        p.color = 0x30211306
        p.strokeWidth = .55f
        repeat(116) { i -> c.drawLine(63f, -121f + 2 * i, 76f, -121f + 2 * i, p) }
    }

    private fun widget(c: Canvas, width: Float, wide: Float) {
        val h = mix(52f, 81f, wide)
        shadow(c, width/2, h, 28f)
        p.shader = widgetSkin
        c.drawRoundRect(-width/2, -h, width/2, h, 28f, 28f, p)
        p.shader = null
        val left = -width / 2 + 20f
        val y = mix(-22f, -35f, wide)
        label(c, "0", left + 10, y + 13, mix(32f, 42f, wide), Color.WHITE, Typeface.DEFAULT_BOLD)
        p.textAlign = Paint.Align.LEFT
        label(c, "Today", left + 32f,
            y + 5f - 8f * wide, 15f, 0xfff2ebe6.toInt(), Typeface.DEFAULT)
        if (wide > .5f) label(c, "No entries yet", left + 32f, y + 16, 13f, 0xffff8547.toInt(), Typeface.DEFAULT)
        p.textAlign = Paint.Align.CENTER
        val half = width * .39f
        c.withTranslation(-half, mix(25f, 39f, wide)) {
            c.scale(half / 105, half / 105)
            p.color = Color.WHITE
            c.drawBitmap(paper, Rect(10, 131, 1077, 226), RectF(0f, -9f, 210f, 9f), p)
            c.translate(22f, 0f)
            p.shader = ember
            c.drawCircle(0f, 0f, 32f, p)
            p.shader = null
            c.scale(.6f, .6f)
            whiteSmoke.draw(c, 2.7f, stationary = true)
        }
    }

    private fun shadow(c: Canvas, w: Float, h: Float, radius: Float) {
        p.color = 0x06170d03
        repeat(14) { i ->
            val d = i * .87f
            c.drawRoundRect(-w - d, -h - d + 9, w + d, h + d + 9, radius + d, radius + d, p)
        }
    }

    private fun label(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, font: Typeface) {
        p.typeface = font
        p.textSize = size
        p.color = color
        c.drawText(s, x, y, p)
    }
}
