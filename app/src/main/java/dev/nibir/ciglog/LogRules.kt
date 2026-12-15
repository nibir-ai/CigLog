package dev.nibir.ciglog

internal const val LOG_GAP_MS = 120_000L
internal const val QUICK_UNDO_MS = 15 * 60_000L
internal const val GAP_HINT = "Keep entries at least 2 minutes apart."
internal const val FUTURE_HINT = "Choose a time that has already passed."

internal class LogRejected(val reason: String) : IllegalArgumentException(reason)

// Use elapsed distance between instants, even across midnight or a clock change.
// Existing journals may have close entries. A tag-only edit must still work.
internal fun Entry.near(at: Long) = millis > at - LOG_GAP_MS && millis < at + LOG_GAP_MS

internal fun List<Entry>.logProblem(at: Long, original: Entry?, now: Long): String? = when {
    original?.millis == at -> null
    at > now -> FUTURE_HINT
    any { it.id != original?.id && it.near(at) } -> GAP_HINT
    else -> null
}
