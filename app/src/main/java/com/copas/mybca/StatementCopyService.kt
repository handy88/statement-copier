package com.copas.mybca

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.TextView
import android.widget.Toast

/**
 * Shows a small floating button while [MainActivity.KEY_TARGET]'s app is in front.
 * Tap copies the visible statement text; long-press scrolls the list itself and
 * copies the whole statement.
 */
class StatementCopyService : AccessibilityService() {

    companion object {
        const val MAX_PAGES = 40
        const val SCROLL_SETTLE_MS = 500L
    }

    private val main = Handler(Looper.getMainLooper())
    private var overlay: TextView? = null
    private var busy = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        addOverlay()
        updateOverlay()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = updateOverlay()

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        removeOverlay()
        super.onDestroy()
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        removeOverlay()
        return super.onUnbind(intent)
    }

    // ---------------------------------------------------------------- overlay

    private fun addOverlay() {
        if (overlay != null) return
        val button = TextView(this).apply {
            text = "Copy"
            setTextColor(Color.WHITE)
            textSize = 14f
            setPadding(42, 24, 42, 24)
            background = GradientDrawable().apply {
                cornerRadius = 96f
                setColor(Color.parseColor("#CC1F6FEB"))
            }
            elevation = 12f
            isClickable = true
            isLongClickable = true
            setOnClickListener { if (!busy) copy(captureVisible()) }
            setOnLongClickListener {
                collectWholeStatement()
                true
            }
            visibility = View.GONE
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 400
        }
        try {
            (getSystemService(WINDOW_SERVICE) as WindowManager).addView(button, params)
            overlay = button
        } catch (e: Exception) {
            // Service enabled while another overlay owner is active; a later event retries.
        }
    }

    private fun removeOverlay() {
        val button = overlay ?: return
        overlay = null
        try {
            (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(button)
        } catch (e: Exception) {
        }
    }

    private fun updateOverlay() {
        if (overlay == null) addOverlay()
        val button = overlay ?: return
        val show = busy || foregroundPackage() == MainActivity.targetPackage(this)
        button.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun setLabel(text: String) = main.post {
        overlay?.text = text
        overlay?.visibility = View.VISIBLE
    }

    // ---------------------------------------------------------------- windows

    private fun appWindow(): AccessibilityWindowInfo? {
        val all = windows ?: return null
        return all.firstOrNull {
            it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.isActive
        } ?: all.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
    }

    private fun foregroundPackage(): String? = appWindow()?.root?.packageName?.toString()

    // ---------------------------------------------------------------- capture

    private fun captureVisible(): String {
        val window = appWindow() ?: return ""
        return StatementStitcher.order(readRows(window)).joinToString("\n")
    }

    private fun collectWholeStatement() {
        if (busy) return
        busy = true
        setLabel("Reading…")
        // Node reads and scroll actions work off the main thread; only the overlay is touched there.
        Thread {
            val text = try {
                captureAll()
            } catch (e: Exception) {
                ""
            }
            main.post {
                busy = false
                setLabel("Copy")
                copy(text)
                updateOverlay()
            }
        }.start()
    }

    private fun captureAll(): String {
        val window = appWindow() ?: return ""
        var acc: List<String> = emptyList()
        var lastHash = 0
        var identicalPages = 0
        for (page in 1..MAX_PAGES) {
            val lines = StatementStitcher.order(readRows(window))
            if (lines.isEmpty()) break
            val merged = StatementStitcher.append(acc, lines)
            val grew = merged.size > acc.size
            acc = merged
            setLabel("Reading… p$page")

            identicalPages = if (lines.hashCode() == lastHash) identicalPages + 1 else 0
            lastHash = lines.hashCode()

            if (identicalPages >= 1 || !grew) break
            if (!scrollForward(window)) break
            Thread.sleep(SCROLL_SETTLE_MS)
        }
        return acc.joinToString("\n")
    }

    private fun readRows(window: AccessibilityWindowInfo): List<TextRow> {
        val root = window.root ?: return emptyList()
        val viewport = Rect()
        window.getBoundsInScreen(viewport)
        val rows = ArrayList<TextRow>()
        collect(root, viewport, rows)
        return rows
    }

    private fun collect(node: AccessibilityNodeInfo?, viewport: Rect, out: MutableList<TextRow>) {
        if (node == null) return
        if (!node.isPassword && !node.isEditable) {
            // Flutter/RN screens publish labels as contentDescription; only trust it on leaves,
            // otherwise every container repeats its children.
            val text = node.text?.toString()?.trim().takeUnless { it.isNullOrEmpty() }
                ?: node.contentDescription?.toString()?.trim()
                    ?.takeIf { it.isNotEmpty() && node.childCount == 0 }
                ?: ""
            if (text.isNotEmpty()) {
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                if (Rect.intersects(bounds, viewport)) out += TextRow(text, bounds.top, bounds.left)
            }
        }
        for (i in 0 until node.childCount) collect(node.getChild(i), viewport, out)
    }

    private fun scrollForward(window: AccessibilityWindowInfo): Boolean {
        findScrollable(window.root)?.let {
            if (it.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) return true
        }
        return swipeUp(window)
    }

    /** Fallback for lists that do not advertise themselves as scrollable (Flutter, RN). */
    private fun swipeUp(window: AccessibilityWindowInfo): Boolean {
        val bounds = Rect()
        window.getBoundsInScreen(bounds)
        if (bounds.height() <= 0) return false
        val x = bounds.centerX().toFloat()
        val path = Path().apply {
            moveTo(x, bounds.top + bounds.height() * 0.75f)
            lineTo(x, bounds.top + bounds.height() * 0.25f)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 250))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    /** First scrollable in tree order, i.e. normally the statement list itself. */
    private fun findScrollable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) findScrollable(node.getChild(i))?.let { return it }
        return null
    }

    // -------------------------------------------------------------- clipboard

    private fun copy(text: String) {
        if (text.isBlank()) {
            toast("Nothing to copy")
            return
        }
        val clip = ClipData.newPlainText("Statement", text)
        if (Build.VERSION.SDK_INT >= 33) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
        // Android 13+ shows its own copy confirmation; ours would be a second one.
        if (Build.VERSION.SDK_INT < 33) toast("Copied ${text.length} chars")
        setLabel("Copy")
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
