package app.memoclock

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.memoclock.ring.Ringing
import app.memoclock.ring.RingingActivity
import app.memoclock.state.ClockStore
import app.memoclock.ui.AlarmsScreen
import app.memoclock.ui.AppBackground
import app.memoclock.ui.ClockScreen
import app.memoclock.ui.Icons
import app.memoclock.ui.MemoClockTheme
import app.memoclock.ui.StopwatchScreen
import app.memoclock.ui.Tab
import app.memoclock.ui.TabBar
import app.memoclock.ui.TimerScreen
import app.memoclock.wu.WuLook

class MainActivity : ComponentActivity() {
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    /**
     * If something rings while the app is opened (e.g. notifications are off,
     * so the full-screen alarm could not show), bring up the ringing screen:
     * there must always be a way to stop it.
     */
    override fun onResume() {
        super.onResume()
        WuLook.refresh(this)
        if (Ringing.current.value != null) {
            startActivity(Intent(this, RingingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Without notifications an alarm cannot show its ringing screen: ask once at start.
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            val state by ClockStore.state.collectAsStateWithLifecycle()
            var tab by rememberSaveable { mutableIntStateOf(0) }
            MemoClockTheme(state.theme, state.followWuos) {
                AppBackground {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f).statusBarsPadding()) {
                            when (tab) {
                                0 -> AlarmsScreen(state)
                                1 -> ClockScreen(state)
                                2 -> TimerScreen(state)
                                else -> StopwatchScreen(state)
                            }
                        }
                        TabBar(
                            listOf(Tab("Alarmes", Icons.alarm), Tab("Horloge", Icons.clock), Tab("Minuteur", Icons.timer), Tab("Chrono", Icons.stopwatch)),
                            tab,
                        ) { tab = it }
                    }
                }
            }
        }
    }
}
