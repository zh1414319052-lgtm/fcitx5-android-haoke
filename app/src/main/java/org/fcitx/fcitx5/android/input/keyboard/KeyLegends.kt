/* SPDX-License-Identifier: LGPL-2.1-or-later */
package org.fcitx.fcitx5.android.input.keyboard

import android.content.Context
import android.content.res.Configuration
import android.view.View
import android.widget.FrameLayout
import org.fcitx.fcitx5.android.data.theme.ThemePrefs.PunctuationPosition
import splitties.dimensions.dp

internal fun placeHintInCorner(hasSecondHint: Boolean, position: PunctuationPosition, orientation: Int) =
    hasSecondHint || position == PunctuationPosition.TopRight ||
        orientation == Configuration.ORIENTATION_LANDSCAPE

/** Same geometry for the interactive key cap and the editable preview. */
internal fun keyLegends(
    context: Context, main: View, hint: View? = null, extra: View? = null,
    above: Boolean = false, icon: Boolean = false, useCorner: () -> Boolean = { false },
    marginX: () -> Int, marginY: () -> Int
): FrameLayout = object : FrameLayout(context) {
    init {
        listOfNotNull(main, hint, extra).forEach { addView(it, LayoutParams(-1, -1)) }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val corner = useCorner()
        val rows = KeyLegendGeometry.place(r - l, b - t, marginX(), marginY(),
            resources.displayMetrics.density, corner && hint?.visibility == VISIBLE,
            extra?.visibility == VISIBLE || (!corner && hint?.visibility == VISIBLE))
        fun View.fit(box: KeyLegendGeometry.Box?, limit: Int = Int.MAX_VALUE) {
            if (box == null || visibility == GONE) return
            val top = if (above) b - t - box.bottom else box.top
            val bottom = if (above) b - t - box.top else box.bottom
            val dx = (box.right - box.left - limit).coerceAtLeast(0) / 2
            val dy = (bottom - top - limit).coerceAtLeast(0) / 2
            layout(box.left + dx, top + dy, box.right - dx, bottom - dy)
        }
        main.fit(rows.letter, if (icon) dp(13) else Int.MAX_VALUE)
        hint?.fit(if (corner) rows.corner else rows.lower)
        extra?.fit(rows.lower)
    }
}
