package app.memoclock.ring

import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.memoclock.R
import app.memoclock.alarm.Kind
import app.memoclock.state.ClockStore
import app.memoclock.ui.AppBackground
import app.memoclock.ui.Fonts
import app.memoclock.ui.Icons
import app.memoclock.ui.MemoClockTheme
import app.memoclock.ui.MemoTheme
import app.memoclock.ui.PillButton

/**
 * Full screen while an alarm or a timer rings, over the lock screen
 * (showWhenLocked / turnScreenOn in the manifest). It closes itself as soon
 * as nothing rings any more, whichever way it was stopped.
 */
class RingingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Android 8.0 predates the manifest's showWhenLocked / turnScreenOn.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        // On while it rings: the screen then goes off only by the power button, which stops it (Presses).
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        ClockStore.init(this)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = pressed()
        })
        setContent {
            val info by Ringing.current.collectAsStateWithLifecycle()
            val state by ClockStore.state.collectAsStateWithLifecycle()
            LaunchedEffect(info) { if (info == null) finish() }
            val current = info ?: return@setContent
            MemoClockTheme(state.theme, state.followWuos) {
                RingingScreen(
                    info = current,
                    theme = state.theme,
                    onStop = { sendRingAction(RingingService.ACTION_DISMISS, current) },
                    onSecondary = {
                        sendRingAction(if (current.kind == Kind.ALARM) RingingService.ACTION_SNOOZE else RingingService.ACTION_ADD_MINUTE, current)
                    },
                )
            }
        }
    }

    private var openedAt = 0L

    /** A button of the phone: as « Arrêter ». */
    private fun pressed() {
        val info = Ringing.current.value ?: return
        if (Presses.counts(SystemClock.elapsedRealtime() - openedAt)) sendRingAction(RingingService.ACTION_DISMISS, info)
    }

    override fun onStart() {
        super.onStart()
        openedAt = SystemClock.elapsedRealtime()
    }

    override fun onResume() {
        super.onResume()
        Presses.shown()
    }

    override fun onPause() {
        Presses.hidden()
        super.onPause()
    }

    /** Accueil or the recent apps (not a call, nor the screen going off). */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        pressed()
    }

    /** Volume, camera, a headset's button… Retour has its own way (above), and a keyboard still moves on the screen. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode in SCREEN_KEYS || KeyEvent.isModifierKey(event.keyCode)) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) pressed()
        return true
    }

    private companion object {
        val SCREEN_KEYS = setOf(
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER,
        )
    }
}

@Composable
private fun RingingScreen(info: RingInfo, theme: String, onStop: () -> Unit, onSecondary: () -> Unit) {
    val c = MemoTheme.colors
    // The cat bobs a little: it just woke up.
    val t by rememberInfiniteTransition(label = "wake").animateFloat(
        0f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "bob",
    )
    AppBackground {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(24.dp))
                // A time ("07:00") is shown huge; a phrase ("Temps écoulé") smaller, on one line.
                Text(
                    info.title, color = c.text, fontFamily = Fonts.grotesk, fontWeight = FontWeight.Bold,
                    fontSize = if (info.title.length <= 5) 84.sp else 44.sp, textAlign = TextAlign.Center,
                )
                Text(info.subtitle, color = c.primary, fontFamily = Fonts.script, fontSize = 36.sp, textAlign = TextAlign.Center)
            }
            Image(
                painterResource(if (theme == "scrapbook") R.drawable.cat_awake_paper else R.drawable.cat_awake_neo),
                contentDescription = "Un chat tout juste réveillé",
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationY = -10f * t
                        rotationZ = (t - 0.5f) * 2.4f
                    },
            )
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton(
                    if (info.kind == Kind.ALARM) "Répéter dans 10 min" else "+1 min",
                    onClick = onSecondary, primary = false, modifier = Modifier.fillMaxWidth().height(60.dp),
                )
                PillButton("Arrêter", onClick = onStop, icon = Icons.x, modifier = Modifier.fillMaxWidth().height(64.dp))
                Text(
                    "ou n'importe quel bouton du téléphone", color = c.muted, fontFamily = Fonts.body, fontSize = 14.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
