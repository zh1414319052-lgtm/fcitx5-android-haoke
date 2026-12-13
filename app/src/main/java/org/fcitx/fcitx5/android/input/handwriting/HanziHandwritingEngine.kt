/*
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * Offline Chinese handwriting recognition engine ported to Kotlin from HanziLookupJS
 * (https://github.com/gugray/HanziLookupJS, GNU GPL v3) and Jordan Kiang's HanziLookup,
 * combining Make Me a Hanzi (Arphic Public License, 9,507 chars with spatial centers)
 * and original HanziLookup data (GNU GPL v3, 15,652 multi-order entries / 10,657 chars).
 */
package org.fcitx.fcitx5.android.input.handwriting

import android.content.Context
import android.graphics.PointF
import org.json.JSONObject
import timber.log.Timber
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object HanziHandwritingEngine {

    private const val ASSET_MMAH = "bundled/handwriting/mmah.json"
    private const val ASSET_ORIG = "bundled/handwriting/orig.json"

    private const val MIN_SEGMENT_LENGTH = 12.5
    private const val MAX_LOCAL_LENGTH_RATIO = 1.1
    private const val MAX_RUNNING_LENGTH_RATIO = 1.09

    private const val MAX_CHARACTER_STROKE_COUNT = 48
    private const val MAX_CHARACTER_SUB_STROKE_COUNT = 64
    private const val DEFAULT_LOOSENESS = 0.15
    private const val AVG_SUBSTROKE_LENGTH = 0.33
    private const val SKIP_PENALTY_MULTIPLIER = 1.75
    private const val CORRECT_NUM_STROKES_BONUS = 0.1
    private const val CORRECT_NUM_STROKES_CAP = 10

    private class Dataset(
        val chars: Array<String>,
        val strokeCounts: IntArray,
        val subStrokeCounts: IntArray,
        val offsets: IntArray,
        val subStrokeBytes: ByteArray
    ) {
        val size: Int get() = chars.size
    }

    private data class SubStroke(
        val direction: Int,
        val length: Int,
        val centerX: Int,
        val centerY: Int
    )

    private data class AnalyzedInput(
        val strokeCount: Int,
        val subStrokes: List<SubStroke>
    )

    private data class ScoredMatch(
        val character: String,
        val score: Double
    )

    private class CubicCurve2D(
        private val x1: Double,
        private val y1: Double,
        private val ctrlX1: Double,
        private val ctrlY1: Double,
        private val ctrlX2: Double,
        private val ctrlY2: Double,
        private val x2: Double,
        private val y2: Double
    ) {
        private fun cx() = 3.0 * (ctrlX1 - x1)
        private fun cy() = 3.0 * (ctrlY1 - y1)
        private fun bx() = 3.0 * (ctrlX2 - ctrlX1) - cx()
        private fun by() = 3.0 * (ctrlY2 - ctrlY1) - cy()
        private fun ax() = x2 - x1 - bx() - cx()
        private fun ay() = y2 - y1 - by() - cy()

        fun getYOnCurve(t: Double): Double {
            val t2 = t * t
            val t3 = t2 * t
            return ay() * t3 + by() * t2 + cy() * t + y1
        }

        fun getFirstSolutionForX(x: Double): Double {
            val a = ax()
            val b = bx()
            val c = cx()
            val d = x1 - x
            if (abs(a) < 1e-12) {
                // Degenerate linear/quadratic fallback
                val denom = (x2 - x1).takeIf { abs(it) > 1e-12 } ?: 1.0
                return ((x - x1) / denom).coerceIn(0.0, 1.0)
            }
            val f = ((3.0 * c / a) - (b * b / (a * a))) / 3.0
            val g = ((2.0 * b * b * b / (a * a * a)) - (9.0 * b * c / (a * a)) + (27.0 * d / a)) / 27.0
            val h = (g * g / 4.0) + (f * f * f / 27.0)

            val roots = DoubleArray(3)
            val rootCount: Int
            if (h > 0.0) {
                val u = -g
                val sqrtH = sqrt(h)
                val r = (u / 2.0) + sqrtH
                val t8 = (u / 2.0) - sqrtH
                val s = cbrt(r)
                val v = cbrt(-t8)
                roots[0] = (s - v) - (b / (3.0 * a))
                rootCount = 1
            } else if (f == 0.0 && g == 0.0 && h == 0.0) {
                roots[0] = -cbrt(d / a)
                rootCount = 1
            } else {
                val i = sqrt(max(0.0, (g * g / 4.0) - h))
                val j = cbrt(i)
                val cosArg = if (i > 0.0) (-g / (2.0 * i)).coerceIn(-1.0, 1.0) else 0.0
                val k = acos(cosArg)
                val l = -j
                val m = cos(k / 3.0)
                val n = sqrt(3.0) * sin(k / 3.0)
                val p = -(b / (3.0 * a))
                roots[0] = 2.0 * j * m + p
                roots[1] = l * (m + n) + p
                roots[2] = l * (m - n) + p
                rootCount = 3
            }

            for (idx in 0 until rootCount) {
                val r = roots[idx]
                if (r >= -1e-7 && r <= 1.0 + 1e-7) {
                    return r.coerceIn(0.0, 1.0)
                }
            }
            return ((x - x1) / (x2 - x1)).coerceIn(0.0, 1.0)
        }
    }

    private val directionScoreTable: DoubleArray by lazy {
        val curve = CubicCurve2D(0.0, 1.0, 0.5, 1.0, 0.25, -2.0, 1.0, 1.0)
        sampleCurve(curve, 256)
    }

    private val lengthScoreTable: DoubleArray by lazy {
        val curve = CubicCurve2D(0.0, 0.0, 0.25, 1.0, 0.75, 1.0, 1.0, 1.0)
        sampleCurve(curve, 129)
    }

    private val posScoreTable: DoubleArray by lazy {
        DoubleArray(451) { i -> 1.0 - sqrt(i.toDouble()) / 22.0 }
    }

    private fun sampleCurve(curve: CubicCurve2D, samples: Int): DoubleArray {
        val out = DoubleArray(samples)
        val inc = 1.0 / samples
        var x = 0.0
        for (i in 0 until samples) {
            val t = curve.getFirstSolutionForX(min(x, 1.0))
            out[i] = curve.getYOnCurve(t)
            x += inc
        }
        return out
    }

    private val loadLock = Any()

    @Volatile
    private var mmahDataset: Dataset? = null

    @Volatile
    private var origDataset: Dataset? = null

    @Volatile
    private var initialized: Boolean = false

    val isReady: Boolean
        get() = initialized && (mmahDataset != null || origDataset != null)

    fun ensureLoaded(context: Context): Boolean {
        if (isReady) return true
        synchronized(loadLock) {
            if (isReady) return true
            val appCtx = context.applicationContext
            mmahDataset = runCatching { loadAssetDataset(appCtx, ASSET_MMAH) }
                .onFailure { Timber.w(it, "Failed to load MMAH handwriting dataset") }
                .getOrNull()
            origDataset = runCatching { loadAssetDataset(appCtx, ASSET_ORIG) }
                .onFailure { Timber.w(it, "Failed to load ORIG handwriting dataset") }
                .getOrNull()
            initialized = true
            Timber.i(
                "Handwriting engine loaded: mmah=%d, orig=%d",
                mmahDataset?.size ?: 0,
                origDataset?.size ?: 0
            )
            return isReady
        }
    }

    private fun loadAssetDataset(context: Context, assetPath: String): Dataset {
        val rawText = context.assets.open(assetPath).bufferedReader(Charsets.UTF_8).use { it.readText() }
        return parseDatasetJson(rawText)
    }

    internal fun loadDatasetsForTest(mmahJson: String?, origJson: String?) {
        synchronized(loadLock) {
            mmahDataset = mmahJson?.let { parseDatasetJson(it) }
            origDataset = origJson?.let { parseDatasetJson(it) }
            initialized = true
        }
    }

    private fun parseDatasetJson(rawText: String): Dataset {
        val root = JSONObject(rawText)
        val subStrokeBytes = decodeBase64Compact(root.getString("substrokes"))
        val charsJson = root.getJSONArray("chars")
        val n = charsJson.length()
        val chars = Array(n) { "" }
        val strokeCounts = IntArray(n)
        val subStrokeCounts = IntArray(n)
        val offsets = IntArray(n)
        for (i in 0 until n) {
            val entry = charsJson.getJSONArray(i)
            chars[i] = entry.getString(0)
            strokeCounts[i] = entry.getInt(1)
            subStrokeCounts[i] = entry.getInt(2)
            offsets[i] = entry.getInt(3)
        }
        return Dataset(chars, strokeCounts, subStrokeCounts, offsets, subStrokeBytes)
    }

    private val base64Lookup: IntArray by lazy {
        IntArray(128) { -1 }.apply {
            val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
            for (i in alphabet.indices) {
                this[alphabet[i].code] = i
            }
        }
    }

    private fun decodeBase64Compact(base64: String): ByteArray {
        val table = base64Lookup
        val clean = StringBuilder(base64.length)
        for (ch in base64) {
            val code = ch.code
            if (code == '='.code || (code in 0..127 && table[code] >= 0)) {
                clean.append(ch)
            }
        }
        val len = clean.length
        if (len < 4) return ByteArray(0)
        var outLen = (len / 4) * 3
        if (clean[len - 1] == '=') outLen--
        if (clean[len - 2] == '=') outLen--
        val out = ByteArray(outLen)
        var i = 0
        var p = 0
        while (i + 3 < len) {
            val e1 = table[clean[i].code].coerceAtLeast(0)
            val e2 = table[clean[i + 1].code].coerceAtLeast(0)
            val e3 = if (clean[i + 2] == '=') 0 else table[clean[i + 2].code].coerceAtLeast(0)
            val e4 = if (clean[i + 3] == '=') 0 else table[clean[i + 3].code].coerceAtLeast(0)
            if (p < outLen) out[p++] = ((e1 shl 2) or (e2 ushr 4)).toByte()
            if (p < outLen) out[p++] = (((e2 and 0x0F) shl 4) or (e3 ushr 2)).toByte()
            if (p < outLen) out[p++] = (((e3 and 0x03) shl 6) or e4).toByte()
            i += 4
        }
        return out
    }

    /**
     * Recognizes a single handwritten Chinese character from raw screen strokes.
     * Safe to invoke from a background worker thread.
     */
    fun recognize(
        rawStrokes: List<List<PointF>>,
        canvasWidth: Float,
        canvasHeight: Float,
        limit: Int = 16
    ): List<String> {
        val pairs = rawStrokes.map { stroke -> stroke.map { it.x to it.y } }
        return recognizeRaw(pairs, canvasWidth, canvasHeight, limit)
    }

    internal fun recognizeRaw(
        rawStrokes: List<List<Pair<Float, Float>>>,
        canvasWidth: Float,
        canvasHeight: Float,
        limit: Int = 16
    ): List<String> {
        if (rawStrokes.isEmpty() || limit <= 0) return emptyList()
        val mmah = mmahDataset
        val orig = origDataset
        if (mmah == null && orig == null) return emptyList()

        val analyzed = analyzeStrokes(rawStrokes, canvasWidth, canvasHeight)
        if (analyzed.strokeCount == 0 || analyzed.subStrokes.isEmpty()) return emptyList()

        val perRepoLimit = max(limit * 2, 24)
        val mmahMatches = mmah?.let { matchDataset(it, analyzed, perRepoLimit, DEFAULT_LOOSENESS) }.orEmpty()
        val origMatches = orig?.let { matchDataset(it, analyzed, perRepoLimit, DEFAULT_LOOSENESS) }.orEmpty()

        // Fuse both datasets: MMAH rewards spatial precision; dual-dataset consensus boosts confidence.
        val merged = LinkedHashMap<String, Double>()
        val mmahSet = HashSet<String>(mmahMatches.size)
        for (m in mmahMatches) {
            mmahSet.add(m.character)
            val weighted = if (m.score >= 0.0) m.score * 1.08 else m.score / 1.08
            val prev = merged[m.character]
            if (prev == null || weighted > prev) {
                merged[m.character] = weighted
            }
        }
        for (m in origMatches) {
            val prev = merged[m.character]
            val candidateScore = if (m.character in mmahSet) {
                val base = max(prev ?: m.score, m.score)
                base + 0.18
            } else {
                m.score
            }
            if (prev == null || candidateScore > prev) {
                merged[m.character] = candidateScore
            }
        }

        return merged.entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key }
    }

    private fun analyzeStrokes(
        rawStrokes: List<List<Pair<Float, Float>>>,
        canvasWidth: Float,
        canvasHeight: Float
    ): AnalyzedInput {
        // Normalize screen coordinates into the 256x256 reference space expected by HanziLookup constants.
        val refSide = max(canvasWidth, canvasHeight).takeIf { it > 1f } ?: 256f
        val scale = 256.0 / refSide.toDouble()

        val scaledStrokes = ArrayList<List<Pair<Double, Double>>>(rawStrokes.size)
        var left = Double.MAX_VALUE
        var right = -Double.MAX_VALUE
        var top = Double.MAX_VALUE
        var bottom = -Double.MAX_VALUE

        for (stroke in rawStrokes) {
            if (stroke.isEmpty()) continue
            val pts = ArrayList<Pair<Double, Double>>(max(2, stroke.size))
            for ((rawX, rawY) in stroke) {
                val x = rawX.toDouble() * scale
                val y = rawY.toDouble() * scale
                if (pts.isEmpty() || dist(pts.last(), x to y) >= 0.5) {
                    pts.add(x to y)
                }
            }
            if (pts.size == 1) {
                // Single-tap dot stroke (e.g. "丶"): synthesize a short downward-right vector.
                val p0 = pts[0]
                pts.add((p0.first + 4.0) to (p0.second + 4.0))
            }
            for ((x, y) in pts) {
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
            scaledStrokes.add(pts)
        }

        if (scaledStrokes.isEmpty()) return AnalyzedInput(0, emptyList())

        val width = max(0.0, right - left)
        val height = max(0.0, bottom - top)
        val maxDim = max(width, height)
        val normalizer = sqrt(maxDim * maxDim * 2.0)

        val allSubStrokes = ArrayList<SubStroke>(scaledStrokes.size * 2)
        for (pts in scaledStrokes) {
            val pivots = getPivotIndexes(pts)
            var prevIdx = 0
            for (ix in pivots) {
                if (ix == prevIdx) continue
                val a = pts[prevIdx]
                val b = pts[ix]
                var dirInt = ((directionRad(a, b) * 256.0) / (2.0 * PI)).roundToInt() and 0xFF
                if (dirInt < 0) dirInt += 256
                val normLen = if (normalizer > 1e-6) min(dist(a, b) / normalizer, 1.0) else 0.1
                val lenInt = (normLen * 255.0).roundToInt().coerceIn(1, 255)

                val cx: Int
                val cy: Int
                if (maxDim > 1e-6) {
                    val mx = (a.first + b.first) * 0.5
                    val my = (a.second + b.second) * 0.5
                    val nx: Double
                    val ny: Double
                    if (width > height) {
                        nx = (mx - left) / width
                        ny = (my - top + (width - height) * 0.5) / width
                    } else {
                        nx = (mx - left + (height - width) * 0.5) / height
                        ny = (my - top) / height
                    }
                    cx = (nx * 15.0).roundToInt().coerceIn(0, 15)
                    cy = (ny * 15.0).roundToInt().coerceIn(0, 15)
                } else {
                    cx = 7
                    cy = 7
                }

                allSubStrokes.add(SubStroke(dirInt, lenInt, cx, cy))
                prevIdx = ix
                if (allSubStrokes.size >= MAX_CHARACTER_SUB_STROKE_COUNT) break
            }
            if (allSubStrokes.size >= MAX_CHARACTER_SUB_STROKE_COUNT) break
        }
        return AnalyzedInput(scaledStrokes.size, allSubStrokes)
    }

    private fun dist(a: Pair<Double, Double>, b: Pair<Double, Double>): Double {
        val dx = a.first - b.first
        val dy = a.second - b.second
        return sqrt(dx * dx + dy * dy)
    }

    private fun directionRad(a: Pair<Double, Double>, b: Pair<Double, Double>): Double {
        val dx = a.first - b.first
        val dy = a.second - b.second
        return PI - atan2(dy, dx)
    }

    private fun getPivotIndexes(points: List<Pair<Double, Double>>): IntArray {
        val n = points.size
        if (n <= 2) return intArrayOf(0, n - 1)
        val markers = BooleanArray(n)
        markers[0] = true
        var prevPtIx = 0
        var firstPtIx = 0
        var pivotPtIx = 1
        var localLength = dist(points[firstPtIx], points[pivotPtIx])
        var runningLength = localLength

        for (i in 2 until n) {
            val nextPt = points[i]
            val pivotLength = dist(points[pivotPtIx], nextPt)
            localLength += pivotLength
            runningLength += pivotLength
            val distFromPrev = dist(points[prevPtIx], nextPt)
            val distFromFirst = dist(points[firstPtIx], nextPt)
            if (localLength > MAX_LOCAL_LENGTH_RATIO * distFromPrev ||
                runningLength > MAX_RUNNING_LENGTH_RATIO * distFromFirst
            ) {
                if (markers[prevPtIx] && dist(points[prevPtIx], points[pivotPtIx]) < MIN_SEGMENT_LENGTH) {
                    markers[prevPtIx] = false
                }
                markers[pivotPtIx] = true
                runningLength = pivotLength
                firstPtIx = pivotPtIx
            }
            localLength = pivotLength
            prevPtIx = pivotPtIx
            pivotPtIx = i
        }
        markers[pivotPtIx] = true
        if (markers[prevPtIx] && dist(points[prevPtIx], points[pivotPtIx]) < MIN_SEGMENT_LENGTH && prevPtIx != 0) {
            markers[prevPtIx] = false
        }
        var count = 0
        for (m in markers) if (m) count++
        val res = IntArray(count)
        var pos = 0
        for (i in 0 until n) {
            if (markers[i]) res[pos++] = i
        }
        return res
    }

    private fun getStrokesRange(strokeCount: Int, looseness: Double): Int {
        if (looseness <= 0.0) return 0
        if (looseness >= 1.0) return MAX_CHARACTER_STROKE_COUNT
        val curve = CubicCurve2D(
            0.0, 0.0,
            0.35, strokeCount * 0.4,
            0.6, strokeCount.toDouble(),
            1.0, MAX_CHARACTER_STROKE_COUNT.toDouble()
        )
        return curve.getYOnCurve(curve.getFirstSolutionForX(looseness)).roundToInt()
    }

    private fun getSubStrokesRange(subStrokeCount: Int, looseness: Double): Int {
        if (looseness >= 1.0) return MAX_CHARACTER_SUB_STROKE_COUNT
        val y0 = subStrokeCount * 0.25
        val ctrl1Y = 1.5 * y0
        val curve = CubicCurve2D(
            0.0, y0,
            0.4, ctrl1Y,
            0.75, 1.5 * ctrl1Y,
            1.0, MAX_CHARACTER_SUB_STROKE_COUNT.toDouble()
        )
        return curve.getYOnCurve(curve.getFirstSolutionForX(looseness)).roundToInt()
    }

    private fun matchDataset(
        dataset: Dataset,
        input: AnalyzedInput,
        limit: Int,
        looseness: Double
    ): List<ScoredMatch> {
        val strokeCount = input.strokeCount
        val subStrokes = input.subStrokes
        val subCount = subStrokes.size
        val strokeRange = getStrokesRange(strokeCount, looseness)
        val minStrokes = max(strokeCount - strokeRange, 1)
        val maxStrokes = min(strokeCount + strokeRange, MAX_CHARACTER_STROKE_COUNT)

        val subRange = getSubStrokesRange(subCount, looseness)
        val minSubs = max(subCount - subRange, 1)
        val maxSubs = min(subCount + subRange, MAX_CHARACTER_SUB_STROKE_COUNT)

        val dim = MAX_CHARACTER_SUB_STROKE_COUNT + 1
        val matrix = DoubleArray(dim * dim)
        for (i in 0 until dim) {
            val pen = -AVG_SUBSTROKE_LENGTH * SKIP_PENALTY_MULTIPLIER * i
            matrix[i * dim] = pen
            matrix[i] = pen
        }

        val dirTable = directionScoreTable
        val lenTable = lengthScoreTable
        val posTable = posScoreTable
        val sbin = dataset.subStrokeBytes
        val bestByChar = HashMap<String, Double>(limit * 2)

        // Keep running top-K threshold to prune HashMap churn
        val topList = ArrayList<ScoredMatch>(limit + 1)

        for (cix in 0 until dataset.size) {
            val cmpStrokes = dataset.strokeCounts[cix]
            if (cmpStrokes < minStrokes || cmpStrokes > maxStrokes) continue
            val cmpSubs = dataset.subStrokeCounts[cix]
            if (cmpSubs < minSubs || cmpSubs > maxSubs || cmpSubs > MAX_CHARACTER_SUB_STROKE_COUNT) continue

            val baseOffset = dataset.offsets[cix]
            if (baseOffset + cmpSubs * 3 > sbin.size) continue

            for (x in 0 until subCount) {
                val inp = subStrokes[x]
                val inDir = inp.direction
                val inLen = inp.length
                val inCx = inp.centerX
                val inCy = inp.centerY
                val rowPrev = x * dim
                val rowCur = (x + 1) * dim

                for (y in 0 until cmpSubs) {
                    var newScore = Double.NEGATIVE_INFINITY
                    if (abs(x - y) <= subRange) {
                        val bOff = baseOffset + y * 3
                        val cmpDir = sbin[bOff].toInt() and 0xFF
                        val cmpLen = sbin[bOff + 1].toInt() and 0xFF
                        val bCenter = sbin[bOff + 2].toInt() and 0xFF

                        val skip1 = matrix[rowPrev + y + 1] - (inLen / 256.0 * SKIP_PENALTY_MULTIPLIER)
                        val skip2 = matrix[rowCur + y] - (cmpLen / 256.0 * SKIP_PENALTY_MULTIPLIER)
                        val skipScore = max(skip1, skip2)

                        var dirScore = dirTable[abs(inDir - cmpDir).coerceIn(0, 255)]
                        if (inLen < 64) {
                            val bonusMax = min(1.0, 1.0 - dirScore)
                            dirScore += bonusMax * (1.0 - inLen / 64.0)
                        }
                        val lenRatio = when {
                            inLen <= 0 && cmpLen <= 0 -> 128
                            inLen > cmpLen -> ((cmpLen * 128.0) / inLen).roundToInt().coerceIn(0, 128)
                            else -> ((inLen * 128.0) / max(1, cmpLen)).roundToInt().coerceIn(0, 128)
                        }
                        var subScore = lenTable[lenRatio] * dirScore
                        if (bCenter > 0) {
                            val dx = inCx - ((bCenter and 0xF0) ushr 4)
                            val dy = inCy - (bCenter and 0x0F)
                            val closeness = posTable[(dx * dx + dy * dy).coerceIn(0, 450)]
                            subScore = if (subScore > 0.0) subScore * closeness else subScore / closeness
                        }
                        newScore = max(matrix[rowPrev + y] + subScore, skipScore)
                    }
                    matrix[rowCur + y + 1] = newScore
                }
            }

            var score = matrix[subCount * dim + cmpSubs]
            if (strokeCount == cmpStrokes && strokeCount < CORRECT_NUM_STROKES_CAP) {
                val bonus = CORRECT_NUM_STROKES_BONUS *
                    max(CORRECT_NUM_STROKES_CAP - strokeCount, 0) / CORRECT_NUM_STROKES_CAP
                score += bonus * score
            }

            val ch = dataset.chars[cix]
            val prev = bestByChar[ch]
            if (prev == null || score > prev) {
                bestByChar[ch] = score
            }
        }

        for ((ch, sc) in bestByChar) {
            if (topList.size < limit) {
                topList.add(ScoredMatch(ch, sc))
                if (topList.size == limit) topList.sortByDescending { it.score }
            } else if (sc > topList.last().score) {
                topList[topList.lastIndex] = ScoredMatch(ch, sc)
                topList.sortByDescending { it.score }
            }
        }
        topList.sortByDescending { it.score }
        return topList
    }
}
