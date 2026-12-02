package app.memoclock.timer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimersTest {
    private val min = 60_000L

    @Test fun countdownRunsPausesAndResumes() {
        var t = CountdownTimer(1, 5 * min).start(now = 0)
        assertTrue(t.running)
        assertEquals(3 * min, t.remaining(2 * min))
        t = t.pause(2 * min)
        assertFalse(t.running)
        assertEquals(3 * min, t.remaining(99 * min)) // frozen while paused
        t = t.start(10 * min)
        assertEquals(13 * min, t.endAt)
    }

    @Test fun remainingNeverGoesNegative() {
        val t = CountdownTimer(1, min).start(0)
        assertEquals(0, t.remaining(5 * min))
        assertEquals(1f, t.progress(5 * min))
    }

    @Test fun extendAddsTimeRunningOrPaused() {
        val running = CountdownTimer(1, min).start(0).extend(min, now = 30_000)
        assertEquals(2 * min, running.endAt)
        val paused = CountdownTimer(1, min).extend(min, 0)
        assertEquals(2 * min, paused.remainingMs)
        // A finished timer that gets +1 min counts from now.
        val done = CountdownTimer(1, min).start(0).extend(min, now = 3 * min)
        assertEquals(4 * min, done.endAt)
    }

    @Test fun stopwatchLaps() {
        var s = Stopwatch().start(1000)
        s = s.lap(1000 + 5000)
        s = s.lap(1000 + 12000)
        assertEquals(listOf(5000L, 7000L), s.lapDurations())
        s = s.pause(1000 + 15000)
        assertEquals(15000, s.elapsed(999_999))
    }

    @Test fun formats() {
        assertEquals("5:00", formatCountdown(5 * min))
        assertEquals("0:01", formatCountdown(1)) // rounded up while counting
        assertEquals("1:05:09", formatCountdown((3600 + 5 * 60 + 9) * 1000L))
        assertEquals("01:02,34", formatStopwatch(62_340))
        assertEquals("1:00:00,00", formatStopwatch(3_600_000))
        assertEquals("5 min", durationName(5 * min))
        assertEquals("1 h 30", durationName(90 * min))
        assertEquals("45 s", durationName(45_000))
    }
}
