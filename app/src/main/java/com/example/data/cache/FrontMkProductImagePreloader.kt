package com.example.data.cache

import android.content.Context
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import com.example.data.model.AffiliateOffer
import com.example.data.remote.LinkPhotoExtractor
import com.example.data.repository.CloudflareR2MediaRepository
import com.example.data.repository.OfferCutoutRepository
import com.example.ui.components.FrontMkImageNegativeCache
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Background disk-cache preloader for all catalog product photos.
 *
 * Ensures every product image (explicit HTTPS URLs, private R2/cutout assets, or link-extracted
 * fallback photos) is persisted to the 250 MB Coil disk cache or local media store with bounded
 * concurrency so scrolling stays frame-stable and GPU-ready.
 */
@Singleton
class FrontMkProductImagePreloader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val offerCutoutRepository: OfferCutoutRepository,
    private val mediaRepository: CloudflareR2MediaRepository,
    private val linkPhotoExtractor: LinkPhotoExtractor
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val concurrencyGate = Semaphore(permits = MAX_CONCURRENT_PREFETCHES)
    private val prefetchedAtByKey = ConcurrentHashMap<String, Long>()
    private val inFlightKeys = ConcurrentHashMap.newKeySet<String>()

    /**
     * Schedules silent background caching for all active [offers].
     * First [WARM_MEMORY_COUNT] offers also warm GPU memory cache; the remainder persist to disk
     * without pressuring RAM.
     */
    fun prefetchAllOffers(offers: List<AffiliateOffer>) {
        if (offers.isEmpty()) return
        val snapshot = offers.toList()
        scope.launch {
            val imageLoader = context.imageLoader
            val now = System.currentTimeMillis()
            snapshot.forEachIndexed { index, offer ->
                val warmMemory = index < WARM_MEMORY_COUNT
                val rawImage = offer.imageUrl.trim()
                val rawAffiliate = offer.affiliateUrl.trim()

                when {
                    OfferCutoutRepository.isCutoutUri(rawImage) -> {
                        val dedupKey = "managed:$rawImage"
                        if (!shouldPrefetchKey(dedupKey, now)) return@forEachIndexed
                        launch {
                            concurrencyGate.withPermit {
                                try {
                                    if (!offerCutoutRepository.isKnownMissing(rawImage)) {
                                        val file = offerCutoutRepository.resolveCutoutFile(rawImage)
                                        if (file != null) {
                                            if (warmMemory) {
                                                val req = ImageRequest.Builder(context)
                                                    .data(file)
                                                    .precision(Precision.INEXACT)
                                                    .size(GRID_DECODE_PX, GRID_DECODE_PX)
                                                    .allowHardware(true)
                                                    .memoryCachePolicy(CachePolicy.ENABLED)
                                                    .diskCachePolicy(CachePolicy.DISABLED)
                                                    .build()
                                                imageLoader.execute(req)
                                            }
                                            prefetchedAtByKey[dedupKey] = System.currentTimeMillis()
                                        }
                                    }
                                } finally {
                                    inFlightKeys.remove(dedupKey)
                                }
                            }
                        }
                    }

                    rawImage.startsWith("https://") && !FrontMkImageNegativeCache.Shared.isFailed(rawImage) -> {
                        val cacheKey = canonicalDiskCacheKey(rawImage)
                        if (!shouldPrefetchKey(cacheKey, now)) return@forEachIndexed
                        launch {
                            concurrencyGate.withPermit {
                                try {
                                    val alreadyOnDisk = runCatching {
                                        imageLoader.diskCache?.openSnapshot(cacheKey)?.use { true } ?: false
                                    }.getOrDefault(false)

                                    if (!alreadyOnDisk || warmMemory) {
                                        val request = ImageRequest.Builder(context)
                                            .data(rawImage)
                                            .diskCacheKey(cacheKey)
                                            .precision(Precision.INEXACT)
                                            .allowHardware(true)
                                            .diskCachePolicy(CachePolicy.ENABLED)
                                            .memoryCachePolicy(
                                                if (warmMemory) CachePolicy.ENABLED else CachePolicy.DISABLED
                                            )
                                            .apply {
                                                if (warmMemory) size(GRID_DECODE_PX, GRID_DECODE_PX)
                                            }
                                            .build()
                                        val result = imageLoader.execute(request)
                                        if (result is coil.request.ErrorResult) {
                                            FrontMkImageNegativeCache.Shared.markFailed(rawImage)
                                        } else {
                                            prefetchedAtByKey[cacheKey] = System.currentTimeMillis()
                                        }
                                    } else {
                                        prefetchedAtByKey[cacheKey] = System.currentTimeMillis()
                                    }
                                } finally {
                                    inFlightKeys.remove(cacheKey)
                                }
                            }
                        }
                    }

                    rawAffiliate.startsWith("https://") && !linkPhotoExtractor.isNegativeCached(rawAffiliate) -> {
                        val dedupKey = "link:$rawAffiliate"
                        if (!shouldPrefetchKey(dedupKey, now)) return@forEachIndexed
                        launch {
                            concurrencyGate.withPermit {
                                try {
                                    val extractedUrl = linkPhotoExtractor.peekCachedFeaturedPhoto(rawAffiliate)
                                        ?: linkPhotoExtractor.extract(rawAffiliate).featuredImageUrl
                                    if (!extractedUrl.isNullOrBlank() &&
                                        extractedUrl.startsWith("https://") &&
                                        !FrontMkImageNegativeCache.Shared.isFailed(extractedUrl)
                                    ) {
                                        val cacheKey = canonicalDiskCacheKey(extractedUrl)
                                        val request = ImageRequest.Builder(context)
                                            .data(extractedUrl)
                                            .diskCacheKey(cacheKey)
                                            .precision(Precision.INEXACT)
                                            .allowHardware(true)
                                            .diskCachePolicy(CachePolicy.ENABLED)
                                            .memoryCachePolicy(
                                                if (warmMemory) CachePolicy.ENABLED else CachePolicy.DISABLED
                                            )
                                            .apply {
                                                if (warmMemory) size(GRID_DECODE_PX, GRID_DECODE_PX)
                                            }
                                            .build()
                                        val result = imageLoader.execute(request)
                                        if (result is coil.request.ErrorResult) {
                                            FrontMkImageNegativeCache.Shared.markFailed(extractedUrl)
                                        } else {
                                            prefetchedAtByKey[cacheKey] = System.currentTimeMillis()
                                        }
                                    }
                                    prefetchedAtByKey[dedupKey] = System.currentTimeMillis()
                                } finally {
                                    inFlightKeys.remove(dedupKey)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun shouldPrefetchKey(key: String, nowMillis: Long): Boolean {
        val last = prefetchedAtByKey[key]
        if (last != null && nowMillis - last < PREFETCH_TTL_MS) return false
        return inFlightKeys.add(key)
    }

    companion object {
        private const val MAX_CONCURRENT_PREFETCHES = 3
        private const val WARM_MEMORY_COUNT = 8
        private const val GRID_DECODE_PX = 420
        private const val PREFETCH_TTL_MS = 30 * 60 * 1000L

        /**
         * Stable, deterministic Coil disk cache key shared between background preloading
         * and [com.example.ui.components.SmartOfferImage] so preloaded images always hit disk.
         */
        fun canonicalDiskCacheKey(url: String): String =
            "frontmk_img_${url.trim()}"

        /**
         * Pure selection helper for JVM unit testing: filters unique valid HTTPS image URLs
         * not marked in [negativeCache] and not already cached in [alreadyCachedKeys].
         */
        fun selectHttpsUrlsToPrefetch(
            rawUrls: List<String>,
            negativeCache: FrontMkImageNegativeCache,
            alreadyCachedKeys: Set<String> = emptySet(),
            nowMillis: Long = System.currentTimeMillis()
        ): List<String> {
            val seen = LinkedHashSet<String>(rawUrls.size)
            for (raw in rawUrls) {
                val trimmed = raw.trim()
                if (!trimmed.startsWith("https://")) continue
                if (negativeCache.isFailed(trimmed, nowMillis)) continue
                val key = canonicalDiskCacheKey(trimmed)
                if (key in alreadyCachedKeys) continue
                seen.add(trimmed)
            }
            return seen.toList()
        }
    }
}
