package gh.otumfour.o24.billing

import gh.otumfour.o24.theme.ThemeId

/**
 * Otumfour Plus rules with no Android or Play types, so they can be unit tested.
 * Prices always come from Google Play. Nothing here holds a price.
 */
object PlusCatalog {
    const val PRODUCT_ID = "otumfour_plus"
    const val BASE_MONTHLY = "monthly"
    const val BASE_YEARLY = "yearly"
    const val FREE_AI_PER_DAY = 5

    /** Free forever: the everyday looks and both jerseys. The rest come with Plus. */
    val FREE_THEMES: Set<ThemeId> = setOf(
        ThemeId.NIGHT,
        ThemeId.DAY,
        ThemeId.OTUMFUO,
        ThemeId.GOLD_REGALIA,
        ThemeId.KENTE,
        ThemeId.ADINKRA,
        ThemeId.ASANTE_FLAG,
        ThemeId.KOTOKO,
        ThemeId.ASANTEMAN_JERSEY,
    )

    const val PREMIUM_STICKER_PACK = "Adinkra"

    fun isPremium(theme: ThemeId): Boolean = theme !in FREE_THEMES

    fun manageUrl(packageName: String): String =
        "https://play.google.com/store/account/subscriptions?sku=$PRODUCT_ID&package=$packageName"
}

/** Who may use a theme right now. A premium theme picked before Plus existed stays usable. */
object PlusGate {
    fun canUse(theme: ThemeId, plus: Boolean, grandfathered: ThemeId?): Boolean =
        plus || !PlusCatalog.isPremium(theme) || theme == grandfathered

    fun effectiveTheme(stored: ThemeId, plus: Boolean, grandfathered: ThemeId?): ThemeId =
        if (canUse(stored, plus, grandfathered)) stored else ThemeId.OTUMFUO

    fun stickerPackOpen(pack: String, plus: Boolean): Boolean =
        plus || pack != PlusCatalog.PREMIUM_STICKER_PACK
}

data class PricingPhase(
    val formattedPrice: String,
    val priceMicros: Long,
    /** ISO 8601, for example P1M, P1Y, P7D. */
    val billingPeriod: String,
    val cycles: Int,
)

data class PlanOffer(
    val basePlanId: String,
    val offerId: String?,
    val offerToken: String,
    val phases: List<PricingPhase>,
) {
    val hasFreeTrial: Boolean get() = phases.size > 1 && phases.first().priceMicros == 0L
    val recurring: PricingPhase? get() = phases.lastOrNull()
    val trialPeriod: String? get() = phases.firstOrNull()?.takeIf { hasFreeTrial }?.billingPeriod
}

data class PlanChoice(val basePlanId: String, val offer: PlanOffer)

object PlanPicker {
    /**
     * One offer per base plan: a free-trial offer when Play lists one (Play only returns
     * offers the user is eligible for), otherwise the plain base plan. Monthly comes first.
     */
    fun pick(offers: List<PlanOffer>): List<PlanChoice> {
        val order = listOf(PlusCatalog.BASE_MONTHLY, PlusCatalog.BASE_YEARLY)
        return offers.groupBy { it.basePlanId }
            .mapNotNull { (base, list) ->
                val best = list.firstOrNull { it.hasFreeTrial } ?: list.firstOrNull { it.offerId == null } ?: list.first()
                if (best.recurring == null) null else PlanChoice(base, best)
            }
            .sortedBy { order.indexOf(it.basePlanId).let { i -> if (i < 0) 99 else i } }
    }

    fun periodLabel(period: String): String = when (period.uppercase()) {
        "P1W" -> "week"
        "P1M" -> "month"
        "P3M" -> "3 months"
        "P6M" -> "6 months"
        "P1Y" -> "year"
        else -> period
    }

    fun trialLabel(period: String): String {
        val match = Regex("P(\\d+)([DWMY])").matchEntire(period.uppercase()) ?: return "Free trial"
        val n = match.groupValues[1].toInt()
        val unit = when (match.groupValues[2]) {
            "D" -> "day"
            "W" -> "week"
            "M" -> "month"
            else -> "year"
        }
        return "$n-$unit free trial"
    }
}

enum class PurchaseKind { ACTIVE, PENDING, NONE }

/** Play's view of one purchase, trimmed to what the rules need. */
data class PurchaseSnapshot(
    val products: List<String>,
    /** Purchase.PurchaseState: 1 purchased, 2 pending, 0 unspecified. */
    val state: Int,
    val acknowledged: Boolean,
    val token: String,
)

object PurchaseRules {
    const val PURCHASED = 1
    const val PENDING = 2

    fun classify(purchases: List<PurchaseSnapshot>): PurchaseKind {
        val ours = purchases.filter { PlusCatalog.PRODUCT_ID in it.products }
        return when {
            ours.any { it.state == PURCHASED } -> PurchaseKind.ACTIVE
            ours.any { it.state == PENDING } -> PurchaseKind.PENDING
            else -> PurchaseKind.NONE
        }
    }

    fun active(purchases: List<PurchaseSnapshot>): PurchaseSnapshot? =
        purchases.firstOrNull { PlusCatalog.PRODUCT_ID in it.products && it.state == PURCHASED }

    /** Only a completed, unacknowledged purchase gets acknowledged. Pending ones must wait. */
    fun needsAcknowledge(p: PurchaseSnapshot): Boolean = p.state == PURCHASED && !p.acknowledged
}

/**
 * What the app remembers between Play checks, so Plus keeps working offline.
 * [checkedAt] is the last time Play confirmed the purchase.
 */
data class PlusCache(
    val active: Boolean = false,
    val pending: Boolean = false,
    val checkedAt: Long = 0L,
    val purchaseToken: String = "",
    val serverToken: String = "",
    val serverTokenExp: Long = 0L,
) {
    /** Trust a cached Plus for [OFFLINE_GRACE_MS] after the last good check, then ask Play again. */
    fun entitled(now: Long): Boolean = active && now - checkedAt in 0..OFFLINE_GRACE_MS

    fun serverTokenValid(now: Long): Boolean = serverToken.isNotBlank() && serverTokenExp - now > 60_000

    fun needsServerToken(now: Long): Boolean =
        entitled(now) && purchaseToken.isNotBlank() && serverTokenExp - now < REFRESH_BEFORE_MS

    companion object {
        const val OFFLINE_GRACE_MS = 3L * 24 * 3_600_000
        const val REFRESH_BEFORE_MS = 60L * 60_000
    }
}

/** Free AI uses left today, as the server last reported. */
data class AiAllowance(val plan: String, val limit: Int, val remaining: Int, val day: String) {
    fun remainingOn(today: String): Int? = if (day == today) remaining else null

    companion object {
        fun fromHeaders(plan: String?, limit: String?, remaining: String?, today: String): AiAllowance? {
            val l = limit?.trim()?.toIntOrNull() ?: return null
            val r = remaining?.trim()?.toIntOrNull() ?: return null
            return AiAllowance(plan?.trim().takeUnless { it.isNullOrBlank() } ?: "free", l, r.coerceIn(0, l), today)
        }
    }
}
