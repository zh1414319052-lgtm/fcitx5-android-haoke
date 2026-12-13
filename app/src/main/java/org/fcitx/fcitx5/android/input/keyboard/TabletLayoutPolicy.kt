/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.input.keyboard

import android.content.res.Configuration
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.prefs.ManagedPreferenceEnum
import kotlin.math.min
import kotlin.math.roundToInt

enum class TabletLayoutMode(override val stringRes: Int) : ManagedPreferenceEnum {
    Auto(R.string.tablet_layout_mode_auto),
    Standard(R.string.tablet_layout_mode_standard),
    Split(R.string.tablet_layout_mode_split),
    Compact(R.string.tablet_layout_mode_compact),
    Off(R.string.tablet_layout_mode_off);
}

enum class TabletCompactDock(override val stringRes: Int) : ManagedPreferenceEnum {
    Center(R.string.tablet_dock_center),
    Left(R.string.tablet_dock_left),
    Right(R.string.tablet_dock_right);
}

enum class TabletNineKeyMode(override val stringRes: Int) : ManagedPreferenceEnum {
    LeftNumberRightT9(R.string.tablet_nine_key_left_num_right_t9),
    LeftT9RightNumber(R.string.tablet_nine_key_left_t9_right_num),
    Centered(R.string.tablet_nine_key_centered);
}

enum class TabletSplitWidthMode(override val stringRes: Int) : ManagedPreferenceEnum {
    Compact(R.string.tablet_split_width_compact),
    Standard(R.string.tablet_split_width_standard),
    Wide(R.string.tablet_split_width_wide);

    fun splitGapPercent(): Float = when (this) {
        Compact -> 0.28f
        Standard -> 0.22f
        Wide -> 0.16f
    }

    fun dualNineKeyGapPercent(): Float = when (this) {
        Compact -> 0.26f
        Standard -> 0.18f
        Wide -> 0.10f
    }

    fun dualNumZonePercent(): Float = when (this) {
        Compact -> 0.32f
        Standard -> 0.36f
        Wide -> 0.38f
    }
}

enum class SplitMiddleRedundantMode(override val stringRes: Int) : ManagedPreferenceEnum {
    Off(R.string.split_redundant_off),
    G(R.string.split_redundant_g),
    FG(R.string.split_redundant_fg),
    TGB(R.string.split_redundant_tgb);
}

enum class BottomRowLayoutPreset(override val stringRes: Int) : ManagedPreferenceEnum {
    Standard(R.string.bottom_row_preset_standard),
    PunctuationRight(R.string.bottom_row_preset_punct_right),
    CompactSpace(R.string.bottom_row_preset_compact);
}

object TabletLayoutPolicy {
    const val TABLET_SMALLEST_WIDTH_DP = 600
    const val WIDE_SCREEN_WIDTH_DP = 600
    const val STANDARD_MAX_WIDTH_DP = 760
    const val AUTO_ULTRA_WIDE_MAX_WIDTH_DP = 920
    const val SPLIT_MAX_WIDTH_DP = 1040
    const val COMPACT_MAX_WIDTH_DP = 440
    const val NINE_KEY_WIDE_MAX_WIDTH_DP = 360
    const val NINE_KEY_MIN_WIDTH_DP = 260
    const val NINE_KEY_MAX_WIDTH_DP = 500
    const val PORTRAIT_MAX_REF_HEIGHT_DP = 960f
    const val LANDSCAPE_MAX_REF_HEIGHT_DP = 600f
    const val MIN_TABLET_KEYBOARD_HEIGHT_DP = 180f

    data class KeyboardGeometry(
        val heightPx: Int,
        val leftPaddingPx: Int,
        val rightPaddingPx: Int,
        val useSplitTextLayout: Boolean,
        val isLargeScreenActive: Boolean,
        val useNineKeyDualLayout: Boolean = false
    )

    fun shouldUseNineKeyDual(
        mode: TabletLayoutMode,
        nineKeyMode: TabletNineKeyMode,
        screenWidthDp: Int
    ): Boolean =
        mode != TabletLayoutMode.Off &&
            mode != TabletLayoutMode.Compact &&
            nineKeyMode != TabletNineKeyMode.Centered &&
            screenWidthDp >= WIDE_SCREEN_WIDTH_DP

