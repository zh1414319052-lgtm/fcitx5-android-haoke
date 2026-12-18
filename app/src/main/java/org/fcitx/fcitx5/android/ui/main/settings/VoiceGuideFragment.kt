/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.ui.main.settings

import android.view.inputmethod.InputMethodInfo
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.ui.common.SettingsUi
import org.fcitx.fcitx5.android.utils.InputMethodUtil

class VoiceGuideFragment : KeyboardPage(R.string.voice_hub) {
    private lateinit var status: TextView
    private lateinit var group: RadioGroup
    private val enabled get() = prefs.keyboard.showVoiceInputButton
    private val preferred get() = prefs.keyboard.preferredVoiceInput

    override fun buildPage() {
        status = note(bold = true)
        toggle(R.string.voice_use, enabled.getValue()) {
            enabled.setValue(it)
            refresh()
        }
        group = RadioGroup(requireContext()).also { content.addView(it, gap()) }
        action(R.string.voice_manage) { systemAction { InputMethodUtil.startSettingsActivity(requireContext()) } }
        action(R.string.voice_picker) { systemAction { InputMethodUtil.showPicker() } }
        note(getString(R.string.voice_help))
        trialBox()
    }

    private fun systemAction(action: () -> Unit) {
        try { action() } catch (_: RuntimeException) { toast(getString(R.string.voice_failed)) }
    }

    private fun InputMethodInfo.title() = loadLabel(requireContext().packageManager).toString()

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val options = runCatching { InputMethodUtil.listVoiceInputMethods().map { it.first } }.getOrDefault(emptyList())
        val installed = runCatching { InputMethodUtil.installedVoiceKeyboards() }.getOrDefault(emptyList())
        val id = preferred.getValue()
        val selected = options.firstOrNull { it.id == id } ?: options.singleOrNull()?.takeIf { id.isEmpty() }
        val state = when {
            installed.isEmpty() && options.isEmpty() -> getString(R.string.voice_missing)
            options.isEmpty() -> getString(R.string.voice_disabled, installed.joinToString { it.title() })
            selected == null -> getString(R.string.voice_choose)
            enabled.getValue() -> getString(R.string.voice_ready, selected.title())
            else -> selected.title()
        }
        status.text = if (enabled.getValue()) state else getString(R.string.voice_off) + "\n" + state
        group.removeAllViews()
        options.forEach { info ->
            group.addView(RadioButton(requireContext()).apply {
                text = info.title()
                isChecked = info.id == selected?.id
                minHeight = dp(52)
                setTextColor(SettingsUi.color(context, R.color.ui_text))
                setOnClickListener {
                    preferred.setValue(info.id)
                    refresh()
                }
            })
        }
    }
}
