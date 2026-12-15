package dev.nibir.ciglog

import androidx.core.graphics.withClip
import androidx.core.graphics.withTranslation
import android.graphics.*
import android.animation.ValueAnimator
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color as Ink
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.*

@Composable
internal fun LogControl(burn: Burn?, log: () -> Unit) {
    val resources = LocalResources.current
    val feedback = (LocalContext.current.applicationContext as CigLog).feedback
    val dark = isNight
    val renderer = remember(resources, dark) { Ignition(resources, dark) }
    val lifecycle = LocalLifecycleOwner.current
    // Only the canvas reads the frame time. Leave the clock and charts out of the frame loop.
    var seconds by remember(burn) {
        mutableFloatStateOf(burn?.seconds(SystemClock.elapsedRealtime()) ?: Burn.LAST_FRAME)
    }
    LaunchedEffect(burn, lifecycle) {
        val run = burn ?: return@LaunchedEffect
        lifecycle.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var previous = run.seconds(SystemClock.elapsedRealtime())
            while (previous < run.finishAt && ValueAnimator.areAnimatorsEnabled()) {
                val now = withFrameNanos { run.seconds(SystemClock.elapsedRealtime()) }
                fun crossed(at: Float) = previous < at && now >= at && now - at < .16f
                when {
                    run.pack > 0 && crossed(Burn.PACK_START + 1.06f) -> feedback.closePack()
                    crossed(run.refillAt + .38f) -> feedback.drawFromPack()
                    crossed(run.closeAt - .04f) -> feedback.closePack()
                }
                seconds = now
                previous = now
            }
            seconds = Burn.LAST_FRAME
        }
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .94f else 1f, label = "Tap response")
    Column(
        Modifier.widthIn(max = 320.dp).fillMaxWidth()
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = log),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Leave this layer unclipped so the plume can rise behind the time scale.
        Canvas(Modifier.fillMaxWidth().height(82.dp)) {
            renderer.draw(drawContext.canvas.nativeCanvas, size.width, size.height, seconds, burn)
        }
        Row(Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
            .background(Brush.verticalGradient(listOf(Ink(0xffff823f), Ink(0xfff2601e))), CircleShape)
            .border(1.dp, Ink.White.copy(.29f), CircleShape)
            .heightIn(min = 49.dp).padding(horizontal = 24.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Glyph(Mark.Plus, 20.dp, Ink(0xff241209), 2.5f)
            Spacer(Modifier.width(8.dp))
            Text("Log cigarette", style = type.labelLarge, color = Ink(0xff241209))
        }
    }
}

private class Ignition(resources: android.content.res.Resources, private val dark: Boolean) {
    private val image = BitmapFactory.decodeResource(resources, R.drawable.cigarette)
    private val carton = BitmapFactory.decodeResource(resources, R.drawable.marlboro,
        BitmapFactory.Options().apply { inSampleSize = 2 })
    private val lid = Rect(10, 4, 502, 223)
    private val box = Rect(10, 223, 502, 764)
    private val char = Rect(20, 262, 333, 453)
    private val ash = Rect(20, 262, 206, 453)
    private val dest = RectF()
    private val halo = RadialGradient(0f, 0f, 1f, 0xffff580a.toInt(), Color.TRANSPARENT, Shader.TileMode.CLAMP)
    private val core = RadialGradient(0f, 0f, 1f, 0xffff9219.toInt(), Color.TRANSPARENT, Shader.TileMode.CLAMP)
    private val foil = LinearGradient(-22f, 0f, 22f, 0f,
        intArrayOf(0xff82776b.toInt(), 0xfffff2d6.toInt(), 0xffb4a78f.toInt(),
            0xfffcf9f2.toInt(), 0xff968874.toInt()), null, Shader.TileMode.CLAMP)

    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val body = Rect(20, 262, 2155, 453)
    private val paper = Rect(468, 266, 748, 452)
    private val flame = Path()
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
    private val shadow = RadialGradient(0f, 0f, 1f, 0x56000000, Color.TRANSPARENT, Shader.TileMode.CLAMP)


    // Coordinates are in a 196 × 64 stage. The paper stays at its original
    // scale as the moving burn edge progressively clips it away.
    fun draw(c: Canvas, width: Float, height: Float, t: Float, run: Burn?) =
        c.withTranslation(width / 2, height / 2f) {
            val factor = min(width / 196, height / 64)
            c.scale(factor, factor)
            p.style = Paint.Style.FILL
            p.shader = null
            val consumed = if (run != null && t < Burn.PACK_START) Burn.consumed(t) else 0f
            c.withTranslation(50f * consumed, 19f) {
                c.scale(92f - 54f * consumed, 6f)
                p.shader = shadow
                p.alpha = 220
                c.drawCircle(0f, 0f, 1f, p)
                p.shader = null
            }
            if (run != null && t in .04f..19.6f) {
                val tip = 113.55f * Burn.consumed(t)
                c.withTranslation(-79f + tip, 4f - .0698f * tip) { smoke(c, t) }
            }
            if (run == null || t >= run.finishAt) {
                ready(c)
            } else if (t < Burn.PACK_START) {
                val fall = ((t - Burn.PAPER_END) / .45f).coerceIn(0f, 1f)
                c.withTranslation(-79f + fall * 5, 4f + 25f * fall * fall) {
                    c.rotate(-4f + t.ease(0f, .16f) * (1 - t.ease(.22f, .58f)) * 3f)
                    c.rotate(-48f * fall, 134f, 0f)
                    val shrink = 1 - fall.ease(.23f, 1f)
                    c.scale(shrink, shrink, 134f, 0f)
                    burning(c, t)
                }
            } else {
                refill(c, t - run.refillAt, run.pack)
            }
        }

