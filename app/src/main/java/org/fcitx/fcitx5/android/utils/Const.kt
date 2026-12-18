/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2023 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.utils

import org.fcitx.fcitx5.android.BuildConfig

object Const {
    const val versionName = "${BuildConfig.VERSION_NAME}-${BuildConfig.BUILD_TYPE}"
    const val githubRepo = "https://github.com/fcitx5-android/fcitx5-android"
    // This is the upstream fork point. A local build may be made on top of an
    // unpublished Haoke commit, so BUILD_GIT_HASH is not an upstream reference.
    const val upstreamCommit = "048f581c652367567b8ee5c28c5163b805288895"
    private const val haokeRepo = "https://github.com/zh1414319052-lgtm/fcitx5-android-haoke"

    fun sourceUrl(version: String, release: Boolean): String {
        if (!release) return haokeRepo
        val tag = Regex("""([0-9]+[.][0-9]+[.][0-9]+)-haoke[.]([0-9]+)""")
            .matchEntire(version) ?: return haokeRepo
        return "$haokeRepo/tree/haoke-v${tag.groupValues[1]}.${tag.groupValues[2]}"
    }

    const val licenseSpdxId = "LGPL-2.1-or-later"
    const val licenseUrl = "https://www.gnu.org/licenses/old-licenses/lgpl-2.1"
    const val privacyPolicyUrl = "https://fcitx5-android.github.io/privacy/"
    const val faqUrl = "https://fcitx5-android.github.io/faq/"
}