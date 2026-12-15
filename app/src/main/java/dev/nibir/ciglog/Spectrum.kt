package dev.nibir.ciglog

import androidx.core.graphics.withSave
import androidx.core.graphics.withScale
import androidx.core.graphics.withTranslation
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import kotlin.math.*

// Morning brass, midday orange, evening ember, night steel. Use richer
// values against paper and brighter ones against the widget and dark UI.
private class Band(val start: Color, val end: Color)
private val onPaper = listOf(
    Band(Color(0xffbd7f12), Color(0xffac6807)),
    Band(Color(0xffdf590e), Color(0xffca430c)),
    Band(Color(0xffc73527), Color(0xff961c21)),
    Band(Color(0xff586777), Color(0xff34414f))
)
private val onInk = listOf(
    Band(Color(0xffd8951c), Color(0xffc38210)),
    Band(Color(0xfff57313), Color(0xffdf5411)),
    Band(Color(0xffcc3b2a), Color(0xffe24a34)),
    Band(Color(0xff647483), Color(0xff8296a6))
)
private fun bands(dark: Boolean) = if (dark) onInk else onPaper
private val boundaries = listOf(5, 11, 16, 21, 29)
fun spectrum(hour: Float, dark: Boolean): Color {
    val h = hour.mod(24f)
    val k = part(h.toInt())
    val t = if (h < 5f) h + 24 else h
    val band = bands(dark)[k]
    return lerp(band.start, band.end, (t - boundaries[k]) / (boundaries[k+1] - boundaries[k]))
}

fun part(hour: Int) = when (hour) {
    in 5..10 -> 0
    in 11..15 -> 1
    in 16..20 -> 2
    else -> 3
}

val parts = listOf("Morning", "Midday", "Evening", "Night")
val hues = listOf(8f, 13f, 18.5f, 1f)
fun Log.hourPosition() = time.toLocalTime().toSecondOfDay() / 3600f

// Shared by the launcher and Compose. A day starts at the top and goes
// clockwise. Arc lengths are local hours, never progress toward a target.
class DayDial(private val compact: Boolean = false) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val icons = listOf(
        "M3 17H21 M6 20H18 M7 14A5 5 0 0 1 17 14 M12 3V6M5 6L7 8M19 6L17 8M2 12H4M20 12H22",
        Mark.Sun.path,
        "M2 14H22 M5 17H19 M8 20H16 M6 11A6 6 0 0 1 18 11 M4 5L5 6M20 5L19 6",
        "M19 14A8.4 8.4 0 0 1 9.5 4A8.6 8.6 0 1 0 19 14Z M17 3V9M14 6H20"
    ).map { androidx.compose.ui.graphics.vector.PathParser().parsePathString(it).toPath().asAndroidPath() }
    private val arc = android.graphics.RectF(-140f, -140f, 140f, 140f)
    private fun gradients(colors: List<Band>) = colors.mapIndexed { i, band ->
        val a = boundaries[i] * PI / 12
        val b = boundaries[i+1] * PI / 12
        LinearGradient(140 * sin(a).toFloat(), -140 * cos(a).toFloat(),
            140 * sin(b).toFloat(), -140 * cos(b).toFloat(),
            band.start.toArgb(), band.end.toArgb(), Shader.TileMode.CLAMP)
    }

    private val darkShaders = gradients(onInk)
    private val lightShaders = gradients(onPaper)

    fun draw(
        canvas: Canvas, width: Float, centerX: Float, centerY: Float, hours: List<Float>,
        phase: Float = 1f, dark: Boolean = true, selected: Float? = null, reveal: Float = 1f
    ) = canvas.withTranslation(centerX, centerY) {
        val shaders = if (dark) darkShaders else lightShaders
        val ink = if (dark) 0xff10100f.toInt() else 0xfff7f5ef.toInt()
        val paper = if (dark) 0xfffffbf3.toInt() else 0xff191815.toInt()
        canvas.scale(width / 336f, width / 336f)
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        val wave = sin(phase * PI).toFloat()
        val gap = if (compact) 12f else 17.7f
        for (i in 0..3) {
            val sweepFraction = ((reveal - i * .105f) / .685f).coerceIn(0f, 1f)
            if (sweepFraction <= 0f) continue
            val start = boundaries[i] * 15f
            val sweep = (boundaries[i+1] - boundaries[i]) * 15f
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = if (compact) 49f else (40f + wave * 2) * min(1f, sweepFraction * 4f)
            paint.shader = shaders[i]
            canvas.drawArc(arc, start - 90f + gap, (sweep - gap * 2) * (1 - (1 - sweepFraction).pow(3)), false, paint)
            paint.shader = null
            if (compact) continue
            val a = start * PI / 180
            canvas.withTranslation(140 * sin(a).toFloat(), -140 * cos(a).toFloat()) {
                val growth = min(1f, sweepFraction * 3.8f)
                canvas.scale(growth, growth)
                paint.style = Paint.Style.FILL
                paint.color = bands(dark)[i].start.toArgb()
                canvas.drawCircle(0f, 0f, 18.4f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.95f
                paint.color = if (i < 2) 0xff171410.toInt() else 0xfffffbf3.toInt()
                canvas.translate(-12f, -12f)
                canvas.drawPath(icons[i], paint)
            }
        }
        if (!compact) {
            paint.style = Paint.Style.STROKE
            canvas.withSave {
                for (i in 0 until 96) {
                    val major = i % 4 == 0
                    paint.strokeWidth = if (major) 1.8f else 1.1f
                    paint.color = if (major) (if (dark) 0xffaaa598 else 0xff858077).toInt()
                        else (if (dark) 0xff57554d else 0xffcfcac0).toInt()
                    canvas.drawLine(0f, -112f, 0f, if (major) -106f else -109.5f, paint)
                    canvas.rotate(3.75f)
                }
            }
        }
        paint.style = Paint.Style.FILL
        if (reveal < 1f) paint.alpha = (255 * reveal).toInt()
        var lane = 0
        hours.forEachIndexed { index, hour ->
            lane = if (index > 0 && abs(hours[index - 1] - hour) < .56f) (lane + 1) % 3 else 0
            val r = if (compact) 139f else 109f + lane * 14f
            val a = hour * PI / 12
            val travel = if (index == 0) (1f - phase) else 0f
            val x = r * sin(a).toFloat() * (1 - travel) + 26f * sin(travel * PI).toFloat()
            val y = -r * cos(a).toFloat() * (1 - travel) + 185f * travel
            val pop = if (index == 0) wave * 3f else 0f
            val growth = ((reveal - .4f) * 2f).coerceIn(0f, 1f)
            canvas.withScale(growth, growth, x, y) {
                paint.color = ink
                canvas.drawCircle(x, y, (if (compact) 12f else 10f) + pop, paint)
                paint.color = paper
                canvas.drawCircle(x, y, (if (compact) 7.5f else 7.8f) + pop, paint)
                if (!compact) {
                    paint.color = spectrum(hour, dark).toArgb()
                    canvas.drawCircle(x, y, 5.3f + pop, paint)
                }
            }
        }
        if (selected != null) {
            canvas.rotate(selected * 15f)
            paint.color = paper
            canvas.drawCircle(0f, -152f, 6f, paint)
        }
    }
}

