/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2023 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.dialog

import android.app.AlertDialog
import android.content.Context
import android.view.ViewGroup
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.core.FcitxAPI
import org.fcitx.fcitx5.android.input.FcitxInputMethodService
import org.fcitx.fcitx5.android.utils.AppUtil
import splitties.dimensions.dp
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.wrapContent
import splitties.views.dsl.recyclerview.recyclerView
import splitties.views.recyclerview.verticalLayoutManager
import splitties.views.topPadding

object InputMethodPickerDialog {
    suspend fun build(
        fcitx: FcitxAPI,
        service: FcitxInputMethodService,
        context: Context
    ): AlertDialog {
        val entries = InputMethodData.resolve(fcitx, service)
        val enabledIM = fcitx.currentIme().uniqueName
        val active = entries.indexOfFirst { it.uniqueName == enabledIM }
        lateinit var dialog: AlertDialog
        dialog = AlertDialog.Builder(context)
            .setTitle(R.string.keyboard_switch_title)
            .setView(context.recyclerView {
                layoutParams = ViewGroup.LayoutParams(matchParent, wrapContent)
                topPadding = dp(8)
                layoutManager = verticalLayoutManager()
                adapter = InputMethodListAdapter(entries, active) { entry ->
                    if (!dialog.isShowing) return@InputMethodListAdapter
                    dialog.dismiss()
                    service.pickKeyboard(entry.uniqueName, entry.enabled)
                }
            })
            .setNeutralButton(R.string.keyboard_switch_manage) { _, _ ->
                AppUtil.launchMainToInputMethodList(context)
            }
            .setPositiveButton(R.string.keyboard_switch_other) { current, _ ->
                current.dismiss()
                service.openSystemPicker()
            }
            .create()
        return dialog
    }
}
