package com.raizo.cursor.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.res.Configuration
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.compose.ui.geometry.Offset
import com.raizo.cursor.overlay.CursorMode
import com.raizo.cursor.overlay.OverlayController

/** Hosts the overlay, reads clickable bounds, and performs taps and swipes. */
class RaizoAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile var instance: RaizoAccessibilityService? = null
            private set
    }

    private val handler = Handler(Looper.getMainLooper())
    private var overlay: OverlayController? = null
    private var clickable: List<Rect> = emptyList()
    private var scanQueued = false
    private val scan = Runnable {
        scanQueued = false
        refreshBounds()
    }

    private val prefs get() = getSharedPreferences("cursor", Context.MODE_PRIVATE)

    val isOverlayShowing get() = overlay?.isShowing == true

    override fun onServiceConnected() {
        instance = this
        overlay = OverlayController(this)
        if (prefs.getBoolean("enabled", false)) overlay?.show()
        refreshBounds()
    }

    fun setOverlayEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("enabled", enabled).apply()
        if (enabled) {
            overlay?.show()
            refreshBounds()
        } else {
            overlay?.hide()
        }
    }

    /** Redraw after the button choices change. */
    fun reloadOverlay() {
        if (!isOverlayShowing) return
        overlay?.hide()
        overlay?.show()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        // Throttle: scan once per 150 ms, even if events never stop.
        if (isOverlayShowing && !scanQueued) {
            scanQueued = true
            handler.postDelayed(scan, 150)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlay?.onScreenChanged()
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        overlay?.hide()
        overlay = null
        instance = null
        super.onDestroy()
    }

    fun probe(at: Offset): CursorMode =
        if (clickable.any { it.contains(at.x.toInt(), at.y.toInt()) }) CursorMode.HOVER_HAND
        else CursorMode.NORMAL_ARROW

    /** Window roots, topmost first, without our own overlay windows. */
    private fun roots(): List<Pair<Rect, AccessibilityNodeInfo?>> =
        windows.filter { it.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY }
            .map { w -> Rect().also { w.getBoundsInScreen(it) } to w.root }

    private fun refreshBounds() {
        val out = ArrayList<Rect>(128)
        roots().forEach { (_, root) -> root?.let { collect(it, out, 0) } }
        clickable = out
    }

    private fun collect(node: AccessibilityNodeInfo, out: MutableList<Rect>, depth: Int) {
        if (depth > 48 || out.size >= 512) return
        if (node.isVisibleToUser && node.isClickable) {
            out.add(Rect().also { node.getBoundsInScreen(it) })
        }
        for (i in 0 until node.childCount) node.getChild(i)?.let { collect(it, out, depth + 1) }
    }

    /** Deepest match first; later siblings are drawn on top, so search them first. */
    private fun find(node: AccessibilityNodeInfo, x: Int, y: Int, long: Boolean, depth: Int): AccessibilityNodeInfo? {
        if (depth > 48 || !node.isVisibleToUser) return null
        for (i in node.childCount - 1 downTo 0) {
            val child = node.getChild(i) ?: continue
            find(child, x, y, long, depth + 1)?.let { return it }
        }
        val bounds = Rect().also { node.getBoundsInScreen(it) }
        val usable = if (long) node.isLongClickable else node.isClickable
        return if (usable && bounds.contains(x, y)) node else null
    }

    fun clickAt(at: Offset, long: Boolean, beforeGesture: () -> Unit, afterGesture: () -> Unit) {
        val x = at.x.toInt()
        val y = at.y.toInt()
        val top = roots().firstOrNull { it.first.contains(x, y) }?.second
        val action = if (long) AccessibilityNodeInfo.ACTION_LONG_CLICK else AccessibilityNodeInfo.ACTION_CLICK
        if (top != null && find(top, x, y, long, 0)?.performAction(action) == true) return
        beforeGesture()
        stroke(at, at, if (long) 700L else 60L, afterGesture)
    }

    fun swipe(from: Offset, to: Offset, done: () -> Unit) = stroke(from, to, 220L, done)

    private fun stroke(from: Offset, to: Offset, duration: Long, done: () -> Unit) {
        // Short delay lets the window manager apply the not-touchable flag first.
        handler.postDelayed({
            val path = Path().apply {
                moveTo(from.x, from.y)
                if (from != to) lineTo(to.x, to.y)
            }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, duration))
                .build()
            val callback = object : GestureResultCallback() {
                override fun onCompleted(description: GestureDescription?) = done()
                override fun onCancelled(description: GestureDescription?) = done()
            }
            if (!dispatchGesture(gesture, callback, null)) done()
        }, 60)
    }
}
