/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.ui.main.settings

import org.fcitx.fcitx5.android.input.keyboard.chooseKeyboard
import android.app.AlertDialog
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.input.keyboard.AutoLayoutPolicy
import org.fcitx.fcitx5.android.input.keyboard.DoublePinyin
import org.fcitx.fcitx5.android.ui.common.SettingsUi

class NineKeyDoubleFragment : KeyboardPage(R.string.t9_double_title) {
    private var codec = DoublePinyin("xiaohe")
    private var enabled = false
    private lateinit var sample: TextView
    private lateinit var collisions: TextView
    private lateinit var trial: EditText
    private val cells = mutableMapOf<String, TextView>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val p = prefs.internal
        enabled = savedInstanceState?.getBoolean("enabled") ?: p.t9Double.getValue()
        codec = DoublePinyin(savedInstanceState?.getString("preset") ?: p.t9DoublePreset.getValue(),
            DoublePinyin.parse(savedInstanceState?.getString("map") ?: p.t9DoubleMap.getValue()).orEmpty())
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("map", codec.serialize())
        outState.putString("preset", codec.preset)
        outState.putBoolean("enabled", enabled)
    }

    override fun buildPage() {
        cells.clear()
        val switch = toggle(R.string.t9_double_enable, enabled) { enabled = it }
        note(getString(R.string.t9_double_help))
        sample = note(bold = true)
        trial = trialBox()
        action(R.string.t9_double_try) {
            switch.isChecked = true
            save(true)
        }
        action(R.string.t9_double_saved_title) { save(false) }
        section(R.string.t9_double_preset)
        val radio = RadioGroup(requireContext()).apply { orientation = RadioGroup.HORIZONTAL }
        content.addView(radio)
        listOf("xiaohe" to R.string.t9_double_xiaohe, "ziranma" to R.string.t9_double_ziranma).forEach { (id, title) ->
            val option = RadioButton(requireContext()).apply {
                setText(title)
                minHeight = dp(50)
                setTextColor(SettingsUi.color(context, R.color.ui_text))
                isChecked = id == codec.preset
                setOnClickListener {
                    if (id != codec.preset) { codec = DoublePinyin(id); render() }
                }
            }
            radio.addView(option, RadioGroup.LayoutParams(0, -2, 1f))
        }
        note(getString(R.string.t9_double_switched))
        note(getString(R.string.t9_double_zero))
        collisions = note()
        addKeys(R.string.t9_double_initial, "i.", DoublePinyin.initials)
        addKeys(R.string.t9_double_final, "f.", DoublePinyin.finals)
        action(R.string.t9_double_reset) { codec = DoublePinyin(codec.preset); render() }
        action(R.string.t9_double_saved_title) { save(false) }
        render()
    }

    private fun addKeys(title: Int, prefix: String, symbols: List<String>) {
        section(title)
        val ctx = requireContext()
        symbols.chunked(5).forEach { keys ->
            val row = LinearLayout(ctx)
            repeat(5) { index ->
                val key = keys.getOrNull(index)
                val cell = if (key == null) Space(ctx) else SettingsUi.text(ctx, "", 14f).apply {
                    gravity = Gravity.CENTER
                    minimumHeight = dp(56)
                    background = SettingsUi.clickableSurface(ctx)
                    cells[prefix + key] = this
                    setOnClickListener { pick(prefix + key) }
                }
                row.addView(cell, LinearLayout.LayoutParams(0, -2, 1f).apply { if (index > 0) marginStart = dp(5) })
            }
            content.addView(row, gap(5))
        }
    }

    private fun pick(key: String) {
        val digits = (2..9).map { it.toString() }.toTypedArray()
        val label = key.substringAfter('.')
        val same = codec.mapping.filter { it.key.startsWith(key.take(2)) && it.value == codec.mapping[key] }
            .keys.joinToString("  ") { it.substringAfter('.') }
        AlertDialog.Builder(requireContext())
            .setTitle(label + "   ·   " + same)
            .setSingleChoiceItems(digits, codec.mapping.getValue(key) - '2') { dialog, index ->
                codec = DoublePinyin(codec.preset, codec.mapping + (key to digits[index].first()))
                render()
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun render() {
        cells.forEach { (key, view) -> view.text = key.substringAfter('.') + "\n" + codec.mapping[key] }
        fun seq(a: String, b: String) = codec.digits(a) + " " + codec.digits(b)
        sample.text = getString(R.string.t9_double_display, seq("ni", "hao"), seq("zhong", "guo"), seq("zhang", "san"))
        val code = codec.digits("ni")
        collisions.text = getString(R.string.t9_double_collision, code + " → " + codec.byDigits[code].orEmpty().joinToString("  "))
    }

    private fun save(tryNow: Boolean) {
        viewLifecycleOwner.lifecycleScope.launch {
            if (tryNow && !model.fcitx.chooseKeyboard(AutoLayoutPolicy.IME_NINE_KEY_PINYIN)) {
                toast(getString(R.string.quick_unavailable))
                return@launch
            }
            prefs.internal.apply {
                t9DoubleMap.setValue(codec.serialize())
                t9DoublePreset.setValue(codec.preset)
                t9Double.setValue(enabled)
            }
            if (tryNow) showTrial(trial, AutoLayoutPolicy.IME_NINE_KEY_PINYIN)
            else toast(getString(if (enabled) R.string.t9_double_enable_first else R.string.t9_double_saved))
        }
    }
}
