package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import com.example.data.cache.FrontMkProductImagePreloader
import com.example.data.remote.LinkPhotoExtractor
import com.example.data.repository.CloudflareR2MediaRepository
import com.example.data.repository.OfferCutoutRepository
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Bounded, thread-safe TTL negative cache for failed remote image URLs so LazyVerticalGrid
 * recycling never retries broken URLs or restarts shimmer/fallback loops on every scroll pass.
 */
class FrontMkImageNegativeCache(
    private val ttlMillis: Long = DEFAULT_TTL_MS,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES
) {
    private val failedTimestamps = ConcurrentHashMap<String, Long>()

    fun markFailed(url: String, nowMillis: Long = System.currentTimeMillis()) {
        val key = url.trim()
        if (key.isEmpty()) return
        if (failedTimestamps.size >= maxEntries && !failedTimestamps.containsKey(key)) {
            pruneExpired(nowMillis)
            if (failedTimestamps.size >= maxEntries) {
                failedTimestamps.clear()
            }
        }
        failedTimestamps[key] = nowMillis
    }

    fun isFailed(url: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val key = url.trim()
        if (key.isEmpty()) return false
        val failedAt = failedTimestamps[key] ?: return false
        if (nowMillis - failedAt <= ttlMillis) return true
        failedTimestamps.remove(key)
        return false
    }

    fun clear() {
        failedTimestamps.clear()
    }

    private fun pruneExpired(nowMillis: Long) {
        val iterator = failedTimestamps.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (nowMillis - entry.value > ttlMillis) {
                iterator.remove()
            }
        }
    }

    companion object {
        const val DEFAULT_TTL_MS: Long = 10 * 60 * 1000L
        const val DEFAULT_MAX_ENTRIES: Int = 512

        val Shared = FrontMkImageNegativeCache()
    }
}

/**
 * Displays an offer's featured photo with memorized Coil GPU ImageRequests, bounded decode size,
 * zero Main-Thread disk I/O, and process-level negative caching + deduplication for missing media:
 * 1. Private Cloudflare R2 media stored under `r2://<mediaId>`,
 * 2. Legacy transparent PNG cutouts stored under `cutout://<id>`,
 * 3. Explicit `https://` image URLs, and
 * 4. Automatic photo resolution from [affiliateUrl] whenever [imageUrl] is blank or fails to load.
 */
