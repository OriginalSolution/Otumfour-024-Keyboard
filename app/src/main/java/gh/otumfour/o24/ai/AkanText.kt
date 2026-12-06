package gh.otumfour.o24.ai

/**
 * Small on-device ɛ/ɔ fixer used when the Akan API cannot be reached.
 * It mirrors the API's deterministic rules: `3` becomes ɛ, and `c` in a vowel slot becomes ɔ.
 * Words that change meaning with ɛ/ɔ are offered as alternatives, never replaced.
 */
object AkanText {
    data class Fix(
        /** The whole phrase with ɛ/ɔ restored. Equal to the input when nothing changed. */
        val text: String,
        /** Full phrases that swap one ambiguous word, for example me to mɛ. */
        val alternatives: List<Alternative>,
        val fromServer: Boolean,
    ) {
        fun changed(original: String): Boolean = text != original
    }

    data class Alternative(val word: String, val phrase: String)

    /** Words whose ɛ/ɔ form is a different word. Offered, never forced. */
    val AMBIGUOUS: Map<String, List<String>> = mapOf(
        "me" to listOf("me", "mɛ"),
        "se" to listOf("se", "sɛ"),
    )

    private val C_EXCEPTIONS = setOf(
        "abc", "arc", "bloc", "c", "disc", "doc", "etc", "mac", "music", "pc", "pic", "sync", "talc", "zinc",
        "clinic", "public", "basic", "magic", "topic", "picnic", "traffic", "garlic", "plastic", "panic",
    )

    private val WORD = Regex("[\\p{L}\\p{M}0-9']+")

    /** True when text looks like ASCII-typed Twi, for keyboards set to English. */
    fun looksLikeAsciiTwi(text: String): Boolean =
        Regex("(?i)[a-zɛɔ]3|3[a-zɛɔ]").containsMatchIn(text)

    fun offline(text: String): Fix {
        val fixed = WORD.replace(text) { match -> fixWord(match.value) }
        return Fix(fixed, alternativesFor(fixed, ambiguousIn(fixed)), fromServer = false)
    }

    fun fixWord(word: String): String {
        if (word.all { it.isDigit() }) return word
        val upper = word.any { it.isLetter() } && word.filter { it.isLetter() }.all { it.isUpperCase() }
        val mapped = word.map { ch ->
            when (ch) {
                '3' -> if (upper) 'Ɛ' else 'ɛ'
                else -> ch
            }
        }.joinToString("")
        return mapVowelC(mapped)
    }

    private fun mapVowelC(word: String): String {
        val lower = word.lowercase()
        if (lower in C_EXCEPTIONS || Regex("(?i)ch|ck|sc|xc").containsMatchIn(word)) return word
        if (word.none { it == 'c' || it == 'C' }) return word
        val chars = word.toCharArray()
        for (i in chars.indices) {
            val ch = chars[i]
            if (ch != 'c' && ch != 'C') continue
            val next = chars.getOrNull(i + 1)
            if (next != null && "aeiouɛɔhkyAEIOUƐƆHKY".indexOf(next) >= 0) continue
            // A lone `c` with no other letters is not Twi.
            if (chars.count { it.isLetter() } < 2) continue
            chars[i] = if (ch == 'C') 'Ɔ' else 'ɔ'
        }
        return String(chars)
    }

    /** Ambiguous words that are still in their plain form, mapped to their options. */
    fun ambiguousIn(text: String): Map<String, List<String>> {
        val found = LinkedHashMap<String, List<String>>()
        WORD.findAll(text).forEach { match ->
            val options = AMBIGUOUS[match.value.lowercase()] ?: return@forEach
            found.putIfAbsent(match.value, options)
        }
        return found
    }

    /** One alternative per ambiguous word: the phrase with that word swapped to its other form. */
    fun alternativesFor(phrase: String, ambiguous: Map<String, List<String>>, limit: Int = 2): List<Alternative> {
        val out = ArrayList<Alternative>()
        for ((word, options) in ambiguous) {
            for (option in options) {
                if (option.equals(word, ignoreCase = true)) continue
                val written = matchCase(word, option)
                val swapped = replaceFirstWord(phrase, word, written) ?: continue
                if (swapped == phrase) continue
                out += Alternative(written, swapped)
                if (out.size >= limit) return out
            }
        }
        return out
    }

    fun replaceFirstWord(phrase: String, word: String, replacement: String): String? {
        val match = WORD.findAll(phrase).firstOrNull { it.value.equals(word, ignoreCase = true) } ?: return null
        return phrase.substring(0, match.range.first) + replacement + phrase.substring(match.range.last + 1)
    }

    fun matchCase(typed: String, suggestion: String): String {
        val letters = typed.filter { it.isLetter() }
        if (letters.length > 1 && letters.all { it.isUpperCase() }) return suggestion.uppercase()
        val first = typed.firstOrNull { it.isLetter() }
        if (first != null && first.isUpperCase()) return suggestion.replaceFirstChar { it.titlecase() }
        return suggestion
    }

    /**
     * The tail of the current line that normalize should look at, starting on a word boundary.
     * Returns "" when there is nothing worth checking.
     */
    fun phraseBeforeCursor(before: String, maxChars: Int = 120): String {
        val line = before.substring(before.lastIndexOf('\n') + 1)
        if (line.length <= maxChars) return if (line.isBlank()) "" else line
        val tail = line.takeLast(maxChars)
        val cut = tail.indexOf(' ')
        val trimmed = if (cut in 0 until tail.length - 1) tail.substring(cut + 1) else tail
        return if (trimmed.isBlank()) "" else trimmed
    }
}
