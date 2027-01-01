package com.raizo.cursor.overlay

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.os.Build
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.raizo.cursor.accessibility.RaizoAccessibilityService
import kotlin.math.roundToInt

/**
 * Two small windows instead of one full-screen one:
 *  - cursor: never touchable,
 *  - pad (or edge handle): touchable only inside its own bounds.
 * Everything else on the phone keeps working.
 */
class OverlayController(private val service: RaizoAccessibilityService) {

    private val wm = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = service.resources.displayMetrics.density
    private var owner: OverlayOwner? = null
    private var cursorView: View? = null
    private var padView: View? = null
    private lateinit var cursorParams: WindowManager.LayoutParams
    private lateinit var padParams: WindowManager.LayoutParams

    private var screen = screenSize()
    private var cursor = Offset(screen.x / 2f, screen.y / 3f)
    private var mode by mutableStateOf(CursorMode.NORMAL_ARROW)
    private var pressed by mutableStateOf(false)
    private var collapsed = false
    private var fabView: View? = null
    private lateinit var fabParams: WindowManager.LayoutParams
    private var fabOpen by mutableStateOf(false)
    private var actions = emptyList<PadAction>()
    private var padX = dp(16)
    private var padY = screen.y - dp(RaizoCursorSpec.PAD_H + 64)

    val isShowing get() = padView != null

    fun show() {
        if (isShowing) return
        owner = OverlayOwner()
        screen = screenSize()
        cursorParams = params(dp(RaizoCursorSpec.CURSOR_BOX), dp(RaizoCursorSpec.CURSOR_BOX), touchable = false)
        cursorView = compose { CursorPointer(mode, pressed) }
        actions = PadAction.load(service)
        fabOpen = false
        addPad()
        addFab()
        wm.addView(cursorView, cursorParams) // added last, so it draws above the pad
        placeCursor()
    }

    fun hide() {
        fabView?.let { wm.removeView(it) }
        fabView = null
        padView?.let { wm.removeView(it) }
        cursorView?.let { wm.removeView(it) }
        padView = null
        cursorView = null
        owner?.destroy()
        owner = null
    }

    fun onScreenChanged() {
        if (!isShowing) return
        screen = screenSize()
        cursor = clamp(cursor)
        placeCursor()
        placePad()
    }

    private fun addPad() {
        padParams = if (collapsed) {
            params(dp(RaizoCursorSpec.HANDLE_W), dp(RaizoCursorSpec.HANDLE_H), touchable = true)
        } else {
            params(dp(RaizoCursorSpec.PAD_W), dp(RaizoCursorSpec.PAD_H), touchable = true)
        }
        padView = compose {
            if (collapsed) {
                EdgeHandle(onExpand = { setCollapsed(false) })
            } else {
                TouchPad(
                    onMoveCursor = ::moveCursor,
                    onPressed = { pressed = it },
                    onTap = { act(long = false) },
                    onLongPress = { act(long = true) },
                    onScroll = ::scroll,
                    onMovePad = { padX += it.x.roundToInt(); padY += it.y.roundToInt(); placePad() }
                )
            }
        }
        position()
        wm.addView(padView, padParams)
    }

    private fun setCollapsed(value: Boolean) {
        // Post: do not remove a view while it is still dispatching its own touch.
        padView?.post {
            if (!isShowing) return@post
            padView?.let { wm.removeView(it) }
            collapsed = value
            cursorView?.visibility = if (value) View.GONE else View.VISIBLE
            addPad()
            fabView?.let {
                wm.removeViewImmediate(it)
                positionFab()
                wm.addView(it, fabParams)
            }
            // Re-add the cursor so it stays above the new pad window.
            cursorView?.let { wm.removeViewImmediate(it); wm.addView(it, cursorParams) }
        }
    }

    private fun position() {
        if (collapsed) {
            padParams.x = screen.x - padParams.width
            padParams.y = (padY + dp(60)).coerceIn(0, (screen.y - padParams.height).coerceAtLeast(0))
        } else {
            padX = padX.coerceIn(0, (screen.x - padParams.width).coerceAtLeast(0))
            padY = padY.coerceIn(0, (screen.y - padParams.height).coerceAtLeast(0))
            padParams.x = padX
            padParams.y = padY
        }
    }

    private fun placePad() {
        val view = padView ?: return
        position()
        wm.updateViewLayout(view, padParams)
        placeFab()
    }

    private fun addFab() {
        fabParams = params(dp(56), dp(56), touchable = true)
        fabView = compose {
            ParentButton(fabOpen, actions, onToggle = { setFabMenuOpen(!fabOpen) }, onAction = ::run)
        }
        positionFab()
        wm.addView(fabView, fabParams)
    }

