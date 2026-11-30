package gh.otumfour.o24.suggest

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.min

data class SwipeSample(val x: Float, val y: Float, val time: Long)

data class SwipeKey(val letter: Char, val x: Float, val y: Float)

/**
 * Gesture typing. Candidates must start and end on the stroke, or a neighbour,
 * and their letters must be passed in order. The stroke and the ideal key path
 * are compared with dynamic time warping, then a length-ratio penalty and a
 * log-frequency prior. A repeated letter adds no extra travel.
 */
object SwipeDecoder {
    private const val PAUSE_MS = 170L
    private const val SAMPLES = 40
    /** First and last letters must sit on the finger's start and end, or on a neighbouring key. */
    private const val NEIGHBOR_RADIUS = 1.35f
    /** A letter counts as passed through when the stroke comes this close to its key. */
    private const val PASS_RADIUS = 1.85f
    private const val DTW_WEIGHT = 2.05
    private const val END_WEIGHT = 1.9
    private const val FREQUENCY_WEIGHT = 0.22
    /** Penalise a word whose ideal path is much shorter than the finger path. */
    private const val LENGTH_WEIGHT = 3.1
    private const val SHORT_PATH_RATIO = 1.12

    fun trace(samples: List<SwipeSample>, keys: List<SwipeKey>, keyWidth: Float): String {
        if (samples.isEmpty() || keys.isEmpty()) return ""
        val visits = ArrayList<Visit>()
        for (sample in samples) {
            val key = nearest(sample.x, sample.y, keys) ?: continue
            val last = visits.lastOrNull()
            if (last != null && last.letter == key.letter) {
                last.end = sample.time
                last.travel += hypot(sample.x - last.x, sample.y - last.y)
                last.x = sample.x
                last.y = sample.y
            } else {
                visits.add(Visit(key.letter, sample.time, sample.time, sample.x, sample.y, 0f))
            }
        }
        val out = StringBuilder()
        for (visit in visits) {
            out.append(visit.letter)
            val paused = visit.end - visit.start >= PAUSE_MS
            val looped = visit.travel > keyWidth * 0.85f
            if (paused || looped) out.append(visit.letter)
        }
        return out.toString()
    }

    fun rank(
        samples: List<SwipeSample>,
        keys: List<SwipeKey>,
        keyWidth: Float,
        words: List<Pair<String, Int>>,
        limit: Int = 5,
    ): List<String> {
        if (samples.size < 2 || keys.isEmpty() || words.isEmpty()) return emptyList()
        val width = keyWidth.coerceAtLeast(1f)
        val byLetter = HashMap<Char, SwipeKey>(keys.size)
        for (key in keys) byLetter[key.letter] = key
        val origin = samples.first()
        val finish = samples.last()
        val fingerPoints = samples.map { it.x to it.y }
        val finger = resample(fingerPoints, SAMPLES)
        val fingerLength = pathLength(fingerPoints).coerceAtLeast(width * 0.35f)
        val radius = width * NEIGHBOR_RADIUS
        val pass = width * PASS_RADIUS
        val pool = words.asSequence()
            .filter { (word, _) ->
                word.length in 1..24 && word.all { it in byLetter }
            }
            .mapNotNull { (word, freq) ->
                val shape = collapse(word)
                val first = byLetter.getValue(shape.first())
                val last = byLetter.getValue(shape.last())
                val startGap = hypot(first.x - origin.x, first.y - origin.y)
                val endGap = hypot(last.x - finish.x, last.y - finish.y)
                if (startGap > radius || endGap > radius) return@mapNotNull null
                if (!passedInOrder(shape, byLetter, fingerPoints, pass)) return@mapNotNull null
                // A repeated letter is the same key twice, so it adds no extra travel.
                Candidate(word, freq, idealPath(shape, byLetter), startGap, endGap)
            }
            .toList()
        if (pool.isEmpty()) return emptyList()
        val ranked = pool.map { candidate ->
            candidate.word to scoreOf(candidate, finger, width, fingerLength)
        }.sortedByDescending { it.second }
        val out = ArrayList<String>(limit)
        for ((word, _) in ranked) {
            if (word !in out) out.add(word)
            if (out.size == limit) break
        }
        return out
    }

