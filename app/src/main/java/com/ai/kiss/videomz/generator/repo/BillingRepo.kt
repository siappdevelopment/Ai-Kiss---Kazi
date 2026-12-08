package com.ai.kiss.videomz.generator.repo

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams

/**
 * Google Play Billing. Product ids to create in Play Console (Monetize):
 *  - Subscriptions: [SUB_IDS]  (each with one auto-renewing base plan)
 *  - In-app products (consumable): [PACK_IDS]
 *
 * Plan credits are granted when a subscription is first bought, packs when they are bought.
 * Renewal credits need a server (real-time developer notifications); not done here.
 */
object BillingRepo {

    /** Premium plan id (PurchasePlan.id) -> Play subscription product id. */
    private val SUB_IDS = mapOf(
        "weekly" to "premium_weekly",
        "monthly" to "premium_monthly",
        "yearly" to "premium_yearly"
    )
    private val PACK_IDS = PurchaseRepo.creditPacks.map { it.id }

    interface Listener {
        /** Prices were loaded (or reloaded). */
        fun onPricesChanged() {}

        /** Something to tell the user: the purchase finished, was cancelled or failed. */
        fun onMessage(message: Message) {}
    }

    enum class Message { SUCCESS, CANCELLED, FAILED, UNAVAILABLE, NOTHING_TO_RESTORE, RESTORED }

    private val main = Handler(Looper.getMainLooper())
    private val details = mutableMapOf<String, ProductDetails>()
    private var client: BillingClient? = null
    private var connecting = false
    private var restoreRequested = false

    var listener: Listener? = null

    /** Debug builds only: when Play has no products (sideloaded build), purchases are simulated. */
    private var simulate = false

    fun init(context: Context) {
        if (client != null) return
        simulate = context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
        client = BillingClient.newBuilder(context.applicationContext)
            .setListener { result, purchases ->
                when (result.responseCode) {
                    BillingResponseCode.OK -> purchases?.forEach { handle(it) }
                    BillingResponseCode.USER_CANCELED -> post(Message.CANCELLED)
                    else -> post(Message.FAILED)
                }
            }
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .build()
        connect { loadProducts(); restore(silent = true) }
    }

    /** Localized price (e.g. "₹340.00") of a plan / pack, or null until Play has answered. */
    fun priceOfPlan(planId: String): String? {
        val d = details[SUB_IDS[planId]] ?: return null
        return d.subscriptionOfferDetails?.firstOrNull()?.pricingPhases?.pricingPhaseList?.lastOrNull()?.formattedPrice
    }

    fun priceOfPack(packId: String): String? = details[packId]?.oneTimePurchaseOfferDetails?.formattedPrice

    fun buyPlan(activity: Activity, planId: String) {
        val id = SUB_IDS[planId] ?: return post(Message.UNAVAILABLE)
        if (simulate && details[id] == null) {
            // Debug test without Play: same result as a real purchase
            CreditsRepo.setPremium(true)
            CreditsRepo.add(PurchaseRepo.plans.firstOrNull { it.id == planId }?.credits ?: 0)
            return post(Message.SUCCESS)
        }
        launch(activity, id)
    }

    fun buyPack(activity: Activity, packId: String) {
        val pack = PurchaseRepo.creditPacks.firstOrNull { it.id == packId }
        if (simulate && pack != null && details[packId] == null) {
            CreditsRepo.add(pack.credits)
            return post(Message.SUCCESS)
        }
        launch(activity, packId)
    }

