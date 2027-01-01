package com.raizo.cursor.overlay

import android.text.format.DateFormat
import android.view.MotionEvent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Date

object RaizoCursorSpec {
    const val BRAND_LABEL = "Raizo™cursor"
    val SurfaceDark = Color(0xCC22252A)
    val SurfaceDeep = Color(0xE614171B)
    val BorderHairline = Color(0x33FFFFFF)
    val AccentTerracotta = Color(0xFFC86D51)
    const val Sensitivity = 1.65f
    const val PAD_W = 270
    const val PAD_H = 240
    const val HANDLE_W = 22
    const val HANDLE_H = 88
    const val CURSOR_BOX = 40
    const val LONG_PRESS_MS = 500L
}

enum class CursorMode { NORMAL_ARROW, HOVER_HAND }

/** Pointer only: pure white, no rings or halos, scale-only press feedback. */
@Composable
fun CursorPointer(mode: CursorMode, pressed: Boolean) {
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 600f),
        label = "clickScale"
    )
    Box(Modifier.size(RaizoCursorSpec.CURSOR_BOX.dp).scale(scale)) {
        if (mode == CursorMode.HOVER_HAND) HandShape(Modifier.size(34.dp))
        else ArrowShape(Modifier.size(26.dp))
    }
}

/** The floating touchpad. All deltas are raw pixels; the controller applies sensitivity. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TouchPad(
    onMoveCursor: (Offset) -> Unit,
    onPressed: (Boolean) -> Unit,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onScroll: (Float) -> Unit,
    onMovePad: (Offset) -> Unit
) {
    val context = LocalContext.current
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            delay(1000)
        }
    }
    val shape = RoundedCornerShape(36.dp)

    Box(
        Modifier
            .size(RaizoCursorSpec.PAD_W.dp, RaizoCursorSpec.PAD_H.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(RaizoCursorSpec.SurfaceDark, RaizoCursorSpec.SurfaceDeep)))
            .border(1.dp, RaizoCursorSpec.BorderHairline, shape)
    ) {
        // Trackpad surface. Keyed on Unit so a gesture is never restarted mid-drag.
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        onPressed(true)
                        var travelled = 0f
                        var moved = false
                        var longFired = false
                        while (true) {
                            val waiting = !moved && !longFired
                            val left = RaizoCursorSpec.LONG_PRESS_MS -
                                (android.os.SystemClock.uptimeMillis() - down.uptimeMillis)
                            val event = if (waiting) {
                                withTimeoutOrNull(left.coerceAtLeast(1L)) { awaitPointerEvent() }
                            } else {
                                awaitPointerEvent()
                            }
                            if (event == null) {
                                longFired = true
                                onLongPress()
                                continue
                            }
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (!moved && !longFired) onTap()
                                break
                            }
                            val delta = change.position - change.previousPosition
                            travelled += delta.getDistance()
                            if (travelled > viewConfiguration.touchSlop) moved = true
                            if (moved && delta != Offset.Zero) onMoveCursor(delta)
                            change.consume()
                        }
                        onPressed(false)
                    }
                }
        )

        DotMatrixBackdrop(Modifier.fillMaxSize().padding(20.dp))

        Column(
            Modifier.align(Alignment.TopStart).padding(start = 22.dp, top = 52.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "hh:mm"
            DotClock(DateFormat.format(pattern, now).toString())
            WeatherLine()
        }

        Text(
            "DRAG TO MOVE  ·  TAP TO CLICK\nHOLD FOR LONG-PRESS",
            color = Color(0xFFAEB4BC),
            fontSize = 9.sp,
            letterSpacing = 0.6.sp,
            lineHeight = 14.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.align(Alignment.Center)
        )

        // Top grip: drag to move the whole pad. Uses raw screen coordinates, because
        // local ones shift while the window moves and would make the pad jitter.
        val last = remember { floatArrayOf(0f, 0f) }
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .size(120.dp, 30.dp)
                .pointerInteropFilter { e ->
                    when (e.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            last[0] = e.rawX
                            last[1] = e.rawY
                        }
                        MotionEvent.ACTION_MOVE -> {
                            onMovePad(Offset(e.rawX - last[0], e.rawY - last[1]))
                            last[0] = e.rawX
                            last[1] = e.rawY
                        }
                    }
                    true
                },
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(44.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x66FFFFFF)))
        }

        // Scroll strip: swipe up or down, scrolls under the cursor.
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 8.dp)
                .size(34.dp, 130.dp)
                .pointerInput(Unit) {
                    var total = 0f
                    detectDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = { onScroll(total) }
                    ) { change, delta ->
                        change.consume()
                        total += delta.y
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(4.dp, 110.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x33FFFFFF)))
        }

        Text(
            "SCROLL",
            color = Color(0x668A9099),
            fontSize = 7.sp,
            letterSpacing = 0.4.sp,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 5.dp)
        )

        Text(
            RaizoCursorSpec.BRAND_LABEL,
            color = Color(0xFFAEB4BC),
            fontSize = 11.sp,
            letterSpacing = 1.4.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp)
        )
    }
}

/** Small tab left on the screen edge while the pad is hidden. */
@Composable
fun EdgeHandle(onExpand: () -> Unit) {
    Box(
        Modifier
            .size(RaizoCursorSpec.HANDLE_W.dp, RaizoCursorSpec.HANDLE_H.dp)
            .clip(RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp))
            .background(RaizoCursorSpec.SurfaceDeep)
            .pointerInput(Unit) { detectTapGestures { onExpand() } },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(4.dp, 36.dp).clip(RoundedCornerShape(2.dp)).background(RaizoCursorSpec.AccentTerracotta))
    }
}

