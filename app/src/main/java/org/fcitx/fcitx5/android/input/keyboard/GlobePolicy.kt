/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.input.keyboard

/** Keyboard identities only. Never store the editor, text or originating application. */
internal object GlobePolicy {
    const val ENGLISH = "keyboard-us"
    const val PINYIN = "pinyin"
    const val NINE = "haoke-pinyin-t9"
    const val DOUBLE = "shuangpin"
    val common = listOf(PINYIN, NINE, DOUBLE, ENGLISH)

    fun choices(enabled: List<String>, available: Set<String>): List<String> =
        (common.filter { it in available || it in enabled } + enabled).distinct()

    /** Return only an enabled layout. Missing pairs go to an explicit choice, never another app. */
    fun other(current: String, enabled: List<String>, previous: String): String? {
        if (current != ENGLISH) return ENGLISH.takeIf { it in enabled }
        if (previous != ENGLISH && previous in enabled) return previous
        return common.firstOrNull { it != ENGLISH && it in enabled }
            ?: enabled.firstOrNull { it != ENGLISH }
    }

    fun initialTap(legacy: String?): String = when (legacy) {
        "ToggleActivate", "NextInputMethodApp" -> legacy
        // AndroidX wrote the old default even on simply visiting the preference page.
        else -> "ChineseEnglish"
    }
}
