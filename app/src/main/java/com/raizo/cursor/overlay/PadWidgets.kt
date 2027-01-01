package com.raizo.cursor.overlay

import android.accessibilityservice.AccessibilityService
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

// 5x7 dot digits, one Int per row (5 bits).
private val GLYPHS = mapOf(
    '0' to intArrayOf(14, 17, 17, 17, 17, 17, 14),
    '1' to intArrayOf(4, 12, 4, 4, 4, 4, 14),
    '2' to intArrayOf(14, 17, 1, 2, 4, 8, 31),
    '3' to intArrayOf(30, 1, 1, 14, 1, 1, 30),
    '4' to intArrayOf(2, 6, 10, 18, 31, 2, 2),
    '5' to intArrayOf(31, 16, 30, 1, 1, 17, 14),
    '6' to intArrayOf(6, 8, 16, 30, 17, 17, 14),
    '7' to intArrayOf(31, 1, 2, 4, 8, 8, 8),
    '8' to intArrayOf(14, 17, 17, 14, 17, 17, 14),
    '9' to intArrayOf(14, 17, 17, 15, 1, 2, 12),
    ':' to intArrayOf(0, 0, 4, 0, 4, 0, 0)
)

@Composable
fun DotClock(text: String) {
    Canvas(Modifier.size((text.length * 30).dp, 35.dp)) {
        val step = 5.dp.toPx()
        text.forEachIndexed { i, ch ->
            GLYPHS[ch]?.forEachIndexed { row, bits ->
                for (col in 0..4) if (bits and (16 shr col) != 0) {
                    drawCircle(Color(0xFFE6E8EB), 2.1.dp.toPx(), Offset(i * step * 6 + col * step + step / 2, row * step + step / 2))
                }
            }
        }
    }
}

/** Live temperature for Muscat from open-meteo.com, refreshed every 30 minutes. */
@Composable
fun WeatherLine() {
    var temp by remember { mutableStateOf("--") }
    LaunchedEffect(Unit) {
        while (true) {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val c = URL("https://api.open-meteo.com/v1/forecast?latitude=23.59&longitude=58.41&current=temperature_2m")
                        .openConnection() as HttpURLConnection
                    c.connectTimeout = 8000
                    c.readTimeout = 8000
                    val body = c.inputStream.bufferedReader().use { it.readText() }
                    JSONObject(body).getJSONObject("current").getDouble("temperature_2m").roundToInt().toString()
                }.getOrNull()
            }
            if (result != null) temp = result
            delay(if (result != null) 30 * 60_000L else 60_000L)
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(24.dp, 18.dp)) {
            val u = size.width / 24f
            val c = Color(0xFFD6D9DF)
            drawCircle(c, 4 * u, Offset(16 * u, 6 * u))
            drawCircle(c, 5 * u, Offset(9 * u, 11 * u))
            drawCircle(c, 4 * u, Offset(5 * u, 13 * u))
            drawCircle(c, 4 * u, Offset(14 * u, 13 * u))
            drawRect(c, Offset(5 * u, 13 * u), androidx.compose.ui.geometry.Size(9 * u, 4 * u))
        }
        Text("  $temp°  Muscat", color = Color(0xFFD6D9DF), fontSize = 14.sp)
    }
}

const val MAX_ACTIONS = 5

/** global = Android action id; 0 = show/hide the pad; -1 = open Accessibility settings. */
enum class PadAction(val icon: String, val label: String, val global: Int) {
    BACK("←", "Back", AccessibilityService.GLOBAL_ACTION_BACK),
    RECENTS("↩", "Recents", AccessibilityService.GLOBAL_ACTION_RECENTS),
    PAD("⏏", "Pad", 0),
    ACCESS("♿", "Access", -1),
    HOME("○", "Home", AccessibilityService.GLOBAL_ACTION_HOME),
    NOTIFY("≡", "Alerts", AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS),
    SHOT("▣", "Shot", AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT),
    LOCK("●", "Lock", AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN);

    companion object {
        fun load(context: Context): List<PadAction> {
            val saved = context.getSharedPreferences("cursor", Context.MODE_PRIVATE).getString("actions", null)
                ?: return entries.take(MAX_ACTIONS)
            return entries.filter { it.name in saved.split(",") }
        }
    }
}

/** One parent button. Open: X on top, then the chosen actions, growing upward. */
@Composable
fun ParentButton(open: Boolean, actions: List<PadAction>, onToggle: () -> Unit, onAction: (PadAction) -> Unit) {
    Column(
        Modifier.fillMaxSize().clip(RoundedCornerShape(28.dp)).background(Color(0xF22A2D33)),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (open) {
            Circle("✕", "Close", false, onToggle)
            actions.forEach { a -> Circle(a.icon, a.label, false) { onAction(a) } }
        }
        Box(Modifier.padding(bottom = 4.dp)) { Circle(if (open) "▾" else "•••", "", true, onToggle) }
    }
}

@Composable
private fun Circle(icon: String, label: String, light: Boolean, onClick: () -> Unit) {
    val ink = if (light) Color(0xFF17191D) else Color.White
    Column(
        Modifier.size(48.dp).clip(CircleShape)
            .background(if (light) Color(0xFFF2F3F5) else Color(0xFF3A3F47))
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(icon, color = ink, fontSize = 16.sp)
        if (label.isNotEmpty()) Text(label, color = ink, fontSize = 8.sp)
    }
}