// The same four silhouettes identify stretches of the day throughout the journal.
@Composable
fun Bloom(kind: Int, size: Dp, modifier: Modifier = Modifier) {
    val dark = isNight
    val band = bands(dark)[kind]
    Canvas(modifier.size(size)) {
        scale(this.size.width / 100f, pivot = Offset.Zero) {
            val hue = hues[kind]
            val fill = Brush.verticalGradient(listOf(band.start,
                spectrum(hue, dark), band.end), 0f, 100f)
            val c = Offset(50f, 50f)
            when (kind) {
                0 -> {
                    repeat(9) {
                        val a = it * 2 * PI / 9
                        drawCircle(fill, 18f, Offset(50f + 31f * cos(a).toFloat(), 50f + 31f * sin(a).toFloat()))
                    }
                    drawCircle(fill, 28f, c)
                }
                1 -> {
                    val sun = Path()
                    repeat(24) {
                        val a = it * PI / 12
                        val r = if (it % 2 == 0) 50f else 37f
                        val x = 50f + cos(a).toFloat() * r
                        val y = 50f + sin(a).toFloat() * r
                        if (it == 0) sun.moveTo(x, y) else sun.lineTo(x, y)
                    }
                    sun.close()
                    drawPath(sun, fill)
                }
                2 -> {
                    val arc = Path().apply {
                        moveTo(3f, 46f)
                        cubicTo(3f, -9f, 97f, -9f, 97f, 46f)
                        lineTo(3f, 46f)
                        moveTo(4f, 54f)
                        cubicTo(4f, 109f, 96f, 109f, 96f, 54f)
                        close()
                    }
                    rotate(-18f, c) { drawPath(arc, fill) }
                }
                else -> {
                    val star = Path().apply {
                        moveTo(50f, 0f)
                        cubicTo(65f, 33f, 67f, 35f, 100f, 50f)
                        cubicTo(67f, 65f, 65f, 67f, 50f, 100f)
                        cubicTo(35f, 67f, 33f, 65f, 0f, 50f)
                        cubicTo(33f, 35f, 35f, 33f, 50f, 0f)
                    }
                    drawPath(star, fill)
                }
            }
        }
    }
}
