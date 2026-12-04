package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.designsystem.LumeMotionTokens
import com.example.data.ads.FrontMkAdConfig
import com.example.data.ads.FrontMkAdInitState
import com.example.data.ads.FrontMkAdNetworkManager
import com.unity3d.services.banners.BannerView

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

/**
 * Discreet 320x50 Banner slot integrated exclusively into the 5-second external store redirect
 * transition. Features:
 * - Frosted editorial glass frame harmonizing with light/dark themes.
 * - Clear, non-intrusive "Publicidade" disclosure label for transparency and Play Policy compliance.
 * - Graceful 0dp collapse when offline or unfilled (no broken gaps or placeholder cards).
 * - Guaranteed [BannerView.destroy] cleanup on disposal to prevent memory leaks.
 */
@Composable
fun FrontMkAdBannerSlot(
    modifier: Modifier = Modifier,
    placementId: String = FrontMkAdConfig.bannerPlacementId
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findHostActivity() }
    val initState by FrontMkAdNetworkManager.initState.collectAsStateWithLifecycle()

    var bannerView by remember(activity, placementId) { mutableStateOf<BannerView?>(null) }
    var isBannerLoaded by remember(activity, placementId) { mutableStateOf(false) }

    // Safety net: ensure SDK initialization has started if not yet running.
    LaunchedEffect(initState) {
        if (initState == FrontMkAdInitState.IDLE) {
            FrontMkAdNetworkManager.initialize(context)
        }
    }

    // Create & load the BannerView once the SDK is ready; always destroy on leave.
    DisposableEffect(activity, initState, placementId) {
        if (activity == null || initState != FrontMkAdInitState.READY) {
            onDispose { }
        } else {
            val created = FrontMkAdNetworkManager.createAndLoadBanner(
                activity = activity,
                placementId = placementId,
                onLoaded = { isBannerLoaded = true },
                onFailed = { isBannerLoaded = false }
            )
            bannerView = created

            onDispose {
                isBannerLoaded = false
                bannerView = null
                runCatching {
                    created?.listener = null
                    (created?.parent as? ViewGroup)?.removeView(created)
                    created?.destroy()
                }
            }
        }
    }

    val disclosureLabel = stringResource(R.string.ad_disclosure_badge)
    val bannerA11yDesc = stringResource(R.string.ad_banner_content_description)

    AnimatedVisibility(
        visible = isBannerLoaded && bannerView != null,
        enter = fadeIn(LumeMotionTokens.gentleEffects()) +
            expandVertically(LumeMotionTokens.expressiveSpatial()),
        exit = fadeOut(tween(durationMillis = 200)) +
            shrinkVertically(tween(durationMillis = 200)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("frontmk_ad_banner_slot")
    ) {
        val currentBanner = bannerView
        if (currentBanner != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = bannerA11yDesc }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                                )
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = disclosureLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.3.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = FrontMkAdConfig.BANNER_WIDTH_DP.dp)
                            .height(FrontMkAdConfig.BANNER_HEIGHT_DP.dp)
                            .clip(RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                FrameLayout(ctx).apply {
                                    (currentBanner.parent as? ViewGroup)?.removeView(currentBanner)
                                    addView(
                                        currentBanner,
                                        FrameLayout.LayoutParams(
                                            FrameLayout.LayoutParams.WRAP_CONTENT,
                                            FrameLayout.LayoutParams.WRAP_CONTENT,
                                            android.view.Gravity.CENTER
                                        )
                                    )
                                }
                            },
                            update = { container ->
                                if (currentBanner.parent !== container) {
                                    (currentBanner.parent as? ViewGroup)?.removeView(currentBanner)
                                    container.removeAllViews()
                                    container.addView(
                                        currentBanner,
                                        FrameLayout.LayoutParams(
                                            FrameLayout.LayoutParams.WRAP_CONTENT,
                                            FrameLayout.LayoutParams.WRAP_CONTENT,
                                            android.view.Gravity.CENTER
                                        )
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(FrontMkAdConfig.BANNER_HEIGHT_DP.dp)
                        )
                    }
                }
            }
        }
    }
}
