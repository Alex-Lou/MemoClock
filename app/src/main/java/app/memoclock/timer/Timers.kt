package app.memoclock.timer

import kotlinx.serialization.Serializable

/**
 * A countdown. While running it is defined by [endAt] (epoch millis), so it
 * keeps counting even if the app is killed; while paused, by [remainingMs].
 */
@Serializable
data class CountdownTimer(
    val id: Int,
    val durationMs: Long,
    val label: String = "",
    val endAt: Long? = null,
    val remainingMs: Long = durationMs,
) {
    val running: Boolean get() = endAt != null

    fun remaining(now: Long): Long = endAt?.let { (it - now).coerceAtLeast(0) } ?: remainingMs

    fun start(now: Long): CountdownTimer = if (running) this else copy(endAt = now + remainingMs)

    fun pause(now: Long): CountdownTimer = if (!running) this else copy(endAt = null, remainingMs = remaining(now))

    /** Add time (the "+1 min" button), running or paused. */
    fun extend(byMs: Long, now: Long): CountdownTimer =
        if (running) copy(endAt = maxOf(endAt!!, now) + byMs, durationMs = durationMs + byMs)
        else copy(remainingMs = remainingMs + byMs, durationMs = durationMs + byMs)

    fun reset(): CountdownTimer = copy(endAt = null, remainingMs = durationMs)

    /** 0 → 1 as time runs out, for the progress ring. */
    fun progress(now: Long): Float =
        if (durationMs <= 0) 1f else (1f - remaining(now).toFloat() / durationMs).coerceIn(0f, 1f)
}

/**
 * The stopwatch. Times are elapsedRealtime millis (monotonic, unaffected by
 * clock changes); [startedAt] is set while running.
 */
@Serializable
data class Stopwatch(
    val accumulatedMs: Long = 0,
    val startedAt: Long? = null,
    /** Lap split times (total elapsed at each lap), oldest first. */
    val laps: List<Long> = emptyList(),
) {
    val running: Boolean get() = startedAt != null

    /** Never negative: after a reboot elapsedRealtime restarts from zero. */
    fun elapsed(now: Long): Long = accumulatedMs + (startedAt?.let { (now - it).coerceAtLeast(0) } ?: 0)

    fun start(now: Long) = if (running) this else copy(startedAt = now)

    fun pause(now: Long) = if (!running) this else copy(accumulatedMs = elapsed(now), startedAt = null)

    fun lap(now: Long) = if (!running) this else copy(laps = laps + elapsed(now))

    /** Each lap's own duration, oldest first. */
    fun lapDurations(): List<Long> = laps.mapIndexed { i, t -> t - (laps.getOrNull(i - 1) ?: 0) }
}

/** 1:05:09, 5:09, 0:09 — for timers (whole seconds, rounded up while counting). */
fun formatCountdown(ms: Long): String {
    val totalS = (ms + 999) / 1000
    val h = totalS / 3600
    val m = (totalS / 60) % 60
    val s = totalS % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** 01:05:09,42 or 05:09,42 — stopwatch, with hundredths. */
fun formatStopwatch(ms: Long): String {
    val cs = (ms / 10) % 100
    val totalS = ms / 1000
    val h = totalS / 3600
    val m = (totalS / 60) % 60
    val s = totalS % 60
    return if (h > 0) "%d:%02d:%02d,%02d".format(h, m, s, cs) else "%02d:%02d,%02d".format(m, s, cs)
}

/** "5 min", "1 h 30", "45 s" — a timer's name when it has no label. */
fun durationName(ms: Long): String {
    val totalS = ms / 1000
    val h = totalS / 3600
    val m = (totalS / 60) % 60
    val s = totalS % 60
    return when {
        h > 0 && m > 0 -> "$h h ${m.toString().padStart(2, '0')}"
        h > 0 -> "$h h"
        m > 0 && s > 0 -> "$m min $s s"
        m > 0 -> "$m min"
        else -> "$s s"
    }
}
