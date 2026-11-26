package com.example.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CachedFavoriteDao {

    @Query("SELECT * FROM cached_favorites ORDER BY savedAtMillis DESC")
    fun observeAll(): Flow<List<CachedFavoriteEntity>>

    @Query("SELECT COUNT(*) FROM cached_favorites")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedFavoriteEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CachedFavoriteEntity)

    @Query("DELETE FROM cached_favorites WHERE offerId = :offerId")
    suspend fun deleteById(offerId: String)

    @Query("DELETE FROM cached_favorites")
    suspend fun clearAll()
}

@Dao
interface SearchHistoryDao {

    @Query("SELECT * FROM search_history ORDER BY lastSearchedAtMillis DESC LIMIT 12")
    fun observeRecent(): Flow<List<SearchHistoryEntity>>

    @Query("SELECT COUNT(*) FROM search_history")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE normalizedQuery = :normalizedQuery")
    suspend fun deleteByKey(normalizedQuery: String)

    @Query("DELETE FROM search_history")
    suspend fun clearAll()
}

@Dao
interface PriceHistoryDao {

    @Query("SELECT * FROM price_history_snapshots WHERE offerId = :offerId ORDER BY recordedAtMillis ASC")
    fun observeForOffer(offerId: String): Flow<List<PriceHistorySnapshotEntity>>

    @Query("SELECT * FROM price_history_snapshots WHERE offerId = :offerId ORDER BY recordedAtMillis ASC")
    suspend fun getForOfferOnce(offerId: String): List<PriceHistorySnapshotEntity>

    @Query("SELECT COUNT(*) FROM price_history_snapshots")
    fun observeTotalCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(snapshots: List<PriceHistorySnapshotEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(snapshot: PriceHistorySnapshotEntity)

    @Query("DELETE FROM price_history_snapshots WHERE offerId = :offerId")
    suspend fun clearForOffer(offerId: String)
}
