package com.raizo.cursor

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.raizo.cursor.accessibility.RaizoAccessibilityService
import com.raizo.cursor.overlay.MAX_ACTIONS
import com.raizo.cursor.overlay.PadAction
import com.raizo.cursor.shizuku.ShizukuBridge
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                var loaded by rememberSaveable { mutableStateOf(false) }
                if (loaded) ControlScreen() else Loading { loaded = true }
            }
        }
    }

    @Composable
    private fun Loading(onDone: () -> Unit) {
        var step by remember { mutableIntStateOf(0) }
        val labels = listOf("preparing cursor surface", "warming overlay", "calibrating hover", "ready")
        LaunchedEffect(Unit) {
            for (i in labels.indices) {
                step = i
                delay(300)
            }
            onDone()
        }
        LoadingScreen(progress = (step + 1) / labels.size.toFloat(), status = labels[step])
    }

    @Composable
    private fun ControlScreen() {
        // Re-read states twice a second, so returning from Settings updates the buttons.
        var tick by remember { mutableIntStateOf(0) }
        LaunchedEffect(Unit) {
            while (true) {
                delay(500)
                tick++
            }
        }
        val service = remember(tick) { RaizoAccessibilityService.instance }
        val showing = remember(tick) { service?.isOverlayShowing == true }
        val shizukuRunning = remember(tick) { ShizukuBridge.isRunning() }
        val shizukuGranted = remember(tick) { ShizukuBridge.isGranted() }

        Column(
            Modifier
                .fillMaxSize()
                .background(Color(0xFF0E1013))
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Raizo™cursor", color = Color.White, style = MaterialTheme.typography.headlineSmall)

            Step(
                if (service != null) "✓ Accessibility enabled" else "1. Enable accessibility service",
                enabled = service == null
            ) { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }

            if (service == null) {
                Note("If Android says \"Restricted setting\": open App info, tap ⋮, choose \"Allow restricted settings\", then try again.")
                Step("Open App info", enabled = true) {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                }
            }

            Step(if (showing) "Stop touch controls" else "2. Start touch controls", enabled = service != null) {
                service?.setOverlayEnabled(!showing)
                tick++
            }

            Step(
                when {
                    shizukuGranted -> "✓ Shizuku granted"
                    shizukuRunning -> "Grant Shizuku (optional)"
                    else -> "Shizuku not running (optional)"
                },
                enabled = shizukuRunning && !shizukuGranted
            ) { ShizukuBridge.requestPermission() }

            Text("Using the floating controller", color = Color.White, style = MaterialTheme.typography.titleMedium)
            Note("Drag anywhere on the pad to move the pointer. Tap to click; hold to long-press. Drag the right strip to scroll, and drag the top grip to move the pad.")
            Note("Tap ••• to open your selected actions. Choose Pad to tuck the controls into the screen edge, then tap the edge handle to show them again.")

            ButtonSettings()

        }
    }

    @Composable
    private fun ButtonSettings() {
        val prefs = getSharedPreferences("cursor", MODE_PRIVATE)
        var chosen by remember { mutableStateOf(PadAction.load(this).toSet()) }
        var left by remember { mutableStateOf(prefs.getBoolean("fabLeft", false)) }

        Text("Choose actions for ••• (up to $MAX_ACTIONS)", color = Color.White, style = MaterialTheme.typography.titleMedium)
        Note("The menu opens above the pad. The close button folds it away.")
        PadAction.entries.forEach { action ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = action in chosen,
                    enabled = action in chosen || chosen.size < MAX_ACTIONS,
                    onCheckedChange = { on ->
                        chosen = if (on) chosen + action else chosen - action
                        prefs.edit().putString("actions", chosen.joinToString(",") { it.name }).apply()
                        RaizoAccessibilityService.instance?.reloadOverlay()
                    }
                )
                Text("${action.icon}  ${action.label}", color = Color.White)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Action menu on left side  ", color = Color.White)
            Switch(checked = left, onCheckedChange = {
                left = it
                prefs.edit().putBoolean("fabLeft", it).apply()
                RaizoAccessibilityService.instance?.reloadOverlay()
            })
        }
    }

    @Composable
    private fun Note(text: String) {
        Text(text, color = Color(0xFF8A9099), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }

    @Composable
    private fun Step(label: String, enabled: Boolean, onClick: () -> Unit) {
        Button(
            onClick = onClick,
            enabled = enabled,
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF22252A),
                contentColor = Color.White,
                disabledContainerColor = Color(0xFF17191D),
                disabledContentColor = Color(0xFF6E747C)
            ),
            modifier = Modifier.fillMaxWidth()
        ) { Text(label) }
    }
}
