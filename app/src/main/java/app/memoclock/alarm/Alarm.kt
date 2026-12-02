package app.memoclock.alarm

import app.memoclock.sound.Sounds
import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * An alarm. [days] uses ISO numbers (1 = Monday … 7 = Sunday); empty means
 * "once": it rings at the next occurrence of its time, then turns itself off.
 */
@Serializable
data class Alarm(
    val id: Int,
    val hour: Int,
    val minute: Int,
    val label: String = "",
    val days: Set<Int> = emptySet(),
    val enabled: Boolean = true,
    val sound: String = Sounds.DEFAULT,
    val vibrate: Boolean = true,
    /** Start quietly and rise to full volume over about 30 seconds. */
    val gentle: Boolean = true,
    /** Set while snoozed: the epoch millis it rings again. */
    val snoozedUntil: Long? = null,
) {
    init {
        require(hour in 0..23 && minute in 0..59) { "bad time $hour:$minute" }
        require(days.all { it in 1..7 }) { "bad days $days" }
    }

    val repeats: Boolean get() = days.isNotEmpty()
}

/**
 * When [alarm] rings next, strictly after [now] (in now's time zone).
 *
 * A snooze wins while it is in the future. Otherwise: today at its time if
 * still ahead, else the next allowed day. On a daylight-saving gap the time
 * moves forward to the first valid instant, on an overlap it takes the
 * earlier one (ZonedDateTime's rules), so it never silently skips a day.
 */
fun nextTrigger(alarm: Alarm, now: ZonedDateTime): ZonedDateTime {
    alarm.snoozedUntil?.let { until ->
        if (until > now.toInstant().toEpochMilli()) {
            return ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(until), now.zone)
        }
    }
    val time = LocalTime.of(alarm.hour, alarm.minute)
    val today = now.toLocalDate()
    for (offset in 0L..7L) {
        val date = today.plusDays(offset)
        if (alarm.repeats && date.dayOfWeek.value !in alarm.days) continue
        val candidate = ZonedDateTime.of(date, time, now.zone)
        if (candidate.isAfter(now)) return candidate
    }
    error("unreachable: a week always holds the next occurrence")
}

/** "dans 7 h 32 min", "dans 12 min", "dans moins d'une minute". */
fun untilText(from: ZonedDateTime, to: ZonedDateTime): String {
    val minutes = java.time.Duration.between(from, to).toMinutes()
    val d = minutes / (60 * 24)
    val h = (minutes / 60) % 24
    val m = minutes % 60
    return when {
        minutes < 1 -> "dans moins d'une minute"
        d > 0 -> "dans $d j ${h} h"
        h > 0 -> "dans $h h ${m.toString().padStart(2, '0')}"
        else -> "dans $m min"
    }
}

/** Short French labels for the repeat days, Monday first. */
val DAY_LETTERS = listOf("L", "M", "M", "J", "V", "S", "D")

/** "Tous les jours", "En semaine", "Le week-end", "Lun, Mer, Ven", or "Une fois". */
fun daysText(days: Set<Int>): String = when {
    days.isEmpty() -> "Une fois"
    days.size == 7 -> "Tous les jours"
    days == setOf(1, 2, 3, 4, 5) -> "En semaine"
    days == setOf(6, 7) -> "Le week-end"
    else -> days.sorted().joinToString(", ") {
        DayOfWeek.of(it).getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.FRENCH)
            .replaceFirstChar(Char::uppercase).trimEnd('.')
    }
}
