package app.memoclock.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.memoclock.alarm.nextTrigger
import app.memoclock.alarm.untilText
import app.memoclock.state.ClockState
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ClockScreen(state: ClockState) {
    val c = MemoTheme.colors
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    // Tick right on the second.
    LaunchedEffect(Unit) {
        while (true) {
            now = ZonedDateTime.now()
            delay(1000L - (System.currentTimeMillis() % 1000L))
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Header("Horloge", state.theme)
        Spacer(Modifier.height(12.dp))
        CatClock(
            now.toLocalTime(),
            Modifier
                .padding(horizontal = 40.dp)
                .widthIn(max = 340.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
                .semantics { contentDescription = "Horloge, il est ${now.format(DateTimeFormatter.ofPattern("H 'heures' mm"))}" },
        )
        Spacer(Modifier.height(16.dp))
        Text(
            now.format(DateTimeFormatter.ofPattern("HH:mm")),
            color = c.text, fontFamily = Fonts.grotesk, fontWeight = FontWeight.Bold, fontSize = 72.sp,
        )
        Text(
            now.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)).replaceFirstChar(Char::uppercase),
            color = c.muted, fontFamily = Fonts.body, fontSize = 18.sp,
        )
        val next = state.alarms.filter { it.enabled }.map { nextTrigger(it, now) }.minOrNull()
        if (next != null) {
            Spacer(Modifier.height(18.dp))
            Text(
                "Prochaine alarme ${next.format(DateTimeFormatter.ofPattern("HH:mm"))} · ${untilText(now, next)}",
                color = c.primary, fontFamily = Fonts.body, fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

private val dialEarL = PathParser().parsePathString("M14 46 C6 28 8 10 18 4 C28 2 40 14 47 24 Z").toPath()
private val dialEarR = PathParser().parsePathString("M86 46 C94 28 92 10 82 4 C72 2 60 14 53 24 Z").toPath()
private val dialEarInL = PathParser().parsePathString("M19 34 C15 24 16 14 21 10 C27 10 35 18 39 24 Z").toPath()
private val dialEarInR = PathParser().parsePathString("M81 34 C85 24 84 14 79 10 C73 10 65 18 61 24 Z").toPath()

/** An analog clock shaped like a cat's head: ears, whiskers, a small nose, blush. */
@Composable
fun CatClock(time: LocalTime, modifier: Modifier = Modifier) {
    val c = MemoTheme.colors
    Canvas(modifier) {
        val k = size.minDimension / 100f
        // In the drawing's own 100×100 space (it is drawn inside scale(k)).
        val grad = Brush.linearGradient(c.grad, Offset(0f, 0f), Offset(100f, 100f))
        scale(k, k, pivot = Offset.Zero) {
            // soft glow behind
            drawCircle(Brush.radialGradient(listOf(c.grad[1].copy(alpha = 0.30f), Color.Transparent), Offset(50f, 58f), 52f), 52f, Offset(50f, 58f))
            drawPath(dialEarL, grad)
            drawPath(dialEarR, grad)
            drawPath(dialEarInL, Color(0x55FFD2E6))
            drawPath(dialEarInR, Color(0x55FFD2E6))
            // face: gradient rim, surface inside
            drawCircle(grad, 40f, Offset(50f, 58f))
            drawCircle(c.surface, 36.5f, Offset(50f, 58f))
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = if (c.isDark) 0.06f else 0.5f), Color.Transparent), Offset(40f, 44f), 36f), 36.5f, Offset(50f, 58f))
            ticks(c.muted, c.text)
            // blush and whiskers
            val blush = c.primary.copy(alpha = if (c.isDark) 0.30f else 0.22f)
            drawCircle(Brush.radialGradient(listOf(blush, Color.Transparent), Offset(30f, 70f), 6f), 6f, Offset(30f, 70f))
            drawCircle(Brush.radialGradient(listOf(blush, Color.Transparent), Offset(70f, 70f), 6f), 6f, Offset(70f, 70f))
            val wc = c.muted.copy(alpha = 0.45f)
            drawLine(wc, Offset(9f, 62f), Offset(-2f, 59f), 1f, StrokeCap.Round)
            drawLine(wc, Offset(9f, 67f), Offset(-1f, 70f), 1f, StrokeCap.Round)
            drawLine(wc, Offset(91f, 62f), Offset(102f, 59f), 1f, StrokeCap.Round)
            drawLine(wc, Offset(91f, 67f), Offset(101f, 70f), 1f, StrokeCap.Round)

            // hands
            val h = (time.hour % 12) + time.minute / 60f
            val m = time.minute + time.second / 60f
            hand(h * 30f, 18f, 3.4f, c.text)
            hand(m * 6f, 27f, 2.4f, c.text)
            hand(time.second * 6f, 30f, 1.1f, c.primary, tail = 7f)
            // pivot = a little pink nose
            drawCircle(c.primary, 2.8f, Offset(50f, 58f))
            drawCircle(Color.White.copy(alpha = 0.7f), 0.8f, Offset(49.2f, 57.2f))
        }
    }
}

private fun DrawScope.ticks(minor: Color, major: Color) {
    for (i in 0 until 60) {
        rotate(i * 6f, Offset(50f, 58f)) {
            val big = i % 5 == 0
            drawLine(
                if (big) major.copy(alpha = 0.85f) else minor.copy(alpha = 0.35f),
                Offset(50f, 58f - 33f), Offset(50f, 58f - if (big) 28.5f else 31f),
                if (big) 1.8f else 0.8f, StrokeCap.Round,
            )
        }
    }
}

private fun DrawScope.hand(deg: Float, length: Float, width: Float, color: Color, tail: Float = 3f) {
    rotate(deg, Offset(50f, 58f)) {
        drawLine(color, Offset(50f, 58f + tail), Offset(50f, 58f - length), width, StrokeCap.Round)
    }
}

