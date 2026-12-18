/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.input.keyboard

data class NineKeyPreeditState(
    val confirmedText: String = "",
    val lockedSyllables: List<String> = emptyList(),
    val unlockedDigits: String = ""
) {
    val hasComposing: Boolean
        get() = confirmedText.isNotEmpty() || lockedSyllables.isNotEmpty() || unlockedDigits.isNotEmpty()
}

/**
 * Complete offline T9 syllable catalog derived from the bundled luna_pinyin dictionary,
 * ordered by corpus frequency so likely syllables appear first when disambiguating names
 * and uncommon phrases on the 9-key sidebar.
 */
object T9PinyinCatalog {

    val idlePunctuations: List<String> = listOf(
        "，", "。", "？", "！", "、", "：", "；", "…", "“", "”", "（", "）", "——"
    )

    // All 424 ASCII syllables from luna_pinyin.dict.yaml, ordered by essay.txt frequency.
    internal val rankedSyllables: List<String> = (
        "de,shi,le,wo,zai,ni,you,he,bu,ta,jiu,ba,yi,ye,hao,yao,yu,qu,dou,mei,ji,wei,ge,dao,na," +
            "shuo,ma,zhe,hui,xiang,hai,shang,dui,zhong,ren,zhi,li,kan,qi,en,lai,da,ne,di,zuo," +
            "xian,xia,qian,yong,deng,er,xi,bei,gei,dian,jiang,duo,jian,dan,wan,jia,hen,xiao,fu," +
            "wu,jiao,bi,hou,guo,neng,yan,mai,cong,jie,la,huo,xin,zhu,chi,ke,yuan,zhen,ya,xie," +
            "jin,hua,zhao,xing,nian,ju,chu,gao,bing,yue,qing,shu,ai,si,fa,tai,shui,cheng,cai,e," +
            "rang,a,wen,me,zi,jing,gai,yin,ban,sha,gan,ying,eng,an,men,dai,zui,lian,du,ting,yun," +
            "hu,lu,gu,sheng,wang,gen,han,fan,tian,huan,fei,bao,yang,xu,zhang,tong,dang,shou," +
            "shen,bian,ling,zheng,ru,kuai,gui,bo,fang,ci,quan,kai,lei,chang,fen,ri,liu,ti,suo," +
            "que,guan,feng,mo,pi,liao,xue,zhan,liang,xuan,geng,mi,lao,tan,gong,cha,shan,tu,zou," +
            "dong,qiu,gang,qiang,ding,zao,shao,man,mao,bang,kao,jun,bie,zong,chen,ha,ming,zu," +
            "gou,hong,nan,zhou,sui,shei,chuan,lan,jue,huang,tang,ze,lin,qin,qiao,mu,pao,diao," +
            "luo,xun,zhuan,tuo,tiao,pei,mang,lv,nin,su,song,meng,ou,nei,zhuang,pai,ping,san," +
            "biao,chou,chan,chao,ben,che,cuo,mian,wa,tou,she,pa,xiu,bai,ku,guai,zhuo,tao,nong," +
            "pian,suan,chong,pu,kui,qie,die,juan,gua,long,pan,ao,ka,guang,peng,lou,cao,zha," +
            "duan,za,po,kuang,rong,mou,tui,lie,sa,min,shuang,hun,nie,cui,lang,tie,dun,lo,chun," +
            "nv,cun,piao,kou,zan,o,can,kong,niu,chuang,kun,wai,miao,luan,pin,nao,ruo,heng,mie," +
            "bin,shua,kang,lun,nai,xiong,cu,huai,pang,qun,ceng,se,rou,hei,sun,ga,zhui,qiong," +
            "sou,ran,chui,zeng,re,niao,zhai,tuan,beng,tun,ning,ce,shuai,jiong,cang,leng,chuo," +
            "reng,sai,kuan,te,nuo,kua,rui,teng,hang,sao,chai,zhua,nu,gun,qia,zang,zun,ruan," +
            "zhun,keng,ken,kuo,yo,fou,cuan,shun,weng,rao,zuan,pen,pou,diu,lve,sang,shai,niang," +
            "lia,ang,pie,zei,fo,nang,sen,ca,nen,cen,run,nou,shuan,nun,cou,zen,nuan,yai,chuai," +
            "lvan,dei,zhuai,nve,zhei,ei,eh,dia,miu,seng,nia,chua,tei,kei,rua,fiao,fong,pia," +
            "biang,wong,den,sei,cei,din"
        ).split(',')

    private val rankIndex: Map<String, Int> =
        rankedSyllables.withIndex().associate { (index, syllable) -> syllable to index }

    private val digitsToSyllables: Map<String, List<String>> =
        rankedSyllables.groupBy { digitsOf(it) }

