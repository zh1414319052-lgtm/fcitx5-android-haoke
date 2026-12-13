/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android

import android.content.res.Configuration
import org.fcitx.fcitx5.android.data.pinyin.CustomShuangpinManager
import org.fcitx.fcitx5.android.input.keyboard.TabletCompactDock
import org.fcitx.fcitx5.android.input.keyboard.TabletLayoutMode
import org.fcitx.fcitx5.android.input.keyboard.TabletLayoutPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabletAndShuangpinPolicyTest {

    @Test
    fun phoneDimensionsKeepClassicBehavior() {
        val geom = TabletLayoutPolicy.computeGeometry(
            mode = TabletLayoutMode.Auto,
            dock = TabletCompactDock.Center,
            screenWidthPx = 1080,
            baseHeightPx = 2400,
            density = 3f,
            smallestScreenWidthDp = 360,
            screenWidthDp = 360,
            screenHeightDp = 800,
            orientation = Configuration.ORIENTATION_PORTRAIT,
            heightPercent = 30,
            userSidePaddingDp = 0,
            isCompactPreferredKeyboard = false,
            isSplitCapableKeyboard = true
        )
        assertFalse(geom.isLargeScreenActive)
        assertFalse(geom.useSplitTextLayout)
        assertEquals(720, geom.heightPx)
        assertEquals(0, geom.leftPaddingPx)
        assertEquals(0, geom.rightPaddingPx)
    }

    @Test
    fun tabletLandscapeClampsHeightAndCentersNineKey() {
        val geom = TabletLayoutPolicy.computeGeometry(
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
            isSplitCapableKeyboard = false
        )
        assertTrue(geom.isLargeScreenActive)
        assertFalse(geom.useSplitTextLayout)
        // Reference landscape height clamped at 600dp (1200px) -> 49% = 588px (~294dp) instead of 784px
        assertEquals(588, geom.heightPx)
        // Nine-key defaults to narrower 360dp (720px) centered on 2560px screen -> 920px each side
        assertEquals(920, geom.leftPaddingPx)
        assertEquals(920, geom.rightPaddingPx)
    }

    @Test
    fun tabletSplitAndCompactDockBehaveAsExpected() {
        val splitGeom = TabletLayoutPolicy.computeGeometry(
            mode = TabletLayoutMode.Split,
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
            isCompactPreferredKeyboard = false,
            isSplitCapableKeyboard = true
        )
        assertTrue(splitGeom.useSplitTextLayout)

        val rightDockGeom = TabletLayoutPolicy.computeGeometry(
            mode = TabletLayoutMode.Compact,
            dock = TabletCompactDock.Right,
            screenWidthPx = 2400,
            baseHeightPx = 1600,
            density = 2f,
            smallestScreenWidthDp = 800,
            screenWidthDp = 1200,
            screenHeightDp = 800,
            orientation = Configuration.ORIENTATION_LANDSCAPE,
            heightPercent = 49,
            userSidePaddingDp = 0,
            isCompactPreferredKeyboard = false,
            isSplitCapableKeyboard = true
        )
        assertFalse(rightDockGeom.useSplitTextLayout)
        assertEquals(0, rightDockGeom.rightPaddingPx)
        assertTrue(rightDockGeom.leftPaddingPx > 1400)
    }

    @Test
    fun customShuangpinValidationDetectsValidAndInvalidProfiles() {
        val sample = CustomShuangpinManager.sampleTemplate()
        val ok = CustomShuangpinManager.validate(sample)
        assertTrue(ok.valid)
        assertEquals("自定义双拼", ok.schemeName)
        assertTrue(ok.mappingCount >= 30)

        val bad = CustomShuangpinManager.validate("random invalid text")
        assertFalse(bad.valid)
    }
}
