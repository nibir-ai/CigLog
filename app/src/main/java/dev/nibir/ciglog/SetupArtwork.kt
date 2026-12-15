package dev.nibir.ciglog

import androidx.core.graphics.withScale
import androidx.core.graphics.withTranslation
import android.content.Context
import android.graphics.*
import android.text.format.DateFormat
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.util.Date
import kotlin.math.*

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

@Composable
internal fun SetupArtwork(modifier: Modifier, position: () -> Float, wide: Boolean) {
    val context = LocalContext.current
    val night = isNight
    val art = remember(context) { JournalScene(context) }
    val arrive = remember { Animatable(0f) }
    val width by animateFloatAsState(if (wide) 1f else 0f,
        spring(dampingRatio = .8f, stiffness = 210f), label = "Widget dimensions")
    val time by produceState("" to 0f, context) {
        val clock = DateFormat.getTimeFormat(context)
        while (true) {
            val now = System.currentTimeMillis()
            val local = java.time.LocalTime.now()
            value = clock.format(Date(now)) to (local.hour + local.minute / 60f)
            delay(60_000 - now % 60_000)
        }
    }
    LaunchedEffect(Unit) { arrive.animateTo(1f, tween(1460, easing = LinearEasing)) }
    var unit by remember { mutableFloatStateOf(0f) }
    Box(modifier.onSizeChanged { unit = min(it.width, it.height) / 360f }.clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        // Each flower moves to its own band of the clock, then back out
        // around the widget. All coordinates share a 360-unit artboard.
        val flowers = remember { listOf(
            floatArrayOf(-99f,-78f, 160f, 108f,59f, -93f,-64f, 145f),
            floatArrayOf(88f,-88f, 144f, -50f,113f, 79f,-87f, 132f),
            floatArrayOf(108f,68f, 129f, -124f,-10f, 91f,76f, 121f),
            floatArrayOf(-96f,99f, 132f, 33f,-119f, -101f,71f, 120f)
        ) }
        flowers.forEachIndexed { i, f ->
            Bloom(i, 128.dp, Modifier.graphicsLayer {
                val scale = unit / density
                val start = arrive.value.ease(.015f + i * .07f, .45f + i * .08f)
                val inDial = position().ease(.03f + i * .04f, .79f + i * .045f)
                val out = position().ease(1.16f + i * .046f, 1.83f + i * .046f)
                val pop = start + .19f * sin(PI * start).toFloat()
                val fromCover = mix(f[2], 0f, inDial) * pop
                val diameter = mix(fromCover, f[7], out) + 18 * sin(out * PI).toFloat()
                translationX = mix(mix(f[0] * pop, f[3], inDial), f[5], out) * unit
                translationY = mix(mix(f[1] * pop, f[4], inDial), f[6], out) * unit
                rotationZ = (1 - start) * -84 + (inDial - out) * 85 + (i - 2) * 7f
                scaleX = scale * diameter / 128f
                scaleY = scaleX
            })
        }
        Canvas(Modifier.fillMaxSize()) {
            art.draw(drawContext.canvas.nativeCanvas, size.width, size.height, position(),
                arrive.value, width, time, night)
        }
    }
}

