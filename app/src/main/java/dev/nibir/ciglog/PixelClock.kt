package dev.nibir.ciglog

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.createBitmap
import kotlin.math.*

fun part(hour: Int) = when (hour) {
    in 5..10 -> 0
    in 11..15 -> 1
    in 16..20 -> 2
    else -> 3
}

val parts = listOf("Morning", "Midday", "Evening", "Night")
fun Log.hourPosition() = time.toLocalTime().toSecondOfDay() / 3600f

/** A single grid for the bezel, numerals and hands. Nearest-neighbour scaling
 * keeps the steps sharp on a launcher bitmap as well as in the moving scenes. */
internal class PixelClock {
    private val frame = createBitmap(73, 73)
    private val canvas = Canvas(frame)
    private val dest = RectF()
    private val paint = Paint(0).apply { isFilterBitmap = false }

    fun draw(c: Canvas, diameter: Float, x: Float, y: Float, hour: Float, second: Int? = null, minuteTurn: Float = hour % 1f) {
        canvas.drawBitmap(face, 0f, 0f, paint)
        hand(hour / 12f, 13, 4, Color.BLACK)
        hand(minuteTurn, 20, 2, Color.BLACK)
        paint.color = Color.BLACK
        canvas.drawRect(34f, 34f, 39f, 39f, paint)
        if (second != null) {
            hand(second / 60f, 19, 1, 0xffca2c1c.toInt(), -4)
            canvas.drawRect(35f, 35f, 38f, 38f, paint)
        }
        dest.set(x - diameter / 2, y - diameter / 2, x + diameter / 2, y + diameter / 2)
        c.drawBitmap(frame, null, dest, paint)
    }

    private fun hand(turn: Float, length: Int, width: Int, ink: Int, start: Int = 0) {
        val a = turn * PI * 2
        val dx = sin(a)
        val dy = -cos(a)
        paint.color = ink
        // Half-pixel sampling keeps the thin seconds hand connected at 45°.
        for (i in start * 2..length * 2) {
            val x = (36.5 + i * dx * .5 - width / 2.0).roundToInt().toFloat()
            val y = (36.5 + i * dy * .5 - width / 2.0).roundToInt().toFloat()
            canvas.drawRect(x, y, x + width, y + width, paint)
        }
    }

    private companion object {
        val face: Bitmap by lazy {
            val digits = arrayOf(
                "6999996", "2622227", "691248f", "e11611e", "1359f11",
                "f88e11e", "688e996", "f112244", "6996996", "6997116"
            )
            val pixels = IntArray(73 * 73)
            for (y in -36..36) for (x in -36..36) {
                val r = hypot(x.toDouble(), y.toDouble())
                val shade = when {
                    r > 36.45 -> continue
                    r > 35.55 -> 107
                    r > 32.5 -> 4
                    r > 31.6 && y < -7 && x < 6 -> 220
                    r > 30.4 -> if (x + y < 0) 87 else 52
                    r > 28.7 -> 12
                    hypot(x - 1.0, y - 1.6) > 28.1 -> 160
                    r > 27.5 -> 239
                    else -> 212
                }
                pixels[(36 + y) * 73 + 36 + x] = Color.rgb(shade, shade, shade)
            }
            for (n in 1..12) {
                val angle = PI * n / 6
                val cx = 36 + (sin(angle) * 23).roundToInt()
                val top = 33 - (cos(angle) * 23).roundToInt()
                n.toString().forEachIndexed { i, digit ->
                    val left = cx + if (n >= 10) i * 5 - 4 else -2
                    digits[digit.digitToInt()].forEachIndexed { row, bits ->
                        for (col in 0..3) if (bits.digitToInt(16) and (8 shr col) != 0)
                            pixels[(top + row) * 73 + left + col] = Color.rgb(48, 48, 48)
                    }
                }
            }
            createBitmap(73, 73).apply { setPixels(pixels, 0, 73, 0, 0, 73, 73) }
        }
    }
}

// 15 × 15 sprites for the four periods in History, Stats and the journal cover.
private val skies = listOf(
    intArrayOf(0,128,128,0,2056,1040,0,992,1552,2056,32767,0,8188,0,1016),
    intArrayOf(128,128,2184,1040,448,800,528,29207,528,800,448,1040,2184,128,128),
    intArrayOf(0,0,0,128,1096,528,448,992,2032,2040,32767,0,8188,0,1016),
    intArrayOf(240,480,968,1998,3976,3968,8064,8065,8129,4086,4092,2040,1008,480,0)
)

@Composable
fun DayIcon(kind: Int, size: Dp, modifier: Modifier = Modifier) {
    val ink = palette.onSurface
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 15
        skies[kind].forEachIndexed { y, row ->
            for (x in 0..14) if ((row shr x) and 1 != 0)
                drawRect(ink, Offset(x * u, y * u), Size(u + .25f, u + .25f))
        }
    }
}
