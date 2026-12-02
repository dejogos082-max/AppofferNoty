package com.example.core.database

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface CachedOfferDao {

    @Query(
        """
        SELECT * FROM cached_offers
        WHERE active = 1
          AND (:platform IS NULL OR platform = :platform)
        ORDER BY flashDeal DESC, discountPercent DESC, createdAtMillis DESC
        """
    )
    fun pagingSourceVitrine(platform: String?): PagingSource<Int, CachedOfferEntity>

    @Query(
        """
        SELECT * FROM cached_offers
        WHERE active = 1
          AND (:platform IS NULL OR platform = :platform)
          AND (:category IS NULL OR LOWER(category) = LOWER(:category))
          AND promoPrice >= :minPrice AND promoPrice <= :maxPrice
          AND discountPercent >= :minDiscount
          AND (:flashOnly = 0 OR flashDeal = 1)
          AND (
            :query = '' OR
            LOWER(title) LIKE '%' || LOWER(:query) || '%' OR
            LOWER(description) LIKE '%' || LOWER(:query) || '%' OR
            LOWER(category) LIKE '%' || LOWER(:query) || '%' OR
            LOWER(couponCode) LIKE '%' || LOWER(:query) || '%'
          )
        ORDER BY
          CASE WHEN :sortMode = 'HIGHEST_DISCOUNT' THEN discountPercent END DESC,
          CASE WHEN :sortMode = 'LOWEST_PRICE' THEN promoPrice END ASC,
          CASE WHEN :sortMode = 'MOST_CLICKED' THEN clickCount END DESC,
          flashDeal DESC,
          discountPercent DESC,
          createdAtMillis DESC
        """
    )
    fun pagingSourceSearch(
        query: String,
        platform: String?,
        category: String?,
        minPrice: Double,
        maxPrice: Double,
        minDiscount: Int,
        flashOnly: Boolean,
        sortMode: String
    ): PagingSource<Int, CachedOfferEntity>

    @Query("SELECT * FROM cached_offers WHERE active = 1 ORDER BY flashDeal DESC, discountPercent DESC, createdAtMillis DESC")
    fun observeAllActive(): Flow<List<CachedOfferEntity>>

    @Query("SELECT * FROM cached_offers")
    suspend fun getAllNow(): List<CachedOfferEntity>

    @Query("SELECT * FROM cached_offers WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CachedOfferEntity?

    @Upsert
    suspend fun upsertAll(offers: List<CachedOfferEntity>)

    @Upsert
    suspend fun upsert(offer: CachedOfferEntity)

    @Query("DELETE FROM cached_offers WHERE id = :offerId")
    suspend fun deleteById(offerId: String)

    @Query("DELETE FROM cached_offers WHERE id IN (:offerIds)")
    suspend fun deleteByIds(offerIds: List<String>)

    @Query("UPDATE cached_offers SET stockCount = :stock, updatedAtMillis = :updatedAt WHERE id = :offerId")
    suspend fun updateStock(offerId: String, stock: Long, updatedAt: Long)

    @Query("UPDATE cached_offers SET active = :active, updatedAtMillis = :updatedAt WHERE id = :offerId")
    suspend fun updateActive(offerId: String, active: Boolean, updatedAt: Long)

    @Query("DELETE FROM cached_offers")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM cached_offers WHERE active = 1")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM cached_offers WHERE active = 1")
    suspend fun countNow(): Int

    @Query("SELECT MAX(cachedAtMillis) FROM cached_offers")
    fun observeLastSyncedAt(): Flow<Long?>
}

@Dao
interface RemoteKeyDao {

    @Upsert
    suspend fun upsertAll(keys: List<RemoteKeyEntity>)

    @Query("SELECT * FROM remote_keys WHERE offerId = :offerId")
    suspend fun remoteKeyByOfferId(offerId: String): RemoteKeyEntity?

    @Query("DELETE FROM remote_keys WHERE offerId IN (:offerIds)")
    suspend fun deleteByIds(offerIds: List<String>)

    @Query("DELETE FROM remote_keys")
    suspend fun clearRemoteKeys()

    @Query("SELECT MAX(createdAtMillis) FROM remote_keys")
    suspend fun getLastCreationTime(): Long?
}
