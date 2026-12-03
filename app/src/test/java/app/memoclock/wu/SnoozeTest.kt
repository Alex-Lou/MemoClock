package app.memoclock.wu

import app.memoclock.alarm.Alarm
import app.memoclock.ring.Ringing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SnoozeTest {
    private val now = 1_000_000L

    @Test fun noSnoozeNoRow() {
        assertNull(Snooze.row(listOf(Alarm(1, 7, 0)), now))
        assertNull(Snooze.row(listOf(Alarm(1, 7, 0, snoozedUntil = now - 1)), now)) // over
        assertNull(Snooze.row(listOf(Alarm(1, 7, 0, enabled = false, snoozedUntil = now + 5)), now))
    }

    @Test fun theFirstSnoozeIsShared() {
        val row = Snooze.row(listOf(Alarm(1, 7, 0, snoozedUntil = now + 500), Alarm(2, 8, 0, label = "Debout", snoozedUntil = now + 100)), now)
        assertEquals(listOf(1, now + 100, Ringing.SNOOZE_MS, "Debout"), row)
        assertEquals(Snooze.COLUMNS.size, row!!.size)
    }
}
