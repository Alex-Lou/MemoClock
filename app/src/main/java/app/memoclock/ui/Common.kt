package app.memoclock.ui

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.memoclock.alarm.Scheduler
import app.memoclock.state.ClockStore
import app.memoclock.update.UpdateCheck
import kotlinx.coroutines.delay

/** Title on the left, the night/paper switch on the right (as in Kit-nNote). */
@Composable
fun Header(title: String, theme: String) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ScreenTitle(title, Modifier.weight(1f))
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClickLabel = "Changer de thème") {
                    ClockStore.update { it.copy(theme = if (theme == "neo") "scrapbook" else "neo") }
                },
            contentAlignment = Alignment.Center,
        ) {
            MemoIcon(if (theme == "neo") Icons.sun else Icons.moon, if (theme == "neo") "Passer au thème papier" else "Passer au thème nuit", tint = MemoTheme.colors.muted)
        }
    }
}

// ---------------------------------------------------------------- Toast --

class ToastState {
    var message by mutableStateOf<String?>(null); private set
    var action by mutableStateOf<Pair<String, () -> Unit>?>(null); private set
    var id by mutableIntStateOf(0); private set

    fun show(message: String, action: Pair<String, () -> Unit>? = null) {
        this.message = message; this.action = action; id++
    }
    fun hide() { message = null; action = null }
}

@Composable
fun rememberToast() = remember { ToastState() }

/** One message at a time, near the bottom, with an optional action ("Annuler"). */
@Composable
fun MemoToast(state: ToastState, modifier: Modifier = Modifier) {
    val c = MemoTheme.colors
    LaunchedEffect(state.id) {
        if (state.message != null) {
            delay(if (state.action != null) 5000 else 3000)
            state.hide()
        }
    }
    AnimatedVisibility(
        visible = state.message != null,
        modifier = modifier,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
    ) {
        Row(
            Modifier
                .widthIn(max = 420.dp)
                .clip(CircleShape)
                .background(c.surface2)
                .border(1.dp, c.border, CircleShape)
                .padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(state.message.orEmpty(), color = c.text, fontFamily = Fonts.body, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
            state.action?.let { (label, run) ->
                Text(
                    label,
                    color = c.primary,
                    fontFamily = Fonts.body,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) { run(); state.hide() }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

// ------------------------------------------------- Reliability checks --

/** Things that would keep an alarm from ringing, each with its fix. */
private data class Issue(val text: String, val button: String, val fix: (Context) -> Unit)

private fun issues(context: Context, hasAlarms: Boolean): List<Issue> {
    val out = mutableListOf<Issue>()
    val nm = context.getSystemService(NotificationManager::class.java)
    if (!nm.areNotificationsEnabled()) {
        out += Issue("Les notifications sont coupées : l'écran d'alarme ne pourra pas s'afficher.", "Activer") { openAppNotificationSettings(it) }
    }
    if (Build.VERSION.SDK_INT >= 34 && !nm.canUseFullScreenIntent()) {
        out += Issue("L'alarme ne peut pas s'afficher en plein écran.", "Autoriser") {
            it.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${it.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
    if (!Scheduler.canRingExactly(context) && Build.VERSION.SDK_INT >= 31) {
        out += Issue("Les alarmes à l'heure exacte sont désactivées pour MemoClock.", "Autoriser") {
            it.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${it.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
    if (!hasAlarms) return out
    val am = context.getSystemService(AudioManager::class.java)
    if (am.getStreamVolume(AudioManager.STREAM_ALARM) == 0) {
        out += Issue("Le volume des alarmes est à zéro : tu n'entendrais rien.", "Monter") {
            val a = it.getSystemService(AudioManager::class.java)
            a.setStreamVolume(AudioManager.STREAM_ALARM, (a.getStreamMaxVolume(AudioManager.STREAM_ALARM) * 0.7).toInt().coerceAtLeast(1), AudioManager.FLAG_SHOW_UI)
        }
    }
    val pm = context.getSystemService(PowerManager::class.java)
    if (!pm.isIgnoringBatteryOptimizations(context.packageName)) {
        out += Issue("Pour que les alarmes sonnent toujours, laisse MemoClock fonctionner en arrière-plan.", "Autoriser") {
            @Suppress("BatteryLife")
            it.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${it.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
    return out
}

private fun openAppNotificationSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

/** Cards for whatever would stop an alarm, re-checked each time the app comes back. */
@Composable
fun HealthBanners(hasAlarms: Boolean) {
    val context = LocalContext.current
    var list by remember { mutableStateOf(emptyList<Issue>()) }
    LifecycleResumeEffect(hasAlarms) {
        list = issues(context, hasAlarms)
        onPauseOrDispose { }
    }
    val c = MemoTheme.colors
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        list.forEach { issue ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.primary.copy(alpha = 0.10f))
                    .border(1.dp, c.primary.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.warn, null, tint = c.primary, modifier = Modifier.size(20.dp))
                Text(issue.text, color = c.text, fontFamily = Fonts.body, fontSize = 13.sp, modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
                Text(
                    issue.button,
                    color = c.primary,
                    fontFamily = Fonts.body,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(role = Role.Button) {
                            issue.fix(context)
                            list = issues(context, hasAlarms)
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
}

// ---------------------------------------------------------- Update pill --

/** "Nouvelle version disponible" when a newer APK is out; opens its download. */
@Composable
fun UpdatePill() {
    val context = LocalContext.current
    var available by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { available = UpdateCheck.isUpdateAvailable() }
    if (!available) return
    val c = MemoTheme.colors
    Row(
        Modifier
            .padding(start = 16.dp, top = 4.dp, bottom = 4.dp)
            .clip(CircleShape)
            .background(c.surface)
            .border(1.dp, c.border, CircleShape)
            .clickable(role = Role.Button, onClickLabel = "Télécharger la nouvelle version") {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(UpdateCheck.APK_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.download, null, tint = c.primary, modifier = Modifier.size(14.dp))
        Text("Nouvelle version disponible", color = c.primary, fontFamily = Fonts.body, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp))
    }
}
