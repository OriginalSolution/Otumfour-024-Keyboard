package gh.otumfour.o24.data

import android.content.Context
import org.json.JSONArray

/** One-tap phrases kept on this phone. Nothing here is uploaded. */
class PhrasesStore(context: Context) {
    private val prefs = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun all(): List<String> {
        val raw = prefs.getString(KEY, null) ?: return PhraseBook.defaults
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return PhraseBook.defaults
        val saved = (0 until array.length()).map { array.optString(it) }.filter { it.isNotBlank() }
        return saved.ifEmpty { PhraseBook.defaults }
    }

    fun save(phrases: List<String>) {
        val array = JSONArray()
        phrases.map { it.trim() }.filter { it.isNotEmpty() }.forEach { array.put(it) }
        prefs.edit().putString(KEY, array.toString()).commit()
    }

    companion object {
        private const val NAME = "o24_phrases"
        private const val KEY = "phrases"
    }
}

object PhraseBook {
    val defaults: List<String> = listOf(
        "Akwaaba",
        "Me ho yɛ",
        "Medaase",
        "Ɛte sɛn?",
        "Yɛbɛhyia bio",
        "Nyame nhyira wo",
    )
}