    /** Re-checks the user's purchases (also run at start-up). */
    fun restore(silent: Boolean = false) {
        restoreRequested = !silent
        ensureConnected {
            val c = client ?: return@ensureConnected
            var found = 0
            var pending = 2
            fun done() {
                if (--pending > 0) return
                if (restoreRequested) post(if (found > 0) Message.RESTORED else Message.NOTHING_TO_RESTORE)
                restoreRequested = false
            }
            c.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(ProductType.SUBS).build()) { r, list ->
                if (r.responseCode == BillingResponseCode.OK) {
                    list.forEach { if (it.purchaseState == Purchase.PurchaseState.PURCHASED) found++; handle(it, quiet = true) }
                    // No active subscription any more -> not premium
                    if (list.none { it.purchaseState == Purchase.PurchaseState.PURCHASED }) CreditsRepo.setPremium(false)
                }
                done()
            }
            c.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(ProductType.INAPP).build()) { r, list ->
                // Unconsumed packs (e.g. the app closed before consuming) are credited now
                if (r.responseCode == BillingResponseCode.OK) list.forEach { handle(it, quiet = true) }
                done()
            }
        }
    }

    private fun launch(activity: Activity, productId: String) {
        val d = details[productId]
        val c = client
        if (d == null || c == null) {
            // Not loaded yet (no network / product missing): retry the load for next time
            ensureConnected { loadProducts() }
            return post(Message.UNAVAILABLE)
        }
        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d)
        d.subscriptionOfferDetails?.firstOrNull()?.let { productParams.setOfferToken(it.offerToken) }
        val flow = BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(productParams.build())).build()
        val result = c.launchBillingFlow(activity, flow)
        if (result.responseCode != BillingResponseCode.OK) post(Message.FAILED)
    }

    private fun handle(purchase: Purchase, quiet: Boolean = false) {
        if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED) return // pending: wait
        val c = client ?: return
        val productId = purchase.products.firstOrNull() ?: return
        val planId = SUB_IDS.entries.firstOrNull { it.value == productId }?.key
        val pack = PurchaseRepo.creditPacks.firstOrNull { it.id == productId }
        when {
            planId != null -> {
                CreditsRepo.setPremium(true)
                if (!purchase.isAcknowledged) {
                    // Credits only the first time (not acknowledged yet); acknowledge or Play refunds in 3 days
                    val credits = PurchaseRepo.plans.firstOrNull { it.id == planId }?.credits ?: 0
                    c.acknowledgePurchase(
                        AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
                    ) { r ->
                        if (r.responseCode == BillingResponseCode.OK) {
                            CreditsRepo.add(credits)
                            if (!quiet) post(Message.SUCCESS) else post(Message.RESTORED)
                        }
                    }
                }
            }
            pack != null -> {
                // Credit first-then-consume would double credit on a crash; consume first, credit on success
                c.consumeAsync(ConsumeParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()) { r, _ ->
                    if (r.responseCode == BillingResponseCode.OK) {
                        CreditsRepo.add(pack.credits)
                        post(Message.SUCCESS)
                    }
                }
            }
        }
    }

    private fun loadProducts() {
        val c = client ?: return
        fun query(type: String, ids: List<String>) {
            val products = ids.map {
                QueryProductDetailsParams.Product.newBuilder().setProductId(it).setProductType(type).build()
            }
            c.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(products).build()) { r, result ->
                if (r.responseCode != BillingResponseCode.OK) return@queryProductDetailsAsync
                result.productDetailsList.forEach { details[it.productId] = it }
                main.post { listener?.onPricesChanged() }
            }
        }
        query(ProductType.SUBS, SUB_IDS.values.toList())
        query(ProductType.INAPP, PACK_IDS)
    }

    private fun ensureConnected(then: () -> Unit) {
        val c = client ?: return
        if (c.isReady) return then()
        connect(then)
    }

    private fun connect(then: () -> Unit) {
        val c = client ?: return
        if (connecting) return
        connecting = true
        c.startConnection(object : com.android.billingclient.api.BillingClientStateListener {
            override fun onBillingSetupFinished(result: com.android.billingclient.api.BillingResult) {
                connecting = false
                if (result.responseCode == BillingResponseCode.OK) then()
            }

            override fun onBillingServiceDisconnected() {
                connecting = false // reconnected on the next call
            }
        })
    }

    private fun post(message: Message) {
        main.post { listener?.onMessage(message) }
    }
}
