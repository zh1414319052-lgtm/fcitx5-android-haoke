/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.input.keyboard

import android.view.inputmethod.EditorInfo
import org.fcitx.fcitx5.android.BuildConfig

/** A one-shot request scoped to the settings editor, never another app or restored state. */
object TrialKeyboard {
    const val OPTION = "org.fcitx.fcitx5.android.TRIAL"
    private var request: String? = null

    fun prepare(method: String?) { request = method }

    internal fun owns(info: EditorInfo) =
        info.packageName == BuildConfig.APPLICATION_ID && info.privateImeOptions == OPTION

    fun takeMethod(info: EditorInfo): String? {
        if (!owns(info) || request == "handwriting") return null
        return request.also { request = null }
    }

    fun takeHandwriting(info: EditorInfo): Boolean {
        if (!owns(info) || request != "handwriting") return false
        request = null
        return true
    }
}
