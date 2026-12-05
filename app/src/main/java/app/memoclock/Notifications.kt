package app.memoclock

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import app.memoclock.alarm.Kind
import app.memoclock.ring.RingInfo
import app.memoclock.ring.Ringing
import app.memoclock.ring.RingingActivity
import app.memoclock.ring.RingingService
import app.memoclock.timer.CountdownTimer
import app.memoclock.timer.durationName

object Notifications {
    private const val CH_RINGING = "ringing"
    // Discreet on Android's side: WuOS's panel shows the timers running. (A new name: Android keeps a channel's importance.)
    private const val CH_TIMERS = "timers_wuos"
    private const val CH_MISSED = "missed"
    const val RINGING_ID = 1
    private const val TIMERS_ID = 2
    private const val MISSED_ID_BASE = 1000

    /** Channels (idempotent). Ringing has no sound of its own: the service plays it. */
    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.deleteNotificationChannel("timers")
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CH_RINGING, "Alarmes et minuteurs qui sonnent", NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(null, null)
                    enableVibration(false)
                    setBypassDnd(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
                NotificationChannel(CH_TIMERS, "Minuteurs en cours", NotificationManager.IMPORTANCE_MIN).apply {
                    setShowBadge(false)
                    lockscreenVisibility = Notification.VISIBILITY_SECRET
                },
                NotificationChannel(CH_MISSED, "Alarmes manquées", NotificationManager.IMPORTANCE_DEFAULT),
            ),
        )
    }

    private fun openApp(context: Context, requestCode: Int = 0): PendingIntent = PendingIntent.getActivity(
        context, requestCode, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun action(context: Context, action: String, info: RingInfo, code: Int): PendingIntent = PendingIntent.getService(
        context, code, RingingService.intent(context, action, info.kind, info.id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** The ringing notification: full screen over the lock screen, with its actions. */
    fun ringing(context: Context, info: RingInfo): Notification {
        val fullScreen = PendingIntent.getActivity(
            context, 1, Intent(context, RingingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val b = NotificationCompat.Builder(context, CH_RINGING)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle("${info.title} · ${info.subtitle}")
            .setContentText(if (info.kind == Kind.ALARM) "C'est l'heure !" else "Le minuteur est terminé")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreen, true)
            .setContentIntent(fullScreen)
        if (info.kind == Kind.ALARM) {
            b.addAction(0, "Répéter 10 min", action(context, RingingService.ACTION_SNOOZE, info, 11))
        } else {
            b.addAction(0, "+1 min", action(context, RingingService.ACTION_ADD_MINUTE, info, 12))
        }
        b.addAction(0, "Arrêter", action(context, RingingService.ACTION_DISMISS, info, 13))
        return b.build()
    }

    /** Briefly shown when a deleted alarm fires (the service must go foreground once). */
    fun placeholder(context: Context): Notification = NotificationCompat.Builder(context, CH_TIMERS)
        .setSmallIcon(R.drawable.ic_notif)
        .setContentTitle("MemoClock")
        .build()

    /** "Alarme manquée": it rang for [Ringing.TIMEOUT_MS] without an answer. */
    fun missed(context: Context, info: RingInfo) {
        val what = if (info.kind == Kind.ALARM) "Alarme manquée" else "Minuteur terminé"
        val n = NotificationCompat.Builder(context, CH_MISSED)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle("$what · ${info.title}")
            .setContentText("${info.subtitle} — a sonné ${Ringing.TIMEOUT_MS / 60_000} min sans réponse")
            .setContentIntent(openApp(context, 3))
            .setAutoCancel(true)
            .build()
        post(context, MISSED_ID_BASE + info.id, n)
    }

    /** A quiet ongoing notification counting down the soonest running timer. */
    fun showRunningTimers(context: Context, running: List<CountdownTimer>) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val next = running.minByOrNull { it.endAt!! }
        if (next == null) {
            nm.cancel(TIMERS_ID)
            return
        }
        val n = NotificationCompat.Builder(context, CH_TIMERS)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(next.label.ifBlank { "Minuteur · ${durationName(next.durationMs)}" })
            .setContentText(if (running.size > 1) "${running.size} minuteurs en cours" else "En cours")
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setWhen(next.endAt!!)
            .setShowWhen(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openApp(context, 4))
            .build()
        post(context, TIMERS_ID, n)
    }

    private fun post(context: Context, id: Int, n: Notification) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.areNotificationsEnabled()) nm.notify(id, n)
    }
}
