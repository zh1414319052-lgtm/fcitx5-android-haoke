/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2024-2026 Fcitx5 for Android Contributors
 */

package org.fcitx.fcitx5.android.ui.main.settings.behavior

import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceScreen
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.prefs.ManagedPreferenceFragment

class CandidatesSettingsFragment : ManagedPreferenceFragment(AppPrefs.getInstance().candidates) {

    override fun onPreferenceUiCreated(screen: PreferenceScreen) {
        val ctx = screen.context
        val keyboardPrefs = AppPrefs.getInstance().keyboard

        // Move existing floating physical-keyboard preferences under a clearly labeled category
        val existingPrefs = ArrayList<Preference>(screen.preferenceCount)
        for (i in 0 until screen.preferenceCount) {
            existingPrefs.add(screen.getPreference(i))
        }
        existingPrefs.forEach { screen.removePreference(it) }

        val barCategory = PreferenceCategory(ctx).apply {
            setTitle(R.string.candidate_bar_section_title)
            isIconSpaceReserved = false
        }
        screen.addPreference(barCategory)

        val barKeys = listOf(
            keyboardPrefs.candidateBarFontSize.key,
            keyboardPrefs.candidateBarHeight.key,
            keyboardPrefs.candidateItemWidth.key,
            keyboardPrefs.horizontalCandidateScrollable.key
        )
        barKeys.forEach { key ->
            val ui = keyboardPrefs.managedPreferencesUi.find { it.key == key } ?: return@forEach
            barCategory.addPreference(ui.createUi(ctx))
        }

        val floatingCategory = PreferenceCategory(ctx).apply {
            setTitle(R.string.floating_candidates_section_title)
            isIconSpaceReserved = false
        }
        screen.addPreference(floatingCategory)
        existingPrefs.forEach { floatingCategory.addPreference(it) }
    }
}
