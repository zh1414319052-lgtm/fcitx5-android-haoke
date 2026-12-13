/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android

import android.content.res.Configuration
import kotlinx.serialization.json.Json
import org.fcitx.fcitx5.android.data.keyboard.CustomKeyOverride
import org.fcitx.fcitx5.android.data.keyboard.CustomKeyboardLayoutManager
import org.fcitx.fcitx5.android.data.keyboard.CustomKeyboardProfile
import org.fcitx.fcitx5.android.data.rime.RimeDataImportManager
import org.fcitx.fcitx5.android.data.theme.BackgroundCarouselMode
import org.fcitx.fcitx5.android.data.theme.CustomThemeSerializer
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.data.theme.ThemePreset
import org.fcitx.fcitx5.android.input.candidates.horizontal.CandidateItemWidthMode
import org.fcitx.fcitx5.android.input.keyboard.BottomRowLayoutPreset
import org.fcitx.fcitx5.android.input.keyboard.KeyDef
import org.fcitx.fcitx5.android.input.keyboard.SplitMiddleRedundantMode
import org.fcitx.fcitx5.android.input.keyboard.T9PinyinCatalog
import org.fcitx.fcitx5.android.input.keyboard.TabletCompactDock
import org.fcitx.fcitx5.android.input.keyboard.TabletLayoutMode
import org.fcitx.fcitx5.android.input.keyboard.TabletLayoutPolicy
import org.fcitx.fcitx5.android.input.keyboard.TabletNineKeyMode
import org.fcitx.fcitx5.android.input.keyboard.TextKeyboard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.abs

class HaokeV6EnhancementsTest {

    @Test
    fun nineKeyPreeditDisplaysReadablePinyinAndDetectsPurePinyinComments() {
        val nihao = T9PinyinCatalog.formatNineKeyDisplayPreedit("64426")
        assertTrue("Expected pinyin letters without digits, got: $nihao", nihao.none { it in '2'..'9' })
        assertTrue(nihao.contains("'"))

        val mixed = T9PinyinCatalog.formatNineKeyDisplayPreedit("你好zhong'486")
        assertTrue(mixed.startsWith("你好zhong'"))
        assertTrue(mixed.none { it in '2'..'9' })

        assertTrue(T9PinyinCatalog.isPurePinyinComment("ni"))
        assertTrue(T9PinyinCatalog.isPurePinyinComment("nü"))
        assertFalse(T9PinyinCatalog.isPurePinyinComment("拼音提示"))
    }

    @Test
    fun tabletNineKeyDualGeometryExpandsToSplitMaxWidth() {
        val dualGeom = TabletLayoutPolicy.computeGeometry(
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
            nineKeyMode = TabletNineKeyMode.LeftNumberRightT9
        )
        assertTrue(dualGeom.useNineKeyDualLayout)
        // Edge-to-edge thumb hugging on wide screens (0 side padding by default)
        assertEquals(0, dualGeom.leftPaddingPx)
        assertEquals(0, dualGeom.rightPaddingPx)
    }

    @Test
    fun splitLayoutBottomPunctuationAndRedundantKeysSumToFullWidth() {
        for (redundant in SplitMiddleRedundantMode.entries) {
            for (bottomPunct in listOf(true, false)) {
                for (numRow in listOf(true, false)) {
                    val rows = TextKeyboard.buildSplitLayout(
                        commaPeriodBottom = bottomPunct,
                        redundantMode = redundant,
                        showNumberRow = numRow,
                        applyCustom = false
                    )
                    assertEquals(if (numRow) 5 else 4, rows.size)
                    rows.forEachIndexed { idx, row ->
                        val sum = row.sumOf { it.appearance.percentWidth.toDouble() }
                        assertTrue(
                            "Split row $idx sum=$sum (redundant=$redundant, bottomPunct=$bottomPunct)",
                            abs(sum - 1.0) < 0.005
                        )
                    }
                    // Verify FG redundant mode puts both F and G on right side of home row
                    if (redundant == SplitMiddleRedundantMode.FG) {
                        val homeRow = rows[if (numRow) 2 else 1]
                        val labels = homeRow.mapNotNull { (it.appearance as? KeyDef.Appearance.AltText)?.displayText }
                        assertEquals(2, labels.count { it == "F" })
                        assertEquals(2, labels.count { it == "G" })
                    }
                }
            }
        }
    }

    @Test
    fun candidateItemWidthModesScaleCleanly() {
        assertTrue(CandidateItemWidthMode.Compact.minWidthDp(false) < CandidateItemWidthMode.Standard.minWidthDp(false))
        assertTrue(CandidateItemWidthMode.Standard.minWidthDp(false) < CandidateItemWidthMode.Wide.minWidthDp(false))
        assertTrue(CandidateItemWidthMode.Standard.minWidthDp(true) >= CandidateItemWidthMode.Standard.minWidthDp(false))
    }

