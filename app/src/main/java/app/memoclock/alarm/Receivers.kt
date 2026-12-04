package app.memoclock.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import app.memoclock.ring.RingingService
import app.memoclock.state.ClockStore

/** AlarmManager calls this when an alarm or a timer is due: start ringing. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Scheduler.ACTION_FIRE) return
        ClockStore.init(context)
        app.memoclock.wu.WuJournal.info(context, "Réveil ou minuteur : ça sonne")
        val service = Intent(context, RingingService::class.java)
            .setAction(RingingService.ACTION_RING)
            .putExtras(intent)
        // Allowed from the background: an exact alarm just fired.
        ContextCompat.startForegroundService(context, service)
    }
}

/**
 * Re-arms everything when what AlarmManager held may be gone or wrong:
 * reboot (even before the first unlock), app update, clock or zone change.
 */
class RearmReceiver : BroadcastReceiver() {
    private val actions = setOf(
        Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
        Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
    )

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in actions) return
        ClockStore.init(context)
        Scheduler.syncAll(context, ClockStore.state.value)
        app.memoclock.wu.WuJournal.info(context, "Réveils réarmés (" + intent.action.orEmpty().substringAfterLast('.') + ")")
    }
}
