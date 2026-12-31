package app.memoclock.ring

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import app.memoclock.Notifications
import app.memoclock.alarm.Kind
import app.memoclock.alarm.Scheduler
import app.memoclock.sound.Sounds
import app.memoclock.state.ClockStore
import app.memoclock.timer.durationName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** What is ringing now, shown by [RingingActivity] and the notification. */
data class RingInfo(val kind: Kind, val id: Int, val title: String, val subtitle: String)

object Ringing {
    private val _current = MutableStateFlow<RingInfo?>(null)
    val current: StateFlow<RingInfo?> = _current.asStateFlow()
    internal fun set(info: RingInfo?) { _current.value = info }

    const val SNOOZE_MS = 10 * 60_000L
    const val TIMEOUT_MS = 10 * 60_000L
    const val RAMP_MS = 30_000L
}

/**
 * Rings: sound on the alarm stream (looping, optionally rising), vibration,
 * a full-screen notification over the lock screen. A foreground service so
 * Android keeps it alive until it is stopped, snoozed, or times out.
 */
class RingingService : Service() {
    companion object {
        private const val TAG = "RingingService"
        const val ACTION_RING = "app.memoclock.RING"
        const val ACTION_DISMISS = "app.memoclock.DISMISS"
        const val ACTION_SNOOZE = "app.memoclock.SNOOZE"
        const val ACTION_ADD_MINUTE = "app.memoclock.ADD_MINUTE"

        fun intent(context: Context, action: String, kind: Kind, id: Int): Intent =
            Intent(context, RingingService::class.java)
                .setAction(action)
                .putExtra(Scheduler.EXTRA_KIND, kind.name)
                .putExtra(Scheduler.EXTRA_ID, id)
    }

    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var ringing: RingInfo? = null
    private var buttons: AnyButton? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ClockStore.init(this)
        val kind = intent?.getStringExtra(Scheduler.EXTRA_KIND)?.let { runCatching { Kind.valueOf(it) }.getOrNull() }
        val id = intent?.getIntExtra(Scheduler.EXTRA_ID, -1) ?: -1
        if (kind == null || id < 0) return finish()

        when (intent?.action) {
            ACTION_RING -> ring(kind, id)
            ACTION_DISMISS -> {
                if (kind == Kind.TIMER) ClockStore.removeTimer(id)
                return finish()
            }
            ACTION_SNOOZE -> {
                ClockStore.alarm(id)?.let {
                    ClockStore.upsertAlarm(it.copy(enabled = true, snoozedUntil = System.currentTimeMillis() + Ringing.SNOOZE_MS))
                }
                return finish()
            }
            ACTION_ADD_MINUTE -> {
                ClockStore.timer(id)?.let {
                    ClockStore.upsertTimer(it.copy(durationMs = 60_000, remainingMs = 60_000, endAt = null).start(System.currentTimeMillis()))
                }
                return finish()
            }
            else -> return finish()
        }
        return START_NOT_STICKY
    }

    private fun ring(kind: Kind, id: Int) {
        val info: RingInfo
        val sound: String
        val vibrate: Boolean
        val gentle: Boolean
        when (kind) {
            Kind.ALARM -> {
                val alarm = ClockStore.alarm(id) ?: run { abandon(); return }
                // Arm the next time now: a repeating alarm moves to its next day,
                // a one-time alarm turns off. The snooze, if any, is used up.
                ClockStore.upsertAlarm(alarm.copy(enabled = alarm.repeats, snoozedUntil = null))
                info = RingInfo(
                    kind, id,
                    title = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")),
                    subtitle = alarm.label.ifBlank { "Réveil" },
                )
                sound = alarm.sound; vibrate = alarm.vibrate; gentle = alarm.gentle
            }
            Kind.TIMER -> {
                val timer = ClockStore.timer(id) ?: run { abandon(); return }
                ClockStore.upsertTimer(timer.copy(endAt = null, remainingMs = 0))
                info = RingInfo(kind, id, title = "Temps écoulé", subtitle = timer.label.ifBlank { durationName(timer.durationMs) })
                sound = Sounds.TIMER; vibrate = true; gentle = false
            }
        }
        // Something already ringing is ended by the newer one (its alarm is already re-armed).
        if (ringing != null) stopSound()
        ringing = info
        Ringing.set(info)

        val notification = Notifications.ringing(this, info)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(Notifications.RINGING_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(Notifications.RINGING_ID, notification)
        }

        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "memoclock:ringing")
            .apply { acquire(Ringing.TIMEOUT_MS + 30_000) }

        startSound(sound, gentle)
        if (vibrate) startVibration()
        // Any button of the phone: as « Arrêter ».
        buttons = AnyButton(this) {
            if (info.kind == Kind.TIMER) ClockStore.removeTimer(info.id)
            finish()
        }.also { it.start() }
        handler.postDelayed(::timeout, Ringing.TIMEOUT_MS)
    }

    private fun startSound(sound: String, gentle: Boolean) {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        // The chosen sound, else our default, else the phone's: an alarm never stays silent.
        val candidates = listOfNotNull(
            Sounds.uri(this, sound),
            Sounds.uri(this, Sounds.DEFAULT),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
        )
        for (uri in candidates) {
            val p = MediaPlayer()
            try {
                p.setAudioAttributes(attrs)
                p.setDataSource(this, uri)
                p.isLooping = true
                p.prepare()
                p.setVolume(if (gentle) 0.08f else 1f, if (gentle) 0.08f else 1f)
                p.start()
                player = p
                if (gentle) rampVolume(System.currentTimeMillis())
                return
            } catch (e: Exception) {
                Log.w(TAG, "cannot play $uri", e)
                p.release()
            }
        }
        Log.e(TAG, "no playable sound")
    }

    /** From quiet to full over RAMP_MS, a step every half second. */
    private fun rampVolume(startedAt: Long) {
        val p = player ?: return
        val t = ((System.currentTimeMillis() - startedAt).toFloat() / Ringing.RAMP_MS).coerceIn(0f, 1f)
        val v = 0.08f + (1f - 0.08f) * t * t // eased: soft at first
        runCatching { p.setVolume(v, v) }
        if (t < 1f) handler.postDelayed({ rampVolume(startedAt) }, 500)
    }

    private fun startVibration() {
        val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION") getSystemService(Vibrator::class.java)
        }
        vibrator = v
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
        @Suppress("DEPRECATION")
        v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 900), 0), attrs)
    }

    /**
     * The alarm or timer was deleted after it was armed. A service started
     * with startForegroundService must still go foreground before stopping,
     * or Android kills the app.
     */
    private fun abandon() {
        if (ringing != null) return // keep ringing what already rings
        startForeground(Notifications.RINGING_ID, Notifications.placeholder(this))
        finish()
    }

    /** Nobody answered: stop, and leave a notification saying so. */
    private fun timeout() {
        ringing?.let { info ->
            if (info.kind == Kind.TIMER) ClockStore.removeTimer(info.id)
            Notifications.missed(this, info)
        }
        finish()
    }

    private fun stopSound() {
        handler.removeCallbacksAndMessages(null)
        buttons?.stop()
        buttons = null
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        vibrator?.cancel()
        vibrator = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    private fun finish(): Int {
        stopSound()
        ringing = null
        Ringing.set(null)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopSound()
        Ringing.set(null)
        super.onDestroy()
    }
}

/** Helper for UI and notification actions. */
fun Context.sendRingAction(action: String, info: RingInfo) {
    startService(RingingService.intent(this, action, info.kind, info.id))
}
