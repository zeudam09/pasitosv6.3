package com.pasitos.app

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/**
 * Premium = compra unica (producto "pasitos_premium" en Play Console, tipo "Producto integrado").
 * El PRECIO lo pones tu en Play Console; la app lo muestra tal cual lo devuelve Google Play.
 * Premium quita los anuncios y desbloquea el contenido extra del Plan.
 */
class BillingManager private constructor(private val ctx: Context) {
    private val prefs = ctx.getSharedPreferences("pasitos_billing", Context.MODE_PRIVATE)
    private val _premium = MutableStateFlow(prefs.getBoolean("premium", false))
    val premium: StateFlow<Boolean> = _premium
    private val _price = MutableStateFlow<String?>(null)
    val price: StateFlow<String?> = _price
    private var details: ProductDetails? = null

    private val listener = PurchasesUpdatedListener { result, purchases ->
        if (result.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) handle(purchases)
    }

    private val client: BillingClient = BillingClient.newBuilder(ctx)
        .setListener(listener)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    fun connect() {
        if (client.isReady) { refresh(); return }
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) refresh()
            }
            override fun onBillingServiceDisconnected() {}
        })
    }

    /** Consulta el precio y comprueba si ya compraste Premium (tambien sirve para "Restaurar compra"). */
    fun refresh() {
        if (!client.isReady) { connect(); return }
        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(PRODUCT_ID).setProductType(BillingClient.ProductType.INAPP).build()
        client.queryProductDetailsAsync(
            QueryProductDetailsParams.newBuilder().setProductList(listOf(product)).build()
        ) { _, res ->
            val d = res.productDetailsList.firstOrNull()
            details = d
            _price.value = d?.oneTimePurchaseOfferDetails?.formattedPrice
        }
        client.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
        ) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                val owned = purchases.any { PRODUCT_ID in it.products && it.purchaseState == Purchase.PurchaseState.PURCHASED }
                if (owned) handle(purchases) else setPremium(false)
            }
        }
    }

    fun buy(act: Activity) {
        val d = details ?: run { connect(); return }
        val p = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).build()
        client.launchBillingFlow(act, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(p)).build())
    }

    private fun handle(purchases: List<Purchase>) {
        purchases.filter { PRODUCT_ID in it.products && it.purchaseState == Purchase.PurchaseState.PURCHASED }.forEach { p ->
            if (!p.isAcknowledged) {
                client.acknowledgePurchase(
                    AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()
                ) { }
            }
            setPremium(true)
        }
    }

    private fun setPremium(v: Boolean) {
        prefs.edit().putBoolean("premium", v).apply()
        _premium.value = v
    }

    companion object {
        const val PRODUCT_ID = "pasitos_premium"
        @Volatile private var inst: BillingManager? = null
        fun get(c: Context): BillingManager = inst ?: synchronized(this) {
            inst ?: BillingManager(c.applicationContext).also { inst = it }
        }
        /** Lectura rapida (sin esperar a Google Play) para decidir si se inician los anuncios. */
        fun cachedPremium(c: Context): Boolean =
            c.applicationContext.getSharedPreferences("pasitos_billing", Context.MODE_PRIVATE).getBoolean("premium", false)
    }
}
