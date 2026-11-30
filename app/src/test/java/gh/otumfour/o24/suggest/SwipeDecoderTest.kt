package gh.otumfour.o24.suggest

import gh.otumfour.o24.ime.BoardPage
import gh.otumfour.o24.ime.KeyBoxes
import gh.otumfour.o24.ime.KeyboardModel
import gh.otumfour.o24.ime.ShiftState
import gh.otumfour.o24.lang.KeyboardLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class SwipeDecoderTest {
    private val keys = qwerty()
    private val keyList = keys.values.toList()
    private val words = listOf(
        "the" to 50000,
        "to" to 20000,
        "and" to 15000,
        "you" to 12000,
        "that" to 11000,
        "until" to 8000,
        "this" to 8000,
        "beautiful" to 7000,
        "with" to 6000,
        "have" to 5000,
        "there" to 4000,
        "they" to 4000,
        "then" to 3000,
        "from" to 3000,
        "about" to 2500,
        "good" to 2000,
        "would" to 2000,
        "too" to 1500,
        "going" to 900,
        "morning" to 800,
        "home" to 700,
        "help" to 600,
        "hello" to 400,
        "thanks" to 350,
        "ghana" to 200,
        "hell" to 100,
        "akwaaba" to 80,
    )
    private val known = words.map { it.first }.toSet()

    @Test
    fun idealSwipesOnTheRealLayoutAreTopOne() {
        val board = realBoard()
        val byLetter = board.keys.associateBy { it.letter }
        val lexicon = english()
        val wanted = listOf(
            "the", "good", "hello", "will", "letter", "see", "all", "coffee",
            "and", "you", "that", "with", "have", "akwaaba", "medaase",
        )
        val misses = ArrayList<String>()
        for (word in wanted) {
            val path = idealSwipe(word, byLetter, board.keyWidth, seed = 5)
            val ranked = SwipeDecoder.rank(path, board.keys, board.keyWidth, lexicon, limit = 5)
            if (ranked.firstOrNull() != word) misses.add("$word -> ${ranked.joinToString()}")
        }
        assertTrue(misses.joinToString(" | "), misses.isEmpty())
    }

    @Test
    fun realisticSwipesWithCutCornersStayTopOne() {
        val board = realBoard()
        val byLetter = board.keys.associateBy { it.letter }
        val lexicon = english()
        assertTrue(lexicon.filter { it.first == "hello" }.sumOf { it.second } > 100_000)
        assertTrue(lexicon.filter { it.first == "letter" }.sumOf { it.second } > 10_000)
        val wanted = listOf(
            "hello", "letter", "medaase", "the", "good", "will", "see", "all",
            "coffee", "and", "you", "akwaaba",
        )
        val misses = ArrayList<String>()
        for (word in wanted) {
            val path = realisticSwipe(word, byLetter, board.keyWidth)
            val ranked = SwipeDecoder.rank(path, board.keys, board.keyWidth, lexicon, limit = 5)
            if (ranked.firstOrNull() != word) misses.add("$word -> ${ranked.joinToString()}")
        }
        assertTrue(misses.joinToString(" | "), misses.isEmpty())
    }

    @Test
    fun englishAndTwiShareTheGlideList() {
        val both = GlideWords.sources(
            KeyboardLanguage.ENGLISH,
            listOf(KeyboardLanguage.ENGLISH, KeyboardLanguage.ASANTE),
        )
        assertTrue(both.contains(KeyboardLanguage.ENGLISH))
        assertTrue(both.contains(KeyboardLanguage.ASANTE))
        val onlyEnglish = GlideWords.sources(KeyboardLanguage.ENGLISH, listOf(KeyboardLanguage.ENGLISH))
        assertEquals(listOf(KeyboardLanguage.ENGLISH), onlyEnglish)
    }

    /** 20ms samples, 3–6px jitter, endpoints 25% off centre, corners cut. */
    private fun realisticSwipe(word: String, keys: Map<Char, SwipeKey>, keyWidth: Float): List<SwipeSample> {
        val letters = StringBuilder()
        for (letter in word) {
            if (letters.isEmpty() || letters.last() != letter) letters.append(letter)
        }
        val raw = letters.map { keys.getValue(it) }.map { it.x to it.y }.toMutableList()
        if (raw.size >= 2) {
            raw[0] = shiftToward(raw[0], raw[1], keyWidth * 0.18f)
            val end = raw.lastIndex
            raw[end] = shiftToward(raw[end], raw[end - 1], keyWidth * 0.18f)
        }
        val cut = cutCorners(raw, 0.18f)
        val random = Random(19)
        val out = ArrayList<SwipeSample>()
        var time = 0L
        fun emit(x: Float, y: Float) {
            val jitter = 3f + random.nextFloat() * 3f
            val angle = random.nextFloat() * (Math.PI.toFloat() * 2f)
            out.add(
                SwipeSample(
                    x + kotlin.math.cos(angle) * jitter,
                    y + kotlin.math.sin(angle) * jitter,
                    time,
                ),
            )
            time += 20L
        }
        emit(cut.first().first, cut.first().second)
        for (index in 1 until cut.size) {
            val from = cut[index - 1]
            val to = cut[index]
            val distance = hypot(to.first - from.first, to.second - from.second).coerceAtLeast(1f)
            val count = (distance / 22f).toInt().coerceAtLeast(1)
            for (sample in 1..count) {
                val t = sample / count.toFloat()
                emit(
                    from.first + (to.first - from.first) * t,
                    from.second + (to.second - from.second) * t,
                )
            }
        }
        return out
    }

    private fun shiftToward(from: Pair<Float, Float>, toward: Pair<Float, Float>, distance: Float): Pair<Float, Float> {
        val dx = toward.first - from.first
        val dy = toward.second - from.second
        val length = hypot(dx, dy).coerceAtLeast(1f)
        return from.first + dx / length * distance to from.second + dy / length * distance
    }

    private fun cutCorners(points: List<Pair<Float, Float>>, cut: Float): List<Pair<Float, Float>> {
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

    private data class Board(val keys: List<SwipeKey>, val keyWidth: Float)

    /** Same placement as the on-screen letter keyboard: capped letter keys, centred rows. */
    private fun realBoard(): Board {
        val width = 1080f
        val height = 640f
        val gap = 14f
        val pad = 11f
        val cap = 176f
        val rows = KeyboardModel.rows(
            BoardPage.LETTERS,
            KeyboardLanguage.ENGLISH,
            ShiftState.OFF,
            "Enter",
            "Manhyia",
        )
        val rowH = (height - pad * 2 - gap * (rows.size - 1)) / rows.size
        val keys = ArrayList<SwipeKey>()
        val widths = ArrayList<Float>()
        rows.forEachIndexed { index, row ->
            val boxes = KeyBoxes.place(row, pad, width - pad, pad + index * (rowH + gap), rowH, gap, cap)
            row.forEachIndexed { keyIndex, key ->
                val value = key.value
                if (value.length == 1 && value[0].isLetter()) {
                    val box = boxes[keyIndex]
                    keys.add(SwipeKey(value[0].lowercaseChar(), box.centerX, box.centerY))
                    widths.add(box.width)
                }
            }
        }
        return Board(keys, widths.average().toFloat())
    }

    /** Collapsed key centres, so a double letter adds no extra travel, plus a little jitter. */
    private fun idealSwipe(word: String, keys: Map<Char, SwipeKey>, keyWidth: Float, seed: Int): List<SwipeSample> {
        val random = Random(seed.toLong())
        val letters = StringBuilder()
        for (letter in word) {
            if (letters.isEmpty() || letters.last() != letter) letters.append(letter)
        }
        val centres = letters.map { keys.getValue(it) }
        val out = ArrayList<SwipeSample>()
        var time = 0L
        val jitter = keyWidth * 0.05f
        val step = keyWidth * 0.12f
        for (index in 0 until centres.size - 1) {
            val from = centres[index]
            val to = centres[index + 1]
            val distance = hypot(to.x - from.x, to.y - from.y).coerceAtLeast(1f)
            val count = (distance / step).toInt().coerceAtLeast(4)
            for (sample in 0 until count) {
                val t = sample / count.toFloat()
                out.add(
                    SwipeSample(
                        from.x + (to.x - from.x) * t + (random.nextFloat() - 0.5f) * jitter,
                        from.y + (to.y - from.y) * t + (random.nextFloat() - 0.5f) * jitter,
                        time,
                    ),
                )
                time += 16L
            }
        }
        val end = centres.last()
        out.add(SwipeSample(end.x + (random.nextFloat() - 0.5f) * jitter, end.y + (random.nextFloat() - 0.5f) * jitter, time))
        return out
    }

    private fun english(): List<Pair<String, Int>> {
        val roots = listOf(java.io.File("src/main/assets/dictionaries"), java.io.File("app/src/main/assets/dictionaries"))
        val root = roots.first { java.io.File(it, "en-freq.txt").exists() }
        val lines = listOf("en-freq.txt", "en.txt", "tw-as.txt").flatMap { java.io.File(root, it).readLines() }
        return lines.mapNotNull { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@mapNotNull null
            val parts = trimmed.split('\t')
            parts[0].lowercase() to (parts.getOrNull(1)?.toIntOrNull() ?: 1)
        }
    }

    @Test
    fun aContinuousHelloPathBeatsFrequentDistractors() {
        assertTop("hello", glide("helo"))
    }

    @Test
    fun helloBeatsHelpEvenWhenHelpIsMuchMoreFrequent() {
        val lexicon = words.map { (word, freq) ->
            when (word) {
                "help" -> word to 666286
                "hello" -> word to 405534
                else -> word to freq
            }
        }
        val ranked = SwipeDecoder.rank(glide("helo"), keyList, 100f, lexicon)
        assertEquals("hello", ranked.firstOrNull())
    }

    @Test
    fun commonWordsWinTheirOwnPath() {
        assertTop("the", glide("the"))
        assertTop("and", glide("and"))
        assertTop("good", glide("god"))
        assertTop("thanks", glide("thanks"))
        assertTop("hello", glide("helo"))
    }

    @Test
    fun aContinuousThanksPathIsNotTheCrossedKeys() {
        assertTop("thanks", glide("thanks"))
    }

    @Test
    fun aContinuousThePathStaysThe() {
        assertTop("the", glide("the"))
    }

    @Test
    fun aContinuousGoodPathAllowsTheRepeatedO() {
        assertTop("good", glide("god"))
    }

    @Test
    fun aContinuousMorningPathMatchesMorning() {
        assertTop("morning", glide("morning"))
    }

    @Test
    fun aContinuousGhanaPathMatchesGhana() {
        assertTop("ghana", glide("ghana"))
    }

    @Test
    fun aContinuousAkwaabaPathMatchesAkwaaba() {
        assertTop("akwaaba", glide("akwaba"))
    }

    @Test
    fun aShortWordSurvivesADensePath() {
        assertTop("to", glide("to"))
    }

    @Test
    fun rankNeverReturnsRawTracedLetters() {
        val samples = glide("hello", seed = 7)
        val ranked = SwipeDecoder.rank(samples, keyList, 100f, words)
        assertTrue(ranked.isNotEmpty())
        assertTrue(ranked.all { it in known })
        val traced = SwipeDecoder.trace(samples, keyList, 100f)
        assertTrue(traced.length > "hello".length)
        assertTrue(traced !in ranked)
    }

    @Test
    fun helloPathWithAPauseOnLBecomesHello() {
        val samples = path(keys.getValue('h'), keys.getValue('e'), linger = keys.getValue('l'), end = keys.getValue('o'))
        assertEquals("hello", SwipeDecoder.trace(samples, keyList, 100f))
    }

    @Test
    fun aShortMoveStaysASingleLetter() {
        val h = keys.getValue('h')
        val samples = listOf(
            SwipeSample(h.x, h.y, 0L),
            SwipeSample(h.x + 10f, h.y, 40L),
        )
        assertEquals("h", SwipeDecoder.trace(samples, keyList, 100f))
    }

    private fun assertTop(expected: String, samples: List<SwipeSample>) {
        val ranked = SwipeDecoder.rank(samples, keyList, 100f, words)
        assertEquals(expected, ranked.firstOrNull())
        assertTrue(ranked.all { it in known })
    }

    /** Straight segments between key centres, with a sample every few pixels and fixed jitter. */
    private fun glide(letters: String, seed: Int = 3): List<SwipeSample> {
        val random = Random(seed.toLong())
        val centres = letters.map { keys.getValue(it) }
        val out = ArrayList<SwipeSample>()
        var time = 0L
        val step = 8f
        for (index in 0 until centres.size - 1) {
            val from = centres[index]
            val to = centres[index + 1]
            val distance = hypot(to.x - from.x, to.y - from.y).coerceAtLeast(1f)
            val count = (distance / step).toInt().coerceAtLeast(6)
            for (sample in 0 until count) {
                val t = sample / count.toFloat()
                val jitter = 7f
                out.add(
                    SwipeSample(
                        from.x + (to.x - from.x) * t + (random.nextFloat() - 0.5f) * jitter,
                        from.y + (to.y - from.y) * t + (random.nextFloat() - 0.5f) * jitter,
                        time,
                    ),
                )
                time += 12L
            }
        }
        val end = centres.last()
        out.add(SwipeSample(end.x, end.y, time))
        return out
    }

    private fun hypot(x: Float, y: Float) = kotlin.math.hypot(x, y)

    private fun path(start: SwipeKey, next: SwipeKey, linger: SwipeKey, end: SwipeKey): List<SwipeSample> {
        val out = ArrayList<SwipeSample>()
        var time = 0L
        fun dwell(key: SwipeKey, ms: Long) {
            var left = ms
            while (left > 0) {
                out.add(SwipeSample(key.x, key.y, time))
                time += 20L
                left -= 20L
            }
        }
        dwell(start, 40)
        dwell(next, 40)
        dwell(linger, 220)
        dwell(end, 40)
        return out
    }

    private fun qwerty(): Map<Char, SwipeKey> {
        val map = HashMap<Char, SwipeKey>()
        fun row(letters: String, y: Float, x0: Float) {
            letters.forEachIndexed { index, ch ->
                map[ch] = SwipeKey(ch, x0 + index * 100f, y)
            }
        }
        row("qwertyuiop", 0f, 0f)
        row("asdfghjkl", 100f, 30f)
        row("zxcvbnm", 200f, 80f)
        return map
    }
}
