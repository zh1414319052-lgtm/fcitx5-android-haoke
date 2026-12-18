/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2023 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.preedit

import android.view.View
import org.fcitx.fcitx5.android.core.FcitxEvent
import org.fcitx.fcitx5.android.core.FormattedText
import org.fcitx.fcitx5.android.core.InputMethodEntry
import org.fcitx.fcitx5.android.core.TextFormatFlag
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.data.theme.ThemeManager
import org.fcitx.fcitx5.android.input.broadcast.InputBroadcastReceiver
import org.fcitx.fcitx5.android.input.dependency.context
import org.fcitx.fcitx5.android.input.dependency.fcitx
import org.fcitx.fcitx5.android.input.dependency.theme
import org.fcitx.fcitx5.android.input.keyboard.AutoLayoutPolicy
import org.fcitx.fcitx5.android.input.keyboard.T9PinyinCatalog
import org.mechdancer.dependency.Dependent
import org.mechdancer.dependency.UniqueComponent
import org.mechdancer.dependency.manager.ManagedHandler
import org.mechdancer.dependency.manager.managedHandler
import splitties.dimensions.dp
import splitties.views.backgroundColor
import splitties.views.horizontalPadding

class PreeditComponent : UniqueComponent<PreeditComponent>(), Dependent, InputBroadcastReceiver,
    ManagedHandler by managedHandler() {

    private val context by manager.context()
    private val theme by manager.theme()
    private val fcitx by manager.fcitx()
    private val nineKeyPreeditAsPinyin by AppPrefs.getInstance().keyboard.nineKeyPreeditAsPinyin

    private var imeKnown: Boolean = false
    private var isNineKeyIme: Boolean = false

    val ui by lazy {
        val keyBorder = ThemeManager.prefs.keyBorder.getValue()
        val bkgColor =
            if (!keyBorder && theme is Theme.Builtin) theme.barColor else theme.backgroundColor
        PreeditUi(context, theme, setupTextView = {
            // Keep the composition legible over the editor, even over a busy app or skin.
            backgroundColor = androidx.core.graphics.ColorUtils.setAlphaComponent(bkgColor, 255)
            horizontalPadding = dp(8)
        }).apply {
            root.visibility = View.INVISIBLE
        }
    }

    override fun onImeUpdate(ime: InputMethodEntry) {
        imeKnown = true
        isNineKeyIme = ime.uniqueName == AutoLayoutPolicy.IME_NINE_KEY_PINYIN
    }

    override fun onInputPanelUpdate(data: FcitxEvent.InputPanelEvent.Data) {
        val currentNineKey = if (imeKnown) {
            isNineKeyIme
        } else {
            fcitx.runImmediately { inputMethodEntryCached.uniqueName } == AutoLayoutPolicy.IME_NINE_KEY_PINYIN
        }
        val displayData = if (currentNineKey && nineKeyPreeditAsPinyin && data.preedit.isNotEmpty()) {
            val raw = data.preedit.toString()
            val formatted = T9PinyinCatalog.formatNineKeyDisplayPreedit(raw)
            if (formatted != raw) {
                data.copy(
                    preedit = FormattedText(
                        arrayOf(formatted),
                        intArrayOf(TextFormatFlag.NoFlag.flag),
                        formatted.length
                    )
                )
            } else {
                data
            }
        } else {
            data
        }
        ui.update(displayData)
        ui.root.visibility = if (ui.visible) View.VISIBLE else View.INVISIBLE
    }
}
