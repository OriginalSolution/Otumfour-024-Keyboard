package gh.otumfour.o24.ai

import gh.otumfour.o24.BuildConfig
import gh.otumfour.o24.data.O24Settings
import gh.otumfour.o24.lang.KeyboardLanguage
import gh.otumfour.o24.theme.ThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AkanClientTest {
    private fun settings(url: String = "", key: String = "") = O24Settings(
        theme = ThemeId.OTUMFUO,
        language = KeyboardLanguage.ASANTE,
        enabledLanguages = KeyboardLanguage.entries.toList(),
        autocorrect = true,
        autoCapitalise = true,
        haptic = true,
        keySound = false,
        aiEndpoint = "",
        aiModel = "",
        aiKey = "",
        aiEnabled = true,
        akanUrl = url,
        akanKey = key,
        akanClientId = "otf-test1234",
    )

    @Test
    fun parsesNormalizeWithAmbiguousWords() {
        val body = """{"text":"Me pɛ sɛ mekɔ fie","dialect":"asante","provider":"rules",""" +
            """"changes":[{"from":"p3","to":"pɛ"}],"ambiguous":[{"word":"me","options":["me","mɛ"]}],"warnings":[]}"""
        val fix = AkanClient.parseNormalize(body)
        assertEquals("Me pɛ sɛ mekɔ fie", fix.text)
        assertEquals(listOf(AkanText.Alternative("Mɛ", "Mɛ pɛ sɛ mekɔ fie")), fix.alternatives)
        assertTrue(fix.fromServer)
    }

    @Test
    fun defaultAuthIsThePublicClientKeyInBothHeaders() {
        val headers = AkanClient.headers(settings()).toMap()
        assertTrue(BuildConfig.AKAN_API_KEY.startsWith("otm_pub_"))
        assertEquals(BuildConfig.O24_AI_ANON, BuildConfig.AKAN_API_KEY)
        assertEquals("https://api.otumfour.com/akan-api", BuildConfig.AKAN_API_URL)
        assertEquals("https://api.otumfour.com/o24-ai", BuildConfig.O24_AI_URL)
        assertEquals("https://api.otumfour.com/o24-gif", BuildConfig.O24_GIF_URL)
        assertEquals("Bearer ${BuildConfig.AKAN_API_KEY}", headers["Authorization"])
        assertEquals(BuildConfig.AKAN_API_KEY, headers["apikey"])
        assertEquals("otf-test1234", headers["x-client-id"])
    }

    @Test
    fun overrideKeyGoesInBothHeaders() {
        val headers = AkanClient.headers(settings(key = "sb_publishable_other")).toMap()
        assertEquals("Bearer sb_publishable_other", headers["Authorization"])
        assertEquals("sb_publishable_other", headers["apikey"])
    }

    @Test
    fun readsAmbiguousWordsFromTokens() {
        val body = """{"text":"Me pa wo kyɛw, wo ho te sɛn?","tokens":[""" +
            """{"start":0,"end":2,"original":"Me","suggestions":["me","mɛ"],"confidence":0.4},""" +
            """{"start":18,"end":20,"original":"ho","suggestions":["ho","hɔ"],"confidence":0.4}]}"""
        val fix = AkanClient.parseNormalize(body)
        assertEquals(listOf("Mɛ", "hɔ"), fix.alternatives.map { it.word })
        assertEquals("Me pa wo kyɛw, wo ho te sɛn?", fix.text)
    }

    @Test
    fun baseUrlFromSettingsWinsOverBuildDefault() {
        assertEquals("http://example.test:9000", AkanClient.resolveBaseUrl(settings(url = "http://example.test:9000/")))
        assertEquals(BuildConfig.AKAN_API_URL.trimEnd('/'), AkanClient.resolveBaseUrl(settings()))
    }

    @Test
    fun unreachableServerReturnsNullForOfflineFallback() {
        assertNull(AkanClient(settings(url = "http://127.0.0.1:1")).normalize("m3p3", "asante"))
    }
}
