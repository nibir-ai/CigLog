package dev.nibir.ciglog

import android.graphics.*
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import kotlin.math.cos
import kotlin.math.sin

/** Shared plume for the journal, first-run cover and launcher animations. */
internal class Smoke(dark: Boolean) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val plume = Path()
    private companion object { const val SLICES = 36 }
    private val centerX = FloatArray(SLICES + 1)
    private val centerY = FloatArray(SLICES + 1)
    private val spread = FloatArray(SLICES + 1)
    private val fold = FloatArray(SLICES + 1)
    private val smokeColor = if (dark) 0xfff4f6ff.toInt() else 0xff504b47.toInt()
    private val haze = LinearGradient(0f, -5f, 0f, -74f, intArrayOf(smokeColor, smokeColor,
        Color.argb(128, Color.red(smokeColor), Color.green(smokeColor), Color.blue(smokeColor)),
        smokeColor and 0x00ffffff), floatArrayOf(0f, .22f, .57f, 1f), Shader.TileMode.CLAMP)
    private val cloud = RadialGradient(0f, 0f, 1f, smokeColor, smokeColor and 0x00ffffff, Shader.TileMode.CLAMP)

    // The source travels with the ember. Each slice higher in the plume was
    // released a little earlier, so it drifts even after the filter falls.
    fun draw(c: Canvas, t: Float, stationary: Boolean = false) {
        val density = t.ease(.04f, .38f) * (1 - t.ease(17.45f, 19.6f))
        val lift = (t - Burn.PAPER_END).coerceAtLeast(0f) * 49
        val height = 76 * t.ease(.04f, 1.04f)
        if (height <= lift) return
        val position = Burn.consumed(t)
        for (i in 0..22) {
            val v = i / 22f
            val y = lift + v * (height - lift)
            val phase = y * .093f - t * 3.17f
            val r = 7 + 20 * v + 3 * sin(phase)
            val x = -v * 11 + (5 + 17 * v) * sin(phase) + v * 8 * cos(phase * 1.6f)
            c.withTranslation(x, -5 - y) {
                c.scale(r, r)
                p.shader = cloud
                p.alpha = (29f * density * (1 - v * v)).toInt()
                c.drawCircle(0f, 0f, 1f, p)
                p.shader = null
            }
        }
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.shader = haze
        // Advect a ribbon through two slower eddies. Neighbouring strands
        // share their centre line, then separate and fold as they rise.
        for (layer in 0..2) {
            val wind = layer * 1.84f
            for (j in 0..SLICES) {
                val h = lift + (height - lift) * j / SLICES
                val v = h / 76f
                val age = t - h / 49f
                val phase = age * 3.4f + wind + 1.3f * sin(age * 1.92f + wind)
                val bend = sin(phase + v * 2.2f) + .52f * cos(age * 6.87f + 1.7f * layer)
                val origin = if (stationary) 0f else 113.55f * (Burn.consumed(age) - position)
                centerX[j] = origin + (2 + v * 12) * bend + (layer - 1) * v * 9 +
                    v * 13 * cos(t * .91f - v * 2)
                centerY[j] = -5f - h + v * v * 10 * cos(phase * 1.21f)
                spread[j] = 1.8f + v * (12 + 10 * sin(phase * 1.8f))
                fold[j] = v * 6 * sin(age * 5.2f + wind)
            }
            for (i in 0..19) {
                val u = (i - 9.5f) / 9.5f
                plume.rewind()
                for (j in 0..SLICES) {
                    val x = centerX[j] + spread[j] * u + u * u * fold[j]
                    val y = centerY[j] + u * fold[j]
                    if (j == 0) plume.moveTo(x, y) else plume.lineTo(x, y)
                }
                p.strokeWidth = if (layer == 0) 1.45f else 2.9f
                p.alpha = ((if (layer == 0) 48 else 18) * (1 - u*u) * density).toInt()
                c.drawPath(plume, p)
            }
        }
        p.shader = null
        p.style = Paint.Style.FILL
    }

    // RemoteViews animates this layer independently of the cigarette bitmap.
    fun widget(wide: Boolean, phase: Float): Bitmap {
        val w = if (wide) 540 else 270
        val result = createBitmap(w, w / 3)
        val c = Canvas(result)
        c.scale(w / 540f, w / 540f)
        c.translate(60f, 88f)
        p.shader = RadialGradient(0f, 0f, 44f, 0xffff8022.toInt(), 0x00ff6000, Shader.TileMode.CLAMP)
        p.alpha = 230
        c.drawCircle(0f, 0f, 44f, p)
        p.shader = null
        draw(c, phase, stationary = true)
        return result
    }
}