    private fun scoreOf(
        candidate: Candidate,
        finger: List<Pair<Float, Float>>,
        width: Float,
        fingerLength: Float,
    ): Double {
        val template = resample(candidate.ideal, SAMPLES)
        val distance = dtw(finger, template) / width
        val idealLength = pathLength(candidate.ideal).coerceAtLeast(width * 0.35f)
        val ratio = fingerLength / idealLength
        val shortfall = if (ratio > SHORT_PATH_RATIO) ln(ratio.toDouble()) else 0.0
        val ends = (candidate.startGap + candidate.endGap) / width
        val prior = ln(candidate.freq.coerceAtLeast(1).toDouble()) * FREQUENCY_WEIGHT
        return -(DTW_WEIGHT * distance + END_WEIGHT * ends + LENGTH_WEIGHT * shortfall) + prior
    }

    /** Each letter's key is visited, in order, somewhere along the stroke. */
    private fun passedInOrder(
        shape: String,
        byLetter: Map<Char, SwipeKey>,
        path: List<Pair<Float, Float>>,
        radius: Float,
    ): Boolean {
        var cursor = 0
        for (letter in shape) {
            val key = byLetter.getValue(letter)
            var found = -1
            var index = cursor
            while (index < path.size) {
                if (hypot(path[index].first - key.x, path[index].second - key.y) <= radius) {
                    found = index
                    break
                }
                index++
            }
            if (found < 0) return false
            cursor = found
        }
        return true
    }

    private fun dtw(a: List<Pair<Float, Float>>, b: List<Pair<Float, Float>>): Float {
        val n = a.size
        val m = b.size
        if (n == 0 || m == 0) return Float.MAX_VALUE
        val band = maxOf(6, abs(n - m) + n / 4)
        val inf = Float.POSITIVE_INFINITY
        var previous = FloatArray(m + 1) { inf }
        var current = FloatArray(m + 1) { inf }
        previous[0] = 0f
        for (i in 1..n) {
            current.fill(inf)
            val start = maxOf(1, i - band)
            val end = min(m, i + band)
            for (j in start..end) {
                val cost = hypot(
                    a[i - 1].first - b[j - 1].first,
                    a[i - 1].second - b[j - 1].second,
                )
                current[j] = cost + minOf(previous[j], current[j - 1], previous[j - 1])
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[m] / (n + m).toFloat()
    }

    private fun pathLength(points: List<Pair<Float, Float>>): Float {
        var total = 0f
        for (index in 1 until points.size) {
            total += hypot(points[index].first - points[index - 1].first, points[index].second - points[index - 1].second)
        }
        return total
    }

    private fun idealPath(word: String, byLetter: Map<Char, SwipeKey>): List<Pair<Float, Float>> =
        word.map { letter ->
            val key = byLetter.getValue(letter)
            key.x to key.y
        }

    /** Consecutive repeats become one key. "hello" is drawn as h-e-l-o, "good" as g-o-d. */
    private fun collapse(word: String): String {
        val out = StringBuilder()
        for (letter in word) {
            if (out.isEmpty() || out.last() != letter) out.append(letter)
        }
        return out.toString()
    }

    private fun nearest(x: Float, y: Float, keys: List<SwipeKey>): SwipeKey? {
        var best: SwipeKey? = null
        var bestD = Float.MAX_VALUE
        for (key in keys) {
            val d = hypot(x - key.x, y - key.y)
            if (d < bestD) {
                bestD = d
                best = key
            }
        }
        return best
    }

    private fun resample(points: List<Pair<Float, Float>>, count: Int): List<Pair<Float, Float>> {
        if (points.isEmpty()) return points
        if (points.size == 1 || count < 2) return List(count.coerceAtLeast(1)) { points.first() }
        val lengths = FloatArray(points.size)
        var total = 0f
        for (i in 1 until points.size) {
            total += hypot(points[i].first - points[i - 1].first, points[i].second - points[i - 1].second)
            lengths[i] = total
        }
        if (total < 1f) return List(count) { points.first() }
        val out = ArrayList<Pair<Float, Float>>(count)
        var index = 1
        for (step in 0 until count) {
            val target = total * step / (count - 1).toFloat()
            while (index < lengths.size - 1 && lengths[index] < target) index++
            val prev = lengths[index - 1]
            val span = (lengths[index] - prev).coerceAtLeast(0.001f)
            val t = ((target - prev) / span).coerceIn(0f, 1f)
            val a = points[index - 1]
            val b = points[index]
            out.add(a.first + (b.first - a.first) * t to a.second + (b.second - a.second) * t)
        }
        return out
    }

    private data class Candidate(
        val word: String,
        val freq: Int,
        val ideal: List<Pair<Float, Float>>,
        val startGap: Float,
        val endGap: Float,
    )

    private class Visit(
        val letter: Char,
        val start: Long,
        var end: Long,
        var x: Float,
        var y: Float,
        var travel: Float,
    )
}
