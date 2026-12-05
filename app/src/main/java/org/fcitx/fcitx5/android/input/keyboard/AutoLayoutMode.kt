/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.input.keyboard

import android.content.res.Configuration
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.prefs.ManagedPreferenceEnum

enum class AutoLayoutMode(override val stringRes: Int) : ManagedPreferenceEnum {
    Off(R.string.auto_layout_mode_off),
    WidthBased(R.string.auto_layout_mode_width),
    OrientationBased(R.string.auto_layout_mode_orientation);
}

object AutoLayoutPolicy {
    const val IME_FULL_PINYIN = "pinyin"
    const val IME_NINE_KEY_PINYIN = "haoke-pinyin-t9"

    enum class ScreenBucket {
        Narrow,
        Wide
    }

    fun isManagedPinyinIme(uniqueName: String): Boolean =
        uniqueName == IME_FULL_PINYIN || uniqueName == IME_NINE_KEY_PINYIN

    fun bucketFor(
        mode: AutoLayoutMode,
        screenWidthDp: Int,
        orientation: Int,
        wideThresholdDp: Int
    ): ScreenBucket? = when (mode) {
        AutoLayoutMode.Off -> null
        AutoLayoutMode.WidthBased -> {
            if (screenWidthDp <= 0) null
            else if (screenWidthDp >= wideThresholdDp) ScreenBucket.Wide else ScreenBucket.Narrow
        }
        AutoLayoutMode.OrientationBased -> {
            if (orientation == Configuration.ORIENTATION_LANDSCAPE) ScreenBucket.Wide else ScreenBucket.Narrow
        }
    }

    fun targetImeFor(bucket: ScreenBucket): String = when (bucket) {
        ScreenBucket.Narrow -> IME_NINE_KEY_PINYIN
        ScreenBucket.Wide -> IME_FULL_PINYIN
    }
}
