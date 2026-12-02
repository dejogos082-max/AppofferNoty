package com.example.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "cached_offers",
    indices = [
        Index(value = ["platform"]),
        Index(value = ["category"]),
        Index(value = ["active"]),
        Index(value = ["discountPercent"]),
        Index(value = ["promoPrice"]),
        Index(value = ["createdAtMillis"])
    ]
)
data class CachedOfferEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val platform: String,
    val category: String,
    val originalPrice: Double,
    val promoPrice: Double,
    val discountPercent: Long,
    val imageUrl: String,
    val videoUrl: String = "",
    val affiliateUrl: String,
    val couponCode: String,
    val stockCount: Long,
    val flashDeal: Boolean,
    val flashEndsAtMillis: Long,
    val targetSegment: String,
    val active: Boolean,
    val clickCount: Long,
    val conversionCount: Long,
    val commissionRate: Double,
    val externalId: String,
    val createdBy: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val cachedAtMillis: Long
)

@Entity(tableName = "remote_keys")
data class RemoteKeyEntity(
    @PrimaryKey val offerId: String,
    val prevKey: Int?,
    val nextKey: Int?,
    val createdAtMillis: Long
)
