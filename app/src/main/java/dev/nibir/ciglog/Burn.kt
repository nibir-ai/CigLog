package dev.nibir.ciglog

import kotlin.math.sin

/** A live entry owns a finite animation. Only the clock advances, never the journal. */
internal data class Burn(val entryId: Long, val startMs: Long, val pack: Int) {
    val refillAt = if (pack > 0) PACK_START + PACK_EXTRA else PACK_START
    val closeAt = refillAt + 1.65f
    val finishAt = refillAt + 2.12f

    fun seconds(nowMs: Long) = ((nowMs - startMs) / 1000f).coerceIn(0f, finishAt)

    companion object {
        const val PAPER_END = 17.4f
        const val PACK_START = 17.85f
        const val PACK_EXTRA = 1.68f
        const val LAST_FRAME = 22f

        fun start(entryId: Long, startMs: Long, count: Int) =
            Burn(entryId, startMs, if (count % 10 == 0) count / 10 else 0)

        // Gentle changes in speed with each draw. The ember always moves forward.
        fun consumed(t: Float): Float {
            val u = (t / PAPER_END).coerceIn(0f, 1f)
            return u + .014f * sin(10f * Math.PI * u).toFloat() + .035f * u.ease(0f, .04f) * (1 - u)
        }
    }
}

internal fun Float.ease(from: Float, to: Float): Float {
    val x = ((this - from) / (to - from)).coerceIn(0f, 1f)
    return x * x * (3 - 2 * x)
}
