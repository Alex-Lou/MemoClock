package app.memoclock.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.memoclock.state.ClockState
import app.memoclock.state.ClockStore
import app.memoclock.timer.Stopwatch
import app.memoclock.timer.formatStopwatch

@Composable
fun StopwatchScreen(state: ClockState) {
    val c = MemoTheme.colors
    val sw = state.stopwatch
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    // Redraw every frame while running (smooth hundredths), else once.
    LaunchedEffect(sw.running) {
        now = SystemClock.elapsedRealtime()
        while (sw.running) withFrameMillis { now = SystemClock.elapsedRealtime() }
    }
    val elapsed = sw.elapsed(now)
    fun set(f: (Stopwatch) -> Stopwatch) = ClockStore.update { it.copy(stopwatch = f(it.stopwatch)) }

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Header("Chrono", state.theme)
        Spacer(Modifier.height(8.dp))
        // The ring turns once a minute, like a seconds hand.
        ProgressRing(
            progress = 1f - (elapsed % 60_000) / 60_000f,
            modifier = Modifier.padding(horizontal = 48.dp).widthIn(max = 300.dp).fillMaxWidth().aspectRatio(1f),
            stroke = 12.dp,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(formatStopwatch(elapsed), color = c.text, fontFamily = Fonts.grotesk, fontWeight = FontWeight.Bold, fontSize = if (elapsed >= 3_600_000) 34.sp else 44.sp)
                if (sw.laps.isNotEmpty()) {
                    val currentLap = elapsed - sw.laps.last()
                    Text("Tour ${sw.laps.size + 1} · ${formatStopwatch(currentLap)}", color = c.muted, fontFamily = Fonts.body, fontSize = 14.sp)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            RoundButton(
                if (sw.running) Icons.flag else Icons.reset,
                if (sw.running) "Tour" else "Remettre à zéro",
                { if (sw.running) set { it.lap(SystemClock.elapsedRealtime()) } else set { Stopwatch() } },
                size = 60.dp,
            )
            CatFab(
                onClick = { set { if (it.running) it.pause(SystemClock.elapsedRealtime()) else it.start(SystemClock.elapsedRealtime()) } },
                contentDescription = if (sw.running) "Pause" else "Démarrer",
                size = 96.dp,
                icon = if (sw.running) Icons.pause else Icons.play,
            )
            // Keeps the play button centred.
            Spacer(Modifier.size(60.dp))
        }
        Spacer(Modifier.height(12.dp))

        val durations = sw.lapDurations()
        val best = durations.minOrNull()
        val worst = durations.maxOrNull()
        LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            itemsIndexed(durations.reversed()) { i, d ->
                val n = durations.size - i
                val color = when {
                    durations.size < 2 -> c.text
                    d == best -> c.accent
                    d == worst -> c.danger
                    else -> c.text
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 8.dp)) {
                    Text("Tour $n", color = c.muted, fontFamily = Fonts.body, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text(formatStopwatch(d), color = color, fontFamily = Fonts.grotesk, fontWeight = FontWeight.Medium, fontSize = 16.sp)
                    Text(formatStopwatch(sw.laps[n - 1]), color = c.muted, fontFamily = Fonts.grotesk, fontSize = 14.sp, modifier = Modifier.padding(start = 20.dp))
                }
            }
        }
    }
}
