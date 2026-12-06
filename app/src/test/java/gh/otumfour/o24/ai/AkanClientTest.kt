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
    fun defaultAuthIsTheAnonKey() {
        val headers = AkanClient.headers(settings()).toMap()
        assertEquals("Bearer ${BuildConfig.O24_AI_ANON}", headers["Authorization"])
        assertEquals(BuildConfig.O24_AI_ANON, headers["apikey"])
    }

    @Test
    fun overrideKeyGoesInAuthorization() {
        val headers = AkanClient.headers(settings(key = "akan_live_test")).toMap()
        assertEquals("Bearer akan_live_test", headers["Authorization"])
        assertEquals(BuildConfig.O24_AI_ANON, headers["apikey"])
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
