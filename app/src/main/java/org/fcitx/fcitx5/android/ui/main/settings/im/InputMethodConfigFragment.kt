/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2025 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.ui.main.settings.im

import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.core.FcitxAPI
import org.fcitx.fcitx5.android.core.RawConfig
import org.fcitx.fcitx5.android.data.pinyin.CustomShuangpinManager
import org.fcitx.fcitx5.android.ui.main.settings.FcitxPreferenceFragment
import org.fcitx.fcitx5.android.ui.main.settings.SettingsRoute
import org.fcitx.fcitx5.android.utils.lazyRoute
import org.fcitx.fcitx5.android.utils.navigateWithAnim

class InputMethodConfigFragment : FcitxPreferenceFragment() {
    val args by lazyRoute<SettingsRoute.InputMethodConfig>()

    override fun getPageTitle(): String = args.name

    override suspend fun obtainConfig(fcitx: FcitxAPI): RawConfig {
        return fcitx.getImConfig(args.uniqueName)
    }

    override suspend fun saveConfig(fcitx: FcitxAPI, newConfig: RawConfig) {
        fcitx.setImConfig(args.uniqueName, newConfig)
    }

    override fun onPreferenceScreenCreated(screen: PreferenceScreen) {
        if (args.uniqueName != "shuangpin") return
        val ctx = requireContext()
        screen.addPreference(Preference(ctx).apply {
            key = CUSTOM_SHUANGPIN_PREF_KEY
            title = ctx.getString(R.string.custom_shuangpin_title)
            summary = buildCustomShuangpinSummary()
            order = 1
            isIconSpaceReserved = false
            isSingleLineTitle = false
            setOnPreferenceClickListener {
                navigateWithAnim(SettingsRoute.CustomShuangpin)
                true
            }
        })
    }

    override fun onResume() {
        super.onResume()
        if (args.uniqueName == "shuangpin") {
            preferenceScreen?.findPreference<Preference>(CUSTOM_SHUANGPIN_PREF_KEY)?.summary =
                buildCustomShuangpinSummary()
        }
    }

    private fun buildCustomShuangpinSummary(): String {
        val ctx = requireContext()
        val existing = CustomShuangpinManager.read()
        return if (existing == null) {
            ctx.getString(R.string.custom_shuangpin_entry_summary_empty)
        } else {
            val check = CustomShuangpinManager.validate(existing)
            ctx.getString(
                R.string.custom_shuangpin_status_configured,
                check.schemeName ?: "sp.dat",
                check.mappingCount
            )
        }
    }

    companion object {
        private const val CUSTOM_SHUANGPIN_PREF_KEY = "haoke_custom_shuangpin_profile"
    }
}