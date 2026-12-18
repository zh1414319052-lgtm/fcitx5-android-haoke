/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.ui.main.settings

import android.os.Bundle
import android.view.View
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import org.fcitx.fcitx5.android.core.FcitxEvent
import org.fcitx.fcitx5.android.input.keyboard.GlobePolicy
import org.fcitx.fcitx5.android.input.keyboard.prepareNineKey
import org.fcitx.fcitx5.android.input.keyboard.LangSwitchBehavior
import org.fcitx.fcitx5.android.input.keyboard.chooseKeyboard
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.input.keyboard.AutoLayoutMode
import org.fcitx.fcitx5.android.input.keyboard.AutoLayoutPolicy
import org.fcitx.fcitx5.android.ui.common.SettingsUi
import org.fcitx.fcitx5.android.utils.navigateWithAnim

class QuickStartFragment : KeyboardPage(R.string.keyboard_hub) {
    private lateinit var status: TextView
    private lateinit var preview: TextView
    private lateinit var editor: EditText
    private lateinit var legend: androidx.appcompat.widget.SwitchCompat
    @androidx.annotation.Keep
    private val observeLabels = org.fcitx.fcitx5.android.data.prefs.ManagedPreference.OnChangeListener<Boolean> { _, on ->
        if (legend.isChecked != on) legend.isChecked = on
    }
    private val choices = linkedMapOf(
        AutoLayoutPolicy.IME_NINE_KEY_PINYIN to R.string.quick_t9,
        AutoLayoutPolicy.IME_FULL_PINYIN to R.string.quick_full,
        "shuangpin" to R.string.quick_double,
        "handwriting" to R.string.quick_hand
    )
    private var job: Job? = null