    private val validDigitPrefixes: Set<String> = buildSet {
        for (code in digitsToSyllables.keys) {
            for (end in 1..code.length) {
                add(code.substring(0, end))
            }
        }
    }

    private val bestPrefixSyllable: Map<String, String> = buildMap {
        // rankedSyllables is already ordered by frequency (index 0 = most frequent).
        for (syl in rankedSyllables) {
            val code = digitsOf(syl)
            for (end in 1..code.length) {
                val prefix = code.substring(0, end)
                if (prefix !in this) {
                    put(prefix, syl.substring(0, end))
                }
            }
        }
    }

    private val purePinyinRegex = Regex("^[a-züv' ]+$", RegexOption.IGNORE_CASE)

    fun isPurePinyinComment(comment: String): Boolean {
        val trimmed = comment.trim()
        return trimmed.isNotEmpty() && trimmed.length <= 32 && purePinyinRegex.matches(trimmed)
    }

    /**
     * Converts a raw T9 preedit (which may contain confirmed Chinese characters, locked Latin
     * syllables, and raw T9 digits like `64426`) into a readable pinyin display string (`ni'hao`).
     * This is display-only so the underlying raw digits still drive T9 sidebar filtering cleanly.
     */
    fun formatNineKeyDisplayPreedit(rawPreedit: String): String {
        if (rawPreedit.isEmpty()) return rawPreedit
        val parsed = parseNineKeyPreedit(rawPreedit)
        if (parsed.unlockedDigits.isEmpty()) {
            return if (parsed.lockedSyllables.isEmpty()) {
                rawPreedit
            } else {
                buildString {
                    append(parsed.confirmedText)
                    append(parsed.lockedSyllables.joinToString("'") { displayLabel(it) })
                }
            }
        }
        val decoded = decodeDigitsToPinyinSegments(parsed.unlockedDigits)
        return buildString {
            append(parsed.confirmedText)
            val allSyllables = ArrayList<String>(parsed.lockedSyllables.size + decoded.size)
            parsed.lockedSyllables.forEach { allSyllables.add(displayLabel(it)) }
            decoded.forEach { allSyllables.add(displayLabel(it)) }
            append(allSyllables.joinToString("'"))
        }
    }

    fun decodeDigitsToPinyinSegments(digits: String): List<String> {
        val clean = digits.filter { it in '2'..'9' }
        if (clean.isEmpty()) return emptyList()
        val n = clean.length
        // DP cost: lower is better. Prefer fewer syllables, full valid syllables, and higher frequency.
        val dpCost = IntArray(n + 1) { Int.MAX_VALUE / 4 }
        val prevIdx = IntArray(n + 1) { -1 }
        val prevWord = arrayOfNulls<String>(n + 1)
        dpCost[0] = 0

        for (i in 0 until n) {
            val base = dpCost[i]
            if (base >= Int.MAX_VALUE / 8) continue
            val maxLen = minOf(6, n - i)
            var matchedFull = false
            for (len in 1..maxLen) {
                val part = clean.substring(i, i + len)
                val full = digitsToSyllables[part]?.firstOrNull()
                if (full != null) {
                    matchedFull = true
                    val rank = rankIndex[full] ?: 500
                    // Encourage longer full syllables and frequent words.
                    val cost = base + 1200 + rank * 2 - len * 180
                    if (cost < dpCost[i + len]) {
                        dpCost[i + len] = cost
                        prevIdx[i + len] = i
                        prevWord[i + len] = full
                    }
                }
            }
            // Allow an incomplete trailing prefix (user is mid-syllable, e.g. "94" -> "zh").
            if (n - i <= 6) {
                val tail = clean.substring(i)
                val partial = bestPrefixSyllable[tail]
                if (partial != null) {
                    val cost = base + 1900 - tail.length * 100
                    if (cost < dpCost[n]) {
                        dpCost[n] = cost
                        prevIdx[n] = i
                        prevWord[n] = partial
                    }
                }
            }
            // Fallback single-digit letter if no full syllable starts here.
            if (!matchedFull) {
                val singleDigit = clean.substring(i, i + 1)
                val letter = bestPrefixSyllable[singleDigit] ?: singleDigit
                val cost = base + 4000
                if (cost < dpCost[i + 1]) {
                    dpCost[i + 1] = cost
                    prevIdx[i + 1] = i
                    prevWord[i + 1] = letter
                }
            }
        }

        val result = ArrayList<String>()
        var cur = n
        while (cur > 0 && prevIdx[cur] >= 0) {
            result.add(prevWord[cur] ?: clean.substring(prevIdx[cur], cur))
            cur = prevIdx[cur]
        }
        result.reverse()
        return result
    }

    fun digitForLetter(ch: Char): Char? = when (ch.lowercaseChar()) {
        'a', 'b', 'c' -> '2'
        'd', 'e', 'f' -> '3'
        'g', 'h', 'i' -> '4'
        'j', 'k', 'l' -> '5'
        'm', 'n', 'o' -> '6'
        'p', 'q', 'r', 's' -> '7'
        't', 'u', 'v', 'ü' -> '8'
        'w', 'x', 'y', 'z' -> '9'
        else -> null
    }

