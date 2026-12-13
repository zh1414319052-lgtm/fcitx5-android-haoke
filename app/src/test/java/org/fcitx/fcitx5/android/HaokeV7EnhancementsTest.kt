/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android

import android.content.res.Configuration
import org.fcitx.fcitx5.android.data.keyboard.CustomKeyOverride
import org.fcitx.fcitx5.android.data.keyboard.CustomKeyboardLayoutManager
import org.fcitx.fcitx5.android.data.keyboard.CustomKeyboardProfile
import org.fcitx.fcitx5.android.data.keyboard.NineKeyEnglishCatalog
import org.fcitx.fcitx5.android.input.handwriting.HanziHandwritingEngine
import org.fcitx.fcitx5.android.input.keyboard.BottomRowLayoutPreset
import org.fcitx.fcitx5.android.input.keyboard.KeyDef
import org.fcitx.fcitx5.android.input.keyboard.SplitMiddleRedundantMode
import org.fcitx.fcitx5.android.input.keyboard.TabletCompactDock
import org.fcitx.fcitx5.android.input.keyboard.TabletLayoutMode
import org.fcitx.fcitx5.android.input.keyboard.TabletLayoutPolicy
import org.fcitx.fcitx5.android.input.keyboard.TabletNineKeyMode
import org.fcitx.fcitx5.android.input.keyboard.TabletSplitWidthMode
import org.fcitx.fcitx5.android.input.keyboard.TextKeyboard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class HaokeV7EnhancementsTest {

    @Test
    fun tabletSplitWidthModesHugEdgesAndSumToFullWidth() {
        for (widthMode in TabletSplitWidthMode.entries) {
            val rows = TextKeyboard.buildSplitLayout(
                commaPeriodBottom = true,
                redundantMode = SplitMiddleRedundantMode.FG,
                showNumberRow = false,
                applyCustom = false,
                widthMode = widthMode
            )
            rows.forEachIndexed { idx, row ->
                val sum = row.sumOf { it.appearance.percentWidth.toDouble() }
                assertTrue(
                    "Split row $idx sum=$sum for widthMode=$widthMode",
                    abs(sum - 1.0) < 0.005
                )
            }
        }
        assertTrue(TabletSplitWidthMode.Compact.splitGapPercent() > TabletSplitWidthMode.Standard.splitGapPercent())
        assertTrue(TabletSplitWidthMode.Standard.splitGapPercent() > TabletSplitWidthMode.Wide.splitGapPercent())
        assertTrue(TabletSplitWidthMode.Compact.dualNineKeyGapPercent() > TabletSplitWidthMode.Wide.dualNineKeyGapPercent())
    }

    @Test
    fun tabletSingleNineKeyDockAndWidthClampCorrectly() {
        val leftGeom = TabletLayoutPolicy.computeGeometry(
            mode = TabletLayoutMode.Auto,
            dock = TabletCompactDock.Center,
            screenWidthPx = 2560,
            baseHeightPx = 1600,
            density = 2f,
            smallestScreenWidthDp = 800,
            screenWidthDp = 1280,
            screenHeightDp = 800,
            orientation = Configuration.ORIENTATION_LANDSCAPE,
            heightPercent = 49,
            userSidePaddingDp = 0,
            isCompactPreferredKeyboard = true,
            isSplitCapableKeyboard = false,
            nineKeyMode = TabletNineKeyMode.Centered,
            nineKeyDock = TabletCompactDock.Left,
            nineKeyWidthDp = 320
        )
        assertEquals(0, leftGeom.leftPaddingPx)
        assertEquals(2560 - 640, leftGeom.rightPaddingPx)

        val rightGeom = TabletLayoutPolicy.computeGeometry(
            mode = TabletLayoutMode.Auto,
            dock = TabletCompactDock.Center,
            screenWidthPx = 2560,
            baseHeightPx = 1600,
            density = 2f,
            smallestScreenWidthDp = 800,
            screenWidthDp = 1280,
            screenHeightDp = 800,
            orientation = Configuration.ORIENTATION_LANDSCAPE,
            heightPercent = 49,
            userSidePaddingDp = 0,
            isCompactPreferredKeyboard = true,
            isSplitCapableKeyboard = false,
            nineKeyMode = TabletNineKeyMode.Centered,
            nineKeyDock = TabletCompactDock.Right,
            nineKeyWidthDp = 100 // clamps to min 260dp (520px)
        )
        assertEquals(2560 - 520, rightGeom.leftPaddingPx)
        assertEquals(0, rightGeom.rightPaddingPx)
    }

    @Test
    fun customKeyboardLayoutSupportsDualSwipeUpAndDownSymbols() {
        val profile = CustomKeyboardProfile(
            enabled = true,
            standardOverrides = mapOf(
                "r0_c0" to CustomKeyOverride(
                    keyId = "r0_c0",
                    label = "q",
                    altText = "1",
                    widthWeight = 1.0f,
                    swipeDownText = "!"
                )
            )
        )
        val json = CustomKeyboardLayoutManager.exportJson(profile)
        val parsed = CustomKeyboardLayoutManager.importJson(json).getOrThrow()
        assertEquals("!", parsed.standardOverrides["r0_c0"]?.swipeDownText)

        val baseRows = TextKeyboard.buildStandardLayout(
            showNumberRow = false,
            bottomRowPreset = BottomRowLayoutPreset.Standard,
            applyCustom = false
        )
        val applied = CustomKeyboardLayoutManager.applyOverrides(baseRows, isSplit = false, profile = parsed)
        val key = applied[0][0]
        val appearance = key.appearance as KeyDef.Appearance.AltText
        assertEquals("1", appearance.altText)
        assertEquals("!", appearance.bottomAltText)
        assertTrue(key.behaviors.any { it is KeyDef.Behavior.SwipeUp })
        assertTrue(key.behaviors.any { it is KeyDef.Behavior.SwipeDown })
        val row0Sum = applied[0].sumOf { it.appearance.percentWidth.toDouble() }
        assertTrue("Expected row 0 width sum ~1.0, got $row0Sum", abs(row0Sum - 1.0) < 0.005)
    }

    @Test
    fun nineKeyEnglishCatalogMatchesBuiltInAndCustomWords() {
        assertEquals("32489", NineKeyEnglishCatalog.digitsForWord("fcitx"))
        assertEquals("54689", NineKeyEnglishCatalog.digitsForWord("Linux"))

        val fcitxHits = NineKeyEnglishCatalog.matchDigits("32489", limit = 4, customWords = emptyList())
        assertTrue("Expected fcitx in $fcitxHits", fcitxHits.contains("fcitx"))

        val linuxHits = NineKeyEnglishCatalog.matchDigits("54689", limit = 4, customWords = emptyList())
        assertTrue("Expected linux/Linux in $linuxHits", linuxHits.any { it.equals("linux", ignoreCase = true) })

        val parsed = NineKeyEnglishCatalog.parseCustomWordsText("HaokeIME\n  a \n123bad\nOpenSource")
        assertEquals(listOf("HaokeIME", "OpenSource"), parsed)

        val customDigits = NineKeyEnglishCatalog.digitsForWord("HaokeIME")
        val customHits = NineKeyEnglishCatalog.matchDigits(customDigits, limit = 4, customWords = parsed)
        assertEquals("HaokeIME", customHits.firstOrNull())
        assertFalse(NineKeyEnglishCatalog.matchDigits("2", limit = 4, customWords = parsed).isNotEmpty())
    }

    @Test
    fun offlineHandwritingEngineLoadsRealDatasetsAndRecognizesCommonCharacters() {
        val mmahFile = File("src/main/assets/bundled/handwriting/mmah.json")
        val origFile = File("src/main/assets/bundled/handwriting/orig.json")
        assertTrue("mmah.json missing at ${mmahFile.absolutePath}", mmahFile.isFile)
        assertTrue("orig.json missing at ${origFile.absolutePath}", origFile.isFile)

        HanziHandwritingEngine.loadDatasetsForTest(
            mmahFile.readText(Charsets.UTF_8),
            origFile.readText(Charsets.UTF_8)
        )
        assertTrue(HanziHandwritingEngine.isReady)

        // Empty strokes return empty list safely
        assertTrue(HanziHandwritingEngine.recognizeRaw(emptyList(), 256f, 256f).isEmpty())

        // Single-tap dot stroke ("丶") should not crash and returns candidates
        val dot = HanziHandwritingEngine.recognizeRaw(listOf(listOf(128f to 128f)), 256f, 256f)
        assertTrue("Expected non-empty candidates for dot stroke", dot.isNotEmpty())

        fun line(x1: Float, y1: Float, x2: Float, y2: Float, steps: Int = 10): List<Pair<Float, Float>> =
            (0..steps).map { i ->
                val t = i.toFloat() / steps
                (x1 + (x2 - x1) * t) to (y1 + (y2 - y1) * t)
            }

        // "一"
        val yi = HanziHandwritingEngine.recognizeRaw(
            listOf(line(40f, 128f, 216f, 128f)),
            256f, 256f
        )
        assertTrue("Expected '一' in top 3, got $yi", yi.take(3).contains("一"))

        // "二"
        val er = HanziHandwritingEngine.recognizeRaw(
            listOf(
                line(60f, 90f, 196f, 90f),
                line(40f, 175f, 216f, 175f)
            ),
            256f, 256f
        )
        assertTrue("Expected '二' in top 3, got $er", er.take(3).contains("二"))

        // "十"
        val shi = HanziHandwritingEngine.recognizeRaw(
            listOf(
                line(40f, 120f, 216f, 120f),
                line(128f, 40f, 128f, 220f)
            ),
            256f, 256f
        )
        assertTrue("Expected '十' in top 3, got $shi", shi.take(3).contains("十"))

        // "人"
        val ren = HanziHandwritingEngine.recognizeRaw(
            listOf(
                line(135f, 45f, 55f, 215f),
                line(120f, 105f, 205f, 215f)
            ),
            256f, 256f
        )
        assertTrue("Expected '人' in top 5, got $ren", ren.take(5).contains("人"))

        // "口" (3 strokes: left vertical, top-right hook, bottom horizontal)
        val kou = HanziHandwritingEngine.recognizeRaw(
            listOf(
                line(65f, 70f, 65f, 190f),
                line(65f, 70f, 190f, 70f) + line(190f, 70f, 190f, 190f).drop(1),
                line(65f, 190f, 190f, 190f)
            ),
            256f, 256f
        )
        assertTrue("Expected '口' in top 3, got $kou", kou.take(3).contains("口"))

        // "大" (horizontal, left diagonal, right diagonal)
        val da = HanziHandwritingEngine.recognizeRaw(
            listOf(
                line(45f, 110f, 210f, 110f),
                line(128f, 40f, 55f, 215f),
                line(128f, 110f, 205f, 215f)
            ),
            256f, 256f
        )
        assertTrue("Expected '大' in top 3, got $da", da.take(3).contains("大"))

        // "中" (left vertical, top-right hook, bottom horizontal, center vertical)
        val zhong = HanziHandwritingEngine.recognizeRaw(
            listOf(
                line(60f, 80f, 65f, 155f),
                line(60f, 80f, 195f, 80f) + line(195f, 80f, 190f, 155f).drop(1),
                line(65f, 155f, 190f, 155f),
                line(128f, 35f, 128f, 230f)
            ),
            256f, 256f
        )
        assertTrue("Expected '中' in top 3, got $zhong", zhong.take(3).contains("中"))
    }
}
