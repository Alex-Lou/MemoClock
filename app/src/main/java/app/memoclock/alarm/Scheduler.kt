package app.memoclock.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import app.memoclock.MainActivity
import app.memoclock.Notifications
import app.memoclock.state.ClockState
import app.memoclock.timer.CountdownTimer
import java.time.ZonedDateTime

/** What rings: an alarm or a countdown timer. */
enum class Kind { ALARM, TIMER }

/**
 * Keeps AlarmManager in step with the state. Everything is armed with
 * setAlarmClock: the alarm-clock API, exact to the second, never deferred by
 * Doze or battery saving, and shown by the system as the next alarm.
 */
object Scheduler {
    private const val TAG = "Scheduler"
    const val ACTION_FIRE = "app.memoclock.FIRE"
    const val EXTRA_KIND = "kind"
    const val EXTRA_ID = "id"

    /** Re-arm after [old] → [new]: cancel what went away, (re)arm what is on. */
    fun sync(context: Context, old: ClockState, new: ClockState) {
        val am = context.getSystemService(AlarmManager::class.java)

        val armedAlarms = new.alarms.filter { it.enabled }.map { it.id }.toSet()
        for (a in old.alarms) if (a.id !in armedAlarms) am.cancel(fireIntent(context, Kind.ALARM, a.id))
        for (a in new.alarms) if (a.enabled) {
            val at = nextTrigger(a, ZonedDateTime.now()).toInstant().toEpochMilli()
            arm(context, am, Kind.ALARM, a.id, at)
        }

        val armedTimers = new.timers.filter { it.running }.map { it.id }.toSet()
        for (t in old.timers) if (t.id !in armedTimers) am.cancel(fireIntent(context, Kind.TIMER, t.id))
        for (t in new.timers) t.endAt?.let { arm(context, am, Kind.TIMER, t.id, it) }

        Notifications.showRunningTimers(context, new.timers.filter(CountdownTimer::running))
    }

    /** Everything from scratch: after a reboot, a clock or time-zone change, an update. */
    fun syncAll(context: Context, state: ClockState) = sync(context, ClockState(), state)

    private fun arm(context: Context, am: AlarmManager, kind: Kind, id: Int, at: Long) {
        // Something already overdue (phone was off) rings right away.
        val triggerAt = maxOf(at, System.currentTimeMillis() + 1000)
        val show = PendingIntent.getActivity(
            context, id, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                Log.e(TAG, "exact alarms not allowed: cannot arm $kind $id")
                return
            }
            am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, show), fireIntent(context, kind, id))
        } catch (e: SecurityException) {
            Log.e(TAG, "could not arm $kind $id", e)
        }
    }

    /** One distinct PendingIntent per alarm/timer (the data URI makes it unique). */
    fun fireIntent(context: Context, kind: Kind, id: Int): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java)
            .setAction(ACTION_FIRE)
            .setData(Uri.parse("memoclock://${kind.name.lowercase()}/$id"))
            .putExtra(EXTRA_KIND, kind.name)
            .putExtra(EXTRA_ID, id)
        return PendingIntent.getBroadcast(
            context, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    /** Can this phone ring us exactly? (false only if the user revoked it on Android 12.) */
    fun canRingExactly(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
}
