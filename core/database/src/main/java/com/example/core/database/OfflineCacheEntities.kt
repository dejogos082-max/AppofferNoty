package com.example.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Offline Room mirror of user favorites so saved offers remain browsable
 * seamlessly even without network connectivity.
 */
@Entity(tableName = "cached_favorites")
data class CachedFavoriteEntity(
    @PrimaryKey val offerId: String,
    val title: String,
    val platform: String,
    val category: String,
    val promoPrice: Double,
    val originalPrice: Double,
    val discountPercent: Int,
    val imageUrl: String,
    val affiliateUrl: String,
    val savedAtMillis: Long
)

/**
 * Local smart-search history table persisted in Room SQLite.
 */
@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val normalizedQuery: String,
    val displayQuery: String,
    val resultCount: Int,
    val lastSearchedAtMillis: Long
)

/**
 * Local Room mirror of real Firestore price history snapshots
 * (`offers/{offerId}/price_history/{snapshotId}`) for instant offline charts.
 */
@Entity(
    tableName = "price_history_snapshots",
    indices = [Index(value = ["offerId", "recordedAtMillis"])]
)
data class PriceHistorySnapshotEntity(
    @PrimaryKey val snapshotKey: String,
    val offerId: String,
    val promoPrice: Double,
    val originalPrice: Double,
    val discountPercent: Int,
    val source: String,
    val recordedAtMillis: Long
)