    fun isTablet(smallestScreenWidthDp: Int): Boolean =
        smallestScreenWidthDp >= TABLET_SMALLEST_WIDTH_DP

    fun isWideWindow(screenWidthDp: Int): Boolean =
        screenWidthDp >= WIDE_SCREEN_WIDTH_DP

    fun nextQuickMode(current: TabletLayoutMode): TabletLayoutMode = when (current) {
        TabletLayoutMode.Auto, TabletLayoutMode.Standard -> TabletLayoutMode.Split
        TabletLayoutMode.Split -> TabletLayoutMode.Compact
        TabletLayoutMode.Compact -> TabletLayoutMode.Standard
        TabletLayoutMode.Off -> TabletLayoutMode.Auto
    }

    fun nextDockPosition(current: TabletCompactDock): TabletCompactDock = when (current) {
        TabletCompactDock.Center -> TabletCompactDock.Right
        TabletCompactDock.Right -> TabletCompactDock.Left
        TabletCompactDock.Left -> TabletCompactDock.Center
    }

    fun computeGeometry(
        mode: TabletLayoutMode,
        dock: TabletCompactDock,
        screenWidthPx: Int,
        baseHeightPx: Int,
        density: Float,
        smallestScreenWidthDp: Int,
        screenWidthDp: Int,
        screenHeightDp: Int,
        orientation: Int,
        heightPercent: Int,
        userSidePaddingDp: Int,
        isCompactPreferredKeyboard: Boolean,
        isSplitCapableKeyboard: Boolean,
        nineKeyMode: TabletNineKeyMode = TabletNineKeyMode.Centered,
        nineKeyDock: TabletCompactDock = TabletCompactDock.Center,
        nineKeyWidthDp: Int = NINE_KEY_WIDE_MAX_WIDTH_DP,
        splitEdgeToEdge: Boolean = true
    ): KeyboardGeometry {
        val safeDensity = if (density > 0f) density else 1f
        val userSidePx = (userSidePaddingDp * safeDensity).roundToInt().coerceAtLeast(0)
        val rawHeightPx = (baseHeightPx * heightPercent / 100).coerceAtLeast(1)

        val isLargeScreen = mode != TabletLayoutMode.Off && (
            smallestScreenWidthDp >= TABLET_SMALLEST_WIDTH_DP ||
                (screenWidthDp >= WIDE_SCREEN_WIDTH_DP && screenHeightDp >= 520)
            )

        if (!isLargeScreen) {
            return KeyboardGeometry(
                heightPx = rawHeightPx,
                leftPaddingPx = userSidePx,
                rightPaddingPx = userSidePx,
                useSplitTextLayout = false,
                isLargeScreenActive = false,
                useNineKeyDualLayout = false
            )
        }

        // Clamp the reference screen height on tablets so default percentages stay comfortable
        // instead of consuming half of an 11-14 inch display, while still scaling with user preference.
        val maxRefHeightDp = if (orientation == Configuration.ORIENTATION_LANDSCAPE) {
            LANDSCAPE_MAX_REF_HEIGHT_DP
        } else {
            PORTRAIT_MAX_REF_HEIGHT_DP
        }
        val effectiveBaseHeightPx = min(baseHeightPx, (maxRefHeightDp * safeDensity).roundToInt())
        val minHeightPx = (MIN_TABLET_KEYBOARD_HEIGHT_DP * safeDensity).roundToInt()
        val maxHeightPx = (baseHeightPx * 0.62f).roundToInt().coerceAtLeast(minHeightPx)
        val clampedHeightPx = (effectiveBaseHeightPx * heightPercent / 100)
            .coerceIn(minHeightPx, maxHeightPx)

        val wideEnough = screenWidthDp >= WIDE_SCREEN_WIDTH_DP
        val useSplit = wideEnough && mode == TabletLayoutMode.Split && isSplitCapableKeyboard
        val useNineKeyDual = isCompactPreferredKeyboard && shouldUseNineKeyDual(mode, nineKeyMode, screenWidthDp)
        val clampedNineKeyWidthDp = nineKeyWidthDp.coerceIn(NINE_KEY_MIN_WIDTH_DP, NINE_KEY_MAX_WIDTH_DP)

        val targetMaxWidthDp: Int? = when {
            !wideEnough -> null
            // Split 26-key & Dual-zone 9-key span edge-to-edge so thumbs hug left/right edges naturally.
            useNineKeyDual -> if (splitEdgeToEdge) null else SPLIT_MAX_WIDTH_DP
            useSplit -> if (splitEdgeToEdge) null else SPLIT_MAX_WIDTH_DP
            isCompactPreferredKeyboard -> if (mode == TabletLayoutMode.Compact) min(COMPACT_MAX_WIDTH_DP, clampedNineKeyWidthDp) else clampedNineKeyWidthDp
            mode == TabletLayoutMode.Compact -> COMPACT_MAX_WIDTH_DP
            mode == TabletLayoutMode.Standard -> STANDARD_MAX_WIDTH_DP
            mode == TabletLayoutMode.Split -> if (splitEdgeToEdge) null else SPLIT_MAX_WIDTH_DP
            mode == TabletLayoutMode.Auto -> if (screenWidthDp >= 960) AUTO_ULTRA_WIDE_MAX_WIDTH_DP else null
            else -> null
        }

        val (leftPad, rightPad) = if (targetMaxWidthDp != null && screenWidthPx > 0) {
            val targetMaxWidthPx = (targetMaxWidthDp * safeDensity).roundToInt()
            val availableWidth = (screenWidthPx - userSidePx * 2).coerceAtLeast(0)
            val extraSpace = (availableWidth - targetMaxWidthPx).coerceAtLeast(0)
            if (extraSpace <= 0) {
                userSidePx to userSidePx
            } else {
                val effectiveDock = when {
                    mode == TabletLayoutMode.Compact -> dock
                    isCompactPreferredKeyboard && !useNineKeyDual -> nineKeyDock
                    else -> TabletCompactDock.Center
                }
                when (effectiveDock) {
                    TabletCompactDock.Left -> userSidePx to (userSidePx + extraSpace)
                    TabletCompactDock.Right -> (userSidePx + extraSpace) to userSidePx
                    TabletCompactDock.Center -> {
                        val half = extraSpace / 2
                        (userSidePx + half) to (userSidePx + extraSpace - half)
                    }
                }
            }
        } else {
            userSidePx to userSidePx
        }

        return KeyboardGeometry(
            heightPx = clampedHeightPx,
            leftPaddingPx = leftPad,
            rightPaddingPx = rightPad,
            useSplitTextLayout = useSplit,
            isLargeScreenActive = true,
            useNineKeyDualLayout = useNineKeyDual
        )
    }

