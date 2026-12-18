/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.input

/** All sizes are pixels in the same window. A system button strip is never optional padding. */
internal object KeyboardInsets {
    fun bottom(
        nav: Int, caption: Int, mandatory: Int, gesture: Int, cutout: Int,
        frame: Int, flush: Boolean, consumed: Int = 0
    ): Int {
        val buttonStrip = maxOf(caption, frame, cutout)
        // Mandatory gestures can extend above the visible navigation handle.
        // A larger optional back gesture area is not a reason to lift the keyboard.
        val safe = when {
            flush -> maxOf(buttonStrip, nav)
            nav > 0 || mandatory > 0 -> maxOf(buttonStrip, nav, mandatory)
            else -> maxOf(buttonStrip, gesture)
        }
        return (safe - consumed.coerceAtLeast(0)).coerceAtLeast(0)
    }

    fun side(edge: Int, alreadyInset: Int, userPadding: Int, floating: Boolean): Int =
        if (floating) 0 else maxOf(userPadding, edge - alreadyInset.coerceAtLeast(0), 0)
}

/** One down/up pair per editor. A cancelled gesture must not dismiss the keyboard. */
internal class ImeBackPress {
    private var pressed = false
    val tracking get() = pressed

    fun down(showing: Boolean, repeating: Boolean): Boolean {
        if (!repeating) pressed = showing
        return pressed
    }

    fun up(cancelled: Boolean, showing: Boolean): Boolean {
        val hide = pressed && !cancelled && showing
        reset()
        return hide
    }

    fun reset() { pressed = false }
}
