package com.raizo.cursor

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * App loading screen: a dot-matrix panel that "assembles" like the YUTULOC
 * reference widget, with the Raizo™cursor label — dark, quiet, no color.
 */
@Composable
fun LoadingScreen(progress: Float, status: String) {
    val reveal by rememberInfiniteTransition(label = "reveal").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dotReveal"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E1013)),
        contentAlignment = Alignment.Center
    ) {
        DotMatrixLoadingPanel(intensity = (0.35f + 0.65f * progress) * (0.6f + 0.4f * reveal))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            androidx.compose.material3.CircularProgressIndicator(
                color = Color(0xFFC86D51),
                modifier = Modifier.size(56.dp)
            )
            Text(
                text = "Raizo™cursor",
                color = Color(0xFFAEB4BC),
                fontSize = 15.sp,
                letterSpacing = 3.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = status,
                color = Color(0xFF7C828A),
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun DotMatrixLoadingPanel(intensity: Float) {
    Canvas(modifier = Modifier.size(width = 220.dp, height = 160.dp)) {
        val step = 12.dp.toPx()
        val cols = (size.width / step).toInt()
        val rows = (size.height / step).toInt()
        for (r in 0..rows) {
            for (c in 0..cols) {
                val wave = ((c + r) % (cols + rows)) / (cols + rows).toFloat()
                val alpha = (0.06f + 0.30f * intensity * (1f - wave)).coerceIn(0.04f, 0.4f)
                drawCircle(
                    color = Color.White.copy(alpha = alpha),
                    radius = 1.4f,
                    center = Offset(c * step, r * step)
                )
            }
        }
    }
}