private class JournalScene(context: Context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val paper = BitmapFactory.decodeResource(context.resources, R.drawable.cigarette,
        BitmapFactory.Options().apply { inSampleSize = 2 })
    private val crop = Rect(159, 131, 1077, 226)
    private val serif = context.resources.getFont(R.font.editorial)
    private val bold = Typeface.DEFAULT_BOLD
    private val dial = DayDial()
    private val compact = DayDial(true)
    private val cover = LinearGradient(-97f, -118f, 86f, 123f,
        intArrayOf(0xff434248.toInt(), 0xff222125.toInt(), 0xff141316.toInt()), null, Shader.TileMode.CLAMP)
    private val binding = LinearGradient(-104f, 0f, -82f, 0f, intArrayOf(0xff827965.toInt(),
        0xffffe7bb.toInt(), 0xffac9171.toInt(), 0xfffff8e7.toInt(), 0xff97816d.toInt()),
        null, Shader.TileMode.CLAMP)
    private val band = LinearGradient(63f, 0f, 76f, 0f,
        intArrayOf(0xff9d8bca.toInt(), 0xffdacafa.toInt(), 0xffb4a2e5.toInt()), null, Shader.TileMode.CLAMP)

    fun draw(c: Canvas, w: Float, h: Float, page: Float, entrance: Float,
             wide: Float, clock: Pair<String, Float>, dark: Boolean) {
        val unit = min(w, h) / 360f
        val restore = c.save()
        c.translate(w/2, h/2)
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
                book(c, entrance, turn)
            }
        }
        val resize = mix(215f, 316f, wide)
        if (fold > 0f) {
            c.withTranslation(-370f * (1 - fold), 0f) {
                c.rotate(8f * (1 - fold))
                widget(c, resize, wide)
            }
        }
        // The cover stamp becomes the 24-hour dial, then the widget's + target.
        val ring = mix(mix(74f, 307f, turn), mix(82f, 130f, wide), fold) + 15 * roll
        val dx = mix(-14f, 0f, turn) + mix(44f, 71f, wide) * fold
        val dy = mix(-48f, 0f, turn) - 29 * roll - 34 * sin(fold * PI).toFloat()
        c.translate(dx, dy)
        c.rotate((1 - turn) * angle + 42 * roll + 23 * sin(fold * PI).toFloat())
        val reveal = entrance.ease(.19f, .85f)
        val detail = turn.ease(.36f, .72f) * (1 - fold * (1 - wide))
        if (detail < 1f) compact.draw(c, ring, 0f, 0f, emptyList(), reveal = reveal * (1 - detail.ease(.1f,.95f)))
        if (detail > 0f) dial.draw(c, ring, 0f, 0f, emptyList(), dark = dark || fold > .55f,
            reveal = min(reveal, detail))
        if (turn > .6f && fold < .45f) {
            val show = turn.ease(.6f,1f) * (1 - fold.ease(0f,.45f))
            c.withScale(show, show) {
                val ink = if (dark) 0xfffaf9f6.toInt() else 0xff17161b.toInt()
                label(c, clock.first, 0f, 7f, if (clock.first.length > 6) 33f else 42f, ink, bold)
                label(c, "Now", 0f, 35f, 20f, ink, serif)
                // Point to the current minute, never invent an entry.
                c.rotate(clock.second * 15f)
                p.strokeCap = Paint.Cap.ROUND
                p.strokeWidth = 3f
                c.drawLine(0f, -94f, 0f, -105f, p)
            }
        }
        if (fold > .6f) {
            val a = fold.ease(.6f,1f)
            val r = mix(16f, 23f, wide)
            c.scale(a,a)
            c.rotate(-90f * (1 - a))
            p.color = 0xfffffaf0.toInt()
            c.drawCircle(0f, 0f, r, p)
            p.color = 0xff19181b.toInt()
            p.strokeCap = Paint.Cap.ROUND
            p.strokeWidth = r * .12f
            c.drawLine(-r*.41f,0f,r*.41f,0f,p)
            c.drawLine(0f,-r*.41f,0f,r*.41f,p)
        }
        c.restoreToCount(restore)
    }

    private fun book(c: Canvas, entrance: Float, turn: Float) {
        val ink = 0xff151417.toInt()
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
            p.color = 0xff0a090d.toInt()
            c.drawCircle(-84f, y, 4.2f, p)
            c.drawRoundRect(-103f, y - 1f, -83f, y + 4f, 3f, 3f, p)
            p.shader = binding
            c.drawRoundRect(-104f, y - 3f, -83f, y + 2f, 3f, 3f, p)
            p.shader = null
        }
        label(c, "CigLog", -7f, 27f, 39f, 0xfffcf7e9.toInt(), serif)
        c.withTranslation(6f + 300f * (1 - entrance.ease(.28f,.79f)) + 80 * turn, 68f) {
            c.rotate(7f + 10 * (1 - entrance))
            p.color = 0x6c000000
            c.drawRoundRect(-107f, -7f, 106f, 15f, 4f, 4f, p)
            p.color = Color.WHITE
            c.drawBitmap(paper, crop, RectF(-108f,-11f,108f,11f), p)
        }
        p.color = 0x55000000
        c.drawRoundRect(62f, -122f, 79f, 116f, 2f, 2f, p)
        p.color = Color.WHITE
        p.shader = band
        c.drawRoundRect(63f, -124f, 76f, 114f, 2f, 2f, p)
        p.shader = null
        p.color = 0x30241a31
        p.strokeWidth = .55f
        repeat(116) { i -> c.drawLine(63f, -121f + 2 * i, 76f, -121f + 2 * i, p) }
    }

    private fun widget(c: Canvas, width: Float, wide: Float) {
        val h = mix(52f, 81f, wide)
        shadow(c, width/2, h, 28f)
        p.color = 0xff19181b.toInt()
        c.drawRoundRect(-width/2, -h, width/2, h, 28f, 28f, p)
        val x = mix(-48f, -71f, wide)
        label(c, "0", x, mix(4f,-2f,wide), mix(35f,46f,wide), 0xfffffaf2.toInt(), bold)
        label(c, if (wide < .5f) "Today" else "cigarettes today", x, 24f, 14f, 0xffe9e3f3.toInt(), Typeface.DEFAULT)
        if (wide > .5f) label(c, "No entries yet", x, 47f, 13f, 0xffc5b8ff.toInt(), Typeface.DEFAULT)
    }

    private fun shadow(c: Canvas, w: Float, h: Float, radius: Float) {
        p.color = 0x060d031d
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
