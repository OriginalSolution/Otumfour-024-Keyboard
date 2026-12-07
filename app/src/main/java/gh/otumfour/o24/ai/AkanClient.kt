package gh.otumfour.o24.ai

import gh.otumfour.o24.BuildConfig
import gh.otumfour.o24.data.O24Settings
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Client for the Akan API: /v1/normalize (ɛ/ɔ restore) and /v1/translate (English and Twi).
 *
 * Auth: `Authorization: Bearer` and `apikey` both carry the project's public publishable key
 * (BuildConfig.AKAN_API_KEY), or the key entered in settings. Never mix it with the legacy anon JWT:
 * the gateway rejects conflicting keys. `x-client-id` is a random per-install id.
 * The base URL comes from settings, or BuildConfig.AKAN_API_URL.
 */
class AkanClient(
    private val settings: O24Settings,
    private val plusToken: String = "",
    private val onAllowance: (gh.otumfour.o24.billing.AiAllowance) -> Unit = {},
) {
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
            val reply = postFull("/v1/translate", payload, TRANSLATE_TIMEOUT)
            if (AiClient.isFreeQuota(reply.first, reply.second)) {
                return AiResult.Unavailable(AiClient.FREE_QUOTA_MESSAGE, upsell = true)
            }
            val body = reply.second.takeIf { reply.first in 200..299 }
                ?: return AiResult.Unavailable("The Akan API could not translate that.")
            val out = JSONObject(body).optString("text").trim()
            if (out.isEmpty()) AiResult.Unavailable("The Akan API returned an empty reply.") else AiResult.Ok(out)
        } catch (_: Exception) {
            AiResult.Unavailable("Could not reach the Akan API. Check your connection.")
        }
    }

    private fun post(path: String, payload: JSONObject, timeout: Int): String? =
        postFull(path, payload, timeout).let { (code, body) -> body.takeIf { code in 200..299 } }

    private fun postFull(path: String, payload: JSONObject, timeout: Int): Pair<Int, String> {
        val connection = URL(endpoint(baseUrl, path)).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            headers(settings).forEach { (name, value) -> connection.setRequestProperty(name, value) }
            // The Plus token only goes to Otumfour's own server, never to a custom address.
            if (plusToken.isNotBlank() && settings.akanUrl.isBlank()) connection.setRequestProperty("x-otumfour-plus", plusToken)
            connection.doOutput = true
            connection.connectTimeout = timeout
            connection.readTimeout = timeout
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (path.endsWith("/translate")) AiClient.reportAllowance(connection, onAllowance)
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            return code to (stream?.bufferedReader()?.use { it.readText() }.orEmpty())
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

        /** Publishable key by default, the key from settings when one is set. Never logged. */
        fun headers(settings: O24Settings): List<Pair<String, String>> {
            val key = settings.akanKey.trim().ifBlank { BuildConfig.AKAN_API_KEY }
            val out = mutableListOf(
                "Authorization" to "Bearer $key",
                "apikey" to key,
                "Content-Type" to "application/json",
            )
            val clientId = settings.akanClientId
            if (clientId.matches(Regex("[A-Za-z0-9_-]{4,64}"))) out += "x-client-id" to clientId
            return out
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
            // Newer responses also carry tokens with offsets. Use them when `ambiguous` is missing.
            val tokens = json.optJSONArray("tokens")
            if (list == null && tokens != null) {
                for (i in 0 until tokens.length()) {
                    val token = tokens.optJSONObject(i) ?: continue
                    val start = token.optInt("start", -1)
                    val end = token.optInt("end", -1)
                    val options = token.optJSONArray("suggestions") ?: continue
                    val values = (0 until options.length()).map { options.optString(it) }.filter { it.isNotBlank() }
                    if (values.size < 2 || start < 0 || end > text.length || start >= end) continue
                    ambiguous.putIfAbsent(text.substring(start, end), values)
                }
            }
            return AkanText.Fix(text, AkanText.alternativesFor(text, ambiguous), fromServer = true)
        }
    }
}
