/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.input.keyboard

import java.io.BufferedReader

/** Frequency-ordered recordings built from the bundled open dictionaries. No editor text is stored. */
class LocalLexicon private constructor(private val rows: List<Row>) {
    data class Row(val word: String, val reading: String, val rank: Int)
    data class Choice(val word: String, val size: Int, val reading: String)
    private val initials = hashMapOf<String, Row>()
    private val exact = hashMapOf<String, Row>()
    private var digitKey = ""
    private var digitIndex = emptyMap<String, List<Row>>()
    private var letterKey = ""
    private var letterIndex = emptyMap<String, Row>()
    private val validSyllables = T9PinyinCatalog.rankedSyllables.toHashSet()

    init {
        rows.forEach { row ->
            val full = row.reading.replace(" ", "")
            if (full !in exact) exact[full] = row
            if (' ' in row.reading) {
                val short = row.reading.split(' ').joinToString("") { it.take(1) }
                if (short !in initials) initials[short] = row
            }
        }
    }

    companion object {
        fun load(reader: BufferedReader): LocalLexicon {
            val rows = arrayListOf<Row>()
            reader.forEachLine {
                val split = it.indexOf('\t')
                if (split > 0 && split < it.lastIndex) rows += Row(it.substring(split + 1), it.take(split), rows.size)
            }
            return LocalLexicon(rows)
        }
        private val nearby = buildMap<Char, List<Char>> {
            val keys = "qwertyuiop asdfghjkl zxcvbnm".split(' ').flatMapIndexed { y, row ->
                row.mapIndexed { x, c -> Triple(c, x + listOf(0f, .25f, .75f)[y], y) }
            }
            for ((c, x, y) in keys) put(c, keys.filter { (k, u, v) ->
                k != c && kotlin.math.abs(x - u) <= 1.01 && kotlin.math.abs(y - v) <= 1
            }.map { it.first })
        }
        fun alternatives(raw: String): Sequence<String> = sequence {
            for (i in raw.indices) {
                if (i < raw.lastIndex && raw[i] != raw[i + 1]) {
                    yield(raw.take(i) + raw[i + 1] + raw[i] + raw.drop(i + 2))
                }
            }
            for (i in raw.indices) {
                for (c in nearby[raw[i]].orEmpty()) yield(raw.take(i) + c + raw.drop(i + 1))
            }
        }
    }

    /**
     * An exact Latin spelling is a selectable alternative, never a replacement.
     * Short Chinese abbreviations (my/yes) and valid double-pinyin sequences keep
     * their native ordering. Do not echo a word already supplied by the engine.
     */
    fun supplemental(raw: String, doubleProfile: String?, latin: Set<String>, existing: List<String>): List<String> {
        if (doubleProfile == null && raw.length in 3..18 && raw in latin && raw != "yes" &&
            raw !in validSyllables && raw !in exact && raw !in initials && existing.none { it.equals(raw, true) }
        ) return listOf(raw)
        return suggest(raw, doubleProfile, latin, existing)
    }

    /** Exact native choices stay ahead. A technical word or valid unambiguous form gets no repair. */
    fun suggest(raw: String, doubleProfile: String?, latin: Set<String>, existing: List<String>): List<String> {
        if (raw.length !in 2..18 || raw.any { it !in 'a'..'z' }) return emptyList()
        val double = doubleProfile != null
        if (!double && raw in setOf("my", "yes") && existing.none { it.length > 1 && it.all { c -> c in '一'..'鿿' } }) {
            val probable = if (raw == "my") "没有" else "也是"
            if (probable !in existing) return listOf(probable)
        }
        if (raw in latin || raw.length < 3) return emptyList()
        if (double && (raw.length % 2 != 0 || doubleProfile !in setOf("xiaohe", "ziranma"))) return emptyList()
        val index = if (double) letterTable(requireNotNull(doubleProfile)) else exact
        if (raw in index || (!double && (raw in validSyllables || raw in initials))) return emptyList()
        if (existing.take(2).any { w -> w.length >= (if (double) raw.length / 2 else 2) &&
                w.all { it in '一'..'鿿' } && rowsByTextMatch(w, raw, index) }) return emptyList()
        return alternatives(raw).distinct().mapNotNull { index[it] }
            .filter { it.word !in existing && (it.word.length >= 2 || (!double && raw.length <= 6)) }
            .distinctBy { it.word }.sortedBy { it.rank }.take(2).map { it.word }.toList()
    }

    private fun rowsByTextMatch(word: String, raw: String, table: Map<String, Row>): Boolean {
        // Native partial matches with an exact prefix are not a reason to replace that prefix.
        return (2..raw.length).any { table[raw.take(it)]?.word == word }
    }

    private fun letterTable(preset: String): Map<String, Row> {
        if (preset == letterKey) return letterIndex
        val codec = DoublePinyin(preset)
        val words = hashMapOf<String, Row>()
        val syllables = T9PinyinCatalog.rankedSyllables.associateWith { codec.letters(it) }
        for (row in rows) {
            val spell = row.reading.split(' ')
            if (spell.size < 2 || spell.any { syllables[it] == null }) continue
            val key = spell.joinToString("") { syllables[it]!! }
            if (key !in words) words[key] = row
        }
        letterIndex = words
        letterKey = preset
        return words
    }

    fun prepare(codec: DoublePinyin) {
        val key = codec.serialize()
        if (key == digitKey) return
        val syllables = T9PinyinCatalog.rankedSyllables.associateWith { codec.digits(it) }
        val index = hashMapOf<String, MutableList<Row>>()
        for (row in rows) {
            val spell = row.reading.split(' ')
            if (spell.any { syllables[it] == null }) continue
            val code = spell.joinToString("") { syllables[it]!! }
            index.getOrPut(code) { arrayListOf() }.add(row)
        }
        digitIndex = index
        digitKey = key
    }

    /** First try the entire phrase. Keep a per-syllable fallback even for long and rare names. */
    fun matches(codec: DoublePinyin, raw: String, locks: Map<Int, String>): List<Choice> {
        if (raw.length < 2) return emptyList()
        prepare(codec)
        val out = arrayListOf<Choice>()
        val used = hashSetOf<String>()
        for (n in minOf(raw.length / 2, 8) downTo 1) {
            val possible = digitIndex[raw.take(n * 2)].orEmpty()
            var count = 0
            for (row in possible) {
                val syllables = row.reading.split(' ')
                if (locks.any { (index, syllable) -> index < n && syllables[index] != syllable }) continue
                if (!used.add(row.word)) continue
                out += Choice(row.word, n, row.reading)
                if (++count >= (if (n == 1) 80 else 14)) break
            }
        }
        return out
    }
}
