/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.input.keyboard

/** Numeric double Pinyin. The base mappings match the bundled libime shuangpindata.h.
 * An initial and a final each take one stroke. Standalone vowels use their original
 * two letters, doubled single vowel or initial vowel + final for long finals.
 */
class DoublePinyin(val preset: String, overrides: Map<String, Char> = emptyMap()) {
    companion object {
        val initials = "b p m f d t n l g k h j q x zh ch sh r z c s y w".split(" ")
        val finals = "a o e i u v ai ei ao ou an en ang eng er ia ie iao iu ian in iang ing iong ua uo uai ui uan un uang ong ue ve".split(" ")
        private val base = mapOf("zh" to 'v', "ch" to 'i', "sh" to 'u')
        private const val XIAOHE = "ao=c ai=d an=j ang=h ei=w en=f eng=g ia=x ian=m iang=l iao=n ie=p in=b ing=k iong=s iu=q ong=s ou=z ua=x uai=k uan=r uang=l ue=t ui=v un=y uo=o ve=t"
        private const val ZIRANMA = "ao=k ai=l an=j ang=h ei=z en=f eng=g ia=w ian=m iang=d iao=c ie=x in=n ing=y iong=s iu=q ong=s ou=b ua=w uai=y uan=r uang=d ue=t ui=v un=p uo=o ve=t"
        private val keys = (initials.map { "i.$it" } + finals.map { "f.$it" }).toSet()
        fun parse(text: String): Map<String, Char>? {
            val out = linkedMapOf<String, Char>()
            if (text.isBlank()) return out
            for (token in text.trim().split(Regex("\\s+"))) {
                val name = token.substringBefore('=')
                val digit = token.substringAfter('=', "").singleOrNull() ?: return null
                if (name !in keys || digit !in '2'..'9' || out.put(name, digit) != null) return null
            }
            return out
        }
    }

    private val finalLetters = (if (preset == "ziranma") ZIRANMA else XIAOHE)
        .split(' ').associate { it.substringBefore('=') to it.last() }
    val mapping: Map<String, Char> = keys.associateWith { key ->
        val syllable = key.substringAfter('.')
        val letter = if (key.startsWith("i.")) base[syllable] else finalLetters[syllable]
        overrides[key] ?: T9PinyinCatalog.digitForLetter(letter ?: syllable.last())!!
    }
    private fun split(s: String): Pair<String, String> {
        val n = when {
            s.startsWith("zh") || s.startsWith("ch") || s.startsWith("sh") -> 2
            s.firstOrNull()?.toString() in initials -> 1
            else -> 0
        }
        return s.take(n) to s.drop(n)
    }

    fun letters(syllable: String): String? {
        if (syllable.isEmpty()) return null
        val (i, f) = split(syllable)
        if (i.isEmpty() && f.length <= 2) return if (f.length == 1) f + f else f
        if (f.isEmpty()) return null
        val initial = base[i] ?: syllable.first()
        val final = finalLetters[f] ?: f.singleOrNull() ?: return null
        return initial.toString() + final
    }

    fun digits(syllable: String): String? {
        if (syllable.isEmpty()) return null
        val (i, f) = split(syllable)
        val initial = if (i.isEmpty()) mapping["f." + f.first()] else mapping["i.$i"]
        // A two-letter independent syllable (an, en, er) ends in a consonant
        // which has no standalone final key. Follow its literal spelling.
        val last = if (i.isEmpty() && f.length == 2) {
            mapping["f." + f.last()] ?: T9PinyinCatalog.digitForLetter(f.last())
        } else mapping["f.$f"]
        return if (initial == null || last == null) null else initial.toString() + last
    }

    val byDigits: Map<String, List<String>> by lazy {
        T9PinyinCatalog.rankedSyllables.filter { digits(it) != null }.groupBy { digits(it)!! }
    }
    fun serialize(): String = mapping.entries.joinToString(" ") { it.key + "=" + it.value }
}

/** The editor receives only chosen words. Partial digits and disambiguation never enter history. */
class DoubleComposition(val codec: DoublePinyin) {
    var raw = ""
        private set
    private val pinned = mutableMapOf<Int, String>()
    private val history = ArrayDeque<Pair<String, Map<Int, String>>>()
    val locked: Map<Int, String> get() = pinned.toMap()
    val pairs: Int get() = raw.length / 2
    val active: Boolean get() = raw.isNotEmpty()
    val focus: Int get() = (0 until pairs).firstOrNull { it !in pinned } ?: pairs
    fun readings(): List<String> {
        val start = focus * 2
        if (raw.length < start + 2) return emptyList()
        return codec.byDigits[raw.substring(start, start + 2)].orEmpty()
    }

    fun display(): String = raw.chunked(2).mapIndexed { idx, digits -> pinned[idx] ?: digits }.joinToString(" · ")

    private fun checkpoint() {
        if (history.size >= 96) history.removeFirst()
        history.addLast(raw to locked)
    }

    fun digit(d: Char): Boolean {
        if (d !in '2'..'9' || raw.length >= 32) return false
        checkpoint()
        raw += d
        return true
    }

    fun pin(syllable: String): Boolean {
        if (syllable !in readings()) return false
        checkpoint()
        pinned[focus] = syllable
        return true
    }

    fun back(): Boolean {
        val (previous, map) = history.removeLastOrNull() ?: return false
        raw = previous
        pinned.clear()
        pinned.putAll(map)
        return true
    }

    fun consume(count: Int) {
        val remaining = raw.drop(2 * count)
        val keep = pinned.filterKeys { it >= count }.mapKeys { it.key - count }
        clear()
        remaining.forEach { digit(it) }
        // Replaying each lock records an undo step for the uncommitted suffix.
        keep.toSortedMap().values.forEach { pin(it) }
    }

    fun clear() {
        raw = ""
        pinned.clear()
        history.clear()
    }
}
