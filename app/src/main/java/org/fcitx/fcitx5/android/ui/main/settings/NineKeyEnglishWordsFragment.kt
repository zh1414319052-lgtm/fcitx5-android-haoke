/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.ui.main.settings

import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.keyboard.NineKeyEnglishCatalog
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.ui.common.SettingsUi
import org.fcitx.fcitx5.android.ui.main.MainViewModel

class NineKeyEnglishWordsFragment : Fragment() {

    private val viewModel: MainViewModel by activityViewModels()
    private lateinit var editor: EditText
    private lateinit var statusView: TextView

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        fun dp(value: Int) = SettingsUi.dp(ctx, value)
        val enabledPref = AppPrefs.getInstance().keyboard.nineKeyEnglishCandidates

        val content = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }

        val headerCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = SettingsUi.surface(ctx, R.color.ui_soft)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            addView(
                SettingsUi.text(ctx, getString(R.string.nine_key_english_title), 18f).apply {
                    setTypeface(typeface, Typeface.BOLD)
                }
            )
            addView(
                SettingsUi.text(ctx, getString(R.string.nine_key_english_subtitle), 13f, muted = true),
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) }
            )
            val switchRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(
                    SettingsUi.text(ctx, getString(R.string.nine_key_english_candidates), 15f),
                    LinearLayout.LayoutParams(0, -2, 1f)
                )
                addView(Switch(ctx).apply {
                    isChecked = enabledPref.getValue()
                    setOnCheckedChangeListener { _, checked ->
                        enabledPref.setValue(checked)
                    }
                })
            }
            addView(switchRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
            statusView = SettingsUi.text(ctx, "", 12f).apply {
                setTextColor(SettingsUi.color(ctx, R.color.ui_primary))
            }
            addView(statusView, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        }
        content.addView(headerCard, LinearLayout.LayoutParams(-1, -2))

        val editorCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = SettingsUi.surface(ctx)
            setPadding(dp(14), dp(12), dp(14), dp(14))
            addView(SettingsUi.text(ctx, getString(R.string.nine_key_english_editor_label), 13f, muted = true))
            editor = EditText(ctx).apply {
                hint = getString(R.string.nine_key_english_editor_hint)
                gravity = Gravity.TOP or Gravity.START
                minLines = 8
                textSize = 15f
                setText(NineKeyEnglishCatalog.getCustomWords().joinToString("\n"))
            }
            addView(editor, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })

            val actions = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                val saveBtn = Button(ctx).apply {
                    text = getString(R.string.save)
                    isAllCaps = false
                    setOnClickListener {
                        val saved = NineKeyEnglishCatalog.saveCustomWords(editor.text.toString())
                        editor.setText(saved.joinToString("\n"))
                        refreshStatus(saved.size)
                        Toast.makeText(
                            ctx,
                            getString(R.string.nine_key_english_saved, saved.size),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                val clearBtn = Button(ctx).apply {
                    text = getString(R.string.nine_key_clear)
                    isAllCaps = false
                    setOnClickListener {
                        NineKeyEnglishCatalog.saveCustomWords("")
                        editor.setText("")
                        refreshStatus(0)
                        Toast.makeText(ctx, R.string.done, Toast.LENGTH_SHORT).show()
                    }
                }
                addView(saveBtn, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })
                addView(clearBtn, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6) })
            }
            addView(actions, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        }
        content.addView(editorCard, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })

        refreshStatus(NineKeyEnglishCatalog.getCustomWords().size)

        return ScrollView(ctx).apply {
            isFillViewport = true
            clipToPadding = false
            setPadding(dp(12), dp(12), dp(12), dp(16))
            setBackgroundColor(SettingsUi.color(ctx, R.color.ui_background))
            addView(content, ViewGroup.LayoutParams(-1, -2))
            SettingsUi.applyBottomInset(this)
        }
    }

    private fun refreshStatus(customCount: Int) {
        statusView.text = getString(
            R.string.nine_key_english_status,
            customCount,
            NineKeyEnglishCatalog.builtInWords.size
        )
    }

    override fun onResume() {
        super.onResume()
        viewModel.setToolbarTitle(getString(R.string.nine_key_english_title))
    }
}
