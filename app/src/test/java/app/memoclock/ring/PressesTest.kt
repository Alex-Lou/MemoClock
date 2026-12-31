package app.memoclock.ring

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A button stops the alarm; nothing else ever does. */
class PressesTest {
    @Test fun aPressAsItStartsWasMeantForSomethingElse() {
        assertFalse(Presses.counts(0))
        assertFalse(Presses.counts(Presses.TOO_SOON_MS - 1))
        assertTrue(Presses.counts(Presses.TOO_SOON_MS))
    }

    @Test fun thePowerButtonOnTheRingingScreen() {
        assertTrue(Presses.isPower(5_000, front = true, leftMsAgo = null))
        assertTrue(Presses.isPower(5_000, front = false, leftMsAgo = 200)) // hidden just before the screen went off
        assertFalse(Presses.isPower(100, front = true, leftMsAgo = null))
    }

    @Test fun thePhoneGoingToSleepByItselfNeverStopsIt() {
        assertFalse(Presses.isPower(30_000, front = false, leftMsAgo = null)) // the ringing screen never showed
        assertFalse(Presses.isPower(30_000, front = false, leftMsAgo = 20_000)) // it was left long before
    }
}
