/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.ui.main.settings

import android.app.AlertDialog
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import androidx.appcompat.widget.SwitchCompat
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.keyboard.CustomKeyOverride
import org.fcitx.fcitx5.android.data.keyboard.CustomKeyboardLayoutManager
import org.fcitx.fcitx5.android.data.keyboard.CustomKeyboardProfile
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.theme.ThemeManager
import org.fcitx.fcitx5.android.data.theme.ThemePrefs
import org.fcitx.fcitx5.android.input.AutoScaleTextView
import org.fcitx.fcitx5.android.input.keyboard.keyLegends
import org.fcitx.fcitx5.android.input.keyboard.placeHintInCorner
import org.fcitx.fcitx5.android.input.keyboard.KeyDef
import org.fcitx.fcitx5.android.input.keyboard.TextKeyboard
import org.fcitx.fcitx5.android.ui.common.SettingsUi
import org.fcitx.fcitx5.android.ui.main.MainViewModel
import kotlin.math.roundToInt

class KeyboardLayoutEditorFragment : Fragment() {

    private val viewModel: MainViewModel by activityViewModels()

    private var editingSplit = false
    private var profile: CustomKeyboardProfile = CustomKeyboardProfile()

    private lateinit var enableSwitch: SwitchCompat
    private lateinit var standardTabBtn: Button
    private lateinit var splitTabBtn: Button
    private lateinit var gridContainer: LinearLayout
    private lateinit var summaryView: TextView

