package app.memoclock.ring

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.MediaMetadata
import android.media.VolumeProvider
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log

/**
 * Any button of the phone stops what rings, wherever one is: on the ringing
 * screen (volume, Retour, Accueil, allumage…), in another app, screen locked.
 * Only real presses count: an alarm must never go quiet by itself.
 */
object Presses {
    /** A press this soon was meant for something else (the volume being changed as it starts to ring). */
    const val TOO_SOON_MS = 800L
    /** The ringing screen leaves the front just before Android says the screen went off. */
    const val JUST_LEFT_MS = 1_500L

    fun counts(rangForMs: Long): Boolean = rangForMs >= TOO_SOON_MS

    /**
     * The screen went off: the power button, only if the ringing screen was in
     * front. It keeps the screen on, so nothing else turns it off there;
     * anywhere else it may be the phone's own sleep, with nobody awake.
     */
    fun isPower(rangForMs: Long, front: Boolean, leftMsAgo: Long?): Boolean =
        counts(rangForMs) && (front || (leftMsAgo != null && leftMsAgo in 0..JUST_LEFT_MS))

    // The ringing screen's place, told by RingingActivity.
    private var front = false
    private var leftAt: Long? = null

    fun shown() { front = true; leftAt = null }
    fun hidden() { front = false; leftAt = SystemClock.elapsedRealtime() }
    internal fun power(rangForMs: Long) = isPower(rangForMs, front, leftAt?.let { SystemClock.elapsedRealtime() - it })
}

/**
 * The buttons Android does not give to a screen: the volume keys (and a
 * headset's), through a media session whose volume is ours while it rings,
 * so also in another app or with the screen locked; and the power button.
 */
class AnyButton(private val context: Context, private val onPress: () -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private val startedAt = SystemClock.elapsedRealtime()
    private var session: MediaSession? = null
    private var done = false

    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF && Presses.power(rangFor())) press()
        }
    }

    private fun rangFor() = SystemClock.elapsedRealtime() - startedAt

    private fun press() {
        if (done || !Presses.counts(rangFor())) return
        done = true
        onPress()
    }

    fun start() {
        runCatching { context.registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF)) }
            .onFailure { Log.w(TAG, "no power button", it) }
        // Never at the cost of the ringing: without a session, the screen and its buttons still stop it.
        runCatching {
            session = MediaSession(context, "MemoClock").apply {
                setPlaybackToRemote(object : VolumeProvider(VOLUME_CONTROL_RELATIVE, 100, 50) {
                    // Android also calls with 0, when the key is let go.
                    override fun onAdjustVolume(direction: Int) { if (direction != 0) handler.post { press() } }
                })
                setCallback(object : MediaSession.Callback() {
                    override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean { press(); return true }
                    override fun onPlay() = press()
                    override fun onPause() = press()
                    override fun onStop() = press()
                }, handler)
                setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, "MemoClock").build())
                setPlaybackState(
                    PlaybackState.Builder()
                        .setActions(PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_STOP)
                        .setState(PlaybackState.STATE_PLAYING, 0, 1f).build(),
                )
                isActive = true
            }
        }.onFailure { Log.w(TAG, "no volume buttons", it) }
    }

    fun stop() {
        done = true
        runCatching { context.unregisterReceiver(screenOff) }
        session?.let { s -> runCatching { s.isActive = false; s.release() } }
        session = null
    }

    private companion object { const val TAG = "AnyButton" }
}
