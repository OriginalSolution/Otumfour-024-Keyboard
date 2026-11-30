package gh.otumfour.o24.suggest

import gh.otumfour.o24.data.KeyHeight
import gh.otumfour.o24.ime.BoardPage
import gh.otumfour.o24.ime.KeyBoxes
import gh.otumfour.o24.ime.KeyMetrics
import gh.otumfour.o24.ime.KeyboardModel
import gh.otumfour.o24.ime.ShiftState
import gh.otumfour.o24.lang.KeyboardLanguage
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Replays the strokes the emulator QA sends, on the real key geometry.
 * Straight key-centre segments use 12 MOVE samples at 16ms, the same shape as
 * `adb input motionevent`. Curved strokes fillet the corners the way a finger does.
 * Accuracy is exact top-1, not the most frequent word of the same letter shape.
 */
class GlideHarnessTest {
    @Test
    fun topOneIsAtLeast95PercentOnPhoneAndFold() {
        val lexicon = lexicon()
        val words = wordSet(lexicon)
        assertTrue("word set ${words.size}", words.size >= 200)
        val phone = board(widthPx = 1080f, density = 420f / 160f)
        val fold = board(widthPx = 1812f, density = 374f / 160f)
        val report = StringBuilder()
        val scores = ArrayList<Pair<String, Double>>()
        for ((name, keys) in listOf("phone 1080x2400@420" to phone, "fold 1812x2176@374" to fold)) {
            val straight = accuracy(words, keys, lexicon, curved = false)
            val curved = accuracy(words, keys, lexicon, curved = true)
            val combined = (straight.hits + curved.hits).toDouble() / (straight.total + curved.total)
            report.appendLine("$name straight ${pct(straight)}  curved ${pct(curved)}  combined ${fmt(combined)}")
            if (straight.misses.isNotEmpty()) {
                report.appendLine("  straight misses: ${straight.misses.take(12).joinToString()}")
            }
            if (curved.misses.isNotEmpty()) {
                report.appendLine("  curved misses: ${curved.misses.take(12).joinToString()}")
            }
            scores.add(name to combined)
        }
        val qa = listOf(
            "will", "coffee", "and", "akwaaba", "medaase", "that", "this", "from",
            "little", "school", "maakye", "ayekoo", "hello", "good", "the", "see", "all", "letter",
            "make", "come",
        )
        val qaMiss = ArrayList<String>()
        val foldMiss = ArrayList<String>()
        for ((label, board, into) in listOf(
            Triple("phone", phone, qaMiss),
            Triple("fold", fold, foldMiss),
        )) {
            val byLetter = board.keys.associateBy { it.letter }
            for (word in qa) {
                val path = straightPath(word, byLetter)
                val top = SwipeDecoder.rank(path, board.keys, board.keyWidth, lexicon, limit = 3)
                if (top.firstOrNull() != word) into.add("$label $word->${top.joinToString("/")}")
            }
        }
        report.appendLine(
            "phone QA straight ${qa.size - qaMiss.size}/${qa.size}" +
                if (qaMiss.isEmpty()) "" else "  " + qaMiss.joinToString(),
        )
        report.appendLine(
            "fold QA straight ${qa.size - foldMiss.size}/${qa.size}" +
                if (foldMiss.isEmpty()) "" else "  " + foldMiss.joinToString(),
        )
        val text = report.toString()
        File("/tmp/glide-accuracy.txt").writeText(text)
        println(text)
        assertTrue(qaMiss.joinToString(), qaMiss.isEmpty())
        scores.forEach { (name, score) ->
            assertTrue("$name ${fmt(score)}\n$text", score >= 0.95)
        }
    }

    private data class Result(val hits: Int, val total: Int, val misses: List<String>)

    private fun accuracy(words: List<String>, board: Board, lexicon: List<Pair<String, Int>>, curved: Boolean): Result {
        val byLetter = board.keys.associateBy { it.letter }
        var hits = 0
        val misses = ArrayList<String>()
        for (word in words) {
            if (word.any { it !in byLetter }) continue
            val path = if (curved) curvedPath(word, byLetter, board.keyWidth) else straightPath(word, byLetter)
            val ranked = SwipeDecoder.rank(path, board.keys, board.keyWidth, lexicon, limit = 3)
            if (ranked.firstOrNull() == word) hits++ else misses.add("$word->${ranked.firstOrNull() ?: "-"}")
        }
        return Result(hits, words.count { word -> word.all { it in byLetter } }, misses)
    }

    private fun pct(result: Result): String = fmt(result.hits.toDouble() / result.total.coerceAtLeast(1))

    private fun fmt(value: Double): String = "${"%.1f".format(value * 100)}%"

    /**
     * The emulator sends `input motionevent` DOWN, then about 12 MOVE samples
     * along each straight key-centre segment, 16ms apart, then UP on the last centre.
     */
    private fun straightPath(word: String, keys: Map<Char, SwipeKey>): List<SwipeSample> {
        val centres = route(word, keys)
        val out = ArrayList<SwipeSample>()
        var time = 0L
        val start = centres.first()
        out.add(SwipeSample(start.x, start.y, time))
        val movesPerSegment = 12
        for (index in 0 until centres.size - 1) {
            val from = centres[index]
            val to = centres[index + 1]
            for (sample in 1..movesPerSegment) {
                time += 16
                val t = sample / movesPerSegment.toFloat()
                out.add(SwipeSample(from.x + (to.x - from.x) * t, from.y + (to.y - from.y) * t, time))
            }
        }
        return out
    }

