/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.input.keyboard

import kotlin.math.roundToInt

/** Coordinates are relative to free travel (not pixels) so a docked edge stays docked. */
data class FloatingPosition(val x: Float, val y: Float, val w: Float, val h: Float) {
    fun encode() = listOf(x, y, w, h).joinToString(",")
    companion object {
        fun decode(encoded: String, landscape: Boolean): FloatingPosition {
            val v = encoded.split(',').map { it.toFloatOrNull() ?: Float.NaN }
            if (v.size == 4 && v.all { it.isFinite() && it in 0f..1f }) {
                return FloatingPosition(v[0], v[1], v[2], v[3])
            }
            return if (landscape) FloatingPosition(.94f, .82f, .58f, .66f)
            else FloatingPosition(.82f, .78f, .84f, .40f)
        }
    }
}

data class FloatingRect(val x: Int, val y: Int, val width: Int, val height: Int)

class FloatingGeometry(
    val left: Int, val top: Int, width: Int, height: Int,
    val density: Float, val barHeight: Int, val handleHeight: Int
) {
    val availableWidth = width.coerceAtLeast(1)
    val availableHeight = height.coerceAtLeast(1)
    private fun dp(value: Int) = (value * density).roundToInt()
    private val minWidth = minOf(dp(266), availableWidth)
    private val minHeight = minOf(dp(132) + barHeight + handleHeight, availableHeight)
    private val maxWidth = minOf(dp(680), availableWidth)
    private val maxHeight = minOf(dp(460) + handleHeight, availableHeight)

    fun place(pos: FloatingPosition): FloatingRect {
        val w = (pos.w * availableWidth).roundToInt().coerceIn(minWidth, maxWidth)
        val h = (pos.h * availableHeight).roundToInt().coerceIn(minHeight, maxHeight)
        return FloatingRect(
            left + ((availableWidth - w) * pos.x.coerceIn(0f, 1f)).roundToInt(),
            top + ((availableHeight - h) * pos.y.coerceIn(0f, 1f)).roundToInt(), w, h
        )
    }

    fun drag(start: FloatingRect, dx: Int, dy: Int, resize: Boolean, snap: Boolean): FloatingPosition {
        // Top-right grip resizes about bottom-left. Clamp before converting to fractions.
        val w = if (resize) (start.width + dx).coerceIn(minWidth, minOf(maxWidth, left + availableWidth - start.x).coerceAtLeast(minWidth)) else start.width
        val h = if (resize) (start.height - dy).coerceIn(minHeight, minOf(maxHeight, start.y + start.height - top).coerceAtLeast(minHeight)) else start.height
        fun fraction(offset: Int, range: Int): Float {
            if (range <= 0) return 0f
            val delta = minOf(dp(14), range / 3)
            return when {
                snap && !resize && offset <= delta -> 0f
                snap && !resize && offset >= range - delta -> 1f
                else -> (offset.toFloat() / range).coerceIn(0f, 1f)
            }
        }
        return FloatingPosition(
            fraction(start.x - left + if (resize) 0 else dx, availableWidth - w),
            fraction(start.y - top + if (resize) start.height - h else dy, availableHeight - h),
            w.toFloat() / availableWidth, h.toFloat() / availableHeight
        )
    }
}
