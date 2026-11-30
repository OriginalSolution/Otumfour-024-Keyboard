package gh.otumfour.o24.suggest

import gh.otumfour.o24.lang.KeyboardLanguage

/**
 * Glide reads every enabled list that can supply the word.
 * English plus any Twi or Fante list are combined, so akwaaba and medaase
 * stay available while English is also on, and hello stays available in Twi.
 */
object GlideWords {
    private val akan = setOf(
        KeyboardLanguage.ASANTE,
        KeyboardLanguage.AKUAPEM,
        KeyboardLanguage.FANTE,
    )

    fun sources(active: KeyboardLanguage, enabled: List<KeyboardLanguage>): List<KeyboardLanguage> {
        val on = enabled.ifEmpty { listOf(KeyboardLanguage.ENGLISH) }
        val chosen = LinkedHashSet<KeyboardLanguage>()
        chosen.add(active)
        val englishOn = KeyboardLanguage.ENGLISH in on || active == KeyboardLanguage.ENGLISH
        val akanOn = on.any { it in akan } || active in akan
        if (englishOn && akanOn) {
            chosen.add(KeyboardLanguage.ENGLISH)
            on.filter { it in akan }.forEach { chosen.add(it) }
        }
        return chosen.toList()
    }
}
