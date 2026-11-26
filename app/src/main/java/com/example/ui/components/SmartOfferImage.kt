package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalOffer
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.remote.LinkPhotoExtractor

/**
 * Displays an offer's featured photo, automatically resolving it from [affiliateUrl]
 * whenever [imageUrl] is blank or fails to load — so offers never require a manual image URL.
 */
@Composable
fun SmartOfferImage(
    imageUrl: String,
    affiliateUrl: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    fallbackIconSize: Dp = 30.dp
) {
    val context = LocalContext.current
    val initialExplicit = remember(imageUrl) {
        imageUrl.trim().takeIf { it.startsWith("https://") }
    }
    var explicitFailed by remember(imageUrl, affiliateUrl) { mutableStateOf(false) }
    var resolvedFromLink by remember(affiliateUrl) {
        mutableStateOf(LinkPhotoExtractor.peekGlobalPhoto(affiliateUrl))
    }
    var isResolving by remember(affiliateUrl) { mutableStateOf(false) }

    val needsLinkResolution = (initialExplicit == null || explicitFailed) &&
        resolvedFromLink == null &&
        affiliateUrl.startsWith("https://")

    LaunchedEffect(affiliateUrl, needsLinkResolution) {
        if (needsLinkResolution) {
            isResolving = true
            resolvedFromLink = LinkPhotoExtractor.resolveGlobalPhoto(affiliateUrl)
            isResolving = false
        }
    }

    val effectiveUrl = when {
        initialExplicit != null && !explicitFailed -> initialExplicit
        resolvedFromLink != null -> resolvedFromLink
        else -> null
    }

    if (effectiveUrl != null) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(effectiveUrl)
                .crossfade(true)
                .build(),
            contentDescription = contentDescription,
            contentScale = contentScale,
            onError = {
                if (effectiveUrl == initialExplicit && !explicitFailed) {
                    explicitFailed = true
                }
            },
            modifier = modifier
        )
    } else if (isResolving) {
        val pulse = rememberInfiniteTransition(label = "smart_img_shimmer")
        val alpha by pulse.animateFloat(
            initialValue = 0.25f,
            targetValue = 0.58f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 750),
                repeatMode = RepeatMode.Reverse
            ),
            label = "smart_img_alpha"
        )
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = alpha * 0.25f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.LocalOffer,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = alpha),
                modifier = Modifier.size(fallbackIconSize)
            )
        }
    } else {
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
