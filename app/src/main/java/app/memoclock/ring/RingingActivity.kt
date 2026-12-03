package app.memoclock.ring

import android.os.Build
import android.os.Bundle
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
        ClockStore.init(this)
        // Back must not silently dismiss an alarm: it only hides this screen.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = moveTaskToBack(true).let { }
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
            }
        }
    }
}
