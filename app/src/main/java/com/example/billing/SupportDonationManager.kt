package com.example.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class SupportTier(
    val productId: String,
    val amountUsd: Int,
    val fallbackPriceLabel: String,
    val isHighlighted: Boolean = false
)

object SupportCatalogHelper {
    const val MINIMUM_DONATION_USD = 1

    val tiers: List<SupportTier> = listOf(
        SupportTier(productId = "vozlibro_support_1", amountUsd = 1, fallbackPriceLabel = "$1 USD"),
        SupportTier(productId = "vozlibro_support_3", amountUsd = 3, fallbackPriceLabel = "$3 USD"),
        SupportTier(productId = "vozlibro_support_5", amountUsd = 5, fallbackPriceLabel = "$5 USD", isHighlighted = true),
        SupportTier(productId = "vozlibro_support_10", amountUsd = 10, fallbackPriceLabel = "$10 USD"),
        SupportTier(productId = "vozlibro_support_25", amountUsd = 25, fallbackPriceLabel = "$25 USD")
    )

    val defaultProductId: String = tiers.first().productId

    fun isValidDonationAmount(amountUsd: Int): Boolean = amountUsd >= MINIMUM_DONATION_USD

    fun tierForProductId(productId: String): SupportTier? =
        tiers.firstOrNull { it.productId == productId }

    fun resolveDisplayPrice(tier: SupportTier, storeFormattedPrice: String?): String {
        val cleaned = storeFormattedPrice?.trim()
        return if (!cleaned.isNullOrEmpty()) cleaned else tier.fallbackPriceLabel
    }
}

sealed interface DonationFeedback {
    data class ThankYou(val amountLabel: String) : DonationFeedback
    data object Pending : DonationFeedback
    data object Canceled : DonationFeedback
    data object StoreUnavailable : DonationFeedback
    data class Error(val detail: String?) : DonationFeedback
}

data class DonationUiState(
    val isConnecting: Boolean = false,
    val isStoreReady: Boolean = false,
    val isProcessingPurchase: Boolean = false,
    val storeUnavailable: Boolean = false,
    val selectedProductId: String = SupportCatalogHelper.defaultProductId,
    val storePricesByProductId: Map<String, String> = emptyMap(),
    val feedback: DonationFeedback? = null
) {
    fun priceLabelFor(tier: SupportTier): String =
        SupportCatalogHelper.resolveDisplayPrice(tier, storePricesByProductId[tier.productId])

    fun selectedTier(): SupportTier =
        SupportCatalogHelper.tierForProductId(selectedProductId) ?: SupportCatalogHelper.tiers.first()
}

class SupportDonationManager(context: Context) {
    private val appContext = context.applicationContext

    private val _uiState = MutableStateFlow(DonationUiState())
    val uiState: StateFlow<DonationUiState> = _uiState.asStateFlow()

    private val productDetailsMap = mutableMapOf<String, ProductDetails>()

    private val purchasesUpdatedListener = PurchasesUpdatedListener { billingResult, purchases ->
        handlePurchasesResult(billingResult, purchases)
    }

    private val billingClient: BillingClient = BillingClient.newBuilder(appContext)
        .setListener(purchasesUpdatedListener)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .enableAutoServiceReconnection()
        .build()

