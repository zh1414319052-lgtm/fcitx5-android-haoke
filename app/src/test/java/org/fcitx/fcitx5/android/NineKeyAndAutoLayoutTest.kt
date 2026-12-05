/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android

import android.content.res.Configuration
import org.fcitx.fcitx5.android.input.keyboard.AutoLayoutMode
import org.fcitx.fcitx5.android.input.keyboard.AutoLayoutPolicy
import org.fcitx.fcitx5.android.input.keyboard.T9PinyinCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NineKeyAndAutoLayoutTest {

    @Test
    fun parsesUnconfirmedDigitsAndLockedSyllablesFromPreedit() {
        val raw = T9PinyinCatalog.parseNineKeyPreedit("226 983 746")
        assertEquals("", raw.confirmedText)
        assertTrue(raw.lockedSyllables.isEmpty())
        assertEquals("226983746", raw.unlockedDigits)

        val partial = T9PinyinCatalog.parseNineKeyPreedit("曹 xue' 746")
        assertEquals("曹 ", partial.confirmedText)
        assertEquals(listOf("xue"), partial.lockedSyllables)
        assertEquals("746", partial.unlockedDigits)

        val umlaut = T9PinyinCatalog.parseNineKeyPreedit("lü' 983")
        assertEquals(listOf("lv"), umlaut.lockedSyllables)
        assertEquals("983", umlaut.unlockedDigits)
        assertEquals("lü", T9PinyinCatalog.displayLabel("lv"))
    }

    @Test
    fun prioritizesSegmentableNamePrefixesOverDeadEndSplits() {
        // 94264726 = zhang(94264) + san(726): zhang must appear before zhan (rest 4726 invalid)
        val zhangSan = T9PinyinCatalog.matchingSyllables("94264726")
        val zhangIdx = zhangSan.indexOf("zhang")
        val zhanIdx = zhangSan.indexOf("zhan")
        assertTrue(zhangIdx in 0..3)
        assertTrue(zhanIdx < 0 || zhangIdx < zhanIdx)

        // 226983746 = cao(226) + xue(983) + qin(746)
        val caoXueQin = T9PinyinCatalog.matchingSyllables("226983746")
        assertTrue(caoXueQin.take(4).contains("cao"))
        assertTrue(caoXueQin.take(4).contains("bao"))
    }

    @Test
    fun autoLayoutSwitchesOnlyBetweenManagedPinyinModes() {
        assertTrue(AutoLayoutPolicy.isManagedPinyinIme(AutoLayoutPolicy.IME_FULL_PINYIN))
        assertTrue(AutoLayoutPolicy.isManagedPinyinIme(AutoLayoutPolicy.IME_NINE_KEY_PINYIN))
        assertFalse(AutoLayoutPolicy.isManagedPinyinIme("keyboard-us"))
        assertFalse(AutoLayoutPolicy.isManagedPinyinIme("anthy"))

        assertNull(
            AutoLayoutPolicy.bucketFor(AutoLayoutMode.Off, 720, Configuration.ORIENTATION_PORTRAIT, 560)
        )
        assertEquals(
            AutoLayoutPolicy.ScreenBucket.Narrow,
            AutoLayoutPolicy.bucketFor(AutoLayoutMode.WidthBased, 390, Configuration.ORIENTATION_PORTRAIT, 560)
        )
        assertEquals(
            AutoLayoutPolicy.ScreenBucket.Wide,
            AutoLayoutPolicy.bucketFor(AutoLayoutMode.WidthBased, 700, Configuration.ORIENTATION_PORTRAIT, 560)
        )
        assertEquals(
            AutoLayoutPolicy.IME_NINE_KEY_PINYIN,
            AutoLayoutPolicy.targetImeFor(AutoLayoutPolicy.ScreenBucket.Narrow)
        )
        assertEquals(
            AutoLayoutPolicy.IME_FULL_PINYIN,
            AutoLayoutPolicy.targetImeFor(AutoLayoutPolicy.ScreenBucket.Wide)
        )
    }
}
