/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.input

import android.os.Build
import android.view.View
import android.view.ViewGroup
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsCompat.Type

/** Insets of the IME window. Activity navigation bars and IME caption bars may differ. */
internal fun WindowInsetsCompat.keyboardBottom(
    flush: Boolean, frame: Int = 0, consumed: Int = 0
): Int = KeyboardInsets.bottom(
    nav = getInsets(Type.navigationBars()).bottom,
    caption = getInsets(Type.captionBar()).bottom,
    mandatory = getInsets(Type.mandatorySystemGestures()).bottom,
    gesture = getInsets(Type.systemGestures()).bottom,
    cutout = getInsets(Type.displayCutout()).bottom,
    frame = frame, flush = flush, consumed = consumed
)

/**
 * On devices which draw the IME navigation controls inside DecorView, the measured
 * strip may be taller than the public navigation inset. Read only visible, bottom
 * aligned, full-width siblings, never take ownership of the system button views.
 */
internal fun View.imeButtonStripHeight(): Int {
    if (Build.VERSION.SDK_INT < 33) return 0
    val decor = rootView as? ViewGroup ?: return 0
    if (decor.height == 0) return 0
    for (i in 0 until decor.childCount) {
        val child = decor.getChildAt(i)
        if (child.visibility != View.VISIBLE || child.height <= 0 ||
            child.width != decor.width || child.bottom != decor.height ||
            child.height > decor.height / 3) continue
        if (child.javaClass.simpleName == "NavigationBarFrame") return child.height
    }
    return 0
}
