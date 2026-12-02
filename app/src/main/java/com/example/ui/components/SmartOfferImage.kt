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
import coil.request.ImageRequest
import coil.size.Precision
import com.example.data.remote.LinkPhotoExtractor
import com.example.data.repository.CloudflareR2MediaRepository
import com.example.data.repository.OfferCutoutRepository
import java.io.File

/**
 * Displays an offer's featured photo with memorized Coil GPU ImageRequests and draw-phase shimmer,
 * seamlessly supporting:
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
    fallbackIconSize: Dp = 30.dp
) {
    val context = LocalContext.current
    val trimmedImage = remember(imageUrl) { imageUrl.trim() }
    val isManagedMedia = remember(trimmedImage) { OfferCutoutRepository.isCutoutUri(trimmedImage) }
    val initialExplicit = remember(trimmedImage) {
        trimmedImage.takeIf { it.startsWith("https://") }
    }

    var mediaFile by remember(trimmedImage) {
        mutableStateOf<File?>(
            if (isManagedMedia) OfferCutoutRepository.peekGlobalCutoutFile(trimmedImage) else null
        )
    }
    var mediaResolveDone by remember(trimmedImage) {
        mutableStateOf(!isManagedMedia || mediaFile != null)
    }
    var explicitFailed by remember(trimmedImage, affiliateUrl) { mutableStateOf(false) }
    var resolvedFromLink by remember(affiliateUrl) {
        mutableStateOf(LinkPhotoExtractor.peekGlobalPhoto(affiliateUrl))
    }
    var isResolving by remember(trimmedImage, affiliateUrl) { mutableStateOf(false) }

    LaunchedEffect(trimmedImage, isManagedMedia) {
        if (isManagedMedia && mediaFile == null) {
            isResolving = true
            mediaFile = OfferCutoutRepository.resolveGlobalCutoutFile(trimmedImage)
            mediaResolveDone = true
            isResolving = false
        }
    }

    val mediaMissing = isManagedMedia && mediaResolveDone && mediaFile == null
    val needsLinkResolution = ((!isManagedMedia && (initialExplicit == null || explicitFailed)) || mediaMissing) &&
        resolvedFromLink == null &&
        affiliateUrl.startsWith("https://")

    LaunchedEffect(affiliateUrl, needsLinkResolution) {
        if (needsLinkResolution) {
            isResolving = true
            resolvedFromLink = LinkPhotoExtractor.resolveGlobalPhoto(affiliateUrl)
            isResolving = false
        }
    }

    val localModel = mediaFile?.takeIf { it.exists() && it.length() > 0L }
    val effectiveUrl = when {
        localModel != null -> null
        initialExplicit != null && !explicitFailed -> initialExplicit
        resolvedFromLink != null -> resolvedFromLink
        else -> null
    }

    when {
        localModel != null -> {
            val localRequest = remember(context, localModel.absolutePath) {
                ImageRequest.Builder(context)
                    .data(localModel)
                    .precision(Precision.INEXACT)
                    .crossfade(120)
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
            val remoteRequest = remember(context, effectiveUrl) {
                ImageRequest.Builder(context)
                    .data(effectiveUrl)
                    .precision(Precision.INEXACT)
                    .crossfade(120)
                    .build()
            }
            AsyncImage(
                model = remoteRequest,
                contentDescription = contentDescription,
                contentScale = contentScale,
                onError = {
                    if (effectiveUrl == initialExplicit && !explicitFailed) {
                        explicitFailed = true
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
 * or as a standard Google/HTTPS photo URL.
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
        isR2 -> r2File?.takeIf { it.exists() && it.length() > 0L }
        trimmed.startsWith("https://") -> trimmed
        else -> null
    }

    if (model != null) {
        val avatarRequest = remember(context, model) {
            ImageRequest.Builder(context)
                .data(model)
                .precision(Precision.INEXACT)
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