    /** A finger cuts corners and drifts a few pixels off the polyline. */
    private fun curvedPath(word: String, keys: Map<Char, SwipeKey>, keyWidth: Float): List<SwipeSample> {
        val centres = route(word, keys).map { it.x to it.y }
        val cut = fillet(centres, 0.2f)
        val out = ArrayList<SwipeSample>()
        var time = 0L
        val step = (keyWidth * 0.36f).coerceAtLeast(10f)
        var along = 0
        fun emit(x: Float, y: Float) {
            val wobble = sin(along * 0.7f) * keyWidth * 0.06f
            out.add(SwipeSample(x + wobble * 0.15f, y + wobble, time))
            time += 16
            along++
        }
        emit(cut.first().first, cut.first().second)
        for (index in 1 until cut.size) {
            val from = cut[index - 1]
            val to = cut[index]
            val distance = hypot(to.first - from.first, to.second - from.second).coerceAtLeast(1f)
            val count = (distance / step).toInt().coerceAtLeast(1)
            for (sample in 1..count) {
                val t = sample / count.toFloat()
                emit(from.first + (to.first - from.first) * t, from.second + (to.second - from.second) * t)
            }
        }
        return out
    }

    private fun fillet(points: List<Pair<Float, Float>>, cut: Float): List<Pair<Float, Float>> {
        if (points.size < 3) return points
        val out = ArrayList<Pair<Float, Float>>()
        out.add(points.first())
        for (index in 1 until points.lastIndex) {
            val previous = points[index - 1]
            val current = points[index]
            val next = points[index + 1]
            out.add(lerp(previous, current, 1f - cut))
            out.add(lerp(current, next, cut))
        }
        out.add(points.last())
        return out
    }

    private fun lerp(from: Pair<Float, Float>, to: Pair<Float, Float>, t: Float): Pair<Float, Float> =
        from.first + (to.first - from.first) * t to from.second + (to.second - from.second) * t

    private fun route(word: String, keys: Map<Char, SwipeKey>): List<SwipeKey> {
        val letters = StringBuilder()
        for (letter in word) {
            if (letters.isEmpty() || letters.last() != letter) letters.append(letter)
        }
        return letters.map { keys.getValue(it) }
    }

    private data class Board(val keys: List<SwipeKey>, val keyWidth: Float)

    private fun board(widthPx: Float, density: Float): Board {
        val widthDp = (widthPx / density).toInt()
        val gap = 5f * density
        val pad = 4f * density
        val cap = when {
            widthDp >= 600 -> 72f * density
            widthDp < 360 -> 48f * density
            else -> 64f * density
        }
        val preferred = KeyMetrics.rowHeightDp(KeyHeight.NORMAL, widthDp, widthDp < 360) * density
        val rows = KeyboardModel.rows(BoardPage.LETTERS, KeyboardLanguage.ENGLISH, ShiftState.OFF, "Enter", "Manhyia")
        // Same height KeyboardView.onMeasure asks for, then the same shrink layoutJoined applies.
        val viewHeight = preferred * rows.size + 10f * density
        val usable = viewHeight - pad * 2 - gap * (rows.size - 1)
        val rowH = (usable / rows.size).coerceAtMost(preferred)
        val keys = ArrayList<SwipeKey>()
        val widths = ArrayList<Float>()
        rows.forEachIndexed { index, row ->
            val y = pad + index * (rowH + gap)
            val boxes = KeyBoxes.place(row, pad, widthPx - pad, y, rowH, gap, cap)
            row.forEachIndexed { keyIndex, key ->
                val value = key.value
                if (value.length == 1 && value[0].isLetter()) {
                    val box = boxes[keyIndex]
                    keys.add(SwipeKey(value[0], box.centerX, box.centerY))
                    widths.add(box.width)
                }
            }
        }
        return Board(keys, widths.average().toFloat())
    }

    private fun wordSet(lexicon: List<Pair<String, Int>>): List<String> {
        val must = listOf(
            "the", "and", "you", "see", "all", "good", "will", "hello", "letter", "coffee",
            "akwaaba", "medaase", "ayekoo", "maakye",
        )
        val ranked = lexicon
            .groupBy { it.first }
            .map { (word, items) -> word to items.maxOf { it.second } }
            .filter { (word, _) -> word.length in 2..12 && word.all { it in 'a'..'z' } }
            .sortedByDescending { it.second }
        val out = LinkedHashSet<String>()
        must.forEach { out.add(it) }
        for ((word, _) in ranked) {
            if (out.size >= 200) break
            out.add(word)
        }
        return out.toList()
    }

    private fun lexicon(): List<Pair<String, Int>> {
        val roots = listOf(File("src/main/assets/dictionaries"), File("app/src/main/assets/dictionaries"))
        val root = roots.first { File(it, "en-freq.txt").exists() }
        val names = listOf("en-freq.txt", "en.txt", "tw-as.txt", "tw-ak.txt")
        return names.flatMap { name ->
            File(root, name).readLines().mapNotNull { line ->
                val trimmed = line.trim()
                if (trimmed.isEmpty() || trimmed.startsWith("#")) return@mapNotNull null
                val parts = trimmed.split('\t', ' ')
                val word = parts[0].lowercase()
                if (word.any { it !in 'a'..'z' }) return@mapNotNull null
                word to (parts.getOrNull(1)?.toIntOrNull() ?: 1)
            }
        }
    }
}
