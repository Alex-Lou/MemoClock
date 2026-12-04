package app.memoclock.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.memoclock.alarm.Alarm
import app.memoclock.alarm.DAY_LETTERS
import app.memoclock.sound.Sounds

private val DAY_NAMES = listOf("lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditor(initial: Alarm, isNew: Boolean, onDismiss: () -> Unit, onSave: (Alarm) -> Unit, onDelete: () -> Unit) {
    val c = MemoTheme.colors
    val context = LocalContext.current
    val time = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    var label by remember { mutableStateOf(initial.label) }
    var days by remember { mutableStateOf(initial.days) }
    var sound by remember { mutableStateOf(initial.sound) }
    var vibrate by remember { mutableStateOf(initial.vibrate) }
    var gentle by remember { mutableStateOf(initial.gentle) }
    var choosingSound by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.bg2,
        contentColor = c.text,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // ✕ to leave without saving, ✓ to save: both in sight, no scrolling down.
            val save = { onSave(initial.copy(hour = time.hour, minute = time.minute, label = label.trim(), days = days, sound = sound, vibrate = vibrate, gentle = gentle)) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                HeaderButton(Icons.x, "Annuler", primary = false, onClick = onDismiss)
                Text(
                    if (isNew) "Nouvelle alarme" else "Modifier l'alarme",
                    fontFamily = MemoTheme.type.display, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = c.text,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                )
                HeaderButton(Icons.check, "Enregistrer", primary = true, onClick = save)
            }
            Spacer(Modifier.height(12.dp))
            TimePicker(
                state = time,
                colors = TimePickerDefaults.colors(
                    clockDialColor = c.surface,
                    clockDialSelectedContentColor = c.onPrimary,
                    clockDialUnselectedContentColor = c.text,
                    selectorColor = c.primary,
                    containerColor = c.bg2,
                    timeSelectorSelectedContainerColor = c.primary.copy(alpha = 0.18f),
                    timeSelectorUnselectedContainerColor = c.surface,
                    timeSelectorSelectedContentColor = c.primary,
                    timeSelectorUnselectedContentColor = c.text,
                ),
            )

            OutlinedTextField(
                value = label,
                onValueChange = { label = it.take(40) },
                label = { Text("Nom (facultatif)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = c.primary, unfocusedBorderColor = c.border,
                    focusedLabelColor = c.primary, unfocusedLabelColor = c.muted, cursorColor = c.primary,
                    focusedTextColor = c.text, unfocusedTextColor = c.text,
                ),
            )

            Spacer(Modifier.height(16.dp))
            Text("Répéter", color = c.muted, fontFamily = Fonts.body, fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                DAY_LETTERS.forEachIndexed { i, letter ->
                    val day = i + 1
                    val on = day in days
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (on) c.primary else c.surface)
                            .clickable(role = Role.Checkbox, onClickLabel = DAY_NAMES[i]) { days = if (on) days - day else days + day },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(letter, color = if (on) c.onPrimary else c.muted, fontFamily = Fonts.body, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Text(
                if (days.isEmpty()) "Une seule fois" else "",
                color = c.muted, fontFamily = Fonts.body, fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )

            Spacer(Modifier.height(8.dp))
            OptionRow(Icons.music, "Son", Sounds.label(context, sound)) { choosingSound = true }
            ToggleRow(Icons.vibrate, "Vibreur", vibrate) { vibrate = it }
            ToggleRow(Icons.wave, "Montée douce du son", gentle) { gentle = it }

            Spacer(Modifier.height(20.dp))
            PillButton(
                "Enregistrer",
                onClick = save,
                modifier = Modifier.fillMaxWidth(),
            )
            if (!isNew) {
                Spacer(Modifier.height(10.dp))
                PillButton("Supprimer", onClick = onDelete, primary = false, icon = Icons.trash, modifier = Modifier.fillMaxWidth())
            }
        }
    }

    if (choosingSound) {
        SoundChooser(current = sound, onDismiss = { choosingSound = false }, onPick = { sound = it; choosingSound = false })
    }
}

@Composable
private fun HeaderButton(icon: ImageVector, label: String, primary: Boolean, onClick: () -> Unit) {
    val c = MemoTheme.colors
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (primary) c.primary else c.surface)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        MemoIcon(icon, label, tint = if (primary) c.onPrimary else c.text, size = 22.dp)
    }
}

@Composable
private fun OptionRow(icon: ImageVector, title: String, value: String, onClick: () -> Unit) {
    val c = MemoTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MemoIcon(icon, null, tint = c.accent, size = 22.dp)
        Text(title, color = c.text, fontFamily = Fonts.body, fontSize = 16.sp, modifier = Modifier.weight(1f).padding(start = 14.dp))
        Text(value, color = c.muted, fontFamily = Fonts.body, fontSize = 14.sp)
    }
}

@Composable
private fun ToggleRow(icon: ImageVector, title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = MemoTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Switch) { onChange(!checked) }.padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MemoIcon(icon, null, tint = c.accent, size = 22.dp)
        Text(title, color = c.text, fontFamily = Fonts.body, fontSize = 16.sp, modifier = Modifier.weight(1f).padding(start = 14.dp))
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = c.onPrimary, checkedTrackColor = c.primary,
                uncheckedThumbColor = c.muted, uncheckedTrackColor = c.surface2, uncheckedBorderColor = c.border,
            ),
        )
    }
}

/** Our sounds (tap to hear them), or the phone's own picker. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SoundChooser(current: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val c = MemoTheme.colors
    val context = LocalContext.current
    var selected by remember { mutableStateOf(current) }
    val preview = remember { Preview() }
    DisposableEffect(Unit) { onDispose { preview.stop() } }

    val phonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri: Uri? = if (Build.VERSION.SDK_INT >= 33) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION") result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            if (uri != null) onPick("uri:$uri")
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.bg2, contentColor = c.text) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text("Son de l'alarme", fontFamily = MemoTheme.type.display, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = c.text)
            Spacer(Modifier.height(8.dp))
            Sounds.BUILTIN.forEach { s ->
                val on = s.key == selected
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (on) c.primary.copy(alpha = 0.14f) else c.surface.copy(alpha = 0f))
                        .clickable(role = Role.RadioButton) { selected = s.key; preview.play(context, s.key) }
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Paw(18.dp, if (on) c.primary else c.border)
                    Text(s.label, color = c.text, fontFamily = Fonts.body, fontSize = 16.sp, modifier = Modifier.padding(start = 14.dp))
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        preview.stop()
                        phonePicker.launch(
                            Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Sonnerie du téléphone"),
                        )
                    }
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MemoIcon(Icons.music, null, tint = c.accent, size = 18.dp)
                Text("Une sonnerie du téléphone…", color = c.text, fontFamily = Fonts.body, fontSize = 16.sp, modifier = Modifier.padding(start = 14.dp))
            }
            Spacer(Modifier.height(16.dp))
            PillButton("Choisir", onClick = { preview.stop(); onPick(selected) }, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Plays a few seconds of a sound on the alarm stream, one at a time. */
private class Preview {
    private var player: MediaPlayer? = null

    fun play(context: Context, key: String) {
        stop()
        val uri = Sounds.uri(context, key) ?: return
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(context, uri)
                prepare()
                start()
            }
        }.getOrNull()
    }

    fun stop() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
    }
}
