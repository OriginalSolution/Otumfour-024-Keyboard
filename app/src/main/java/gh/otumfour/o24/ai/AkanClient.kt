package gh.otumfour.o24.ai

import gh.otumfour.o24.BuildConfig
import gh.otumfour.o24.data.O24Settings
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Client for the Akan API: /v1/normalize (ɛ/ɔ restore) and /v1/translate (English and Twi).
 *
 * Auth follows [AiClient]'s proxy: `Authorization: Bearer` and `apikey` carry the public
 * Supabase anon key, so a deployment next to o24-ai works with no extra secret. When the user
 * enters an Akan API key in settings, that key goes in `Authorization` instead.
 * The base URL comes from settings, or BuildConfig.AKAN_API_URL (debug: the emulator host).
 */
class AkanClient(private val settings: O24Settings) {
    val baseUrl: String get() = resolveBaseUrl(settings)

    /** Returns null when the request failed. Callers fall back to [AkanText.offline]. */
    fun normalize(text: String, dialect: String): AkanText.Fix? {
        if (baseUrl.isBlank() || text.isBlank()) return null
        return try {
            val body = post("/v1/normalize", JSONObject().put("text", text).put("dialect", dialect), NORMALIZE_TIMEOUT)
                ?: return null
            parseNormalize(body)
        } catch (_: Exception) {
            null
        }
    }

    fun translate(text: String, source: String, target: String, dialect: String): AiResult {
        val limited = AiClient.limit(text) ?: return AiResult.Unavailable("Shorten that to ${AiClient.MAX_CHARS} characters or fewer.")
        if (baseUrl.isBlank()) return AiResult.Unavailable("Add the Akan API address in Otumfour settings, AI page.")
        return try {
            val payload = JSONObject()
                .put("text", limited)
                .put("source", source)
                .put("target", target)
                .put("dialect", dialect)
            val body = post("/v1/translate", payload, TRANSLATE_TIMEOUT)
                ?: return AiResult.Unavailable("The Akan API could not translate that.")
            val out = JSONObject(body).optString("text").trim()
            if (out.isEmpty()) AiResult.Unavailable("The Akan API returned an empty reply.") else AiResult.Ok(out)
        } catch (_: Exception) {
            AiResult.Unavailable("Could not reach the Akan API. Check your connection.")
        }
    }

    private fun post(path: String, payload: JSONObject, timeout: Int): String? {
        val connection = URL(endpoint(baseUrl, path)).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            headers(settings).forEach { (name, value) -> connection.setRequestProperty(name, value) }
            connection.doOutput = true
            connection.connectTimeout = timeout
            connection.readTimeout = timeout
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code !in 200..299) return null
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val NORMALIZE_TIMEOUT = 4_000
        const val TRANSLATE_TIMEOUT = 20_000
        val DIALECTS = listOf("asante", "akuapem", "fante")

        fun resolveBaseUrl(settings: O24Settings): String =
            settings.akanUrl.trim().ifBlank { BuildConfig.AKAN_API_URL }.trim().trimEnd('/')

        fun endpoint(base: String, path: String): String = base.trim().trimEnd('/') + path

        /** Anon key by default, the user's Akan API key when one is set. Never logged. */
        fun headers(settings: O24Settings): List<Pair<String, String>> {
            val anon = BuildConfig.O24_AI_ANON
            val bearer = settings.akanKey.trim().ifBlank { anon }
            return listOf(
                "Authorization" to "Bearer $bearer",
                "apikey" to anon,
                "Content-Type" to "application/json",
            )
        }

        fun dialectLabel(dialect: String): String = when (dialect) {
            "akuapem" -> "Akuapem"
            "fante" -> "Fante"
            else -> "Asante"
        }

        fun parseNormalize(body: String): AkanText.Fix {
            val json = JSONObject(body)
            val text = json.getString("text")
            val ambiguous = LinkedHashMap<String, List<String>>()
            val list = json.optJSONArray("ambiguous")
            if (list != null) {
                for (i in 0 until list.length()) {
                    val entry = list.optJSONObject(i) ?: continue
                    val word = entry.optString("word")
                    val options = entry.optJSONArray("options") ?: continue
                    val values = (0 until options.length()).map { options.optString(it) }.filter { it.isNotBlank() }
                    // The API reports the folded word. Find it as written in the phrase.
                    val written = Regex("[\\p{L}\\p{M}0-9']+").findAll(text)
                        .map { it.value }
                        .firstOrNull { it.equals(word, ignoreCase = true) } ?: continue
                    if (values.size > 1) ambiguous.putIfAbsent(written, values)
                }
            }
            return AkanText.Fix(text, AkanText.alternativesFor(text, ambiguous), fromServer = true)
        }
    }
}
