package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.auth.attemptAutoSignIn
import com.example.core.designsystem.LumeMotionTokens
import com.example.core.designsystem.frontMkElasticPress
import com.example.core.designsystem.rememberReducedMotionEnabled
import com.example.ui.components.UnifiedAuthPanel
import com.example.ui.components.resolveAuthContrastForeground
import com.example.ui.components.resolveEditorialSafeAccent
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val reducedMotion = rememberReducedMotionEnabled()

    var headerVisible by remember { mutableStateOf(reducedMotion) }
    var panelVisible by remember { mutableStateOf(reducedMotion) }

    LaunchedEffect(Unit) {
        headerVisible = true
        panelVisible = true
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = { /* Show interactive sign-in / sign-up options */ }
        )
    }

    val colorScheme = MaterialTheme.colorScheme
    val isDarkTheme = colorScheme.background.luminance() < 0.5f
    val primaryGlow = colorScheme.primary.copy(alpha = if (isDarkTheme) 0.22f else 0.14f)
    val secondaryGlow = colorScheme.tertiary.copy(alpha = if (isDarkTheme) 0.18f else 0.12f)

    val ambientTransition = rememberInfiniteTransition(label = "auth_glass_ambient")
    val auraAngle by ambientTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "auth_glass_aura_angle"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background)
            .drawWithCache {
                val r1 = size.maxDimension * 0.55f
                val r2 = size.maxDimension * 0.48f
                val b1 = Brush.radialGradient(
                    colors = listOf(primaryGlow, Color.Transparent),
                    center = Offset.Zero,
                    radius = r1
                )
                val b2 = Brush.radialGradient(
                    colors = listOf(secondaryGlow, Color.Transparent),
                    center = Offset.Zero,
                    radius = r2
                )
                onDrawBehind {
                    val phase = if (reducedMotion) 0f else auraAngle
                    translate(
                        left = size.width * (0.82f + cos(phase) * 0.10f),
                        top = size.height * (0.14f + sin(phase) * 0.06f)
                    ) {
                        drawCircle(brush = b1, radius = r1, center = Offset.Zero)
                    }
                    translate(
                        left = size.width * (0.16f + sin(phase * 0.8f) * 0.09f),
                        top = size.height * (0.78f + cos(phase * 0.8f) * 0.07f)
                    ) {
                        drawCircle(brush = b2, radius = r2, center = Offset.Zero)
                    }
                }
            }
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_editorial_hero_1795673231035),
            contentDescription = "Capa FrontMK Offers",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .align(Alignment.TopCenter)
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            colorScheme.background.copy(alpha = if (isDarkTheme) 0.52f else 0.28f),
                            colorScheme.background.copy(alpha = if (isDarkTheme) 0.88f else 0.82f),
                            colorScheme.background.copy(alpha = 0.97f),
                            colorScheme.background
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp)
                .widthIn(max = 560.dp)
                .align(Alignment.Center),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            val badgeBg = resolveEditorialSafeAccent(
                primary = colorScheme.primary,
                darkEditorial = isDarkTheme
            )
            val badgeFg = resolveAuthContrastForeground(
                background = badgeBg,
                preferred = colorScheme.onPrimary
            )

            AnimatedVisibility(
                visible = headerVisible,
                enter = fadeIn(LumeMotionTokens.gentleEffects()) +
                    slideInVertically(
                        animationSpec = LumeMotionTokens.defaultSpatial(),
                        initialOffsetY = { -it / 3 }
                    )
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = badgeBg,
                        shadowElevation = if (isDarkTheme) 0.dp else 2.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = badgeFg,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "FRONTMK OFFERS",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = badgeFg
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    Text(
                        text = stringResource(R.string.auth_headline),
                        style = MaterialTheme.typography.displayLarge,
                        color = colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.auth_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }

            AnimatedVisibility(
                visible = panelVisible,
                enter = fadeIn(LumeMotionTokens.gentleEffects()) +
                    slideInVertically(
                        animationSpec = LumeMotionTokens.slowSpatial(),
                        initialOffsetY = { it / 8 }
                    )
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    UnifiedAuthPanel(
                        onAuthSuccess = onAuthSuccess,
                        darkEditorial = false,
                        useGlassContainer = true
                    )

                    Text(
                        text = stringResource(R.string.auth_footer_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoogleSignInPromptSheet(
    reason: String,
    onDismiss: () -> Unit,
    onAuthSuccess: () -> Unit
) {
    var isBusy by remember { mutableStateOf(false) }
    val colorScheme = MaterialTheme.colorScheme
    val isDarkTheme = colorScheme.background.luminance() < 0.5f

    ModalBottomSheet(
        onDismissRequest = { if (!isBusy) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colorScheme.surfaceContainerLow,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = colorScheme.outlineVariant.copy(alpha = 0.85f)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.28f)),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.LockOpen,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Entrar ou criar conta",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = colorScheme.onSurface
                    )
                    Text(
                        text = reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }

            UnifiedAuthPanel(
                onAuthSuccess = onAuthSuccess,
                darkEditorial = false,
                testTagPrefix = "sheet_",
                useGlassContainer = true,
                onBusyChange = { isBusy = it }
            )

            val guestCtaColor = resolveAuthContrastForeground(
                background = colorScheme.surfaceContainerLow,
                preferred = if (isDarkTheme) colorScheme.onSurfaceVariant else colorScheme.primary
            )
            val guestInteraction = remember { MutableInteractionSource() }
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy,
                interactionSource = guestInteraction,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .frontMkElasticPress(interactionSource = guestInteraction, pressedScale = 0.97f)
                    .testTag("sheet_continue_guest_button")
            ) {
                Text(
                    text = "Continuar sem login",
                    style = MaterialTheme.typography.labelLarge,
                    color = guestCtaColor
                )
            }

            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
fun GuestSignInCard(
    title: String,
    subtitle: String,
    highlights: List<String>,
    onAuthSuccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val isDarkTheme = colorScheme.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotionEnabled()
    var cardVisible by remember { mutableStateOf(reducedMotion) }

    LaunchedEffect(Unit) {
        cardVisible = true
    }

    val topHighlight = if (isDarkTheme) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.55f)
    val accentGlow = colorScheme.primary.copy(alpha = if (isDarkTheme) 0.14f else 0.08f)
    val secondaryGlow = colorScheme.tertiary.copy(alpha = if (isDarkTheme) 0.10f else 0.06f)

    AnimatedVisibility(
        visible = cardVisible,
        enter = fadeIn(LumeMotionTokens.gentleEffects()) +
            slideInVertically(
                animationSpec = LumeMotionTokens.defaultSpatial(),
                initialOffsetY = { it / 12 }
            ),
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = colorScheme.surfaceContainerLow.copy(alpha = if (isDarkTheme) 0.90f else 0.94f),
            border = BorderStroke(
                1.dp,
                colorScheme.outlineVariant.copy(alpha = if (isDarkTheme) 0.60f else 0.85f)
            ),
            shadowElevation = if (isDarkTheme) 0.dp else 4.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawWithCache {
                        val rim = Brush.verticalGradient(
                            colors = listOf(topHighlight, Color.Transparent),
                            startY = 0f,
                            endY = size.height * 0.22f
                        )
                        val orb1 = Brush.radialGradient(
                            colors = listOf(accentGlow, Color.Transparent),
                            center = Offset(size.width * 0.90f, size.height * 0.06f),
                            radius = size.maxDimension * 0.65f
                        )
                        val orb2 = Brush.radialGradient(
                            colors = listOf(secondaryGlow, Color.Transparent),
                            center = Offset(size.width * 0.10f, size.height * 0.92f),
                            radius = size.maxDimension * 0.50f
                        )
                        onDrawBehind {
                            drawRect(brush = orb1)
                            drawRect(brush = orb2)
                            drawRect(brush = rim)
                        }
                    }
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.25f)),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = colorScheme.onSurface
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (highlights.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colorScheme.surface.copy(alpha = if (isDarkTheme) 0.45f else 0.72f),
                            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.55f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                highlights.forEach { item ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.VerifiedUser,
                                            contentDescription = null,
                                            tint = colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = item,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    UnifiedAuthPanel(
                        onAuthSuccess = onAuthSuccess,
                        darkEditorial = false,
                        testTagPrefix = "guest_",
                        useGlassContainer = false
                    )
                }
            }
        }
    }
}