/** Tip of the arrow is at (0.12, 0.06) of its box. */
@Composable
private fun ArrowShape(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.12f, h * 0.06f)
            lineTo(w * 0.12f, h * 0.88f)
            lineTo(w * 0.36f, h * 0.66f)
            lineTo(w * 0.54f, h * 0.96f)
            lineTo(w * 0.70f, h * 0.88f)
            lineTo(w * 0.52f, h * 0.58f)
            lineTo(w * 0.84f, h * 0.58f)
            close()
        }
        drawPath(path, Color.White)
        // Thin dark edge so the pointer stays visible on white screens.
        drawPath(path, Color(0x66000000), style = Stroke(width = 1.dp.toPx()))
    }
}

/** Fingertip is at (0.40, 0.10) of its box. */
@Composable
private fun HandShape(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        fun part(x: Float, y: Float, pw: Float, ph: Float) {
            val at = Offset(w * x, h * y)
            val s = androidx.compose.ui.geometry.Size(w * pw, h * ph)
            val r = androidx.compose.ui.geometry.CornerRadius(w * 0.07f)
            drawRoundRect(Color.White, at, s, r)
            drawRoundRect(Color(0x66000000), at, s, r, style = Stroke(1.dp.toPx()))
        }
        part(0.14f, 0.52f, 0.30f, 0.15f) // thumb
        part(0.33f, 0.10f, 0.14f, 0.60f) // index finger
        part(0.47f, 0.38f, 0.13f, 0.32f)
        part(0.60f, 0.42f, 0.12f, 0.30f)
        part(0.72f, 0.47f, 0.11f, 0.27f)
        part(0.31f, 0.60f, 0.52f, 0.34f) // palm
    }
}

@Composable
private fun DotMatrixBackdrop(modifier: Modifier) {
    Canvas(modifier) {
        val step = 14.dp.toPx()
        val cols = (size.width / step).toInt()
        val rows = (size.height / step).toInt()
        for (r in 0..rows) {
            for (c in 0..cols) {
                val accent = r == rows / 2 && c == cols - 3
                drawCircle(
                    color = if (accent) RaizoCursorSpec.AccentTerracotta else Color(0x22FFFFFF),
                    radius = if (accent) 2.dp.toPx() else 0.8.dp.toPx(),
                    center = Offset(c * step, r * step)
                )
            }
        }
    }
}
