package com.example.data.repository

import android.util.Log
import com.example.core.model.MarketIndicatorsSnapshot
import com.example.core.model.ProductMarketSnapshot
import com.example.data.model.AffiliateOffer
import com.example.data.remote.FarejaPrecoOpenDataClient
import com.example.data.remote.FarejaPrecoParsers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Silent background market intelligence repository with TTL caching and in-flight deduplication.
 * Never throws UI-facing errors and never overrides app/official-link offer fields.
 */
@Singleton
class MarketIntelligenceRepository @Inject constructor(
    private val client: FarejaPrecoOpenDataClient
) {
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cacheMutex = Mutex()

    private val productCache = HashMap<String, CachedProductEntry>()
    private val inFlightProducts = HashMap<String, Deferred<ProductMarketSnapshot?>>()

    private val _marketIndicators = MutableStateFlow(MarketIndicatorsSnapshot())
    val marketIndicators: StateFlow<MarketIndicatorsSnapshot> = _marketIndicators.asStateFlow()

    private var indicatorsDeferred: Deferred<MarketIndicatorsSnapshot>? = null

    private data class CachedProductEntry(
        val snapshot: ProductMarketSnapshot?,
        val storedAtMillis: Long
    )

    suspend fun preloadMarketIndicators(forceRefresh: Boolean = false): MarketIndicatorsSnapshot {
        val current = _marketIndicators.value
        val now = System.currentTimeMillis()
        if (!forceRefresh && current.loadedAtMillis > 0L && (now - current.loadedAtMillis) < INDICATORS_TTL_MILLIS) {
            return current
        }

        val deferred = cacheMutex.withLock {
            val existing = indicatorsDeferred
            if (existing != null && existing.isActive) {
                existing
            } else {
                repoScope.async {
                    try {
                        val fetched = client.fetchMarketIndicators()
                        if (fetched.categoryIndex.isNotEmpty() ||
                            fetched.componentIndices.isNotEmpty() ||
                            fetched.weeklyRadar.isNotEmpty() ||
                            fetched.catalogIndicators.activeProductsCount > 0L ||
                            fetched.entities.categories.isNotEmpty()
                        ) {
                            _marketIndicators.value = fetched
                            fetched
                        } else {
                            // Keep previous data if available; update timestamp to avoid hot-looping
                            _marketIndicators.value.copy(loadedAtMillis = System.currentTimeMillis()).also {
                                _marketIndicators.value = it
                            }
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (err: Throwable) {
                        Log.d(TAG, "Silent market indicators preload failed: ${err.javaClass.simpleName}")
                        _marketIndicators.value
                    }
                }.also { indicatorsDeferred = it }
            }
        }
        return deferred.await()
    }

    suspend fun getOrFetchProductSnapshot(offer: AffiliateOffer): ProductMarketSnapshot? {
        val cacheKey = offer.id.ifBlank { offer.externalId.ifBlank { offer.title } }
        if (cacheKey.isBlank()) return null

        val now = System.currentTimeMillis()
        val deferred = cacheMutex.withLock {
            val cached = productCache[cacheKey]
            if (cached != null && (now - cached.storedAtMillis) < PRODUCT_TTL_MILLIS) {
                return cached.snapshot
            }
            val active = inFlightProducts[cacheKey]
            if (active != null && active.isActive) {
                active
            } else {
                repoScope.async {
                    val fetched = resolveProductAndHistory(offer)
                    cacheMutex.withLock {
                        productCache[cacheKey] = CachedProductEntry(
                            snapshot = fetched,
                            storedAtMillis = System.currentTimeMillis()
                        )
                        inFlightProducts.remove(cacheKey)
                    }
                    fetched
                }.also { inFlightProducts[cacheKey] = it }
            }
        }

        return try {
            deferred.await()
        } catch (ce: CancellationException) {
            throw ce
        } catch (err: Throwable) {
            Log.d(TAG, "Silent product enrichment failed: ${err.javaClass.simpleName}")
            null
        }
    }

    private suspend fun resolveProductAndHistory(offer: AffiliateOffer): ProductMarketSnapshot? {
        val identifiers = FarejaPrecoParsers.extractStableIdentifiers(
            externalId = offer.externalId,
            affiliateUrl = offer.affiliateUrl,
            title = offer.title
        )

        var matched: ProductMarketSnapshot? = null

        // 1. Direct stable Mercado Livre ID lookup
        if (!identifiers.mercadoLivreId.isNullOrBlank()) {
            matched = client.fetchProductById(identifiers.mercadoLivreId)
        }

        // 2. Direct GTIN/EAN lookup
        if (matched == null && !identifiers.gtin.isNullOrBlank()) {
            val candidates = client.searchProductsByGtin(identifiers.gtin)
            matched = candidates.firstOrNull { candidate ->
                candidate.matchedTitle.isBlank() || FarejaPrecoParsers.isReliableProductMatch(
                    offerTitle = offer.title,
                    offerPromoPrice = offer.promoPrice,
                    candidateTitle = candidate.matchedTitle,
                    candidatePrice = candidate.lowestAcrossStores ?: candidate.checkedPrice
                )
            }
        }

        // 3. Conservative text search with strict false-positive rejection
        if (matched == null) {
            val cleanQuery = FarejaPrecoParsers.buildCleanSearchQuery(offer.title)
            if (cleanQuery.length >= 4) {
                val candidates = client.searchProductsByQuery(query = cleanQuery, limit = 5)
                matched = candidates.firstOrNull { candidate ->
                    FarejaPrecoParsers.isReliableProductMatch(
                        offerTitle = offer.title,
                        offerPromoPrice = offer.promoPrice,
                        candidateTitle = candidate.matchedTitle,
                        candidatePrice = candidate.lowestAcrossStores ?: candidate.checkedPrice
                    )
                }
            }
        }

        val resolved = matched ?: return null
        val externalId = resolved.externalProductId
        val historyPoints = if (externalId.isNotBlank()) {
            client.fetchProductHistory(
                productId = externalId,
                offerId = offer.id.ifBlank { externalId },
                days = 90
            )
        } else {
            emptyList()
        }

        return resolved.copy(
            hasHistory = resolved.hasHistory || historyPoints.isNotEmpty(),
            dailyHistoryPoints = historyPoints,
            fetchedAtMillis = System.currentTimeMillis()
        )
    }

    companion object {
        private const val TAG = "MarketIntelRepo"
        private const val PRODUCT_TTL_MILLIS = 30L * 60L * 1000L // 30 minutes
        private const val INDICATORS_TTL_MILLIS = 6L * 60L * 60L * 1000L // 6 hours
    }
}
