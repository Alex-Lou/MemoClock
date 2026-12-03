package app.memoclock.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.memoclock.R
import app.memoclock.alarm.Alarm
import app.memoclock.alarm.daysText
import app.memoclock.alarm.nextTrigger
import app.memoclock.alarm.untilText
import app.memoclock.ring.Ringing
import app.memoclock.state.ClockState
import app.memoclock.state.ClockStore
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun AlarmsScreen(state: ClockState) {
    val toast = rememberToast()
    // null: closed; an alarm: editing it (new or existing).
    var editing by remember { mutableStateOf<Pair<Alarm, Boolean>?>(null) }
    // Refresh "dans …" texts every 30 s, and every second while a snooze counts down.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val snoozing = state.alarms.any { (it.snoozedUntil ?: 0L) > now }
    LaunchedEffect(snoozing) { while (true) { delay(if (snoozing) 1_000 else 30_000); now = System.currentTimeMillis() } }

    val alarms = state.alarms.sortedWith(compareBy({ it.hour }, { it.minute }))
    val zNow = ZonedDateTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.systemDefault())

    fun announce(alarm: Alarm) {
        if (alarm.enabled) toast.show("Sonne ${untilText(ZonedDateTime.now(), nextTrigger(alarm, ZonedDateTime.now()))}")
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 140.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Header("Alarmes", state.theme) }
            item { UpdatePill() }
            item { HealthBanners(hasAlarms = alarms.any { it.enabled }) }
            item { NextAlarmLine(alarms, zNow) }

            if (alarms.isEmpty()) {
                item { EmptyAlarms(state.theme) }
            }
            items(alarms, key = { it.id }) { alarm ->
                AlarmCard(
                    alarm = alarm,
                    now = zNow,
                    onToggle = { on ->
                        val updated = alarm.copy(enabled = on, snoozedUntil = null)
                        ClockStore.upsertAlarm(updated)
                        announce(updated)
                    },
                    onOpen = { editing = alarm to false },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            MemoToast(toast, Modifier.padding(bottom = 8.dp, start = 16.dp, end = 16.dp))
            Row(Modifier.fillMaxWidth().padding(end = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.End) {
                CatFab(onClick = { editing = Alarm(id = 0, hour = 7, minute = 0) to true }, contentDescription = "Nouvelle alarme")
            }
        }
    }

    editing?.let { (alarm, isNew) ->
        AlarmEditor(
            initial = alarm,
            isNew = isNew,
            onDismiss = { editing = null },
            onSave = { edited ->
                val saved = if (isNew) edited.copy(id = ClockStore.takeId()) else edited
                ClockStore.upsertAlarm(saved.copy(enabled = true, snoozedUntil = null))
                editing = null
                announce(saved.copy(enabled = true, snoozedUntil = null))
            },
            onDelete = {
                ClockStore.removeAlarm(alarm.id)
                editing = null
                toast.show("Alarme supprimée", "Annuler" to { ClockStore.upsertAlarm(alarm) })
            },
        )
    }
}

/** "Prochaine alarme : demain à 07:00 · dans 9 h 12". */
@Composable
private fun NextAlarmLine(alarms: List<Alarm>, now: ZonedDateTime) {
    val next = alarms.filter { it.enabled }.map { nextTrigger(it, now) }.minOrNull() ?: return
    val c = MemoTheme.colors
    val day = when (next.toLocalDate()) {
        now.toLocalDate() -> "aujourd'hui"
        now.toLocalDate().plusDays(1) -> "demain"
        else -> next.format(DateTimeFormatter.ofPattern("EEEE d", Locale.FRENCH))
    }
    Text(
        "Prochaine alarme $day à ${next.format(DateTimeFormatter.ofPattern("HH:mm"))} · ${untilText(now, next)}",
        color = c.muted,
        fontFamily = Fonts.body,
        fontSize = 14.sp,
        modifier = Modifier.padding(horizontal = 20.dp),
    )
}

@Composable
private fun AlarmCard(alarm: Alarm, now: ZonedDateTime, onToggle: (Boolean) -> Unit, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val c = MemoTheme.colors
    val time = "%02d:%02d".format(alarm.hour, alarm.minute)
    MemoCard(modifier.fillMaxWidth(), onClick = onOpen) {
        Row(Modifier.padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    time,
                    color = if (alarm.enabled) c.text else c.muted,
                    fontFamily = Fonts.grotesk,
                    fontWeight = FontWeight.Bold,
                    fontSize = 46.sp,
                    modifier = Modifier.semantics { contentDescription = "Alarme à $time" },
                )
                val sub = buildList {
                    if (alarm.label.isNotBlank()) add(alarm.label)
                    add(daysText(alarm.days))
                }.joinToString(" · ")
                Text(sub, color = c.muted, fontFamily = Fonts.body, fontSize = 14.sp)
                val snooze = alarm.snoozedUntil?.takeIf { it > now.toInstant().toEpochMilli() }
                if (snooze != null) {
                    val at = ZonedDateTime.ofInstant(Instant.ofEpochMilli(snooze), now.zone).format(DateTimeFormatter.ofPattern("HH:mm"))
                    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        SnoozeRing(left = snooze - now.toInstant().toEpochMilli())
                        Text(
                            "Répétée, sonne à $at",
                            color = c.primary, fontFamily = Fonts.body, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
            Switch(
                checked = alarm.enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = c.onPrimary, checkedTrackColor = c.primary,
                    uncheckedThumbColor = c.muted, uncheckedTrackColor = c.surface2, uncheckedBorderColor = c.border,
                ),
                modifier = Modifier.semantics { contentDescription = if (alarm.enabled) "Désactiver l'alarme de $time" else "Activer l'alarme de $time" },
            )
        }
    }
}

/** The snooze's time left: a ring that empties over the 10 minutes, the minutes left inside. */
@Composable
private fun SnoozeRing(left: Long) {
    val c = MemoTheme.colors
    val part = (left.toFloat() / Ringing.SNOOZE_MS).coerceIn(0f, 1f)
    val minutes = ((left + 59_999) / 60_000).coerceAtLeast(1)
    Box(
        Modifier.size(30.dp).semantics { contentDescription = "Encore $minutes min" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            val inset = stroke.width / 2
            val arc = Size(size.width - stroke.width, size.height - stroke.width)
            drawArc(c.border, 0f, 360f, false, Offset(inset, inset), arc, style = stroke)
            drawArc(c.primary, -90f, 360f * part, false, Offset(inset, inset), arc, style = stroke)
        }
        Text("$minutes", color = c.primary, fontFamily = Fonts.grotesk, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}

@Composable
private fun EmptyAlarms(theme: String) {
    val c = MemoTheme.colors
    Column(Modifier.fillMaxWidth().padding(top = 24.dp, start = 24.dp, end = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(
            painterResource(if (theme == "scrapbook") R.drawable.cat_sleep_paper else R.drawable.cat_sleep_neo),
            contentDescription = "Un chat endormi",
            modifier = Modifier.widthIn(max = 300.dp).fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        Text("Pas encore d'alarme…", color = c.primary, fontFamily = Fonts.script, fontSize = 34.sp)
        Text("Touche le + pour en créer une.", color = c.muted, fontFamily = Fonts.body, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
    }
}