    override fun buildPage() {
        status = note(bold = true)
        val grid = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        content.addView(grid)
        choices.entries.chunked(2).forEach { pair ->
            val row = LinearLayout(requireContext())
            grid.addView(row, gap())
            pair.forEachIndexed { i, (id, title) ->
                val button = action(title) { activate(id) }
                content.removeView(button)
                row.addView(button, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i > 0) marginStart = dp(8) })
            }
        }
        preview = note().apply {
            gravity = Gravity.CENTER
            contentDescription = getString(R.string.quick_preview)
            letterSpacing = 0.08f
            setPadding(dp(4), dp(10), dp(4), dp(10))
            background = SettingsUi.surface(context)
        }
        editor = trialBox()
        if (prefs.keyboard.autoLayoutMode.getValue() != AutoLayoutMode.Off) note(getString(R.string.quick_autolayout))
        legend = toggle(R.string.legend_switch, prefs.keyboard.showKeyAltSymbols.getValue()) {
            if (prefs.keyboard.showKeyAltSymbols.getValue() != it) prefs.keyboard.showKeyAltSymbols.setValue(it)
        }
        prefs.keyboard.showKeyAltSymbols.registerOnChangeListener(observeLabels)
        note(getString(R.string.legend_hint))
        if (prefs.keyboard.showLangSwitchKey.getValue()) {
            val pair = prefs.keyboard.langSwitchKeyBehavior.getValue() == LangSwitchBehavior.ChineseEnglish
            note(getString(if (pair) R.string.keyboard_globe_hint else R.string.keyboard_globe_hold))
        }
        note(getString(R.string.keyboard_hide_hint))
        action(R.string.quick_more) { navigateWithAnim(SettingsRoute.InputMethodList) }
        action(R.string.t9_double_title) { navigateWithAnim(SettingsRoute.NineKeyDouble) }
        toggle(R.string.fixed_switch_keys, prefs.keyboard.fixedSwitch.getValue()) {
            prefs.keyboard.fixedSwitch.setValue(it)
        }
        note(getString(R.string.fixed_switch_hint))
        toggle(R.string.local_corrections, prefs.keyboard.localCorrections.getValue()) {
            prefs.keyboard.localCorrections.setValue(it)
        }
        note(getString(R.string.local_correction_hint))
        action(R.string.voice_hub) { navigateWithAnim(SettingsRoute.VoiceGuide) }
        action(R.string.quick_done) { findNavController().popBackStack() }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // Globe taps and picker selections can switch layouts while this page stays resumed.
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.fcitx.runImmediately { eventFlow }.collect { event ->
                    if (event is FcitxEvent.IMChangeEvent && job?.isActive != true && editor.isEnabled) {
                        render(event.data.uniqueName, event.data.displayName)
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        prefs.keyboard.showKeyAltSymbols.unregisterOnChangeListener(observeLabels)
        super.onDestroyView()
    }

    override fun onResume() {
        super.onResume()
        if (job?.isActive == true) return
        job = viewLifecycleOwner.lifecycleScope.launch {
            val beforeTrial = !editor.hasFocus()
            val im = model.fcitx.runOnReady {
                val active = currentIme()
                val list = enabledIme()
                val choice = prefs.internal.selectedKeyboard.getValue()
                // After service selection the native engine may still expose its first
                // subtype until the first text editor starts. Match the IME restore policy.
                val pending = beforeTrial && active.uniqueName == list.firstOrNull()?.uniqueName
                list.firstOrNull { pending && it.uniqueName == choice }
                    ?: list.firstOrNull { it.uniqueName == active.uniqueName }
                    ?: list.firstOrNull { it.uniqueName == choice }
                    ?: list.firstOrNull()
                    ?: active
            }
            render(im.uniqueName, im.displayName)
        }
    }

    private fun render(id: String, fallback: String = id) {
        val label = when {
            id == AutoLayoutPolicy.IME_NINE_KEY_PINYIN && prefs.internal.t9Double.getValue() ->
                getString(R.string.t9_double_title)
            id == GlobePolicy.ENGLISH -> getString(R.string.keyboard_switch_english)
            else -> choices[id]?.let { getString(it) } ?: fallback
        }
        val title = if (id.isBlank()) getString(R.string.quick_choose) else getString(R.string.quick_current, label)
        if (!title.contentEquals(status.text)) status.text = title
        val layout = when (id) {
            AutoLayoutPolicy.IME_NINE_KEY_PINYIN -> "1 ·     2 ABC    3 DEF\n4 GHI    5 JKL    6 MNO\n7 PQRS    8 TUV    9 WXYZ"
            "handwriting" -> "一   丨   丿   丶   乛"
            "shuangpin", "pinyin", "keyboard-us", "" -> "Q W E R T Y U I O P\nA S D F G H J K L\nZ X C V B N M"
            else -> fallback
        }
        // English and full pinyin share the same preview. Do not reflow it on every tap.
        if (!layout.contentEquals(preview.text)) preview.text = layout
    }

    private fun activate(id: String) {
        job?.cancel()
        job = viewLifecycleOwner.lifecycleScope.launch {
            try {
                if (id == AutoLayoutPolicy.IME_NINE_KEY_PINYIN) {
                    status.setText(R.string.quick_loading)
                    preview.setText(R.string.quick_loading_detail)
                    editor.isEnabled = false
                    if (!model.fcitx.prepareNineKey()) {
                        status.setText(R.string.quick_loading_failed)
                        preview.setText(R.string.quick_unavailable)
                        return@launch
                    }
                }
                if (id != "handwriting" && !model.fcitx.chooseKeyboard(id)) {
                    toast(getString(R.string.quick_unavailable))
                    return@launch
                }
                if (id == AutoLayoutPolicy.IME_NINE_KEY_PINYIN) prefs.internal.t9Double.setValue(false)
                editor.isEnabled = true
                render(id)
                showTrial(editor, id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status.setText(R.string.quick_unavailable)
                toast(getString(R.string.quick_unavailable))
            } finally {
                if (view != null) editor.isEnabled = true
            }
        }
    }
}
