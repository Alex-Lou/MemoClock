package app.memoclock.alarm

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class NextTriggerTest {
    private val paris = ZoneId.of("Europe/Paris")

    // Wednesday 3 December 2025, 08:00 in Paris.
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int) = ZonedDateTime.of(y, mo, d, h, mi, 0, 0, paris)
    private val wed8 = at(2025, 12, 3, 8, 0)

    @Test fun onceLaterToday() {
        assertEquals(at(2025, 12, 3, 9, 30), nextTrigger(Alarm(1, 9, 30), wed8))
    }

    @Test fun onceAlreadyPassedGoesToTomorrow() {
        assertEquals(at(2025, 12, 4, 7, 0), nextTrigger(Alarm(1, 7, 0), wed8))
    }

    @Test fun exactlyNowIsTooLate() {
        assertEquals(at(2025, 12, 4, 8, 0), nextTrigger(Alarm(1, 8, 0), wed8))
    }

    @Test fun weekdaysSkipTheWeekend() {
        val fri20 = at(2025, 12, 5, 20, 0)
        val alarm = Alarm(1, 7, 0, days = setOf(1, 2, 3, 4, 5))
        assertEquals(at(2025, 12, 8, 7, 0), nextTrigger(alarm, fri20)) // Monday
    }

    @Test fun sameDayLaterTimeIfAllowed() {
        val alarm = Alarm(1, 18, 0, days = setOf(3)) // Wednesdays
        assertEquals(at(2025, 12, 3, 18, 0), nextTrigger(alarm, wed8))
    }

    @Test fun onlyTodayButPassedWaitsAWeek() {
        val alarm = Alarm(1, 7, 0, days = setOf(3))
        assertEquals(at(2025, 12, 10, 7, 0), nextTrigger(alarm, wed8))
    }

    @Test fun snoozeWinsWhileAhead() {
        val until = wed8.plusMinutes(10).toInstant().toEpochMilli()
        val alarm = Alarm(1, 7, 0, days = setOf(1, 2, 3, 4, 5), snoozedUntil = until)
        assertEquals(wed8.plusMinutes(10), nextTrigger(alarm, wed8))
    }

    @Test fun pastSnoozeIsIgnored() {
        val until = wed8.minusMinutes(1).toInstant().toEpochMilli()
        assertEquals(at(2025, 12, 4, 7, 0), nextTrigger(Alarm(1, 7, 0, snoozedUntil = until), wed8))
    }

    @Test fun springForwardGapMovesToFirstValidInstant() {
        // 29 March 2026: clocks jump from 02:00 to 03:00 in Paris.
        val before = at(2026, 3, 28, 23, 0)
        val result = nextTrigger(Alarm(1, 2, 30), before)
        assertEquals(29, result.dayOfMonth)
        assertEquals(3, result.hour)
        assertEquals(30, result.minute)
    }

    @Test fun fallBackOverlapRingsOnce() {
        // 25 October 2026: 02:00–03:00 happens twice; the alarm takes the earlier.
        val before = at(2026, 10, 24, 23, 0)
        val result = nextTrigger(Alarm(1, 2, 30), before)
        assertEquals(25, result.dayOfMonth)
        assertEquals(2, result.hour)
        assertEquals(2 * 3600, result.offset.totalSeconds) // summer time, the first 02:30
    }

    @Test fun untilTextReadsNaturally() {
        assertEquals("dans 7 h 32", untilText(wed8, wed8.plusMinutes(7 * 60 + 32)))
        assertEquals("dans 12 min", untilText(wed8, wed8.plusMinutes(12)))
        assertEquals("dans moins d'une minute", untilText(wed8, wed8.plusSeconds(30)))
        assertEquals("dans 2 j 3 h", untilText(wed8, wed8.plusHours(51)))
    }

    @Test fun daysTextNamesCommonSets() {
        assertEquals("Une fois", daysText(emptySet()))
        assertEquals("En semaine", daysText(setOf(1, 2, 3, 4, 5)))
        assertEquals("Le week-end", daysText(setOf(6, 7)))
        assertEquals("Tous les jours", daysText((1..7).toSet()))
        assertEquals("Lun, Mer", daysText(setOf(3, 1)))
    }
}