    @Test
    fun rimeZipImportBlocksZipSlipAndStripsSingleTopDir() {
        assertNull(RimeDataImportManager.sanitizeRelativePath("../evil.yaml"))
        assertNull(RimeDataImportManager.sanitizeRelativePath("__MACOSX/flypy.schema.yaml"))
        assertEquals("flypy.schema.yaml", RimeDataImportManager.sanitizeRelativePath("/flypy.schema.yaml"))

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("xiaohe-rime/default.custom.yaml"))
            zos.write("patch:\n  schema_list:\n    - schema: flypy\n".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("xiaohe-rime/flypy.schema.yaml"))
            zos.write("schema:\n  schema_id: flypy\n".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("../escape.yaml"))
            zos.write("bad".toByteArray())
            zos.closeEntry()
        }

        val tempDir = Files.createTempDirectory("haoke-rime-test").toFile()
        try {
            val summary = RimeDataImportManager.importZipStream(ByteArrayInputStream(baos.toByteArray()), tempDir)
            assertEquals(2, summary.importedFiles)
            assertEquals("xiaohe-rime", summary.strippedTopDir)
            assertEquals(listOf("flypy.schema.yaml"), summary.schemaFiles)
            assertTrue(tempDir.resolve("flypy.schema.yaml").exists())
            assertTrue(tempDir.resolve("default.custom.yaml").exists())
            assertFalse(tempDir.parentFile?.resolve("escape.yaml")?.exists() == true)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun multiImageCustomThemeSerializesAndRotates() {
        val primary = Theme.Custom.CustomBackground("/tmp/1c.png", "/tmp/1s.jpg", 70, null, 0)
        val extras = (2..9).map { idx ->
            Theme.Custom.CustomBackground("/tmp/${idx}c.png", "/tmp/${idx}s.jpg", 75, null, 0)
        }
        val theme = ThemePreset.HaokeDark.deriveCustomNoBackground("multi-9").copy(
            backgroundImage = primary,
            extraBackgroundImages = extras,
            backgroundCarouselMode = BackgroundCarouselMode.OnShow
        )
        assertEquals(9, theme.allBackgroundImages().size)
        assertEquals(0, theme.resolveBackgroundIndex(0, 10) { 0 })
        assertEquals(3, theme.resolveBackgroundIndex(3, 10) { 0 })
        assertEquals(1, theme.resolveBackgroundIndex(10, 10) { 0 })

        val dailyTheme = theme.copy(backgroundCarouselMode = BackgroundCarouselMode.Daily)
        assertEquals(2, dailyTheme.resolveBackgroundIndex(0, 20) { 0 })

        val encoded = Json.encodeToString(CustomThemeSerializer, theme)
        val decoded = Json.decodeFromString(CustomThemeSerializer, encoded)
        assertEquals(9, decoded.allBackgroundImages().size)
        assertEquals(BackgroundCarouselMode.OnShow, decoded.backgroundCarouselMode)
    }

    @Test
    fun customKeyboardLayoutSanitizesAndPreservesRowWidth() {
        val rawProfile = CustomKeyboardProfile(
            enabled = true,
            standardOverrides = mapOf(
                "r0_c0" to CustomKeyOverride("r0_c0", "1", "!", 1.3f),
                "invalid_key" to CustomKeyOverride("invalid_key", "X", "", 5.0f)
            )
        )
        val encoded = CustomKeyboardLayoutManager.exportJson(rawProfile)
        val parsed = CustomKeyboardLayoutManager.importJson(encoded).getOrThrow()
        assertEquals(1, parsed.standardOverrides.size)
        assertEquals(1.3f, parsed.standardOverrides["r0_c0"]!!.widthWeight)

        val baseRows = TextKeyboard.buildStandardLayout(
            showNumberRow = false,
            bottomRowPreset = BottomRowLayoutPreset.Standard,
            applyCustom = false
        )
        val applied = CustomKeyboardLayoutManager.applyOverrides(baseRows, isSplit = false, profile = parsed)
        val firstKey = applied[0][0].appearance as KeyDef.Appearance.AltText
        assertEquals("1", firstKey.displayText)
        assertEquals("!", firstKey.altText)
        val row0Sum = applied[0].sumOf { it.appearance.percentWidth.toDouble() }
        assertTrue("Expected row 0 width sum ~1.0, got $row0Sum", abs(row0Sum - 1.0) < 0.005)
    }
}