    private fun photo(c: Canvas, bitmap: Bitmap, crop: Rect, l: Float, top: Float, r: Float, b: Float) {
        p.color = Color.WHITE
        dest.set(l, top, r, b)
        c.drawBitmap(bitmap, crop, dest, p)
    }

    private fun ready(c: Canvas) = c.withTranslation(-79f, 4f) {
        c.rotate(-4f)
        fresh(c)
    }

    private fun fresh(c: Canvas) {
        photo(c, image, body, 0f, -7.45f, 158f, 7.45f)
        photo(c, image, paper, 0f, -7.47f, 22f, 7.47f)
        p.color = 0xff64462d.toInt()
        c.drawOval(-.9f, -6.8f, .95f, 6.81f, p)
        p.color = 0xffbf9067.toInt()
        repeat(7) { i -> c.drawCircle(.4f * sin(i * 5f), -5.4f + i * 1.76f, .42f, p) }
    }

    private val breaks = floatArrayOf(3.36f, 6.98f, 10.28f, 13.95f, 17.28f)
    private fun burning(c: Canvas, t: Float) {
        val tip = 113.55f * Burn.consumed(t)
        val draw = (.5f + .5f * cos(10 * PI * t / Burn.PAPER_END)).toFloat()
        val heat = t.ease(0f, .125f) * (1 - t.ease(17.08f, 17.68f))
        val flicker = heat * (.55f + .37f * draw + .047f * sin(t * 54) + .03f * cos(t * 93))
        var start = 0f
        for (i in breaks.indices) {
            val elapsed = t - breaks[i]
            if (elapsed < 0f) break
            val end = 113.55f * Burn.consumed(breaks[i]) - 2.7f
            if (elapsed < .52f) {
                val pivot = (start + end) * .5f
                c.withTranslation(-elapsed * 13, 126 * elapsed * elapsed) {
                    c.rotate(-elapsed * (142 + i * 16), pivot, 0f)
                    val shrink = 1 - elapsed.ease(.21f, .49f)
                    c.scale(shrink, shrink, pivot, 0f)
                    photo(c, image, ash, start, -7.21f, end, 7.23f)
                }
                for (j in 0..8) {
                    p.color = if (j == 3) 0xfffb883d.toInt() else 0xffcbc7c1.toInt()
                    p.alpha = (216 * (1 - elapsed / .52f)).toInt()
                    c.drawCircle(pivot + sin(j * 21f) * (5 + elapsed * 49),
                        elapsed * elapsed * (66 + 14 * j), .5f + .22f * (j % 3), p)
                }
            }
            start = end
        }

        c.withClip(tip, -8f, 159f, 8f) { fresh(c) }
        // Keep the fine char texture at the actual edge, including at the filter.
        if (tip > .01f) {
            val seam = tip - 14.4f
            if (start < seam) photo(c, image, ash, start, -7.3f, seam + 1f, 7.3f)
            c.withClip(start, -8f, 116.15f, 8f) {
                photo(c, image, char, seam, -7.4f, tip + 8.8f, 7.4f)
            }
        }
        if (heat > 0f) {
            glow(c, tip, 0f, 29f, halo, flicker * .53f)
            glow(c, tip, 0f, 11f, core, flicker * .93f)
            for (i in 0..27) {
                val y = i * .49f - 6.5f
                p.color = if (i % 3 == 0) 0xffffe78a.toInt() else 0xffff6611.toInt()
                p.alpha = (230 * flicker).toInt()
                c.drawCircle(tip + sin(i * .61f) + sin(i * 2.4f), y, .62f + .25f * sin(7f * i + 42 * t), p)
            }
            val flare = t.ease(0f, .14f) * (1 - t.ease(.32f, .76f))
            if (flare > 0f) {
                c.withTranslation(tip - 2f, 3f + (1 - t.ease(0f, .18f)) * 22f) {
                    fire(c, t, flare)
                }
            }
        }
    }

    private fun glow(c: Canvas, x: Float, y: Float, radius: Float, gradient: Shader, alpha: Float) {
        c.withTranslation(x, y) {
            c.scale(radius, radius)
            p.shader = gradient
            p.alpha = (alpha * 255).toInt()
            c.drawCircle(0f, 0f, 1f, p)
            p.shader = null
        }
    }