    fun candidateGridSpanCount(
        configuredSpan: Int,
        screenWidthDp: Int,
        mode: TabletLayoutMode
    ): Int {
        if (mode == TabletLayoutMode.Off || screenWidthDp < WIDE_SCREEN_WIDTH_DP) {
            return configuredSpan
        }
        val recommendedMin = when {
            screenWidthDp >= 900 -> 10
            else -> 8
        }
        return configuredSpan.coerceAtLeast(recommendedMin).coerceAtMost(12)
    }

    fun statusAreaSpanCount(screenWidthDp: Int): Int = when {
        screenWidthDp >= 840 -> 6
        screenWidthDp >= WIDE_SCREEN_WIDTH_DP -> 5
        else -> 4
    }

    fun contentHorizontalPaddingPx(
        availableWidthPx: Int,
        density: Float,
        maxContentWidthDp: Int = 720,
        minMarginDp: Int = 16
    ): Int {
        val safeDensity = if (density > 0f) density else 1f
        val minMarginPx = (minMarginDp * safeDensity).roundToInt()
        val maxWidthPx = (maxContentWidthDp * safeDensity).roundToInt()
        if (availableWidthPx <= maxWidthPx + minMarginPx * 2) {
            return minMarginPx
        }
        return ((availableWidthPx - maxWidthPx) / 2).coerceAtLeast(minMarginPx)
    }
}