    private val importLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@registerForActivityResult
            val ctx = requireContext()
            lifecycleScope.launch {
                val raw = withContext(Dispatchers.IO) {
                    runCatching {
                        ctx.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    }.getOrNull()
                }
                if (raw.isNullOrBlank()) {
                    Toast.makeText(ctx, R.string.layout_editor_import_failed, Toast.LENGTH_SHORT).show()
                    return@launch
                }
                CustomKeyboardLayoutManager.importJson(raw).onSuccess { imported ->
                    profile = CustomKeyboardLayoutManager.saveProfile(imported)
                    renderAll()
                    Toast.makeText(ctx, R.string.layout_editor_imported, Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(ctx, R.string.layout_editor_import_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }

    private val exportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri == null) return@registerForActivityResult
            val ctx = requireContext()
            val text = CustomKeyboardLayoutManager.exportJson(profile)
            lifecycleScope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        ctx.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(text) }
                        true
                    }.getOrDefault(false)
                }
                Toast.makeText(
                    ctx,
                    if (ok) R.string.layout_editor_exported else R.string.layout_editor_export_failed,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        fun dp(value: Int) = SettingsUi.dp(ctx, value)
        profile = CustomKeyboardLayoutManager.getProfile()

        val rootContent = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }

        val headerCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = SettingsUi.surface(ctx, R.color.ui_soft)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            addView(
                SettingsUi.text(ctx, getString(R.string.layout_editor_title), 18f).apply {
                    setTypeface(typeface, Typeface.BOLD)
                }
            )
            addView(
                SettingsUi.text(ctx, getString(R.string.layout_editor_subtitle), 13f, muted = true),
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) }
            )
            val switchRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(
                    SettingsUi.text(ctx, getString(R.string.layout_editor_enable), 15f),
                    LinearLayout.LayoutParams(0, -2, 1f)
                )
                enableSwitch = SwitchCompat(ctx).apply {
                    isChecked = profile.enabled
                    setOnCheckedChangeListener { _, checked ->
                        if (profile.enabled != checked) {
                            profile = CustomKeyboardLayoutManager.saveProfile(profile.copy(enabled = checked))
                            renderSummary()
                        }
                    }
                }
                addView(enableSwitch, LinearLayout.LayoutParams(-2, -2))
            }
            addView(switchRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
            summaryView = SettingsUi.text(ctx, "", 12f).apply {
                setTextColor(SettingsUi.color(ctx, R.color.ui_primary))
            }
            addView(summaryView, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        }
        rootContent.addView(headerCard, LinearLayout.LayoutParams(-1, -2))

        val modeTabs = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            standardTabBtn = Button(ctx).apply {
                text = getString(R.string.layout_editor_mode_standard)
                isAllCaps = false
                setOnClickListener {
                    editingSplit = false
                    renderAll()
                }
            }
            splitTabBtn = Button(ctx).apply {
                text = getString(R.string.layout_editor_mode_split)
                isAllCaps = false
                setOnClickListener {
                    editingSplit = true
                    renderAll()
                }
            }
            addView(standardTabBtn, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })
            addView(splitTabBtn, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6) })
        }
        rootContent.addView(modeTabs, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })

        gridContainer = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = SettingsUi.surface(ctx)
            setPadding(dp(8), dp(12), dp(8), dp(12))
        }
        rootContent.addView(gridContainer, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        val bottomActions = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            val importBtn = Button(ctx).apply {
                text = getString(R.string.layout_editor_import)
                isAllCaps = false
                setOnClickListener { importLauncher.launch(arrayOf("application/json", "*/*")) }
            }
            val exportBtn = Button(ctx).apply {
                text = getString(R.string.layout_editor_export)
                isAllCaps = false
                setOnClickListener { exportLauncher.launch("haoke_keyboard_layout.json") }
            }
            val resetBtn = Button(ctx).apply {
                text = getString(R.string.layout_editor_reset)
                isAllCaps = false
                setOnClickListener {
                    AlertDialog.Builder(ctx)
                        .setTitle(R.string.layout_editor_reset)
                        .setMessage(R.string.layout_editor_reset_confirm)
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(android.R.string.ok) { _, _ ->
                            profile = CustomKeyboardLayoutManager.resetToDefault()
                            renderAll()
                            Toast.makeText(ctx, R.string.done, Toast.LENGTH_SHORT).show()
                        }
                        .show()
                }
            }
            addView(importBtn, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(4) })
            addView(exportBtn, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(4); marginEnd = dp(4) })
            addView(resetBtn, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(4) })
        }
        rootContent.addView(bottomActions, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })

        renderAll()

        return ScrollView(ctx).apply {
            isFillViewport = true
            clipToPadding = false
            setPadding(dp(12), dp(12), dp(12), dp(16))
            setBackgroundColor(SettingsUi.color(ctx, R.color.ui_background))
            addView(rootContent, ViewGroup.LayoutParams(-1, -2))
            SettingsUi.applyBottomInset(this)
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.setToolbarTitle(getString(R.string.layout_editor_title))
    }

    private fun currentBaseRows(): List<List<KeyDef>> {
        val prefs = AppPrefs.getInstance().keyboard
        return if (editingSplit) {
            TextKeyboard.buildSplitLayout(
                commaPeriodBottom = prefs.splitCommaPeriodBottom.getValue(),
                redundantMode = prefs.splitMiddleRedundantKeys.getValue(),
                showNumberRow = prefs.showNumberRowOnTextKeyboard.getValue(),
                applyCustom = false,
                widthMode = prefs.tabletSplitWidthMode.getValue()
            )
        } else {
            TextKeyboard.buildStandardLayout(
                showNumberRow = prefs.showNumberRowOnTextKeyboard.getValue(),
                bottomRowPreset = prefs.bottomRowLayoutPreset.getValue(),
                applyCustom = false
            )
        }
    }

    private fun renderAll() {
        enableSwitch.isChecked = profile.enabled
        standardTabBtn.alpha = if (!editingSplit) 1f else 0.55f
        splitTabBtn.alpha = if (editingSplit) 1f else 0.55f
        renderSummary()
        renderGrid()
    }

    private fun renderSummary() {
        val map = if (editingSplit) profile.splitOverrides else profile.standardOverrides
        summaryView.text = getString(
            R.string.layout_editor_status,
            map.size,
            if (profile.enabled) getString(R.string.layout_editor_state_on) else getString(R.string.layout_editor_state_off)
        )
    }

    private fun renderGrid() {
        val ctx = context ?: return
        fun dp(value: Int) = SettingsUi.dp(ctx, value)
        gridContainer.removeAllViews()

        val baseRows = currentBaseRows()
        val overrides = if (editingSplit) profile.splitOverrides else profile.standardOverrides
        val customized = CustomKeyboardLayoutManager.applyOverrides(
            baseRows,
            isSplit = editingSplit,
            profile = profile.copy(enabled = true)
        )

        val keyboard = AppPrefs.getInstance().keyboard
        val displayRows = when {
            !keyboard.fixedSwitch.getValue() -> customized
            editingSplit -> TextKeyboard.withSplitSwitches(
                customized, keyboard.splitCommaPeriodBottom.getValue(), keyboard.tabletSplitWidthMode.getValue()
            )
            else -> TextKeyboard.withStandardSwitches(customized, keyboard.bottomRowLayoutPreset.getValue())
        }
        val primaryColor = SettingsUi.color(ctx, R.color.ui_primary)
        val lineColor = SettingsUi.color(ctx, R.color.ui_line)
        val softColor = SettingsUi.color(ctx, R.color.ui_soft)
        val surfaceColor = SettingsUi.color(ctx, R.color.ui_background)

        val position = ThemeManager.prefs.punctuationPosition.getValue()
        val hints = AppPrefs.getInstance().keyboard.showKeyAltSymbols.getValue() &&
            position != ThemePrefs.PunctuationPosition.None
        displayRows.forEachIndexed { rIdx, row ->
            val rowLayout = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            row.forEach cell@{ def ->
                // The fixed bottom row reuses the editable key instances in their new
                // positions. Resolve them to the saved, pre-reorder slot for editing.
                val original = customized[rIdx].indexOfFirst { it === def }
                val baseDef = baseRows[rIdx].getOrNull(original) ?: def
                val keyId = CustomKeyboardLayoutManager.keySlotId(rIdx, original)
                val editable = original >= 0 && CustomKeyboardLayoutManager.isEditableKey(baseDef)
                val isModified = editable && keyId in overrides
                val weight = def.appearance.percentWidth.takeIf { it > 0f } ?: 0.25f

                if (def.appearance is KeyDef.Appearance.Spacer) {
                    rowLayout.addView(View(ctx), LinearLayout.LayoutParams(0, dp(42), weight))
                    return@cell
                }

                val labelText = when (val app = def.appearance) {
                    is KeyDef.Appearance.AltText -> app.displayText
                    is KeyDef.Appearance.Text -> app.displayText
                    is KeyDef.Appearance.Image -> when (app.viewId) {
                        R.id.button_caps -> "⇧"
                        R.id.button_backspace -> "⌫"
                        R.id.button_return -> "↵"
                        R.id.button_lang -> "🌐"
                        else -> "•"
                    }
                    else -> "•"
                }
                val altText = (def.appearance as? KeyDef.Appearance.AltText)?.altText.orEmpty()
                val bottomAltText = (def.appearance as? KeyDef.Appearance.AltText)?.bottomAltText.orEmpty()

                fun label(value: String, main: Boolean, color: Int) = AutoScaleTextView(ctx).apply {
                    includeFontPadding = false
                    text = value
                    textSize = if (!main) 9.5f else if (value.length > 2) 12f else 17f
                    gravity = Gravity.CENTER
                    setTypeface(typeface, if (isModified) Typeface.BOLD else Typeface.NORMAL)
                    setTextColor(color)
                    legend = if (main && def.appearance is KeyDef.Appearance.AltText) AutoScaleTextView.Legend.Letter
                        else AutoScaleTextView.Legend.Symbol
                    setPadding(0, 0, 0, 0)
                }
                val cell = keyLegends(
                    ctx,
                    label(labelText, true, if (isModified) primaryColor else SettingsUi.color(ctx, R.color.ui_text)),
                    altText.takeIf { hints && it.isNotBlank() }?.let {
                        label(it, false, if (isModified) primaryColor else SettingsUi.color(ctx, R.color.ui_muted))
                    },
                    bottomAltText.takeIf { hints && it.isNotBlank() }?.let { label(it, false, primaryColor) },
                    useCorner = { placeHintInCorner(bottomAltText.isNotEmpty(), position, resources.configuration.orientation) },
                    marginX = { dp(1) }, marginY = { dp(3) }
                ).apply {
                    background = GradientDrawable().apply {
                        cornerRadius = dp(6).toFloat()
                        setColor(if (editable) surfaceColor else softColor)
                        setStroke(dp(if (isModified) 2 else 1), if (isModified) primaryColor else lineColor)
                    }
                    alpha = if (editable) 1f else 0.65f
                    if (editable) {
                        setOnClickListener {
                            showKeyEditDialog(keyId, baseDef, overrides[keyId])
                        }
                    }
                }
                rowLayout.addView(
                    cell,
                    LinearLayout.LayoutParams(0, dp(48), weight).apply {
                        setMargins(dp(1), dp(2), dp(1), dp(2))
                    }
                )
            }
            gridContainer.addView(rowLayout, LinearLayout.LayoutParams(-1, -2))
        }
    }

    private fun showKeyEditDialog(keyId: String, baseDef: KeyDef, currentOverride: CustomKeyOverride?) {
        val ctx = requireContext()
        fun dp(value: Int) = SettingsUi.dp(ctx, value)

        val defaultLabel = when (val app = baseDef.appearance) {
            is KeyDef.Appearance.AltText -> app.displayText
            is KeyDef.Appearance.Text -> app.displayText
            else -> ""
        }
        val defaultAlt = (baseDef.appearance as? KeyDef.Appearance.AltText)?.altText.orEmpty()
        val isAltCapable = baseDef.appearance is KeyDef.Appearance.AltText

        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(4))
        }

        val labelInput = EditText(ctx).apply {
            hint = getString(R.string.layout_editor_primary_hint)
            setText(currentOverride?.label ?: defaultLabel)
            isSingleLine = true
        }
        container.addView(SettingsUi.text(ctx, getString(R.string.layout_editor_primary_label), 13f, muted = true))
        container.addView(labelInput)

        var altInput: EditText? = null
        var swipeDownInput: EditText? = null
        if (isAltCapable) {
            altInput = EditText(ctx).apply {
                hint = getString(R.string.layout_editor_alt_hint)
                setText(currentOverride?.altText ?: defaultAlt)
                isSingleLine = true
            }
            container.addView(
                SettingsUi.text(ctx, getString(R.string.layout_editor_alt_label), 13f, muted = true),
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
            )
            container.addView(altInput)

            val defaultBottom = (baseDef.appearance as? KeyDef.Appearance.AltText)?.bottomAltText.orEmpty()
            swipeDownInput = EditText(ctx).apply {
                hint = getString(R.string.layout_editor_swipe_down_hint)
                setText(currentOverride?.swipeDownText ?: defaultBottom)
                isSingleLine = true
            }
            container.addView(
                SettingsUi.text(ctx, getString(R.string.layout_editor_swipe_down_label), 13f, muted = true),
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
            )
            container.addView(swipeDownInput)
        }

        var weightPercent = ((currentOverride?.widthWeight ?: 1.0f) * 100f).roundToInt().coerceIn(70, 140)
        val weightLabel = SettingsUi.text(ctx, getString(R.string.layout_editor_width_weight, weightPercent), 13f, muted = true)
        val seekBar = SeekBar(ctx).apply {
            max = 70 // 70%..140%
            progress = weightPercent - 70
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    weightPercent = 70 + p
                    weightLabel.text = getString(R.string.layout_editor_width_weight, weightPercent)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        container.addView(weightLabel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        container.addView(seekBar)

        AlertDialog.Builder(ctx)
            .setTitle(getString(R.string.layout_editor_edit_key_title, defaultLabel))
            .setView(container)
            .setPositiveButton(R.string.save) { _, _ ->
                val newLabel = labelInput.text.toString().trim().take(4)
                if (newLabel.isEmpty()) return@setPositiveButton
                val newAlt = altInput?.text?.toString()?.trim()?.take(4) ?: ""
                val newSwipeDown = swipeDownInput?.text?.toString()?.trim()?.take(4) ?: ""
                val newWeight = weightPercent / 100f
                val ov = CustomKeyOverride(keyId, newLabel, newAlt, newWeight, newSwipeDown)
                val updated = if (editingSplit) {
                    profile.copy(enabled = true, splitOverrides = profile.splitOverrides + (keyId to ov))
                } else {
                    profile.copy(enabled = true, standardOverrides = profile.standardOverrides + (keyId to ov))
                }
                profile = CustomKeyboardLayoutManager.saveProfile(updated)
                renderAll()
            }
            .setNeutralButton(R.string.layout_editor_reset_single) { _, _ ->
                val updated = if (editingSplit) {
                    profile.copy(splitOverrides = profile.splitOverrides - keyId)
                } else {
                    profile.copy(standardOverrides = profile.standardOverrides - keyId)
                }
                profile = CustomKeyboardLayoutManager.saveProfile(updated)
                renderAll()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
