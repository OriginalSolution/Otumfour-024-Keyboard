package gh.otumfour.o24.billing

import gh.otumfour.o24.BuildConfig
import gh.otumfour.o24.ai.AiClient
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Talks to api.otumfour.com for Plus: swaps a Play purchase token for a short-lived Plus token. */
object PlusServer {
    sealed class Verify {
        data class Plus(val token: String, val expiresAt: Long) : Verify()
        /** Play says the purchase is not active (expired, refunded, wrong product). */
        object NotActive : Verify()
        /** The server can't check yet (no service account) or is unreachable. Free quota applies. */
        data class Unavailable(val code: String) : Verify()
    }

    fun headers(clientId: String, plusToken: String = ""): List<Pair<String, String>> {
        val key = BuildConfig.O24_AI_ANON
        val out = mutableListOf("Authorization" to "Bearer $key", "apikey" to key, "Content-Type" to "application/json")
        if (clientId.matches(Regex("[A-Za-z0-9_-]{4,64}"))) out += "x-client-id" to clientId
        if (plusToken.isNotBlank()) out += "x-otumfour-plus" to plusToken
        return out
    }

    fun verify(clientId: String, purchaseToken: String): Verify = try {
        val c = URL(BuildConfig.OTUMFOUR_API_BASE + "/plus/verify").openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            headers(clientId).forEach { (k, v) -> c.setRequestProperty(k, v) }
            c.doOutput = true
            c.connectTimeout = 12_000
            c.readTimeout = 20_000
            val body = JSONObject().put("purchaseToken", purchaseToken).put("productId", PlusCatalog.PRODUCT_ID).toString()
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            parseVerify(code, text)
        } finally {
            c.disconnect()
        }
    } catch (_: Exception) {
        Verify.Unavailable("offline")
    }

    fun parseVerify(code: Int, body: String): Verify {
        val plus = body.contains("\"plus\":true") || body.contains("\"plus\": true")
        val token = AiClient.jsonStringField(body, "token")
        val exp = Regex("\"expiresAt\"\\s*:\\s*(\\d+)").find(body)?.groupValues?.get(1)?.toLongOrNull()
        if (code in 200..299 && plus && !token.isNullOrBlank() && exp != null) return Verify.Plus(token, exp)
        if (code in 200..299) return Verify.NotActive
        return Verify.Unavailable(AiClient.jsonStringField(body, "code") ?: "http_$code")
    }
}