    private fun fire(c: Canvas, t: Float, scale: Float) {
        c.scale(sqrt(scale), scale)
        glow(c, 0f, -10f, 28f, halo, .8f)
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

    // The source travels with the ember. Each slice higher in the plume was
    // released a little earlier, so it drifts even after the filter falls.
    private fun smoke(c: Canvas, t: Float) {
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
            glow(c, x, -5 - y, r, cloud, .113f * density * (1 - v * v))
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
                val origin = 113.55f * (Burn.consumed(age) - position)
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

    private fun refill(c: Canvas, t: Float, number: Int) {
        // On a tenth entry show the ten filters dropping in and the numbered
        // pack closing. Every entry then uses the same opening and extraction.
        val intro = if (number > 0) t + Burn.PACK_EXTRA else t
        val drop = if (number > 0) intro else 10f
        val closing = drop.ease(.84f, 1.1f)
        val tilt = t.ease(.10f, .79f)
        val leave = t.ease(1.56f, 2.06f)
        val rise = intro.ease(0f, .37f)
        val open = 1 - closing + t.ease(.34f, .72f) * (1 - t.ease(1.33f, 1.65f))
        val pull = t.ease(.72f, 1.38f)
        val x = -16f - 48f * tilt - 19f * leave
        val y = (1 - rise) * 24f + 12f * tilt + 15f * leave
        val angle = -7f * (1 - rise) + 67f * tilt + leave * 16f
        val scale = 1 - .22f * tilt - (1 - closing) * .18f
        val turn = t.ease(1.38f, 2.08f)
        c.withTranslation(x, y) {
            // The carton emerges from just behind the button.
            c.scale(rise * (1 - leave), rise * (1 - leave))
            c.rotate(angle)
            c.scale(scale, scale)
            if (open > 0f) {
                p.color = 0xff721008.toInt()
                c.drawRoundRect(-22f, -31.5f, 22f, 5f, 1.1f, 1.1f, p)
                p.shader = foil
                c.drawRect(-21.4f, -30.7f, 21.4f, -12f, p)
                p.shader = null
                p.color = 0xff473626.toInt()
                c.drawRect(-20.7f, -29.8f, 20.7f, -12f, p)
                c.withClip(-23f, -152f, 23f, -13f) {
                    for (i in 0..9) {
                        if (i == 7 && turn > 0f) continue
                        val slot = (i % 5 - 2) * 8.1f
                        val fall = drop.ease(.045f + i * .058f, .35f + i * .058f)
                        val top = (if (i < 5) -30f else -24.5f) - (1 - fall) * 31f -
                            (if (i == 7) pull * 73 else 0f)
                        c.withTranslation(slot, top) {
                            c.scale(fall, fall)
                            c.rotate(-90f)
                            c.scale(.395f, .53f)
                            c.translate(-158f, 0f)
                            fresh(c)
                        }
                        p.color = 0xfff6e3c4.toInt()
                        c.drawOval(slot - 3.8f * fall, top - .65f, slot + 3.8f * fall, top + .65f, p)
                    }
                }
                p.shader = foil
                c.drawRect(-21f, -17.4f, 21f, -13f, p)
                p.shader = null
            }
            photo(c, carton, box, -22f, -14.45f, 22f, 34f)
            if (open < 1f) {
                val hinge = open * (PI / 2).toFloat()
                val top = -34f - 16f * sin(hinge)
                val seam = top + 19.63f * cos(hinge)
                photo(c, carton, lid, -22f, top, 22f, seam)
                if (open > 0f) {
                    p.color = 0x560e0502
                    p.alpha = (open * 110).toInt()
                    c.drawRect(-22f, seam, 22f, seam + 1.8f, p)
                }
            }
        }
        if (number > 0 && t < .18f) {
            val caption = drop.ease(.94f, 1.17f) * (1 - t.ease(-.14f, .18f))
            p.color = if (dark) 0xfffdfaf4.toInt() else 0xff241d1b.toInt()
            p.alpha = (255 * caption).toInt()
            p.textAlign = Paint.Align.LEFT
            p.typeface = Typeface.DEFAULT_BOLD
            p.textSize = 14f
            c.drawText("Pack", 20f, -3f + 10 * (1 - caption), p)
            c.drawText("#$number", 20f, 14f + 10 * (1 - caption), p)
        }
        // Continue in stage coordinates from the exact point where the paper
        // clears the mouth. The box can now drop away independently.
        if (turn > 0f) {
            val a = Math.toRadians(-23.0)
            val fromX = -64f + .78f * (97.5f - 158 * .395f) * cos(a).toFloat()
            val fromY = 12f + .78f * (97.5f - 158 * .395f) * sin(a).toFloat()
            c.withTranslation(fromX + (-79f - fromX) * turn,
                fromY + (4f - fromY) * turn - 6f * sin(PI * turn).toFloat()) {
                c.rotate(-23f + 19f * turn)
                c.scale(1 - (1 - .78f * .395f) * (1 - turn), 1 - (1 - .78f * .53f) * (1 - turn))
                fresh(c)
            }
        }
    }
}
