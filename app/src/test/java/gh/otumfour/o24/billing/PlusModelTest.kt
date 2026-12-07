package gh.otumfour.o24.billing

import gh.otumfour.o24.theme.ThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlusModelTest {
    private fun phase(price: String, micros: Long, period: String, cycles: Int = 0) = PricingPhase(price, micros, period, cycles)

    @Test
    fun freeThemesStayOpenAndPremiumNeedsPlus() {
        assertTrue(PlusGate.canUse(ThemeId.OTUMFUO, plus = false, grandfathered = null))
        assertTrue(PlusGate.canUse(ThemeId.KOTOKO, plus = false, grandfathered = null))
        assertFalse(PlusGate.canUse(ThemeId.SIKA_DWA, plus = false, grandfathered = null))
        assertTrue(PlusGate.canUse(ThemeId.SIKA_DWA, plus = true, grandfathered = null))
        assertEquals(ThemeId.OTUMFUO, PlusGate.effectiveTheme(ThemeId.YAA_PHOTO, plus = false, grandfathered = null))
        assertEquals(ThemeId.KENTE, PlusGate.effectiveTheme(ThemeId.KENTE, plus = false, grandfathered = null))
    }

    @Test
    fun aThemeChosenBeforePlusKeepsWorking() {
        assertEquals(ThemeId.ROYAL_CREST, PlusGate.effectiveTheme(ThemeId.ROYAL_CREST, plus = false, grandfathered = ThemeId.ROYAL_CREST))
        assertFalse(PlusGate.canUse(ThemeId.SIKA_DWA, plus = false, grandfathered = ThemeId.ROYAL_CREST))
    }

    @Test
    fun adinkraPackNeedsPlusKenteDoesNot() {
        assertFalse(PlusGate.stickerPackOpen("Adinkra", plus = false))
        assertTrue(PlusGate.stickerPackOpen("Adinkra", plus = true))
        assertTrue(PlusGate.stickerPackOpen("Kente", plus = false))
    }

    @Test
    fun pickerPrefersTrialAndOrdersMonthlyFirst() {
        val yearlyBase = PlanOffer("yearly", null, "t-y", listOf(phase("GH₵65.00", 65_000_000, "P1Y")))
        val yearlyTrial = PlanOffer("yearly", "yearly-trial-7d", "t-yt", listOf(phase("Free", 0, "P7D", 1), phase("GH₵65.00", 65_000_000, "P1Y")))
        val monthly = PlanOffer("monthly", null, "t-m", listOf(phase("GH₵12.00", 12_000_000, "P1M")))
        val picked = PlanPicker.pick(listOf(yearlyBase, yearlyTrial, monthly))
        assertEquals(listOf("monthly", "yearly"), picked.map { it.basePlanId })
        assertEquals("t-yt", picked[1].offer.offerToken)
        assertTrue(picked[1].offer.hasFreeTrial)
        assertEquals("GH₵65.00", picked[1].offer.recurring!!.formattedPrice)
        assertEquals("P7D", picked[1].offer.trialPeriod)
        assertFalse(picked[0].offer.hasFreeTrial)
        assertNull(picked[0].offer.trialPeriod)
    }

    @Test
    fun pickerFallsBackToBasePlanWhenNotEligibleForTrial() {
        val yearlyBase = PlanOffer("yearly", null, "t-y", listOf(phase("$8.99", 8_990_000, "P1Y")))
        assertEquals("t-y", PlanPicker.pick(listOf(yearlyBase)).single().offer.offerToken)
        assertTrue(PlanPicker.pick(emptyList()).isEmpty())
    }

    @Test
    fun labels() {
        assertEquals("month", PlanPicker.periodLabel("P1M"))
        assertEquals("year", PlanPicker.periodLabel("P1Y"))
        assertEquals("7-day free trial", PlanPicker.trialLabel("P7D"))
        assertEquals("1-month free trial", PlanPicker.trialLabel("P1M"))
    }

    @Test
    fun purchaseStates() {
        val done = PurchaseSnapshot(listOf("otumfour_plus"), PurchaseRules.PURCHASED, acknowledged = false, token = "a")
        val pending = PurchaseSnapshot(listOf("otumfour_plus"), PurchaseRules.PENDING, acknowledged = false, token = "b")
        val other = PurchaseSnapshot(listOf("something_else"), PurchaseRules.PURCHASED, acknowledged = true, token = "c")
        assertEquals(PurchaseKind.ACTIVE, PurchaseRules.classify(listOf(pending, done)))
        assertEquals(PurchaseKind.PENDING, PurchaseRules.classify(listOf(pending, other)))
        assertEquals(PurchaseKind.NONE, PurchaseRules.classify(listOf(other)))
        assertEquals(PurchaseKind.NONE, PurchaseRules.classify(emptyList()))
        assertTrue(PurchaseRules.needsAcknowledge(done))
        assertFalse(PurchaseRules.needsAcknowledge(pending))
        assertFalse(PurchaseRules.needsAcknowledge(done.copy(acknowledged = true)))
        assertEquals("a", PurchaseRules.active(listOf(pending, done))!!.token)
    }

    @Test
    fun offlineCacheTrustsPlusForThreeDays() {
        val t = 1_800_000_000_000L
        val cache = PlusCache(active = true, checkedAt = t, purchaseToken = "p")
        assertTrue(cache.entitled(t + 2 * 86_400_000L))
        assertFalse(cache.entitled(t + 4 * 86_400_000L))
        assertFalse(PlusCache(active = false, checkedAt = t).entitled(t))
        assertTrue(cache.needsServerToken(t))
        val fresh = cache.copy(serverToken = "s", serverTokenExp = t + 6 * 3_600_000L)
        assertFalse(fresh.needsServerToken(t))
        assertTrue(fresh.serverTokenValid(t))
        assertTrue(fresh.needsServerToken(t + 5 * 3_600_000L + 1))
        assertFalse(fresh.serverTokenValid(t + 6 * 3_600_000L))
    }

    @Test
    fun allowanceFromServerHeaders() {
        val a = AiAllowance.fromHeaders("free", "5", "2", "2026-12-07")!!
        assertEquals(2, a.remainingOn("2026-12-07"))
        assertNull(a.remainingOn("2026-12-08"))
        assertNull(AiAllowance.fromHeaders(null, null, "2", "d"))
        assertEquals(0, AiAllowance.fromHeaders(null, "5", "-3", "d")!!.remaining)
        assertEquals("free", AiAllowance.fromHeaders(null, "5", "1", "d")!!.plan)
    }

    @Test
    fun manageLinkPointsAtThisSubscription() {
        assertEquals(
            "https://play.google.com/store/account/subscriptions?sku=otumfour_plus&package=gh.otumfour.o24",
            PlusCatalog.manageUrl("gh.otumfour.o24"),
        )
    }

    @Test
    fun verifyReplies() {
        val ok = PlusServer.parseVerify(200, """{"plus":true,"token":"abc.def","expiresAt":1800000000000,"plan":"monthly"}""")
        assertEquals(PlusServer.Verify.Plus("abc.def", 1_800_000_000_000L), ok)
        assertEquals(PlusServer.Verify.NotActive, PlusServer.parseVerify(200, """{"plus":false,"code":"not_active"}"""))
        assertEquals(PlusServer.Verify.Unavailable("verify_unavailable"), PlusServer.parseVerify(503, """{"plus":false,"code":"verify_unavailable"}"""))
        assertEquals(PlusServer.Verify.Unavailable("http_502"), PlusServer.parseVerify(502, ""))
    }

    @Test
    fun headersCarryInstallIdAndPlusTokenOnlyWhenSet() {
        val plain = PlusServer.headers("otf-abc123").toMap()
        assertEquals("otf-abc123", plain["x-client-id"])
        assertFalse(plain.containsKey("x-otumfour-plus"))
        assertEquals(plain["apikey"], plain["Authorization"]!!.removePrefix("Bearer "))
        assertEquals("tok", PlusServer.headers("otf-abc123", "tok").toMap()["x-otumfour-plus"])
        assertFalse(PlusServer.headers("bad id!").toMap().containsKey("x-client-id"))
    }
}
