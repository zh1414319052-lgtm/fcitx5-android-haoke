/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.input.keyboard

import android.os.Build
import kotlinx.coroutines.delay
import org.fcitx.fcitx5.android.core.FcitxAPI
import org.fcitx.fcitx5.android.core.SubtypeManager
import org.fcitx.fcitx5.android.daemon.FcitxConnection
import org.fcitx.fcitx5.android.data.prefs.AppPrefs

// A first installation may spend several seconds compiling its local Rime data.
// The screen stays responsive. Do not enable or save the method before it is ready.
internal suspend fun FcitxConnection.prepareNineKey(): Boolean {
    if (runOnReady { availableIme().none { it.uniqueName == AutoLayoutPolicy.IME_NINE_KEY_PINYIN } }) return false
    repeat(240) {
        val status = runOnReady {
            setAddonSubConfig("rime", "haoke-prepare-nine")
            getAddonSubConfig("rime", "haoke-schema").findByName("cfg")?.findByName("NineKey")?.value
        }
        when (status) {
            "ready" -> return true
            "busy" -> delay(250)
            else -> return false
        }
    }
    return false
}

/** Append only, so re-selecting a layout never moves or duplicates an existing entry. */
internal suspend fun FcitxConnection.chooseKeyboard(method: String) = runOnReady {
    selectKeyboard(method, remember = true)
}

internal suspend fun FcitxAPI.selectKeyboard(method: String, remember: Boolean): Boolean {
    val enabled = enabledIme().map { it.uniqueName }
    if (method !in enabled) {
        if (availableIme().none { it.uniqueName == method }) return false
        setEnabledIme((enabled + method).toTypedArray())
        if (Build.VERSION.SDK_INT >= 34) SubtypeManager.syncWith(enabledIme())
        if (enabledIme().none { it.uniqueName == method }) return false
    }
    activateIme(method)
    if (remember) AppPrefs.getInstance().internal.apply {
        selectedKeyboard.setValue(method)
        rememberGlobe(method)
    }
    // setEnabledIme already persists the list. Global save() tears down every live Rime session.
    return true
}
