/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.input.keyboard

import kotlin.math.roundToInt

/** Pixel rectangles are relative to the key face. Touch bounds always stay on the outer view. */
internal object KeyLegendGeometry {
    data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int)
    data class Rows(val letter: Box, val corner: Box?, val lower: Box?)

    fun place(w: Int, h: Int, marginX: Int, marginY: Int, density: Float, corner: Boolean, bottom: Boolean): Rows {
        fun px(n: Float) = (density * n).roundToInt().coerceAtLeast(1)
        val x = minOf(marginX + px(1f), w / 4)
        val y = minOf(marginY + px(1.5f), h / 4)
        val end = w - x
        val base = h - y - minOf(px(1f), h / 12)
        val innerHeight = base - y
        val gap = minOf(px(2f), innerHeight / 8)
        val lower = if (bottom) {
            val height = minOf(px(11f), ((innerHeight - gap) * .31f).roundToInt())
            Box(x, base - height, end, base)
        } else null
        val endY = lower?.let { it.top - gap } ?: base
        val upper = if (corner) {
            val size = minOf(px(10f), (end - x) / 3, endY - y)
            Box(end - size, y, end, y + size)
        } else null
        val right = upper?.let { it.left - minOf(px(1f), (end - x) / 10) } ?: end
        // Only shift the letter left if the corner really needs part of its centered area.
        val left = if (upper == null) x else minOf(x + end - right, (right - px(16f)).coerceAtLeast(x))
        return Rows(Box(left, y, right, endY), upper, lower)
    }
}
