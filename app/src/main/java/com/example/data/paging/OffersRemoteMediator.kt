package com.example.data.paging

import android.util.Log
import androidx.paging.ExperimentalPagingApi
import androidx.paging.LoadType
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingState
import androidx.paging.RemoteMediator
import androidx.paging.map
import androidx.room.withTransaction
import com.example.core.database.CachedOfferDao
import com.example.core.database.CachedOfferEntity
import com.example.core.database.LumeCacheDatabase
import com.example.core.database.RemoteKeyDao
import com.example.core.database.RemoteKeyEntity
import com.example.data.model.AffiliateOffer
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Date
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pure diff result comparing currently cached Room rows against an incoming active-offer snapshot.
 * Ignores volatile [CachedOfferEntity.cachedAtMillis] so identical Firestore snapshots become zero-write no-ops.
 */
data class OfferCacheDiff(
    val toUpsert: List<CachedOfferEntity>,
    val toDeleteIds: List<String>
) {
    val hasChanges: Boolean get() = toUpsert.isNotEmpty() || toDeleteIds.isNotEmpty()
}

fun CachedOfferEntity.contentEqualsIgnoringCacheTimestamp(other: CachedOfferEntity): Boolean =
    id == other.id &&
        title == other.title &&
        description == other.description &&
        platform == other.platform &&
        category == other.category &&
        originalPrice == other.originalPrice &&
        promoPrice == other.promoPrice &&
        discountPercent == other.discountPercent &&
        imageUrl == other.imageUrl &&
        videoUrl == other.videoUrl &&
        affiliateUrl == other.affiliateUrl &&
        couponCode == other.couponCode &&
        stockCount == other.stockCount &&
        flashDeal == other.flashDeal &&
        flashEndsAtMillis == other.flashEndsAtMillis &&
        targetSegment == other.targetSegment &&
        active == other.active &&
        clickCount == other.clickCount &&
        conversionCount == other.conversionCount &&
        commissionRate == other.commissionRate &&
        externalId == other.externalId &&
        createdBy == other.createdBy &&
        createdAtMillis == other.createdAtMillis &&
        updatedAtMillis == other.updatedAtMillis

fun computeOfferCacheDiff(
    existing: List<CachedOfferEntity>,
    incoming: List<CachedOfferEntity>
): OfferCacheDiff {
    val existingById = existing.associateBy { it.id }
    val incomingIds = HashSet<String>(incoming.size * 2)
    val toUpsert = ArrayList<CachedOfferEntity>()

    for (item in incoming) {
        incomingIds.add(item.id)
        val current = existingById[item.id]
        if (current == null || !current.contentEqualsIgnoringCacheTimestamp(item)) {
            toUpsert.add(item)
        }
    }

    val toDeleteIds = existing
        .asSequence()
        .map { it.id }
        .filter { it !in incomingIds }
        .toList()

    return OfferCacheDiff(
        toUpsert = toUpsert,
        toDeleteIds = toDeleteIds
    )
}

fun AffiliateOffer.toCachedEntity(nowMillis: Long = System.currentTimeMillis()): CachedOfferEntity =
    CachedOfferEntity(
        id = id.ifBlank { externalId.ifBlank { "offer_${title.hashCode()}" } },
        title = title,
        description = description,
        platform = platform,
        category = category,
        originalPrice = originalPrice,
        promoPrice = promoPrice,
        discountPercent = discountPercent,
        imageUrl = imageUrl,
        videoUrl = videoUrl,
        affiliateUrl = affiliateUrl,
        couponCode = couponCode,
        stockCount = stockCount,
        flashDeal = flashDeal,
        flashEndsAtMillis = flashEndsAtMillis,
        targetSegment = targetSegment,
        active = active,
        clickCount = clickCount,
        conversionCount = conversionCount,
        commissionRate = commissionRate,
        externalId = externalId,
        createdBy = createdBy,
        createdAtMillis = createdAt?.toDate()?.time ?: nowMillis,
        updatedAtMillis = updatedAt?.toDate()?.time ?: nowMillis,
        cachedAtMillis = nowMillis
    )

fun CachedOfferEntity.toAffiliateOffer(): AffiliateOffer =
    AffiliateOffer(
        id = id,
        title = title,
        description = description,
        platform = platform,
        category = category,
        originalPrice = originalPrice,
        promoPrice = promoPrice,
        discountPercent = discountPercent,
        imageUrl = imageUrl,
        videoUrl = videoUrl,
        affiliateUrl = affiliateUrl,
        couponCode = couponCode,
        stockCount = stockCount,
        flashDeal = flashDeal,
        flashEndsAtMillis = flashEndsAtMillis,
        targetSegment = targetSegment,
        active = active,
        clickCount = clickCount,
        conversionCount = conversionCount,
        commissionRate = commissionRate,
        externalId = externalId,
        createdBy = createdBy,
        createdAt = Timestamp(Date(createdAtMillis)),
        updatedAt = Timestamp(Date(updatedAtMillis))
    )

