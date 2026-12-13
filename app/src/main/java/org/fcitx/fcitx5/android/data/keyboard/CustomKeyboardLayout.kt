/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.data.keyboard

import kotlinx.serialization.Serializable

@Serializable
data class CustomKeyOverride(
    val keyId: String,
    val label: String,
    val altText: String = "",
    val widthWeight: Float = 1.0f,
    val swipeDownText: String = ""
)

@Serializable
data class CustomKeyboardProfile(
    val enabled: Boolean = false,
    val standardOverrides: Map<String, CustomKeyOverride> = emptyMap(),
    val splitOverrides: Map<String, CustomKeyOverride> = emptyMap(),
    val revision: Long = 0L
)
