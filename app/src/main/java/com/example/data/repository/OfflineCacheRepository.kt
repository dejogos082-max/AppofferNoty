package com.example.data.repository

import com.example.core.database.CachedFavoriteDao
import com.example.core.database.CachedFavoriteEntity
import com.example.core.database.CachedOfferDao
import com.example.core.database.PriceHistoryDao
import com.example.core.database.PriceHistorySnapshotEntity
import com.example.core.database.SearchHistoryDao
import com.example.core.database.SearchHistoryEntity
import com.example.core.model.PriceHistoryPoint
import com.example.data.model.FavoriteOffer
import com.example.data.model.PriceHistorySnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class OfflineCacheStats(
    val cachedOffersCount: Int = 0,
    val cachedFavoritesCount: Int = 0,
    val cachedPricePointsCount: Int = 0,
    val searchHistoryCount: Int = 0
)

/**
 * Unified Room SQLite offline cache coordinator for favorites, smart-search history,
 * and mirrored price-history snapshots.
 */
@Singleton
class OfflineCacheRepository @Inject constructor(
    private val cachedOfferDao: CachedOfferDao,
    private val cachedFavoriteDao: CachedFavoriteDao,
    private val searchHistoryDao: SearchHistoryDao,
    private val priceHistoryDao: PriceHistoryDao
) {
    fun observeOfflineFavorites(): Flow<List<FavoriteOffer>> =
        cachedFavoriteDao.observeAll().map { entities ->
            entities.map { entity ->
                FavoriteOffer(
                    id = entity.offerId,
                    offerId = entity.offerId,
                    title = entity.title,
                    platform = entity.platform,
                    category = entity.category,
                    promoPrice = entity.promoPrice,
                    originalPrice = entity.originalPrice,
                    discountPercent = entity.discountPercent.toLong(),
                    imageUrl = entity.imageUrl,
                    affiliateUrl = entity.affiliateUrl
                )
            }
        }

    suspend fun mirrorFavorites(favorites: List<FavoriteOffer>) {
        cachedFavoriteDao.clearAll()
        if (favorites.isNotEmpty()) {
            val now = System.currentTimeMillis()
            cachedFavoriteDao.upsertAll(
                favorites.mapIndexed { idx, fav ->
                    CachedFavoriteEntity(
                        offerId = fav.offerId.ifBlank { fav.id },
                        title = fav.title,
                        platform = fav.platform,
                        category = fav.category,
                        promoPrice = fav.promoPrice,
                        originalPrice = fav.originalPrice,
                        discountPercent = fav.discountPercent.toInt(),
                        imageUrl = fav.imageUrl,
                        affiliateUrl = fav.affiliateUrl,
                        savedAtMillis = fav.savedAt?.toDate()?.time ?: (now - idx * 1000L)
                    )
                }
            )
        }
    }

    fun observeRecentSearches(): Flow<List<SearchHistoryEntity>> =
        searchHistoryDao.observeRecent()

    suspend fun recordSearch(query: String, resultCount: Int) {
        val clean = query.trim()
        if (clean.length < 2) return
        searchHistoryDao.upsert(
            SearchHistoryEntity(
                normalizedQuery = clean.lowercase(),
                displayQuery = clean,
                resultCount = resultCount,
                lastSearchedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteSearch(query: String) {
        searchHistoryDao.deleteByKey(query.trim().lowercase())
    }

    suspend fun clearSearchHistory() {
        searchHistoryDao.clearAll()
    }

    fun observeCachedPriceHistory(offerId: String): Flow<List<PriceHistoryPoint>> =
        priceHistoryDao.observeForOffer(offerId).map { list ->
            list.map { entity ->
                PriceHistoryPoint(
                    id = entity.snapshotKey,
                    offerId = entity.offerId,
                    promoPrice = entity.promoPrice,
                    originalPrice = entity.originalPrice,
                    discountPercent = entity.discountPercent,
                    source = entity.source,
                    recordedAtMillis = entity.recordedAtMillis
                )
            }
        }

    suspend fun mirrorPriceSnapshots(offerId: String, snapshots: List<PriceHistorySnapshot>) {
        if (snapshots.isEmpty()) return
        val entities = snapshots.mapNotNull { snap ->
            if (snap.promoPrice <= 0.0) return@mapNotNull null
            val ts = snap.recordedAt?.toDate()?.time ?: System.currentTimeMillis()
            val key = snap.id.ifBlank { "${offerId}_cloud_${ts}" }
            PriceHistorySnapshotEntity(
                snapshotKey = key,
                offerId = offerId,
                promoPrice = snap.promoPrice,
                originalPrice = snap.originalPrice.coerceAtLeast(snap.promoPrice),
                discountPercent = snap.discountPercent.toInt().coerceIn(0, 99),
                source = snap.source.ifBlank { "SYNC" },
                recordedAtMillis = ts
            )
        }
        if (entities.isNotEmpty()) {
            priceHistoryDao.upsertAll(entities)
        }
    }

    /**
     * Explicitly persists a verified price point (e.g. ADMIN_CREATE, ADMIN_UPDATE, or SYNC) into
     * local Room storage so Price History updates immediately even before cloud echo or while offline.
     */
    suspend fun recordPricePoint(
        offerId: String,
        promoPrice: Double,
        originalPrice: Double,
        discountPercent: Int,
        source: String,
        recordedAtMillis: Long = System.currentTimeMillis()
    ) {
        if (offerId.isBlank() || promoPrice <= 0.0) return
        val existing = priceHistoryDao.getForOfferOnce(offerId)
        val last = existing.lastOrNull()
        val samePrice = last != null && kotlin.math.abs(last.promoPrice - promoPrice) <= 0.01
        val isDuplicateBurst = samePrice && (recordedAtMillis - (last?.recordedAtMillis ?: 0L)) < 5_000L
        if (source == "SYNC" && samePrice) return
        if (isDuplicateBurst) return

        val safeTimestamp = if (last != null && recordedAtMillis <= last.recordedAtMillis) {
            last.recordedAtMillis + 1L
        } else {
            recordedAtMillis
        }

        priceHistoryDao.upsert(
            PriceHistorySnapshotEntity(
                snapshotKey = "${offerId}_${source.lowercase()}_${safeTimestamp}",
                offerId = offerId,
                promoPrice = promoPrice,
                originalPrice = originalPrice.coerceAtLeast(promoPrice),
                discountPercent = discountPercent.coerceIn(0, 99),
                source = source,
                recordedAtMillis = safeTimestamp
            )
        )
    }

    /**
     * Scans a freshly fetched catalog snapshot and records a new SYNC price point for every offer
     * whose promoPrice changed compared to its latest stored snapshot (or has no baseline yet).
     */
    suspend fun syncDetectedPriceChanges(
        offers: List<com.example.data.model.AffiliateOffer>,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (offers.isEmpty()) return
        for (offer in offers) {
            if (offer.id.isBlank() || offer.promoPrice <= 0.0) continue
            val existing = priceHistoryDao.getForOfferOnce(offer.id)
            val last = existing.lastOrNull()
            if (last == null || kotlin.math.abs(last.promoPrice - offer.promoPrice) > 0.01) {
                val ts = if (last != null && nowMillis <= last.recordedAtMillis) {
                    last.recordedAtMillis + 1L
                } else {
                    nowMillis
                }
                priceHistoryDao.upsert(
                    PriceHistorySnapshotEntity(
                        snapshotKey = "${offer.id}_sync_${ts}",
                        offerId = offer.id,
                        promoPrice = offer.promoPrice,
                        originalPrice = offer.originalPrice.coerceAtLeast(offer.promoPrice),
                        discountPercent = offer.discountPercent.toInt().coerceIn(0, 99),
                        source = "SYNC",
                        recordedAtMillis = ts
                    )
                )
            }
        }
    }

    suspend fun recordLocalBaselinePriceIfMissing(
        offerId: String,
        promoPrice: Double,
        originalPrice: Double,
        discountPercent: Int
    ) {
        recordPricePoint(
            offerId = offerId,
            promoPrice = promoPrice,
            originalPrice = originalPrice,
            discountPercent = discountPercent,
            source = "SYNC"
        )
    }

    fun observeStats(): Flow<OfflineCacheStats> = combine(
        cachedOfferDao.observeCount(),
        cachedFavoriteDao.observeCount(),
        priceHistoryDao.observeTotalCount(),
        searchHistoryDao.observeCount()
    ) { offers, favs, pricePts, searches ->
        OfflineCacheStats(
            cachedOffersCount = offers,
            cachedFavoritesCount = favs,
            cachedPricePointsCount = pricePts,
            searchHistoryCount = searches
        )
    }
}
