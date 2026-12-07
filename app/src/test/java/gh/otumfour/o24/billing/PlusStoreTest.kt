package gh.otumfour.o24.billing

import org.robolectric.RuntimeEnvironment
import gh.otumfour.o24.theme.ThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PlusStoreTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun grandfathersOnlyThePremiumThemeInUseAtUpdate() {
        val store = PlusStore(context)
        assertEquals(ThemeId.SIKA_DWA, store.grandfatheredTheme("sika_dwa"))
        // Recorded once: a later pick does not move it.
        assertEquals(ThemeId.SIKA_DWA, store.grandfatheredTheme("royal_crest"))
    }

    @Test
    fun freeThemeAtUpdateGrandfathersNothing() {
        assertNull(PlusStore(context).grandfatheredTheme("otumfuo"))
    }

    @Test
    fun cacheAndAllowanceRoundTrip() {
        val store = PlusStore(context)
        assertFalse(store.isPlus())
        assertEquals(PlusCatalog.FREE_AI_PER_DAY, store.freeUsesLeft())
        store.saveAllowance(AiAllowance("free", 5, 1, PlusStore.today()))
        assertEquals(1, store.freeUsesLeft())
        store.saveAllowance(AiAllowance("free", 5, 0, "2000-01-01"))
        assertEquals(PlusCatalog.FREE_AI_PER_DAY, store.freeUsesLeft())
        val now = System.currentTimeMillis()
        store.save(PlusCache(active = true, checkedAt = now, purchaseToken = "p", serverToken = "s", serverTokenExp = now + 3_600_000))
        assertTrue(store.isPlus())
        assertEquals("s", store.serverToken())
        store.save(PlusCache(active = true, checkedAt = now, purchaseToken = "p", serverToken = "s", serverTokenExp = now + 1_000))
        assertEquals("", store.serverToken())
    }
}
