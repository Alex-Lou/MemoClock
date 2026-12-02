package app.memoclock.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.memoclock.state.ClockState
import app.memoclock.state.ClockStore
import app.memoclock.timer.CountdownTimer
import app.memoclock.timer.durationName
import app.memoclock.timer.formatCountdown
import kotlinx.coroutines.delay

private val PRESETS_MIN = listOf(1, 3, 5, 10, 15, 20, 30, 45, 60)

private fun startNew(durationMs: Long, label: String = "") {
    val id = ClockStore.takeId()
    ClockStore.upsertTimer(CountdownTimer(id, durationMs, label).start(System.currentTimeMillis()))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimerScreen(state: ClockState) {
    val c = MemoTheme.colors
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val anyRunning = state.timers.any { it.running }
    LaunchedEffect(anyRunning) {
        while (anyRunning) { now = System.currentTimeMillis(); delay(200) }
        now = System.currentTimeMillis()
    }
    var keypad by remember { mutableStateOf(false) }
    val toast = rememberToast()

    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 140.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Header("Minuteur", state.theme) }
            items(state.timers, key = { it.id }) { t ->
                TimerCard(t, now, Modifier.padding(horizontal = 16.dp)) {
                    ClockStore.removeTimer(t.id)
                    toast.show("Minuteur supprimé", "Annuler" to { ClockStore.upsertTimer(t) })
                }
            }
            item {
                Text(
                    if (state.timers.isEmpty()) "Lance un minuteur en un tap" else "Un autre ?",
                    color = c.muted, fontFamily = Fonts.body, fontSize = 14.sp,
                    modifier = Modifier.padding(start = 20.dp, top = 8.dp),
                )
            }
            item {
                FlowRow(
                    Modifier.padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PRESETS_MIN.forEach { m ->
                        val ms = m * 60_000L
                        Chip(durationName(ms), selected = false, onClick = { startNew(ms) }, contentDescription = "Lancer un minuteur de ${durationName(ms)}")
                    }
                }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            MemoToast(toast, Modifier.padding(bottom = 8.dp, start = 16.dp, end = 16.dp))
            Row(Modifier.fillMaxWidth().padding(end = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.End) {
                CatFab(onClick = { keypad = true }, contentDescription = "Minuteur sur mesure")
            }
        }
    }

    if (keypad) DurationKeypad(onDismiss = { keypad = false }) { ms, label -> startNew(ms, label); keypad = false }
}

@Composable
private fun TimerCard(t: CountdownTimer, now: Long, modifier: Modifier, onDelete: () -> Unit) {
    val c = MemoTheme.colors
    val remaining = t.remaining(now)
    val done = remaining == 0L && !t.running
    MemoCard(modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            ProgressRing(t.progress(now), Modifier.size(84.dp), stroke = 7.dp) {
                Text(
                    if (done) "0:00" else formatCountdown(remaining),
                    color = if (t.running) c.text else c.muted,
                    fontFamily = Fonts.grotesk, fontWeight = FontWeight.Bold, fontSize = if (remaining >= 3_600_000) 14.sp else 18.sp,
                )
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(t.label.ifBlank { durationName(t.durationMs) }, color = c.text, fontFamily = Fonts.body, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text(
                    when { done -> "Terminé"; t.running -> "En cours"; else -> "En pause" },
                    color = if (done) c.primary else c.muted, fontFamily = Fonts.body, fontSize = 13.sp,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!done) {
                    RoundButton(
                        if (t.running) Icons.pause else Icons.play,
                        if (t.running) "Mettre en pause" else "Reprendre",
                        { ClockStore.upsertTimer(if (t.running) t.pause(System.currentTimeMillis()) else t.start(System.currentTimeMillis())) },
                        size = 44.dp, primary = true,
                    )
                }
                SmallTextButton("+1") { ClockStore.upsertTimer(t.extend(60_000, System.currentTimeMillis()).let { if (done) it.start(System.currentTimeMillis()) else it }) }
                RoundButton(Icons.x, "Supprimer le minuteur", onDelete, size = 44.dp)
            }
        }
    }
}

@Composable
private fun SmallTextButton(text: String, onClick: () -> Unit) {
    val c = MemoTheme.colors
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(c.surface2).clickable(role = Role.Button, onClickLabel = "Ajouter une minute", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = c.text, fontFamily = Fonts.grotesk, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
}

/** Type a duration like on a microwave: digits fill hh mm ss from the right. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DurationKeypad(onDismiss: () -> Unit, onStart: (Long, String) -> Unit) {
    val c = MemoTheme.colors
    var digits by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    val padded = digits.padStart(6, '0')
    val h = padded.substring(0, 2).toInt(); val m = padded.substring(2, 4).toInt(); val s = padded.substring(4, 6).toInt()
    val ms = ((h * 3600L) + m * 60L + s) * 1000L

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.bg2, contentColor = c.text) {
        Column(Modifier.padding(horizontal = 24.dp).navigationBarsPadding().padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom) {
                DurationPart(padded.substring(0, 2), "h", digits.length > 4)
                DurationPart(padded.substring(2, 4), "min", digits.length > 2)
                DurationPart(padded.substring(4, 6), "s", digits.isNotEmpty())
            }
            Spacer(Modifier.height(12.dp))
            val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "00", "0", "⌫")
            keys.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { k ->
                        Box(
                            Modifier
                                .weight(1f)
                                .aspectRatio(1.9f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(c.surface)
                                .clickable(role = Role.Button, onClickLabel = if (k == "⌫") "Effacer" else k) {
                                    digits = when (k) {
                                        "⌫" -> digits.dropLast(1)
                                        else -> (digits + k).trimStart('0').take(6)
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) { Text(k, color = c.text, fontFamily = Fonts.grotesk, fontWeight = FontWeight.Medium, fontSize = 24.sp) }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            OutlinedTextField(
                value = label, onValueChange = { label = it.take(30) }, label = { Text("Nom (facultatif)") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = c.primary, unfocusedBorderColor = c.border, focusedLabelColor = c.primary,
                    unfocusedLabelColor = c.muted, cursorColor = c.primary, focusedTextColor = c.text, unfocusedTextColor = c.text,
                ),
            )
            Spacer(Modifier.height(16.dp))
            PillButton("Lancer", onClick = { onStart(ms, label.trim()) }, enabled = ms > 0, icon = Icons.play, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun DurationPart(value: String, unit: String, active: Boolean) {
    val c = MemoTheme.colors
    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(horizontal = 6.dp)) {
        Text(value, color = if (active) c.text else c.muted.copy(alpha = 0.6f), fontFamily = Fonts.grotesk, fontWeight = FontWeight.Bold, fontSize = 52.sp)
        Text(unit, color = c.muted, fontFamily = Fonts.body, fontSize = 18.sp, modifier = Modifier.padding(start = 2.dp, bottom = 10.dp))
    }
}
