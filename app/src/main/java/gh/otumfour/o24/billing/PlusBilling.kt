package gh.otumfour.o24.billing

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import gh.otumfour.o24.data.SettingsStore
import java.util.concurrent.Executors

/**
 * Google Play Billing for Otumfour Plus. Prices and trials come from Play; nothing is hardcoded.
 * Completed purchases are acknowledged here (and again by the server as a backup), pending ones wait
 * until Play reports them complete, and the result is cached in [PlusStore] so Plus works offline.
 */
class PlusBilling(context: Context, private val listener: Listener) : PurchasesUpdatedListener {
    interface Listener {
        fun onPlans(plans: List<PlanChoice>) {}
        fun onPlusChanged(kind: PurchaseKind) {}
        fun onMessage(message: String) {}
    }

    private val app = context.applicationContext
    private val store = PlusStore(app)
    private val main = Handler(Looper.getMainLooper())
    private var product: ProductDetails? = null
    private var ready = false
    private val queue = mutableListOf<() -> Unit>()

    private val client: BillingClient = BillingClient.newBuilder(app)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().enablePrepaidPlans().build())
        .enableAutoServiceReconnection()
        .build()

    fun connect() {
        if (ready) return
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                main.post {
                    ready = result.responseCode == BillingClient.BillingResponseCode.OK
                    if (ready) {
                        queue.toList().forEach { it() }
                    } else {
                        listener.onMessage("Google Play billing isn't available on this device right now.")
                        listener.onPlusChanged(currentKind())
                    }
                    queue.clear()
                }
            }

            override fun onBillingServiceDisconnected() {
                main.post { ready = false }
            }
        })
    }

    private fun whenReady(block: () -> Unit) {
        if (ready) block() else {
            queue += block
            connect()
        }
    }

    fun end() {
        queue.clear()
        runCatching { client.endConnection() }
    }

    fun loadPlans() = whenReady {
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(PlusCatalog.PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.SUBS)
                        .build(),
                ),
            )
            .build()
        client.queryProductDetailsAsync(params) { result, details ->
            val list = if (result.responseCode == BillingClient.BillingResponseCode.OK) details.productDetailsList else emptyList()
            val found = list.firstOrNull { it.productId == PlusCatalog.PRODUCT_ID }
            main.post {
                product = found
                listener.onPlans(found?.let { PlanPicker.pick(offersOf(it)) }.orEmpty())
            }
        }
    }

    fun buy(activity: Activity, choice: PlanChoice) {
        val details = product ?: run {
            listener.onMessage("Plans are still loading. Try again in a moment.")
            return
        }
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(details)
                        .setOfferToken(choice.offer.offerToken)
                        .build(),
                ),
            )
            .build()
        val result = client.launchBillingFlow(activity, params)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            listener.onMessage("Google Play couldn't open the purchase (${result.responseCode}).")
        }
    }

    /** Asks Play for the current subscription. Also used by Restore. */
    fun refresh() = whenReady {
        client.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build(),
        ) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) handle(purchases, fromRefresh = true)
            else main.post { listener.onPlusChanged(currentKind()) }
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> handle(purchases.orEmpty(), fromRefresh = false)
            BillingClient.BillingResponseCode.USER_CANCELED -> main.post { listener.onMessage("No charge. You can join Plus any time.") }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> refresh()
            else -> main.post { listener.onMessage("Google Play couldn't finish the purchase (${result.responseCode}).") }
        }
    }

    private fun handle(purchases: List<Purchase>, fromRefresh: Boolean) {
        val snaps = purchases.map { PurchaseSnapshot(it.products, it.purchaseState, it.isAcknowledged, it.purchaseToken) }
        snaps.filter { PlusCatalog.PRODUCT_ID in it.products && PurchaseRules.needsAcknowledge(it) }.forEach { p ->
            client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.token).build()) { }
        }
        val kind = PurchaseRules.classify(snaps)
        val now = System.currentTimeMillis()
        val active = PurchaseRules.active(snaps)
        store.update { old ->
            when (kind) {
                PurchaseKind.ACTIVE -> old.copy(
                    active = true,
                    pending = false,
                    checkedAt = now,
                    purchaseToken = active!!.token,
                    serverToken = if (old.purchaseToken == active.token) old.serverToken else "",
                    serverTokenExp = if (old.purchaseToken == active.token) old.serverTokenExp else 0L,
                )
                PurchaseKind.PENDING -> old.copy(active = false, pending = true, checkedAt = now, serverToken = "", serverTokenExp = 0L)
                // Play answered and has no subscription: Plus is off. (Offline errors never reach here.)
                PurchaseKind.NONE -> PlusCache(checkedAt = now)
            }
        }
        store.markRefreshed(now)
        main.post {
            if (kind == PurchaseKind.PENDING && !fromRefresh) listener.onMessage("Payment pending. Plus starts once Google Play confirms it.")
            if (kind == PurchaseKind.ACTIVE && !fromRefresh) listener.onMessage("Welcome to Otumfour Plus.")
            listener.onPlusChanged(kind)
        }
        if (kind == PurchaseKind.ACTIVE) verifyInBackground(app)
    }

    private fun currentKind(): PurchaseKind {
        val c = store.cache()
        return when {
            c.entitled(System.currentTimeMillis()) -> PurchaseKind.ACTIVE
            c.pending -> PurchaseKind.PENDING
            else -> PurchaseKind.NONE
        }
    }

    companion object {
        private val io = Executors.newSingleThreadExecutor()

        fun offersOf(details: ProductDetails): List<PlanOffer> =
            details.subscriptionOfferDetails.orEmpty().map { offer ->
                PlanOffer(
                    basePlanId = offer.basePlanId,
                    offerId = offer.offerId,
                    offerToken = offer.offerToken,
                    phases = offer.pricingPhases.pricingPhaseList.map {
                        PricingPhase(it.formattedPrice, it.priceAmountMicros, it.billingPeriod, it.billingCycleCount)
                    },
                )
            }

        /** Swaps the cached Play purchase token for a server Plus token when it's missing or about to expire. */
        fun verifyInBackground(context: Context, force: Boolean = false) {
            val app = context.applicationContext
            io.execute {
                val store = PlusStore(app)
                val now = System.currentTimeMillis()
                val cache = store.cache()
                if (!force && !cache.needsServerToken(now)) return@execute
                if (!cache.entitled(now) || cache.purchaseToken.isBlank()) return@execute
                val clientId = SettingsStore(app).get().akanClientId
                when (val r = PlusServer.verify(clientId, cache.purchaseToken)) {
                    is PlusServer.Verify.Plus -> store.update { it.copy(serverToken = r.token, serverTokenExp = r.expiresAt) }
                    // The server asked Play and Play says no: drop Plus until Play says otherwise.
                    PlusServer.Verify.NotActive -> store.update { PlusCache(checkedAt = now) }
                    // Can't verify yet: keep the Play cache, AI stays on the free quota (fail closed).
                    is PlusServer.Verify.Unavailable -> Unit
                }
            }
        }

        /** Background check from the keyboard or home screen, at most every [everyMs]. */
        fun refreshQuietly(context: Context, everyMs: Long = 6L * 3_600_000) {
            val store = PlusStore(context)
            val now = System.currentTimeMillis()
            if (now - store.lastRefresh() < everyMs) {
                verifyInBackground(context)
                return
            }
            val billing = arrayOfNulls<PlusBilling>(1)
            billing[0] = PlusBilling(context, object : Listener {
                override fun onPlusChanged(kind: PurchaseKind) {
                    billing[0]?.end()
                }
            })
            billing[0]?.refresh()
        }
    }
}
