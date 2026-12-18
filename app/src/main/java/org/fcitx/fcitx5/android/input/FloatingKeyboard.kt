/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.input

import android.annotation.SuppressLint
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.input.keyboard.FloatingGeometry
import org.fcitx.fcitx5.android.input.keyboard.FloatingPosition
import org.fcitx.fcitx5.android.input.keyboard.FloatingRect
import splitties.dimensions.dp

/** All views live in the IME window. Only [bounds] is touchable in floating mode. */
internal class FloatingKeyboard(private val host: InputView, private val refresh: () -> Unit) {
    private val ctx = host.context
    private val prefs = AppPrefs.getInstance().internal
    var enabled by prefs.floatEnabled
        private set
    private val landscape get() = host.width > host.height
    private val saved get() = if (landscape) prefs.floatLandscape else prefs.floatPortrait
    private var start: FloatingRect? = null
    private var pending: FloatingPosition? = null
    private var anchorX = 0f
    private var anchorY = 0f
    private var geometry: FloatingGeometry? = null
    private var target: FloatingRect? = null
    val gripHeight = ctx.dp(34)
    val bounds = Rect()
    private val location = IntArray(2)
    val grip = LinearLayout(ctx).apply {
        id = View.generateViewId()
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        visibility = View.GONE
        background = GradientDrawable().apply {
            setColor(host.theme.altKeyBackgroundColor)
            val r = ctx.dp(12).toFloat()
            cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        }
        addView(label(ctx.getString(R.string.float_restore), R.string.float_restore).apply {
            setOnClickListener { toggle() }
        }, LinearLayout.LayoutParams(ctx.dp(72), -1))
        addView(label("—  " + ctx.getString(R.string.float_move) + "  —", R.string.float_move).apply {
            wireDrag(this, resize = false)
        }, LinearLayout.LayoutParams(0, -1, 1f))
        addView(label("↺", R.string.float_reset).apply {
            textSize = 20f
            setOnClickListener { saved.setValue(""); refresh() }
        }, LinearLayout.LayoutParams(ctx.dp(42), -1))
        addView(label("↗", R.string.float_resize).apply {
            textSize = 22f
            wireDrag(this, resize = true)
        }, LinearLayout.LayoutParams(ctx.dp(46), -1))
    }

    private fun label(value: String, description: Int) = TextView(ctx).apply {
        gravity = Gravity.CENTER
        textSize = 12f
        maxLines = 1
        setTextColor(host.theme.altKeyTextColor)
        text = value
        contentDescription = ctx.getString(description)
    }

    fun toggle() {
        enabled = !enabled
        cancelGesture()
        host.requestApplyInsets()
        refresh()
    }

    private fun cancelGesture() {
        pending = null
        start = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun wireDrag(view: View, resize: Boolean) {
        view.setOnTouchListener { v, event ->
            val g = geometry ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    start = target
                    anchorX = event.rawX
                    anchorY = event.rawY
                    v.parent.requestDisallowInterceptTouchEvent(true)
                }
                MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                    val initial = start ?: return@setOnTouchListener true
                    val end = event.actionMasked == MotionEvent.ACTION_UP
                    val p = g.drag(initial, (event.rawX - anchorX).toInt(), (event.rawY - anchorY).toInt(), resize, end)
                    pending = p
                    if (end) {
                        saved.setValue(p.encode())
                        cancelGesture()
                    }
                    if (resize) refresh()
                    else {
                        target = g.place(p)
                        host.requestLayout()
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    cancelGesture()
                    refresh()
                }
            }
            true
        }
    }

    fun measure(barHeight: Int): FloatingRect? {
        if (!enabled || host.width <= 0 || host.height <= 0) {
            target = null
            grip.visibility = View.GONE
            return null
        }
        val insets = ViewCompat.getRootWindowInsets(host)?.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
        ) ?: androidx.core.graphics.Insets.NONE
        host.getLocationInWindow(location)
        val left = (insets.left - location[0]).coerceIn(0, host.width / 3)
        val top = (insets.top - location[1]).coerceIn(0, host.height / 3)
        val right = (insets.right - (host.rootView.width - host.width - location[0])).coerceIn(0, host.width / 3)
        val bottom = maxOf(host.bottomSafeArea,
            insets.bottom - (host.rootView.height - host.height - location[1])).coerceIn(0, host.height / 3)
        val g = FloatingGeometry(left, top, host.width - left - right, host.height - top - bottom,
            ctx.resources.displayMetrics.density, barHeight, gripHeight)
        if (geometry?.availableWidth != g.availableWidth || geometry?.availableHeight != g.availableHeight) cancelGesture()
        geometry = g
        grip.visibility = View.VISIBLE
        return g.place(pending ?: FloatingPosition.decode(saved.getValue(), landscape)).also { target = it }
    }

    fun position(keyboard: View, preedit: View) {
        val box = target
        val dx = if (box == null) 0f else (box.x - keyboard.left).toFloat()
        val dy = if (box == null) 0f else (box.y + gripHeight - keyboard.top).toFloat()
        keyboard.translationX = dx
        keyboard.translationY = dy
        grip.translationX = dx
        grip.translationY = dy
        preedit.translationX = dx
        preedit.translationY = if (box == null) 0f else dy - gripHeight
        if (box == null) bounds.setEmpty()
        else {
            grip.getLocationInWindow(location)
            bounds.set(location[0], location[1], location[0] + keyboard.width,
                location[1] + gripHeight + keyboard.height)
        }
    }
}