/**
 * Paging 3 RemoteMediator coordinating Firebase Firestore active offers with the local Room SQLite cache.
 * Falls back cleanly to cached SQLite offers whenever the device is offline.
 */
@OptIn(ExperimentalPagingApi::class)
class OffersRemoteMediator(
    private val firestore: FirebaseFirestore,
    private val database: LumeCacheDatabase,
    private val onOfflineModeChanged: (Boolean) -> Unit
) : RemoteMediator<Int, CachedOfferEntity>() {

    override suspend fun initialize(): InitializeAction {
        val lastUpdated = database.remoteKeyDao().getLastCreationTime() ?: 0L
        val cacheTimeoutMs = 5 * 60 * 1000L // 5 minutes fresh window
        return if (System.currentTimeMillis() - lastUpdated <= cacheTimeoutMs && database.cachedOfferDao().countNow() > 0) {
            InitializeAction.SKIP_INITIAL_REFRESH
        } else {
            InitializeAction.LAUNCH_INITIAL_REFRESH
        }
    }

    override suspend fun load(
        loadType: LoadType,
        state: PagingState<Int, CachedOfferEntity>
    ): MediatorResult {
        val page = when (loadType) {
            LoadType.REFRESH -> 0
            LoadType.PREPEND -> return MediatorResult.Success(endOfPaginationReached = true)
            LoadType.APPEND -> {
                val lastItem = state.lastItemOrNull()
                    ?: return MediatorResult.Success(endOfPaginationReached = true)
                val remoteKey = database.remoteKeyDao().remoteKeyByOfferId(lastItem.id)
                remoteKey?.nextKey ?: return MediatorResult.Success(endOfPaginationReached = true)
            }
        }

        return try {
            val pageSize = state.config.pageSize.coerceIn(6, 40)
            val snapshot = firestore.collection("offers")
                .whereEqualTo("active", true)
                .get()
                .await()

            val allRemote = withContext(Dispatchers.Default) {
                snapshot.toObjects(
                    AffiliateOffer::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedWith(
                    compareByDescending<AffiliateOffer> { it.flashDeal }
                        .thenByDescending { it.discountPercent }
                        .thenByDescending { it.createdAt?.seconds ?: 0L }
                )
            }

            val fromIndex = (page * pageSize).coerceAtMost(allRemote.size)
            val toIndex = (fromIndex + pageSize).coerceAtMost(allRemote.size)
            val pageItems = if (fromIndex < toIndex) allRemote.subList(fromIndex, toIndex) else emptyList()
            val endReached = toIndex >= allRemote.size
            val now = System.currentTimeMillis()
            val prevKey = if (page == 0) null else page - 1
            val nextKey = if (endReached) null else page + 1
            val entities = pageItems.map { it.toCachedEntity(nowMillis = now) }

            withContext(Dispatchers.IO) {
                if (loadType == LoadType.REFRESH) {
                    val existing = database.cachedOfferDao().getAllNow()
                    val diff = computeOfferCacheDiff(existing = existing, incoming = entities)
                    if (diff.hasChanges || existing.isEmpty()) {
                        database.withTransaction {
                            diff.toDeleteIds.chunked(450).forEach { chunk ->
                                database.cachedOfferDao().deleteByIds(chunk)
                                database.remoteKeyDao().deleteByIds(chunk)
                            }
                            if (diff.toUpsert.isNotEmpty()) {
                                database.cachedOfferDao().upsertAll(diff.toUpsert)
                            }
                            if (entities.isNotEmpty()) {
                                val keys = entities.map { entity ->
                                    RemoteKeyEntity(
                                        offerId = entity.id,
                                        prevKey = prevKey,
                                        nextKey = nextKey,
                                        createdAtMillis = now
                                    )
                                }
                                database.remoteKeyDao().upsertAll(keys)
                            }
                        }
                    }
                } else if (entities.isNotEmpty()) {
                    val keys = entities.map { entity ->
                        RemoteKeyEntity(
                            offerId = entity.id,
                            prevKey = prevKey,
                            nextKey = nextKey,
                            createdAtMillis = now
                        )
                    }
                    database.withTransaction {
                        database.cachedOfferDao().upsertAll(entities)
                        database.remoteKeyDao().upsertAll(keys)
                    }
                }
            }

            onOfflineModeChanged(false)
            MediatorResult.Success(endOfPaginationReached = endReached)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "RemoteMediator serving Room offline cache (${e.javaClass.simpleName})")
            val hasLocalCache = database.cachedOfferDao().countNow() > 0
            onOfflineModeChanged(true)
            if (hasLocalCache) {
                MediatorResult.Success(endOfPaginationReached = true)
            } else {
                MediatorResult.Error(e)
            }
        }
    }

    companion object {
        private const val TAG = "OffersRemoteMediator"
    }
}

