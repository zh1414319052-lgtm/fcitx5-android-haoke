/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.data.keyboard

import kotlinx.serialization.json.Json
import org.fcitx.fcitx5.android.input.keyboard.AlphabetKey
import org.fcitx.fcitx5.android.input.keyboard.KeyDef
import org.fcitx.fcitx5.android.input.keyboard.SymbolKey
import org.fcitx.fcitx5.android.utils.WeakHashSet
import org.fcitx.fcitx5.android.utils.appContext
import timber.log.Timber
import java.io.File

object CustomKeyboardLayoutManager {

    private const val FILE_NAME = "custom_keyboard_layout.json"
    private const val MAX_OVERRIDES_PER_MODE = 64
    const val MIN_WIDTH_WEIGHT = 0.7f
    const val MAX_WIDTH_WEIGHT = 1.4f

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun interface OnLayoutChangeListener {
        fun onCustomLayoutChanged(profile: CustomKeyboardProfile)
    }

    private val listeners = WeakHashSet<OnLayoutChangeListener>()

    @Volatile
    private var cachedProfile: CustomKeyboardProfile? = null

    private fun storageFile(): File = File(appContext.filesDir, FILE_NAME)

    fun addOnChangeListener(listener: OnLayoutChangeListener) {
        listeners.add(listener)
    }

    fun removeOnChangeListener(listener: OnLayoutChangeListener) {
        listeners.remove(listener)
    }

    fun getProfile(): CustomKeyboardProfile {
        cachedProfile?.let { return it }
        val loaded = runCatching {
            val f = storageFile()
            if (!f.exists()) CustomKeyboardProfile()
            else sanitizeProfile(json.decodeFromString<CustomKeyboardProfile>(f.readText()))
        }.getOrElse {
            Timber.w(it, "Failed to load custom keyboard layout; falling back to default")
            CustomKeyboardProfile()
        }
        cachedProfile = loaded
        return loaded
    }

    fun saveProfile(profile: CustomKeyboardProfile): CustomKeyboardProfile {
        val next = sanitizeProfile(profile).copy(revision = System.currentTimeMillis())
        cachedProfile = next
        runCatching {
            storageFile().writeText(json.encodeToString(CustomKeyboardProfile.serializer(), next))
        }.onFailure {
            Timber.w(it, "Failed to save custom keyboard layout")
        }
        listeners.forEach { it.onCustomLayoutChanged(next) }
        return next
    }

    fun resetToDefault(): CustomKeyboardProfile {
        val empty = CustomKeyboardProfile(enabled = false, revision = System.currentTimeMillis())
        cachedProfile = empty
        runCatching { storageFile().delete() }
        listeners.forEach { it.onCustomLayoutChanged(empty) }
        return empty
    }

    fun exportJson(profile: CustomKeyboardProfile = getProfile()): String =
        json.encodeToString(CustomKeyboardProfile.serializer(), sanitizeProfile(profile))

    fun importJson(raw: String): Result<CustomKeyboardProfile> = runCatching {
        val decoded = json.decodeFromString(CustomKeyboardProfile.serializer(), raw)
        sanitizeProfile(decoded)
    }

    fun sanitizeProfile(profile: CustomKeyboardProfile): CustomKeyboardProfile {
        fun cleanMap(map: Map<String, CustomKeyOverride>): Map<String, CustomKeyOverride> {
            val out = LinkedHashMap<String, CustomKeyOverride>()
            for ((k, v) in map) {
                if (out.size >= MAX_OVERRIDES_PER_MODE) break
                val id = k.trim()
                if (!id.matches(Regex("^r\\d+_c\\d+$"))) continue
                val label = v.label.trim().take(4)
                if (label.isEmpty()) continue
                val alt = v.altText.trim().take(4)
                val swipeDown = v.swipeDownText.trim().take(4)
                val weight = v.widthWeight.coerceIn(MIN_WIDTH_WEIGHT, MAX_WIDTH_WEIGHT)
                out[id] = CustomKeyOverride(id, label, alt, weight, swipeDown)
            }
            return out
        }
        return profile.copy(
            standardOverrides = cleanMap(profile.standardOverrides),
            splitOverrides = cleanMap(profile.splitOverrides)
        )
    }

    fun keySlotId(rowIndex: Int, colIndex: Int): String = "r${rowIndex}_c${colIndex}"

    fun isEditableKey(def: KeyDef): Boolean = when (def) {
        is AlphabetKey -> true
        is SymbolKey -> def.appearance.viewId == -1
        else -> false
    }

    fun applyOverrides(
        rows: List<List<KeyDef>>,
        isSplit: Boolean,
        profile: CustomKeyboardProfile = getProfile()
    ): List<List<KeyDef>> {
        if (!profile.enabled) return rows
        val map = if (isSplit) profile.splitOverrides else profile.standardOverrides
        if (map.isEmpty()) return rows

        return rows.mapIndexed { rIdx, row ->
            val hasRowOverride = row.indices.any { cIdx ->
                keySlotId(rIdx, cIdx) in map && isEditableKey(row[cIdx])
            }
            if (!hasRowOverride) return@mapIndexed row

            // Re-normalize widths only across editable keys in this row so total width stays exact.
            val editableIndices = row.indices.filter { isEditableKey(row[it]) && row[it].appearance.percentWidth > 0f }
            val originalEditableSum = editableIndices.sumOf { row[it].appearance.percentWidth.toDouble() }.toFloat()
            val weightedSum = editableIndices.sumOf { cIdx ->
                val w = row[cIdx].appearance.percentWidth
                val mult = map[keySlotId(rIdx, cIdx)]?.widthWeight ?: 1.0f
                (w * mult).toDouble()
            }.toFloat()
            val scale = if (weightedSum > 0f && originalEditableSum > 0f) originalEditableSum / weightedSum else 1f

            row.mapIndexed { cIdx, def ->
                val id = keySlotId(rIdx, cIdx)
                val ov = map[id]
                val editable = isEditableKey(def)
                if (!editable) return@mapIndexed def

                val baseWidth = def.appearance.percentWidth
                val mult = ov?.widthWeight ?: 1.0f
                val adjustedWidth = if (baseWidth > 0f) baseWidth * mult * scale else baseWidth

                when (def) {
                    is AlphabetKey -> {
                        val app = def.appearance as KeyDef.Appearance.AltText
                        val nextLabel = ov?.label ?: app.displayText
                        val nextAlt = ov?.altText ?: app.altText
                        val nextSwipeDown = ov?.swipeDownText ?: app.bottomAltText
                        AlphabetKey(
                            character = nextLabel,
                            punctuation = nextAlt,
                            variant = app.variant,
                            percentWidth = adjustedWidth,
                            swipeDownPunctuation = nextSwipeDown
                        )
                    }
                    is SymbolKey -> {
                        val app = def.appearance as KeyDef.Appearance.Text
                        val nextLabel = ov?.label ?: app.displayText
                        SymbolKey(
                            symbol = nextLabel,
                            percentWidth = adjustedWidth,
                            variant = app.variant
                        )
                    }
                    else -> def
                }
            }
        }
    }
}
