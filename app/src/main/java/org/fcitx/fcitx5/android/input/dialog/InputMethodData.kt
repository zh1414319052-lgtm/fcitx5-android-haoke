/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2023 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.dialog

import android.content.Context
import org.fcitx.fcitx5.android.core.FcitxAPI
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.input.keyboard.GlobePolicy

data class InputMethodData(
    val uniqueName: String,
    val name: String,
    val enabled: Boolean
) {
    companion object {
        suspend fun resolve(fcitx: FcitxAPI, context: Context): List<InputMethodData> {
            val enabled = fcitx.enabledIme().associateBy { it.uniqueName }
            val available = fcitx.availableIme().associateBy { it.uniqueName }
            val nineDouble = AppPrefs.getInstance().internal.t9Double.getValue()
            return GlobePolicy.choices(enabled.keys.toList(), available.keys).mapNotNull { id ->
                val entry = enabled[id] ?: available[id] ?: return@mapNotNull null
                val label = when (id) {
                    GlobePolicy.PINYIN -> context.getString(R.string.quick_full)
                    GlobePolicy.NINE -> context.getString(if (nineDouble) R.string.t9_double_title else R.string.quick_t9)
                    GlobePolicy.DOUBLE -> context.getString(R.string.quick_double)
                    GlobePolicy.ENGLISH -> context.getString(R.string.keyboard_switch_english)
                    else -> entry.displayName
                }
                InputMethodData(id, label, id in enabled)
            }
        }
    }
}
