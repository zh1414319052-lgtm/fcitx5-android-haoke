/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.ui.main.settings.behavior

import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.clipboard.ClipboardManager
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.prefs.ManagedPreferenceFragment
import org.fcitx.fcitx5.android.ui.main.settings.EditTextIntPreference
import org.fcitx.fcitx5.android.utils.AppUtil

class ClipboardSettingsFragment : ManagedPreferenceFragment(AppPrefs.getInstance().clipboard) {
    private val limit = AppPrefs.getInstance().clipboard.clipboardHistoryLimit
    private var check: Job? = null
    private var dialog: AlertDialog? = null

    override fun onPreferenceUiCreated(screen: PreferenceScreen) {
        val ctx = screen.context
        val setting = screen.findPreference<EditTextIntPreference>(limit.key) ?: return
        setting.summaryProvider = Preference.SummaryProvider<EditTextIntPreference> {
            limit.getValue().toString() + "\n" + getString(R.string.clip_limit_rule)
        }
        setting.setOnPreferenceChangeListener { _, value ->
            val target = value as? Int ?: return@setOnPreferenceChangeListener false
            check?.cancel()
            if (target >= limit.getValue()) return@setOnPreferenceChangeListener true
            check = lifecycleScope.launch {
                val excess = ClipboardManager.unpinnedCount() - target
                if (!isResumed) return@launch
                if (excess <= 0) setting.text = target.toString()
                else {
                    dialog = AlertDialog.Builder(requireContext())
                        .setTitle(R.string.clipboard_limit)
                        .setMessage(getString(R.string.clip_confirm, target, excess))
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(R.string.clip_limit_yes) { _, _ -> setting.text = target.toString() }
                        .show()
                }
            }
            false
        }
        screen.addPreference(Preference(ctx).apply {
            setTitle(R.string.clip_search)
            setSummary(R.string.clip_private)
            setOnPreferenceClickListener { AppUtil.launchClipboardSearch(ctx); true }
        })
    }

    override fun onDestroyView() {
        check?.cancel()
        dialog?.dismiss()
        dialog = null
        super.onDestroyView()
    }
}
