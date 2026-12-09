/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.ui.main.settings

import android.app.AlertDialog
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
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
import org.fcitx.fcitx5.android.data.pinyin.CustomShuangpinManager
import org.fcitx.fcitx5.android.ui.common.SettingsUi
import org.fcitx.fcitx5.android.ui.main.MainViewModel

class CustomShuangpinFragment : Fragment() {

    private val viewModel: MainViewModel by activityViewModels()

    private lateinit var statusView: TextView
    private lateinit var editorView: EditText

    private val importLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@registerForActivityResult
            lifecycleScope.launch {
                val text = withContext(Dispatchers.IO) {
                    runCatching {
                        requireContext().contentResolver.openInputStream(uri)
                            ?.bufferedReader(Charsets.UTF_8)
                            ?.use { it.readText() }
                    }.getOrNull()
                }
                if (text.isNullOrBlank()) {
                    Toast.makeText(
                        requireContext(),
                        R.string.custom_shuangpin_import_failed,
                        Toast.LENGTH_SHORT
                    ).show()
                    return@launch
                }
                editorView.setText(text)
                saveAndReload(text)
            }
        }

    private val exportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            if (uri == null) return@registerForActivityResult
            val content = editorView.text?.toString().orEmpty()
            lifecycleScope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        requireContext().contentResolver.openOutputStream(uri)
                            ?.bufferedWriter(Charsets.UTF_8)
                            ?.use { it.write(content) }
                        true
                    }.getOrDefault(false)
                }
                Toast.makeText(
                    requireContext(),
                    if (ok) R.string.custom_shuangpin_exported else R.string.custom_shuangpin_export_failed,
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

        val rootContent = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }

        val infoCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = SettingsUi.surface(ctx, R.color.ui_soft)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            addView(
                SettingsUi.text(ctx, getString(R.string.custom_shuangpin_title), 17f).apply {
                    setTypeface(typeface, Typeface.BOLD)
                }
            )
            addView(
                SettingsUi.text(ctx, getString(R.string.custom_shuangpin_hint), 13f, muted = true),
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) }
            )
            statusView = SettingsUi.text(ctx, "", 13f).apply {
                setTextColor(SettingsUi.color(ctx, R.color.ui_primary))
            }
            addView(statusView, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        }
        rootContent.addView(infoCard, LinearLayout.LayoutParams(-1, -2))

        fun actionButton(labelRes: Int, onClick: () -> Unit): Button = Button(ctx).apply {
            text = getString(labelRes)
            isAllCaps = false
            setOnClickListener { onClick() }
        }

        val actionsRow1 = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(
                actionButton(R.string.custom_shuangpin_import) {
                    importLauncher.launch(arrayOf("*/*"))
                },
                LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) }
            )
            addView(
                actionButton(R.string.custom_shuangpin_load_template) {
                    editorView.setText(CustomShuangpinManager.sampleTemplate())
                },
                LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6) }
            )
        }
        rootContent.addView(actionsRow1, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })

        val actionsRow2 = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(
                actionButton(R.string.custom_shuangpin_export) {
                    exportLauncher.launch("sp.dat")
                },
                LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) }
            )
            addView(
                actionButton(R.string.custom_shuangpin_clear) {
                    AlertDialog.Builder(ctx)
                        .setTitle(R.string.custom_shuangpin_clear)
                        .setMessage(R.string.custom_shuangpin_clear_confirm)
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(android.R.string.ok) { _, _ ->
                            lifecycleScope.launch {
                                withContext(Dispatchers.IO) { CustomShuangpinManager.delete() }
                                viewModel.fcitx.runOnReady { reloadConfig() }
                                editorView.setText("")
                                refreshStatus()
                                Toast.makeText(ctx, R.string.done, Toast.LENGTH_SHORT).show()
                            }
                        }
                        .show()
                },
                LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6) }
            )
        }
        rootContent.addView(actionsRow2, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        editorView = EditText(ctx).apply {
            background = SettingsUi.surface(ctx)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            gravity = Gravity.TOP or Gravity.START
            minLines = 12
            textSize = 13f
            typeface = Typeface.MONOSPACE
            setTextColor(SettingsUi.color(ctx, R.color.ui_text))
            setHintTextColor(SettingsUi.color(ctx, R.color.ui_muted))
            hint = getString(R.string.custom_shuangpin_editor_hint)
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setHorizontallyScrolling(false)
        }
        rootContent.addView(editorView, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })

        val saveBtn = actionButton(R.string.custom_shuangpin_save_apply) {
            saveAndReload(editorView.text?.toString().orEmpty())
        }
        rootContent.addView(saveBtn, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })

        return ScrollView(ctx).apply {
            isFillViewport = true
            clipToPadding = false
            setPadding(dp(16), dp(12), dp(16), dp(16))
            setBackgroundColor(SettingsUi.color(ctx, R.color.ui_background))
            addView(rootContent, ViewGroup.LayoutParams(-1, -2))
            SettingsUi.applyBottomInset(this)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        lifecycleScope.launch {
            val existing = withContext(Dispatchers.IO) { CustomShuangpinManager.read() }
            if (existing != null) {
                editorView.setText(existing)
            }
            refreshStatus()
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.setToolbarTitle(getString(R.string.custom_shuangpin_title))
    }

    private fun refreshStatus() {
        val current = CustomShuangpinManager.read()
        statusView.text = if (current == null) {
            getString(R.string.custom_shuangpin_status_empty)
        } else {
            val check = CustomShuangpinManager.validate(current)
            val name = check.schemeName ?: "sp.dat"
            getString(R.string.custom_shuangpin_status_configured, name, check.mappingCount)
        }
    }

    private fun saveAndReload(content: String) {
        val check = CustomShuangpinManager.validate(content)
        if (!check.valid) {
            Toast.makeText(
                requireContext(),
                R.string.custom_shuangpin_invalid_format,
                Toast.LENGTH_LONG
            ).show()
            return
        }
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                CustomShuangpinManager.save(content)
            }
            viewModel.fcitx.runOnReady {
                reloadConfig()
            }
            refreshStatus()
            Toast.makeText(
                requireContext(),
                R.string.custom_shuangpin_saved_applied,
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