@Composable
fun SmartOfferImage(
    imageUrl: String,
    affiliateUrl: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    fallbackIconSize: Dp = 30.dp,
    enableCrossfade: Boolean = true,
    decodeSizePx: Int = 0
) {
    val context = LocalContext.current
    val trimmedImage = remember(imageUrl) { imageUrl.trim() }
    val trimmedAffiliate = remember(affiliateUrl) { affiliateUrl.trim() }
    val isManagedMedia = remember(trimmedImage) { OfferCutoutRepository.isCutoutUri(trimmedImage) }
    val initialExplicit = remember(trimmedImage) {
        trimmedImage.takeIf { it.startsWith("https://") }
    }

    // Strictly O(1) memory-only lookups during composition — zero File.exists()/File.length() on Main Thread
    var mediaFile by remember(trimmedImage) {
        mutableStateOf<File?>(
            if (isManagedMedia) OfferCutoutRepository.peekGlobalCutoutFile(trimmedImage) else null
        )
    }
    var mediaResolveDone by remember(trimmedImage) {
        mutableStateOf(
            !isManagedMedia ||
                mediaFile != null ||
                OfferCutoutRepository.isKnownMissingGlobal(trimmedImage)
        )
    }
    var explicitFailed by remember(trimmedImage) {
        mutableStateOf(
            initialExplicit != null && FrontMkImageNegativeCache.Shared.isFailed(initialExplicit)
        )
    }
    var resolvedFromLink by remember(trimmedAffiliate) {
        mutableStateOf(
            LinkPhotoExtractor.peekGlobalPhoto(trimmedAffiliate)
                ?.takeUnless { FrontMkImageNegativeCache.Shared.isFailed(it) }
        )
    }
    var linkResolveDone by remember(trimmedAffiliate) {
        mutableStateOf(
            resolvedFromLink != null ||
                !trimmedAffiliate.startsWith("https://") ||
                LinkPhotoExtractor.isGloballyNegativeCached(trimmedAffiliate)
        )
    }
    var resolvedLinkFailed by remember(trimmedAffiliate) { mutableStateOf(false) }
    var isResolving by remember(trimmedImage, trimmedAffiliate) { mutableStateOf(false) }

    LaunchedEffect(trimmedImage, isManagedMedia) {
        if (isManagedMedia && mediaFile == null && !mediaResolveDone) {
            isResolving = true
            mediaFile = OfferCutoutRepository.resolveGlobalCutoutFile(trimmedImage)
            mediaResolveDone = true
            isResolving = false
        }
    }

    val mediaMissing = isManagedMedia && mediaResolveDone && mediaFile == null
    val needsLinkResolution =
        ((!isManagedMedia && (initialExplicit == null || explicitFailed)) || mediaMissing) &&
            resolvedFromLink == null &&
            !linkResolveDone &&
            trimmedAffiliate.startsWith("https://")

    LaunchedEffect(trimmedAffiliate, needsLinkResolution) {
        if (needsLinkResolution) {
            isResolving = true
            val found = LinkPhotoExtractor.resolveGlobalPhoto(trimmedAffiliate)
            if (found != null && !FrontMkImageNegativeCache.Shared.isFailed(found)) {
                resolvedFromLink = found
            }
            linkResolveDone = true
            isResolving = false
        }
    }

    val localModel = mediaFile
    val effectiveUrl = when {
        localModel != null -> null
        initialExplicit != null && !explicitFailed -> initialExplicit
        resolvedFromLink != null && !resolvedLinkFailed -> resolvedFromLink
        else -> null
    }

    when {
        localModel != null -> {
            val localRequest = remember(context, localModel.absolutePath, enableCrossfade, decodeSizePx) {
                ImageRequest.Builder(context)
                    .data(localModel)
                    .precision(Precision.INEXACT)
                    .allowHardware(true)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .apply {
                        if (decodeSizePx > 0) size(decodeSizePx, decodeSizePx)
                        if (enableCrossfade) crossfade(120) else crossfade(false)
                    }
                    .build()
            }
            Box(
                modifier = modifier,
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = localRequest,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp)
                )
            }
        }

        effectiveUrl != null -> {
            val remoteRequest = remember(context, effectiveUrl, enableCrossfade, decodeSizePx) {
                ImageRequest.Builder(context)
                    .data(effectiveUrl)
                    .diskCacheKey(FrontMkProductImagePreloader.canonicalDiskCacheKey(effectiveUrl))
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .allowHardware(true)
                    .precision(Precision.INEXACT)
                    .apply {
                        if (decodeSizePx > 0) size(decodeSizePx, decodeSizePx)
                        if (enableCrossfade) crossfade(120) else crossfade(false)
                    }
                    .build()
            }
            AsyncImage(
                model = remoteRequest,
                contentDescription = contentDescription,
                contentScale = contentScale,
                onError = {
                    FrontMkImageNegativeCache.Shared.markFailed(effectiveUrl)
                    if (effectiveUrl == initialExplicit && !explicitFailed) {
                        explicitFailed = true
                    } else if (effectiveUrl == resolvedFromLink && !resolvedLinkFailed) {
                        resolvedLinkFailed = true
                    }
                },
                modifier = modifier
            )
        }

        isResolving || (isManagedMedia && !mediaResolveDone) -> {
            val pulse = rememberInfiniteTransition(label = "smart_img_shimmer")
            val alphaState = pulse.animateFloat(
                initialValue = 0.25f,
                targetValue = 0.58f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 800),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "smart_img_alpha"
            )
            Box(
                modifier = modifier
                    .graphicsLayer { alpha = alphaState.value }
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.LocalOffer,
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(fallbackIconSize)
                )
            }
        }

        else -> {
            Box(
                modifier = modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.LocalOffer,
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(fallbackIconSize)
                )
            }
        }
    }
}

/**
 * Displays a user profile avatar stored either in private Cloudflare R2 (`r2://<mediaId>`)
 * or as a standard HTTPS photo URL, without synchronous Main-Thread disk I/O.
 */
@Composable
fun SmartProfileAvatarImage(
    photoUri: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    fallbackIconSize: Dp = 30.dp
) {
    val context = LocalContext.current
    val trimmed = remember(photoUri) { photoUri?.trim().orEmpty() }
    val isR2 = remember(trimmed) { CloudflareR2MediaRepository.isR2Uri(trimmed) }

    var r2File by remember(trimmed) {
        mutableStateOf<File?>(
            if (isR2) CloudflareR2MediaRepository.peekGlobalMediaFile(trimmed) else null
        )
    }

    LaunchedEffect(trimmed, isR2) {
        if (isR2 && r2File == null) {
            r2File = CloudflareR2MediaRepository.resolveGlobalMediaFile(trimmed)
        }
    }

    val model: Any? = when {
        isR2 -> r2File
        trimmed.startsWith("https://") -> trimmed
        else -> null
    }

    if (model != null) {
        val avatarRequest = remember(context, model) {
            ImageRequest.Builder(context)
                .data(model)
                .precision(Precision.INEXACT)
                .size(256, 256)
                .crossfade(120)
                .build()
        }
        AsyncImage(
            model = avatarRequest,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Filled.Person,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(fallbackIconSize)
            )
        }
    }
}
