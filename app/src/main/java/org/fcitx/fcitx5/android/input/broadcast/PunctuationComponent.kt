/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2023 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.broadcast

import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.CancellationException
import timber.log.Timber
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.fcitx.fcitx5.android.core.Action
import org.fcitx.fcitx5.android.data.punctuation.PunctuationManager
import org.fcitx.fcitx5.android.input.dependency.fcitx
import org.fcitx.fcitx5.android.input.dependency.inputMethodService
import org.mechdancer.dependency.Dependent
import org.mechdancer.dependency.UniqueComponent
import org.mechdancer.dependency.manager.ManagedHandler
import org.mechdancer.dependency.manager.managedHandler
import org.mechdancer.dependency.manager.must

class PunctuationComponent :
    UniqueComponent<PunctuationComponent>(), Dependent, ManagedHandler by managedHandler() {

    private val fcitx by manager.fcitx()
    private val service by manager.inputMethodService()
    private val broadcaster: InputBroadcaster by manager.must()

    private var mapping: Map<String, String> = emptyMap()

    var enabled: Boolean = false
        private set

    fun transform(p: String) = mapping.getOrDefault(p, p)

    private var pending: Job? = null
    private var requestedLanguage: String? = null

    fun cancelPending() {
        pending?.cancel()
        pending = null
        requestedLanguage = null
    }

    private fun apply(next: Map<String, String>) {
        if (mapping == next) return
        mapping = next
        broadcaster.onPunctuationUpdate(next)
    }

    fun updatePunctuationMapping(actions: Array<Action>, language: String) {
        enabled = actions.any { it.name == "punctuation" && it.icon == "fcitx-punc-active" }
        if (enabled && requestedLanguage == language && pending?.isActive == true) return
        val previous = requestedLanguage
        cancelPending()
        if (!enabled || previous != language) apply(emptyMap())
        if (!enabled) return
        requestedLanguage = language
        pending = service.lifecycleScope.launch {
            try {
                val next = withContext(Dispatchers.Default) {
                    fcitx.runOnReady {
                        val result = HashMap<String, String>()
                        PunctuationManager.load(this, language).forEach { entry ->
                            if (entry.key !in result) result[entry.key] = entry.mapping
                        }
                        result
                    }
                }
                coroutineContext.ensureActive()
                if (requestedLanguage == language && enabled) apply(next)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Timber.w(error, "Unable to refresh punctuation mapping")
            }
        }
    }
}