    fun selectTier(productId: String) {
        if (SupportCatalogHelper.tierForProductId(productId) != null) {
            _uiState.update { it.copy(selectedProductId = productId, feedback = null) }
        }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(feedback = null) }
    }

    fun connectAndLoadTiers() {
        if (_uiState.value.isConnecting) return
        if (billingClient.isReady && productDetailsMap.isNotEmpty()) {
            queryUnconsumedDonations()
            return
        }

        _uiState.update { it.copy(isConnecting = true, storeUnavailable = false) }
        runCatching {
            billingClient.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(billingResult: BillingResult) {
                    if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                        queryDonationProducts()
                        queryUnconsumedDonations()
                    } else {
                        Log.d(TAG, "Play Billing setup unavailable: code=${billingResult.responseCode}")
                        _uiState.update {
                            it.copy(
                                isConnecting = false,
                                isStoreReady = false,
                                storeUnavailable = true
                            )
                        }
                    }
                }

                override fun onBillingServiceDisconnected() {
                    Log.d(TAG, "Play Billing service disconnected; auto-reconnection enabled")
                    _uiState.update { it.copy(isConnecting = false, isStoreReady = false) }
                }
            })
        }.onFailure { err ->
            Log.d(TAG, "Unable to start Play Billing connection: ${err.message}")
            _uiState.update {
                it.copy(
                    isConnecting = false,
                    isStoreReady = false,
                    storeUnavailable = true
                )
            }
        }
    }

    fun onResumeRefresh() {
        if (billingClient.isReady) {
            queryUnconsumedDonations()
        }
    }

    fun launchDonationFlow(activity: Activity?, productId: String = _uiState.value.selectedProductId) {
        val tier = SupportCatalogHelper.tierForProductId(productId) ?: return
        if (!SupportCatalogHelper.isValidDonationAmount(tier.amountUsd)) return

        if (activity == null) {
            _uiState.update { it.copy(feedback = DonationFeedback.Error(null)) }
            return
        }

        val details = productDetailsMap[tier.productId]
        if (!billingClient.isReady || details == null) {
            connectAndLoadTiers()
            _uiState.update {
                it.copy(
                    storeUnavailable = true,
                    feedback = DonationFeedback.StoreUnavailable
                )
            }
            return
        }

        val productDetailsParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .apply {
                details.oneTimePurchaseOfferDetailsList
                    ?.firstOrNull()
                    ?.offerToken
                    ?.let { token -> setOfferToken(token) }
            }
            .build()

        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productDetailsParams))
            .build()

        _uiState.update { it.copy(isProcessingPurchase = true, feedback = null) }
        val launchResult = billingClient.launchBillingFlow(activity, flowParams)
        if (launchResult.responseCode != BillingClient.BillingResponseCode.OK) {
            _uiState.update {
                it.copy(
                    isProcessingPurchase = false,
                    feedback = if (launchResult.responseCode == BillingClient.BillingResponseCode.BILLING_UNAVAILABLE) {
                        DonationFeedback.StoreUnavailable
                    } else {
                        DonationFeedback.Error(launchResult.debugMessage.takeIf { msg -> msg.isNotBlank() })
                    }
                )
            }
        }
    }

    private fun queryDonationProducts() {
        val products = SupportCatalogHelper.tiers.map { tier ->
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(tier.productId)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        }
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(products)
            .build()

        billingClient.queryProductDetailsAsync(params) { billingResult, productDetailsResult ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                val list = productDetailsResult.productDetailsList
                val prices = mutableMapOf<String, String>()
                productDetailsMap.clear()
                list.forEach { details ->
                    productDetailsMap[details.productId] = details
                    val formatted = details.oneTimePurchaseOfferDetails?.formattedPrice
                        ?: details.oneTimePurchaseOfferDetailsList?.firstOrNull()?.formattedPrice
                    if (!formatted.isNullOrBlank()) {
                        prices[details.productId] = formatted
                    }
                }
                _uiState.update {
                    it.copy(
                        isConnecting = false,
                        isStoreReady = list.isNotEmpty(),
                        storeUnavailable = list.isEmpty(),
                        storePricesByProductId = prices
                    )
                }
            } else {
                Log.d(TAG, "Product details query failed: code=${billingResult.responseCode}")
                _uiState.update {
                    it.copy(
                        isConnecting = false,
                        isStoreReady = false,
                        storeUnavailable = true
                    )
                }
            }
        }
    }

    private fun queryUnconsumedDonations() {
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        billingClient.queryPurchasesAsync(params) { billingResult, purchases ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                purchases.forEach { purchase ->
                    if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                        consumeDonationPurchase(purchase, silentThankYou = true)
                    }
                }
            }
        }
    }

    private fun handlePurchasesResult(billingResult: BillingResult, purchases: List<Purchase>?) {
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val list = purchases.orEmpty()
                if (list.isEmpty()) {
                    _uiState.update { it.copy(isProcessingPurchase = false) }
                    return
                }
                list.forEach { purchase ->
                    when (purchase.purchaseState) {
                        Purchase.PurchaseState.PURCHASED -> {
                            consumeDonationPurchase(purchase, silentThankYou = false)
                        }
                        Purchase.PurchaseState.PENDING -> {
                            _uiState.update {
                                it.copy(
                                    isProcessingPurchase = false,
                                    feedback = DonationFeedback.Pending
                                )
                            }
                        }
                        else -> {
                            _uiState.update { it.copy(isProcessingPurchase = false) }
                        }
                    }
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _uiState.update {
                    it.copy(
                        isProcessingPurchase = false,
                        feedback = DonationFeedback.Canceled
                    )
                }
            }
            BillingClient.BillingResponseCode.BILLING_UNAVAILABLE,
            BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE,
            BillingClient.BillingResponseCode.ITEM_UNAVAILABLE -> {
                _uiState.update {
                    it.copy(
                        isProcessingPurchase = false,
                        storeUnavailable = true,
                        feedback = DonationFeedback.StoreUnavailable
                    )
                }
            }
            else -> {
                _uiState.update {
                    it.copy(
                        isProcessingPurchase = false,
                        feedback = DonationFeedback.Error(
                            billingResult.debugMessage.takeIf { msg -> msg.isNotBlank() }
                        )
                    )
                }
            }
        }
    }

    private fun consumeDonationPurchase(purchase: Purchase, silentThankYou: Boolean) {
        val consumeParams = ConsumeParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()
        val matchedProductId = purchase.products.firstOrNull()
        val tier = matchedProductId?.let { SupportCatalogHelper.tierForProductId(it) }
        val amountLabel = tier?.let { _uiState.value.priceLabelFor(it) }
            ?: SupportCatalogHelper.tiers.first().fallbackPriceLabel

        billingClient.consumeAsync(consumeParams) { consumeResult, _ ->
            if (consumeResult.responseCode == BillingClient.BillingResponseCode.OK) {
                _uiState.update {
                    it.copy(
                        isProcessingPurchase = false,
                        feedback = if (silentThankYou && it.feedback != null) {
                            it.feedback
                        } else {
                            DonationFeedback.ThankYou(amountLabel)
                        }
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isProcessingPurchase = false,
                        feedback = DonationFeedback.Error(
                            consumeResult.debugMessage.takeIf { msg -> msg.isNotBlank() }
                        )
                    )
                }
            }
        }
    }

    fun release() {
        runCatching {
            if (billingClient.isReady) {
                billingClient.endConnection()
            }
        }
    }

    private companion object {
        const val TAG = "SupportDonationManager"
    }
}
