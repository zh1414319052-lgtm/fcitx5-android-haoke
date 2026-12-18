/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android

import org.fcitx.fcitx5.android.input.ImeBackPress
import org.fcitx.fcitx5.android.input.KeyboardInsets
import org.fcitx.fcitx5.android.input.keyboard.GlobePolicy
import org.fcitx.fcitx5.android.utils.Const
import org.junit.Assert.*
import org.junit.Test

class NavigationAndGlobeTest {
    @Test fun upstreamAndDistributionHaveSeparateVersionLinks() {
        assertEquals("048f581c652367567b8ee5c28c5163b805288895", Const.upstreamCommit)
        assertEquals(
            "https://github.com/zh1414319052-lgtm/fcitx5-android-haoke/tree/haoke-v0.1.3.9",
            Const.sourceUrl("0.1.3-haoke.9", true)
        )
        assertTrue(Const.sourceUrl("0.1.4-haoke.12", true).endsWith("/tree/haoke-v0.1.4.12"))
    }

    @Test fun customOrDebugBuildsNeverInventTags() {
        val repo = "https://github.com/zh1414319052-lgtm/fcitx5-android-haoke"
        assertEquals(repo, Const.sourceUrl("0.1.3-haoke.9", false))
        assertEquals(repo, Const.sourceUrl("0.1.3-haoke.9-local", true))
        assertEquals(repo, Const.sourceUrl("0.1.3-haoke.9/../../", true))
    }

    @Test fun imeStripWinsOverShortGestureHandle() {
        assertEquals(132, KeyboardInsets.bottom(48, 132, 96, 96, 0, 0, false))
        assertEquals(132, KeyboardInsets.bottom(48, 0, 96, 96, 0, 132, false))
        assertEquals(132, KeyboardInsets.bottom(48, 132, 96, 96, 0, 132, true))
    }

    @Test fun zeroInsetsAndPreconsumedBarsDoNotAddBlankSpace() {
        assertEquals(0, KeyboardInsets.bottom(0, 0, 0, 0, 0, 0, false))
        assertEquals(0, KeyboardInsets.bottom(144, 0, 0, 0, 0, 0, false, 144))
        assertEquals(84, KeyboardInsets.bottom(48, 132, 96, 96, 0, 0, false, 48))
        assertEquals(0, KeyboardInsets.bottom(28, 0, 0, 0, 0, 0, false, 55))
    }

    @Test fun landscapeCutoutGesturesAndUserPreference() {
        assertEquals(96, KeyboardInsets.bottom(48, 0, 96, 160, 0, 0, false))
        assertEquals(48, KeyboardInsets.bottom(48, 0, 96, 160, 0, 0, true))
        assertEquals(66, KeyboardInsets.bottom(0, 0, 0, 0, 66, 0, true))
        assertEquals(51, KeyboardInsets.bottom(0, 0, 0, 51, 0, 0, false))
        assertEquals(110, KeyboardInsets.side(132, 22, 14, false))
        assertEquals(27, KeyboardInsets.side(0, 0, 27, false))
        assertEquals(0, KeyboardInsets.side(132, 0, 20, true))
    }

    @Test fun returnsOnlyOnValidKeyUp() {
        val key = ImeBackPress()
        assertFalse(key.down(false, false))
        assertFalse(key.up(false, true))
        assertTrue(key.down(true, false))
        assertTrue(key.down(true, true))
        assertTrue(key.up(false, true))
        assertFalse(key.up(false, true))
        assertFalse(key.tracking)
        key.down(true, false)
        assertFalse(key.up(true, true))
        key.down(true, false)
        key.reset()
        assertFalse(key.up(false, true))
        key.down(true, false)
        assertFalse(key.up(false, false))
    }

    @Test fun globeKeepsLastChineseKeyboard() = with(GlobePolicy) {
        val enabled = listOf(ENGLISH, PINYIN, NINE, DOUBLE)
        assertEquals(ENGLISH, other(NINE, enabled, PINYIN))
        assertEquals(NINE, other(ENGLISH, enabled, NINE))
        assertEquals(DOUBLE, other(ENGLISH, enabled, DOUBLE))
        assertEquals(PINYIN, other(ENGLISH, enabled, "removed"))
        assertNull(other(ENGLISH, listOf(ENGLISH), PINYIN))
        assertNull(other(PINYIN, listOf(PINYIN, NINE), NINE))
        assertEquals("rime", other(ENGLISH, listOf(ENGLISH, "rime"), "rime"))
    }

    @Test fun menuContainsAvailableAndUserEnabledWithoutDuplicates() = with(GlobePolicy) {
        val enabled = listOf(ENGLISH, "rime", PINYIN, "rime")
        assertEquals(listOf(PINYIN, NINE, DOUBLE, ENGLISH, "rime"),
            choices(enabled, setOf(NINE, ENGLISH, DOUBLE, "not-enabled")))
        assertEquals(listOf(ENGLISH), choices(listOf(ENGLISH), emptySet()))
    }

    @Test fun legacyOptionsRemainAvailableAfterUpgrade() {
        assertEquals("ChineseEnglish", GlobePolicy.initialTap(null))
        assertEquals("ChineseEnglish", GlobePolicy.initialTap("Enumerate"))
        assertEquals("ToggleActivate", GlobePolicy.initialTap("ToggleActivate"))
        assertEquals("NextInputMethodApp", GlobePolicy.initialTap("NextInputMethodApp"))
    }
}