    /** Sits just above the pad; the bottom stays fixed while it grows upward. */
    private fun positionFab() {
        val rows = if (fabOpen) actions.size + 2 else 1
        fabParams.height = dp(rows * 52 + 4).coerceAtMost(screen.y)
        val left = service.getSharedPreferences("cursor", Context.MODE_PRIVATE).getBoolean("fabLeft", false)
        val anchorX = if (collapsed) {
            screen.x - padParams.width - fabParams.width - dp(8)
        } else if (left) {
            padX
        } else {
            padX + dp(RaizoCursorSpec.PAD_W - 56)
        }
        val anchorY = if (collapsed) padY + dp(60) else padY
        fabParams.x = anchorX.coerceIn(0, (screen.x - fabParams.width).coerceAtLeast(0))
        fabParams.y = (anchorY - dp(8) - fabParams.height).coerceAtLeast(0)
    }

    private fun placeFab() {
        val view = fabView ?: return
        positionFab()
        wm.updateViewLayout(view, fabParams)
    }

    private fun setFabMenuOpen(value: Boolean) {
        fabOpen = value
        placeFab()
    }

    private fun run(action: PadAction) {
        fabView?.post {
            if (!isShowing) return@post
            setFabMenuOpen(false)
            when (action.global) {
                0 -> setCollapsed(!collapsed)
                -1 -> service.startActivity(
                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                else -> service.performGlobalAction(action.global)
            }
        }
    }

    private fun placeCursor() {
        val view = cursorView ?: return
        // Offset the window so the arrow tip / fingertip sits exactly on the cursor point.
        val hand = mode == CursorMode.HOVER_HAND
        val box = if (hand) 34 else 26
        val hotX = (box * (if (hand) 0.40f else 0.12f) * density).roundToInt()
        val hotY = (box * (if (hand) 0.10f else 0.06f) * density).roundToInt()
        cursorParams.x = cursor.x.roundToInt() - hotX
        cursorParams.y = cursor.y.roundToInt() - hotY
        wm.updateViewLayout(view, cursorParams)
    }

    private fun moveCursor(delta: Offset) {
        cursor = clamp(cursor + delta * RaizoCursorSpec.Sensitivity)
        mode = service.probe(cursor)
        placeCursor()
    }

    private fun act(long: Boolean) {
        val view = padView ?: return
        view.performHapticFeedback(
            if (long) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.VIRTUAL_KEY
        )
        val bounds = Rect(padParams.x, padParams.y, padParams.x + padParams.width, padParams.y + padParams.height)
        val fab = Rect(fabParams.x, fabParams.y, fabParams.x + fabParams.width, fabParams.y + fabParams.height)
        val underPad = bounds.contains(cursor.x.toInt(), cursor.y.toInt()) ||
            fab.contains(cursor.x.toInt(), cursor.y.toInt())
        service.clickAt(cursor, long, beforeGesture = { if (underPad) setPadTouchable(false) }) {
            if (underPad) setPadTouchable(true)
        }
    }

    private fun scroll(dy: Float) {
        if (kotlin.math.abs(dy) < dp(12)) return
        val distance = (dy * 3f).coerceIn(-screen.y * 0.4f, screen.y * 0.4f)
        val endY = (cursor.y + distance).coerceIn(1f, screen.y - 1f)
        setPadTouchable(false)
        service.swipe(cursor, Offset(cursor.x, endY)) { setPadTouchable(true) }
    }

    private fun setPadTouchable(touchable: Boolean) {
        val off = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        listOfNotNull(padView?.let { it to padParams }, fabView?.let { it to fabParams }).forEach { (view, p) ->
            p.flags = if (touchable) p.flags and off.inv() else p.flags or off
            wm.updateViewLayout(view, p)
        }
    }

    private fun compose(content: @Composable () -> Unit): ComposeView {
        val view = ComposeView(service)
        view.setViewTreeLifecycleOwner(owner)
        view.setViewTreeSavedStateRegistryOwner(owner)
        // The pad is drawn left-to-right even on Arabic (RTL) phones.
        view.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { content() }
        }
        return view
    }

    private fun params(w: Int, h: Int, touchable: Boolean): WindowManager.LayoutParams {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        if (!touchable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        return WindowManager.LayoutParams(
            w, h, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, flags, PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun screenSize(): Point =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            wm.maximumWindowMetrics.bounds.let { Point(it.width(), it.height()) }
        } else {
            Point().also { wm.defaultDisplay.getRealSize(it) }
        }

    private fun clamp(o: Offset) = Offset(o.x.coerceIn(0f, screen.x - 1f), o.y.coerceIn(0f, screen.y - 1f))

    private fun dp(value: Int) = (value * density).roundToInt()
}
