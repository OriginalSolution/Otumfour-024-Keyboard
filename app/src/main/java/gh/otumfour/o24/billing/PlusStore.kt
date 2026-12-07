package gh.otumfour.o24.billing

import android.content.Context
import gh.otumfour.o24.theme.ThemeId
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Local Plus state: the cached purchase, the server's short-lived token, and today's AI allowance. */
class PlusStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun cache(): PlusCache = PlusCache(
        active = prefs.getBoolean(K_ACTIVE, false),
        pending = prefs.getBoolean(K_PENDING, false),
        checkedAt = prefs.getLong(K_CHECKED, 0L),
        purchaseToken = prefs.getString(K_PURCHASE, "").orEmpty(),
        serverToken = prefs.getString(K_SERVER, "").orEmpty(),
        serverTokenExp = prefs.getLong(K_SERVER_EXP, 0L),
    )

    fun save(cache: PlusCache) {
        prefs.edit()
            .putBoolean(K_ACTIVE, cache.active)
            .putBoolean(K_PENDING, cache.pending)
            .putLong(K_CHECKED, cache.checkedAt)
            .putString(K_PURCHASE, cache.purchaseToken)
            .putString(K_SERVER, cache.serverToken)
            .putLong(K_SERVER_EXP, cache.serverTokenExp)
            .apply()
    }

    fun update(block: (PlusCache) -> PlusCache) = save(block(cache()))

    fun isPlus(now: Long = System.currentTimeMillis()): Boolean = cache().entitled(now)

    /** The server token to send as x-otumfour-plus, or blank. */
    fun serverToken(now: Long = System.currentTimeMillis()): String =
        cache().takeIf { it.entitled(now) && it.serverTokenValid(now) }?.serverToken.orEmpty()

    /**
     * A premium theme someone had already chosen before Plus arrived keeps working for them.
     * Recorded once, the first time this runs after the update.
     */
    fun grandfatheredTheme(storedTheme: String?): ThemeId? {
        if (!prefs.getBoolean(K_GF_DONE, false)) {
            val theme = storedTheme?.let { ThemeId.fromStorage(it) }
            val keep = theme?.takeIf { PlusCatalog.isPremium(it) }
            prefs.edit().putBoolean(K_GF_DONE, true).putString(K_GF_THEME, keep?.storage).apply()
        }
        return prefs.getString(K_GF_THEME, null)?.let { ThemeId.fromStorage(it) }
    }

    fun allowance(): AiAllowance? {
        val day = prefs.getString(K_AI_DAY, null) ?: return null
        return AiAllowance(prefs.getString(K_AI_PLAN, "free").orEmpty(), prefs.getInt(K_AI_LIMIT, 0), prefs.getInt(K_AI_LEFT, 0), day)
    }

    fun saveAllowance(a: AiAllowance) {
        prefs.edit().putString(K_AI_PLAN, a.plan).putInt(K_AI_LIMIT, a.limit).putInt(K_AI_LEFT, a.remaining).putString(K_AI_DAY, a.day).apply()
    }

    /** Free uses left today, or the full free allowance when nothing was reported yet today. */
    fun freeUsesLeft(): Int = allowance()?.takeIf { it.plan == "free" }?.remainingOn(today()) ?: PlusCatalog.FREE_AI_PER_DAY

    fun lastRefresh(): Long = prefs.getLong(K_REFRESHED, 0L)

    fun markRefreshed(now: Long = System.currentTimeMillis()) = prefs.edit().putLong(K_REFRESHED, now).apply()

    companion object {
        private const val NAME = "otumfour_plus"
        private const val K_ACTIVE = "active"
        private const val K_PENDING = "pending"
        private const val K_CHECKED = "checked_at"
        private const val K_PURCHASE = "purchase_token"
        private const val K_SERVER = "server_token"
        private const val K_SERVER_EXP = "server_token_exp"
        private const val K_GF_DONE = "grandfather_done"
        private const val K_GF_THEME = "grandfather_theme"
        private const val K_AI_PLAN = "ai_plan"
        private const val K_AI_LIMIT = "ai_limit"
        private const val K_AI_LEFT = "ai_left"
        private const val K_AI_DAY = "ai_day"
        private const val K_REFRESHED = "refreshed_at"

        /** The server counts uses per UTC day, which is Accra time. */
        fun today(now: Long = System.currentTimeMillis()): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(now))
    }
}