    fun digitsOf(syllable: String): String = buildString(syllable.length) {
        for (c in syllable) {
            digitForLetter(c)?.let(::append)
        }
    }

    fun displayLabel(rawSyllable: String): String = when {
        rawSyllable.startsWith("nv") -> "nü" + rawSyllable.substring(2)
        rawSyllable.startsWith("lv") -> "lü" + rawSyllable.substring(2)
        else -> rawSyllable
    }

    fun parseNineKeyPreedit(preedit: String): NineKeyPreeditState {
        if (preedit.isEmpty()) return NineKeyPreeditState()
        val firstCodeIdx = preedit.indexOfFirst { isCodeChar(it) }
        if (firstCodeIdx < 0) {
            return NineKeyPreeditState(confirmedText = preedit)
        }
        val confirmed = preedit.substring(0, firstCodeIdx)
        val tail = preedit.substring(firstCodeIdx)
        val locked = mutableListOf<String>()
        val unlocked = StringBuilder()
        var inDigits = false
        val currentWord = StringBuilder()

        fun flushWord() {
            if (currentWord.isNotEmpty()) {
                locked.add(currentWord.toString())
                currentWord.setLength(0)
            }
        }

        for (ch in tail) {
            when {
                ch in '2'..'9' -> {
                    flushWord()
                    inDigits = true
                    unlocked.append(ch)
                }
                !inDigits && (ch in 'a'..'z' || ch in 'A'..'Z' || ch == 'ü' || ch == 'Ü') -> {
                    val normalized = if (ch == 'ü' || ch == 'Ü') 'v' else ch.lowercaseChar()
                    currentWord.append(normalized)
                }
                ch == '\'' || ch.isWhitespace() -> {
                    if (!inDigits) flushWord()
                }
                else -> {
                    if (!inDigits) flushWord()
                }
            }
        }
        flushWord()
        return NineKeyPreeditState(
            confirmedText = confirmed,
            lockedSyllables = locked,
            unlockedDigits = unlocked.toString()
        )
    }

    /**
     * Returns candidate syllables matching a prefix of [digits], prioritizing:
     * 1. Exact full-string matches
     * 2. Prefixes whose remaining digits can be segmented into valid pinyin syllables/prefix
     * 3. Longer syllable matches, then corpus frequency
     */
    fun matchingSyllables(digits: String): List<String> {
        val clean = digits.filter { it in '2'..'9' }
        if (clean.isEmpty()) return emptyList()
        val maxLen = minOf(clean.length, 6)
        val exact = mutableListOf<String>()
        val segmentable = mutableListOf<Pair<Int, String>>()
        val fallback = mutableListOf<Pair<Int, String>>()

        // Memoized DP: can clean[idx..] be broken into 0+ full syllables plus an optional valid prefix?
        val memo = arrayOfNulls<Boolean>(clean.length + 1)
        memo[clean.length] = true
        fun canContinueFrom(start: Int): Boolean {
            memo[start]?.let { return it }
            val remainLen = clean.length - start
            if (remainLen <= 6 && clean.substring(start) in validDigitPrefixes) {
                memo[start] = true
                return true
            }
            val limit = minOf(remainLen, 6)
            for (len in limit downTo 1) {
                val part = clean.substring(start, start + len)
                if (part in digitsToSyllables && canContinueFrom(start + len)) {
                    memo[start] = true
                    return true
                }
            }
            memo[start] = false
            return false
        }

        for (len in maxLen downTo 1) {
            val prefix = clean.substring(0, len)
            val list = digitsToSyllables[prefix] ?: continue
            if (len == clean.length) {
                exact.addAll(list)
            } else if (canContinueFrom(len)) {
                for (syl in list) segmentable.add(len to syl)
            } else {
                for (syl in list) fallback.add(len to syl)
            }
        }

        val result = LinkedHashSet<String>()
        exact.sortedBy { rankIndex[it] ?: Int.MAX_VALUE }.forEach(result::add)
        segmentable
            .sortedWith(compareByDescending<Pair<Int, String>> { it.first }.thenBy { rankIndex[it.second] ?: Int.MAX_VALUE })
            .forEach { result.add(it.second) }
        fallback
            .sortedWith(compareByDescending<Pair<Int, String>> { it.first }.thenBy { rankIndex[it.second] ?: Int.MAX_VALUE })
            .forEach { result.add(it.second) }
        return result.toList()
    }

    private fun isCodeChar(ch: Char): Boolean =
        ch in '2'..'9' || ch in 'a'..'z' || ch in 'A'..'Z' || ch == 'ü' || ch == 'Ü'
}
