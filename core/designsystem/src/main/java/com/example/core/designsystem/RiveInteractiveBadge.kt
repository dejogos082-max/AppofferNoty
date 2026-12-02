package com.example.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.rive.runtime.kotlin.RiveAnimationView
import com.example.core.model.RiveDealMood
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Interactive Rive state-machine badge with guaranteed zero-crash native Compose Canvas fallback.
 *
 * When [remoteRiveUrl] points to a valid HTTPS `.riv` asset (e.g., via Firebase Remote Config),
 * bytes are fetched asynchronously on [Dispatchers.IO] and loaded into a live [RiveAnimationView]
 * via [RiveAnimationView.setRiveBytes], wired to state-machine inputs (`isSaved`, `isInCart`,
 * `hasAlert`, `isFlash`, `pulse`). When offline or no remote `.riv` asset is configured, it runs
 * the identical interactive state machine on Compose Canvas with spring bursts and orbital rings.
 */
@Composable
fun RiveInteractiveDealBadge(
    mood: RiveDealMood,
    remoteRiveUrl: String = "",
    modifier: Modifier = Modifier,
    badgeSize: Dp = 46.dp,
    showPillLabel: Boolean = true,
    onTapFeedback: (() -> Unit)? = null
) {
    var tapCount by remember { mutableIntStateOf(0) }
    var riveLoadFailed by remember(remoteRiveUrl) { mutableStateOf(false) }
    var downloadedRiveBytes by remember(remoteRiveUrl) { mutableStateOf<ByteArray?>(null) }

    val hasValidRemoteRiveUrl = remoteRiveUrl.startsWith("https://") &&
        remoteRiveUrl.endsWith(".riv", ignoreCase = true)

    LaunchedEffect(remoteRiveUrl) {
        if (!hasValidRemoteRiveUrl) {
            downloadedRiveBytes = null
            return@LaunchedEffect
        }
        val bytes = withContext(Dispatchers.IO) {
            runCatching {
                val connection = (URL(remoteRiveUrl).openConnection() as? HttpURLConnection)
                    ?: return@runCatching null
                connection.connectTimeout = 5_000
                connection.readTimeout = 5_000
                connection.requestMethod = "GET"
                try {
                    if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                        connection.inputStream.use { input ->
                            val data = input.readBytes()
                            if (data.isNotEmpty() && data.size <= 2 * 1024 * 1024) data else null
                        }
                    } else {
                        null
                    }
                } finally {
                    connection.disconnect()
                }
            }.getOrNull()
        }
        if (bytes != null) {
            downloadedRiveBytes = bytes
        } else {
            riveLoadFailed = true
        }
    }

    val activeRiveBytes = downloadedRiveBytes?.takeIf { !riveLoadFailed }

    val accentColor by animateColorAsState(
        targetValue = when (mood) {
            RiveDealMood.FLASH_HOT -> MaterialTheme.colorScheme.primary
            RiveDealMood.SAVED -> MaterialTheme.colorScheme.primary
            RiveDealMood.CART_ADDED -> MaterialTheme.colorScheme.secondary
            RiveDealMood.ALERT_ACTIVE -> MaterialTheme.colorScheme.tertiary
            RiveDealMood.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "riveMoodAccent"
    )

    val burstProgress = remember { Animatable(0f) }
    LaunchedEffect(mood, tapCount) {
        burstProgress.snapTo(0f)
        burstProgress.animateTo(
            targetValue = 1f,
            animationSpec = LumeMotionTokens.defaultSpatial()
        )
    }

    val pulseScaleState = animateFloatAsState(
        targetValue = if (burstProgress.value < 0.45f) 1.12f else 1f,
        animationSpec = LumeMotionTokens.fastSpatial(),
        label = "riveBadgeScale"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "riveOrbit")
    val orbitAngleState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (mood == RiveDealMood.FLASH_HOT) 2400 else 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "riveOrbitAngle"
    )

    val badgeIcon = when (mood) {
        RiveDealMood.FLASH_HOT -> Icons.Filled.Bolt
        RiveDealMood.SAVED -> Icons.Filled.Favorite
        RiveDealMood.CART_ADDED -> Icons.Filled.ShoppingCart
        RiveDealMood.ALERT_ACTIVE -> Icons.Filled.NotificationsActive
        RiveDealMood.IDLE -> Icons.Filled.Verified
    }

    Surface(
        modifier = modifier
            .semantics { contentDescription = "Estado interativo Rive: ${mood.label}" }
            .clip(RoundedCornerShape(999.dp))
            .clickable(role = Role.Button) {
                tapCount++
                onTapFeedback?.invoke()
            },
        shape = RoundedCornerShape(999.dp),
        color = accentColor.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.38f))
    ) {
        Row(
            modifier = Modifier.padding(
                start = 6.dp,
                end = if (showPillLabel) 12.dp else 6.dp,
                top = 4.dp,
                bottom = 4.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(badgeSize)
                    .graphicsLayer {
                        val s = pulseScaleState.value
                        scaleX = s
                        scaleY = s
                    },
                contentAlignment = Alignment.Center
            ) {
                if (activeRiveBytes != null) {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape),
                        factory = { ctx ->
                            RiveAnimationView(ctx).apply {
                                try {
                                    app.rive.runtime.kotlin.core.Rive.init(ctx.applicationContext)
                                    setRiveBytes(
                                        bytes = activeRiveBytes,
                                        stateMachineName = "DealStateMachine",
                                        autoplay = true
                                    )
                                } catch (_: Throwable) {
                                    riveLoadFailed = true
                                }
                            }
                        },
                        update = { view ->
                            try {
                                view.setBooleanState("DealStateMachine", "isSaved", mood == RiveDealMood.SAVED)
                                view.setBooleanState("DealStateMachine", "isInCart", mood == RiveDealMood.CART_ADDED)
                                view.setBooleanState("DealStateMachine", "hasAlert", mood == RiveDealMood.ALERT_ACTIVE)
                                view.setBooleanState("DealStateMachine", "isFlash", mood == RiveDealMood.FLASH_HOT)
                                if (tapCount > 0) {
                                    view.fireState("DealStateMachine", "pulse")
                                }
                            } catch (_: Throwable) {
                                riveLoadFailed = true
                            }
                        }
                    )
                } else {
                    // Interactive native Canvas State-Machine fallback
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val radius = size.minDimension / 2f
                        val center = Offset(size.width / 2f, size.height / 2f)

                        // Soft inner disc
                        drawCircle(
                            color = accentColor.copy(alpha = 0.16f),
                            radius = radius * 0.68f,
                            center = center
                        )

                        // Rotating orbital arc (read in Draw phase — 0 recompositions/sec)
                        val arcInset = radius * 0.16f
                        drawArc(
                            color = accentColor,
                            startAngle = orbitAngleState.value,
                            sweepAngle = if (mood == RiveDealMood.IDLE) 110f else 220f,
                            useCenter = false,
                            topLeft = Offset(arcInset, arcInset),
                            size = Size(size.width - arcInset * 2f, size.height - arcInset * 2f),
                            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                        )

                        // Radial spark particles on state transition / tap
                        val p = burstProgress.value
                        if (p in 0.02f..0.96f) {
                            val particleAlpha = (1f - p).coerceIn(0f, 1f)
                            val particleCount = 6
                            for (i in 0 until particleCount) {
                                val angleRad = (i * (360.0 / particleCount) + orbitAngleState.value * 0.25) * PI / 180.0
                                val dist = radius * (0.48f + 0.48f * p)
                                val px = center.x + (cos(angleRad) * dist).toFloat()
                                val py = center.y + (sin(angleRad) * dist).toFloat()
                                drawCircle(
                                    color = accentColor.copy(alpha = particleAlpha),
                                    radius = (2.4.dp.toPx() * (1f - p * 0.5f)).coerceAtLeast(1f),
                                    center = Offset(px, py)
                                )
                            }
                        }
                    }

                    Icon(
                        imageVector = badgeIcon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(badgeSize * 0.44f)
                    )
                }
            }

            if (showPillLabel) {
                Text(
                    text = mood.label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor
                )
            }
        }
    }
}
