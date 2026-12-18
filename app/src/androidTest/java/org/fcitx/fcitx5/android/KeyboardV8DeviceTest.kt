/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.fcitx.fcitx5.android.daemon.FcitxDaemon
import org.fcitx.fcitx5.android.data.pinyin.PinyinDictManager
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.theme.ThemeManager
import org.fcitx.fcitx5.android.data.theme.ThemePrefs.PunctuationPosition
import org.fcitx.fcitx5.android.input.keyboard.*
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class KeyboardV8DeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext

    private fun onUi(block: () -> Unit) {
        var error: Throwable? = null
        instrumentation.runOnMainSync { error = runCatching(block).exceptionOrNull() }
        error?.let { throw it }
    }

    @Test fun previewSlotsFollowTheLiveBottomRow() {
        for (numeric in listOf(true, false)) {
            for (preset in BottomRowLayoutPreset.entries) {
                val source = TextKeyboard.buildStandardLayout(numeric, preset, applyCustom = false)
                val moved = TextKeyboard.withStandardSwitches(source, preset)
                val live = TextKeyboard.buildStandardLayout(numeric, preset, applyCustom = false, fixedSwitch = true)
                assertEquals("123", (moved.last().first().appearance as KeyDef.Appearance.Text).displayText)
                assertEquals(live.last().map { it.appearance.percentWidth }, moved.last().map { it.appearance.percentWidth })
                for (key in source.last().filterIsInstance<SymbolKey>()) assertTrue(moved.last().any { it === key })
            }
            for (width in TabletSplitWidthMode.entries) for (bottom in listOf(true, false)) {
                val source = TextKeyboard.buildSplitLayout(bottom, showNumberRow = numeric, applyCustom = false, widthMode = width)
                val moved = TextKeyboard.withSplitSwitches(source, bottom, width)
                val live = TextKeyboard.buildSplitLayout(bottom, showNumberRow = numeric, applyCustom = false,
                    widthMode = width, fixedSwitch = true)
                assertEquals(live.last().map { it.appearance.percentWidth }, moved.last().map { it.appearance.percentWidth })
                for (key in source.last().filterIsInstance<SymbolKey>()) assertTrue(moved.last().any { it === key })
            }
        }
    }

    @Test fun independentRowsAndTouchTargets() = onUi {
        val pref = AppPrefs.getInstance().keyboard.showKeyAltSymbols
        val position = ThemeManager.prefs.punctuationPosition
        val oldPref = pref.getValue()
        val oldPosition = position.getValue()
        val density = context.resources.displayMetrics.density
        fun ink(view: View): IntRange {
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val rows = (0 until bitmap.height).filter { y ->
                (0 until bitmap.width).any { x -> Color.alpha(bitmap.getPixel(x, y)) > 50 }
            }
            bitmap.recycle()
            assertTrue("No visible glyph", rows.isNotEmpty())
            return view.top + rows.first()..view.top + rows.last()
        }
        try {
            position.setValue(PunctuationPosition.Bottom)
            for (show in listOf(true, false)) {
                pref.setValue(show)
                for (size in listOf(24 to 30, 32 to 42, 36 to 48, 65 to 56)) {
                    val w = (size.first * density).toInt()
                    val h = (size.second * density).toInt()
                    for ((main, hint, extra) in listOf(Triple("q","1",""), Triple("y","6",""),
                        Triple("j","#",""), Triple("g","=",""), Triple("P","0",""), Triple("p","0","%"),
                        Triple("Q","→","/"), Triple("j","",":"))) {
                        val key = AlphabetKey(main, hint, swipeDownPunctuation = extra)
                        val view = AltTextKeyView(context, ThemeManager.activeTheme, key.appearance as KeyDef.Appearance.AltText)
                        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                        view.layout(0, 0, w, h)
                        assertEquals(w, view.width)
                        assertEquals(h, view.height)
                        assertTrue(view.isClickable)
                        val letters = ink(view.mainText)
                        assertEquals(show && hint.isNotEmpty(), view.altText.visibility == View.VISIBLE)
                        assertEquals(show && extra.isNotEmpty(), view.bottomAltText.visibility == View.VISIBLE)
                        for (v in listOf(view.altText, view.bottomAltText).filter { it.visibility == View.VISIBLE }) {
                            val small = ink(v)
                            if (v.left < view.mainText.right) assertTrue("Overlap: $main/$hint", letters.last + 1 < small.first)
                            else assertTrue(view.mainText.right <= v.left)
                            assertTrue(small.last < h)
                        }
                        if (!show) assertEquals(w, view.mainText.left + view.mainText.right)
                        assertTrue(key.behaviors.any { it is KeyDef.Behavior.Swipe || it is KeyDef.Behavior.SwipeDown })
                    }
                }
            }
            position.setValue(PunctuationPosition.TopRight)
            assertTrue(pref.getValue())
            position.setValue(PunctuationPosition.None)
            assertFalse(pref.getValue())
            pref.setValue(true)
            assertEquals(PunctuationPosition.Bottom, position.getValue())
        } finally {
            position.setValue(oldPosition)
            pref.setValue(oldPref)
        }
    }

    @Test fun validAndMalformedCompiledPinyinAreDistinguished() = runBlocking {
        check(context.packageName.endsWith(".debug"))
        val connection = FcitxDaemon.connect(javaClass.name)
        try {
            connection.runOnReady { enabledIme() }
            val stamp = UUID.randomUUID().toString()
            with(PinyinDictManager) {
                val name = "qa-$stamp.txt"
                val good = "你好 ni'hao 100\n"
                val valid = importFromInputStream(good.byteInputStream(), name).getOrThrow()
                val initial = valid.file.readBytes()
                assertTrue(initial.isNotEmpty())
                assertTrue(importFromInputStream("bad".byteInputStream(), name).isFailure)
                assertArrayEquals(initial, valid.file.readBytes())
                assertTrue(importFromInputStream("bad".byteInputStream(), "invalid-$stamp.dict").isFailure)
                assertTrue(importFromInputStream("".byteInputStream(), "empty-$stamp.txt").isFailure)
                assertTrue(importFromInputStream(initial.inputStream(), "copy-$stamp.dict").isSuccess)
            }
        } finally {
            FcitxDaemon.disconnect(javaClass.name)
        }
    }
}