@Singleton
class OffersPagingRepository @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val database: LumeCacheDatabase,
    private val cachedOfferDao: CachedOfferDao,
    private val remoteKeyDao: RemoteKeyDao
) {
    private val _isOfflineMode = MutableStateFlow(false)
    val isOfflineMode: StateFlow<Boolean> = _isOfflineMode.asStateFlow()

    val cachedOfferCount: Flow<Int> = cachedOfferDao.observeCount()
    val lastSyncedAtMillis: Flow<Long?> = cachedOfferDao.observeLastSyncedAt()
    val cachedActiveOffers: Flow<List<AffiliateOffer>> = cachedOfferDao.observeAllActive()
        .map { list -> list.map { it.toAffiliateOffer() } }

    @OptIn(ExperimentalPagingApi::class)
    fun vitrinePagedOffers(platform: String?, pageSize: Int): Flow<PagingData<AffiliateOffer>> {
        val safePageSize = pageSize.coerceIn(6, 40)
        return Pager(
            config = PagingConfig(
                pageSize = safePageSize,
                prefetchDistance = 3,
                initialLoadSize = safePageSize,
                enablePlaceholders = false
            ),
            remoteMediator = OffersRemoteMediator(
                firestore = firestore,
                database = database,
                onOfflineModeChanged = { offline -> _isOfflineMode.value = offline }
            ),
            pagingSourceFactory = { cachedOfferDao.pagingSourceVitrine(platform) }
        ).flow.map { pagingData -> pagingData.map { it.toAffiliateOffer() } }
    }

    fun searchPagedOffers(
        query: String,
        platform: String?,
        category: String?,
        minPrice: Double,
        maxPrice: Double,
        minDiscount: Int,
        flashOnly: Boolean,
        sortMode: String,
        pageSize: Int
    ): Flow<PagingData<AffiliateOffer>> {
        val safePageSize = pageSize.coerceIn(6, 40)
        return Pager(
            config = PagingConfig(
                pageSize = safePageSize,
                prefetchDistance = 3,
                initialLoadSize = safePageSize,
                enablePlaceholders = false
            ),
            pagingSourceFactory = {
                cachedOfferDao.pagingSourceSearch(
                    query = query.trim(),
                    platform = platform,
                    category = category,
                    minPrice = minPrice,
                    maxPrice = maxPrice,
                    minDiscount = minDiscount,
                    flashOnly = flashOnly,
                    sortMode = sortMode
                )
            }
        ).flow.map { pagingData -> pagingData.map { it.toAffiliateOffer() } }
    }

    /**
     * Incrementally mirrors real-time Firestore snapshot updates into the Room SQLite cache
     * on [Dispatchers.IO]. Skips Room writes completely when snapshot content is unchanged,
     * preventing full-table invalidations and Paging 3 scroll resets.
     */
    suspend fun mirrorActiveOffersToCache(offers: List<AffiliateOffer>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val incomingEntities = offers.map { it.toCachedEntity(nowMillis = now) }
        val existingEntities = cachedOfferDao.getAllNow()
        val diff = computeOfferCacheDiff(existing = existingEntities, incoming = incomingEntities)

        if (!diff.hasChanges) {
            _isOfflineMode.value = false
            return@withContext
        }

        database.withTransaction {
            if (incomingEntities.isEmpty()) {
                cachedOfferDao.clearAll()
                remoteKeyDao.clearRemoteKeys()
            } else {
                diff.toDeleteIds.chunked(450).forEach { chunk ->
                    cachedOfferDao.deleteByIds(chunk)
                    remoteKeyDao.deleteByIds(chunk)
                }
                if (diff.toUpsert.isNotEmpty()) {
                    cachedOfferDao.upsertAll(diff.toUpsert)
                    val keys = diff.toUpsert.map {
                        RemoteKeyEntity(
                            offerId = it.id,
                            prevKey = null,
                            nextKey = null,
                            createdAtMillis = now
                        )
                    }
                    remoteKeyDao.upsertAll(keys)
                }
            }
        }
        _isOfflineMode.value = false
    }

    suspend fun clearLocalCache() {
        database.withTransaction {
            remoteKeyDao.clearRemoteKeys()
            cachedOfferDao.clearAll()
        }
    }

    suspend fun deleteCachedOffer(offerId: String) {
        cachedOfferDao.deleteById(offerId)
    }

    suspend fun updateCachedStock(offerId: String, newStock: Long) {
        cachedOfferDao.updateStock(offerId, newStock, System.currentTimeMillis())
    }

    suspend fun updateCachedActive(offerId: String, active: Boolean) {
        cachedOfferDao.updateActive(offerId, active, System.currentTimeMillis())
    }
}
