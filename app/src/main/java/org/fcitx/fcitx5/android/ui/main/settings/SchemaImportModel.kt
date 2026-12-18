/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.ui.main.settings

import org.fcitx.fcitx5.android.input.keyboard.chooseKeyboard
import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.fcitx.fcitx5.android.core.reloadPinyinDict
import org.fcitx.fcitx5.android.daemon.FcitxConnection
import org.fcitx.fcitx5.android.data.pinyin.PinyinDictManager
import org.fcitx.fcitx5.android.data.rime.ImportBatch
import org.fcitx.fcitx5.android.data.rime.RimeDataImportManager
import java.io.File
import java.io.IOException

/** Keep a pending review across rotations. The UI never owns the actual file writes. */
class SchemaImportModel(application: Application) : AndroidViewModel(application) {
    data class State(
        val busy: Boolean = false, val review: Boolean = false, val entries: List<ImportBatch.Entry> = emptyList(),
        val deployments: Map<String, String> = emptyMap(), val version: Int = 0
    )
    val state = MutableStateFlow(State())
    private var batch: ImportBatch? = null
    private val context get() = getApplication<Application>()

    fun prepare(uris: List<Uri>) {
        if (state.value.busy || uris.isEmpty()) return
        cancelReview()
        state.value = State(busy = true)
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val names = PinyinDictManager.listDictionaries().map { it.name.lowercase() }.toSet()
                    val plan = ImportBatch(context.cacheDir, RimeDataImportManager.rimeUserDir(context), names)
                    try {
                        for (uri in uris) {
                            ensureActive()
                            val name = RimeDataImportManager.resolveDisplayName(context, uri) ?: "?"
                            try {
                                val input = context.contentResolver.openInputStream(uri) ?: throw IOException()
                                input.use { plan.read(name, it) }
                            } catch (ex: IOException) { plan.failed(name, ex) }
                            catch (ex: SecurityException) { plan.failed(name, ex) }
                        }
                        plan.validate()
                        ensureActive()
                        batch = plan
                    } catch (e: Exception) {
                        plan.close()
                        throw e
                    }
                }
                state.value = State(review = true, entries = batch?.entries.orEmpty())
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { state.value = State(deployments = mapOf("Rime" to "read")) }
        }
    }

    fun cancelReview() {
        val old = batch
        batch = null
        if (old != null) old.close()
        state.value = State()
    }

    fun confirm(connection: FcitxConnection) {
        if (!state.value.review) return
        val plan = batch ?: return
        batch = null
        state.value = State(busy = true)
        viewModelScope.launch {
            val results = linkedMapOf<String, String>()
            try {
                withContext(NonCancellable + Dispatchers.IO) {
                    plan.use { b ->
                        b.apply { source, name ->
                            source.inputStream().use { PinyinDictManager.importFromInputStream(it, name).getOrThrow() }
                        }
                    }
                }
                val written = plan.entries.filter { it.state == ImportBatch.State.WRITTEN }
                if (written.any { it.kind == ImportBatch.Kind.PINYIN }) {
                    connection.runOnReady { reloadPinyinDict() }
                    results["Pinyin"] = "pinyin"
                }
                val schemas = written.mapNotNull { it.schema }
                if (schemas.isEmpty() && written.any { it.kind == ImportBatch.Kind.DICTIONARY }) {
                    results["Rime"] = "dict"
                } else if (schemas.isEmpty() && written.any { it.kind == ImportBatch.Kind.RIME }) {
                    results["Rime"] = "pending"
                }
                for (schema in schemas) results[schema] = deploy(connection, schema, false)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { results["Rime"] = "failed" }
            finally { state.value = State(entries = plan.entries, deployments = results, version = 1) }
        }
    }

    suspend fun deploy(connection: FcitxConnection, id: String, choose: Boolean): String {
        val missing = withContext(Dispatchers.IO) {
            val dir = RimeDataImportManager.rimeUserDir(context)
            val source = File(dir, "$id.schema.yaml")
            if (!source.isFile || ImportBatch.schemaId(source) != id) return@withContext listOf("$id.schema.yaml")
            ImportBatch.missingDictionaries(source, dir)
        }
        if (missing.isNotEmpty()) return "missing " + missing.joinToString()
        if (connection.runOnReady { availableIme().none { it.uniqueName == "rime" } }) return "disabled"
        val path = if (choose) "haoke-select/$id" else "haoke-build/$id"
        repeat(40) {
            val result = connection.runOnReady {
                setAddonSubConfig("rime", path)
                val cfg = getAddonSubConfig("rime", "haoke-schema").findByName("cfg")
                if (cfg?.findByName("Schema")?.value != id) "pending"
                else cfg.findByName("Outcome")?.value ?: "pending"
            }
            if (choose && result == "selected" && !connection.chooseKeyboard("rime")) return "disabled"
            if (result != "busy") return result
            delay(250)
        }
        return "pending"
    }

    suspend fun redeploy(connection: FcitxConnection): String {
        if (connection.runOnReady { availableIme().none { it.uniqueName == "rime" } }) return "disabled"
        connection.runOnReady { setAddonSubConfig("rime", "deploy") }
        repeat(100) {
            delay(250)
            val result = connection.runOnReady {
                getAddonSubConfig("rime", "haoke-schema").findByName("cfg")?.findByName("Outcome")?.value
            }
            if (result == "success" || result == "failure") return result
        }
        return "pending"
    }

    override fun onCleared() {
        batch?.close()
        batch = null
    }
}
