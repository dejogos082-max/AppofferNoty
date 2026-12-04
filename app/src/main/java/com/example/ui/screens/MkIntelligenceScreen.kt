package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ThumbDownOffAlt
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.ThumbUpOffAlt
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.designsystem.LumeMotionTokens
import com.example.core.designsystem.frontMkElasticPress
import com.example.core.designsystem.rememberReducedMotionEnabled
import com.example.data.model.AffiliateOffer
import com.example.domain.intelligence.MkChatMessage
import com.example.domain.intelligence.MkGeminiTransportMode
import com.example.domain.intelligence.MkIntelligenceUiState
import com.example.domain.intelligence.MkKnowledgePackTier
import com.example.domain.intelligence.MkReasoningDisplayMode
import com.example.domain.intelligence.MkResponseVisualBlock
import com.example.domain.intelligence.MkRichResponseFormatter
import com.example.domain.intelligence.MkStyledTextSegment
import com.example.ui.components.MkAuraCardBackdrop
import com.example.ui.components.MkAuraPalette
import com.example.ui.components.MkFluidAuraOrb
import com.example.ui.components.mkAuraLuminanceBorder
import com.example.ui.components.resolveAuthContrastForeground
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Aura Gradient palette (Blue / Violet / Cyan fluid aurora behind MK Intelligence)
private val AuraBlue = Color(0xFF2563EB)
private val AuraViolet = Color(0xFF7C3AED)
private val AuraCyan = Color(0xFF06B6D4)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MkIntelligenceScreen(
    state: MkIntelligenceUiState,
    favoriteIds: Set<String>,
    cartItemIds: Set<String>,
    alertOfferIds: Set<String>,
    onSubmitQuery: (String) -> Unit,
    onTeachPreference: (String) -> Unit,
    onDeletePersonalMemory: (String) -> Unit,
    onSelectKnowledgePackTier: (MkKnowledgePackTier) -> Unit,
    onClearKnowledgePack: () -> Unit,
    onResetConversation: () -> Unit,
    onOpenRecommendation: (AffiliateOffer, Boolean) -> Unit,
    onToggleFavorite: (AffiliateOffer) -> Unit,
    onAddToCart: (AffiliateOffer) -> Unit,
    onToggleAlert: (AffiliateOffer) -> Unit,
    onCancelGeneration: () -> Unit = {},
    onSelectReasoningDisplayMode: (MkReasoningDisplayMode) -> Unit = {},
    onSelectGeminiTransportMode: (MkGeminiTransportMode) -> Unit = {},
    onSubmitMessageFeedback: (String, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    var showMemorySheet by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val seenMessageIds = remember { HashSet<String>() }

    val primaryBg = MaterialTheme.colorScheme.primary
    val primaryFg = resolveAuthContrastForeground(primaryBg, MaterialTheme.colorScheme.onPrimary)

    LaunchedEffect(state.messages.size, state.isAnalyzing, state.activeThinkingSteps.size) {
        val targetIndex = state.messages.size + (if (state.isAnalyzing) 0 else -1)
        if (targetIndex >= 0) {
            listState.animateScrollToItem(targetIndex)
        }
    }

    fun sendCurrentPrompt() {
        val clean = inputText.trim()
        if (clean.isBlank() || state.isAnalyzing) return
        inputText = ""
        focusManager.clearFocus()
        onSubmitQuery(clean)
    }

    if (showMemorySheet) {
        MkMemoryViewerSheet(
            globalMemories = state.globalMemories,
            personalMemories = state.personalMemories,
            totalMemoryCount = state.totalMemoryCount,
            knowledgePackStatus = state.knowledgePackStatus,
            localModelStatus = state.localModelStatus,
            onTeachPreference = onTeachPreference,
            onDeletePersonalMemory = onDeletePersonalMemory,
            onSelectKnowledgePackTier = onSelectKnowledgePackTier,
            onClearKnowledgePack = onClearKnowledgePack,
            onDismiss = { showMemorySheet = false }
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("mk_intelligence_screen")
    ) {
        // Animated fluid Blue / Violet / Cyan Aura Gradient background
        MkAuraGradientBackground(
            isThinking = state.isAnalyzing || state.isStreamingResponse,
            modifier = Modifier
                .fillMaxSize()
                .testTag("mk_aura_gradient_bg")
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            // 1. Minimalist Aura Header — zero manual category/source HUD controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        MkFluidAuraOrb(
                            size = 44.dp,
                            active = state.isAnalyzing || state.isStreamingResponse,
                            accentColor = MaterialTheme.colorScheme.primary,
                            showPulseWaves = state.isAnalyzing || state.isStreamingResponse,
                            contentDescription = "MK Intelligence"
                        )

                        Column {
                            Text(
                                text = "MK Intelligence",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (state.isAnalyzing) {
                                    state.currentThinkingLabel.ifBlank { "Pensando na resposta…" }
                                } else {
                                    "Seleção automática de fontes e categorias"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                            border = BorderStroke(
                                width = 0.9.dp,
                                color = AuraBlue.copy(alpha = 0.32f)
                            ),
                            modifier = Modifier
                                .height(36.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { showMemorySheet = true }
                                .testTag("mk_open_memory_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.BookmarkAdded,
                                    contentDescription = "Abrir memória",
                                    tint = AuraBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Memória",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        IconButton(
                            onClick = onResetConversation,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("mk_reset_chat_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Nova conversa",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Compact Firebase AI Logic status & thinking visibility pill row
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mk_firebase_status_row")
                ) {
                    item(key = "gemini_badge") {
                        val modelStatus = state.localModelStatus
                        val speedSuffix = if (modelStatus.lastTokensPerSecond > 0.0) {
                            " • ${String.format("%.0f", modelStatus.lastTokensPerSecond)} tok/s"
                        } else ""
                        val statusText = if (state.isDeviceOffline) {
                            "Sem conexão • ${state.geminiTransportMode.shortLabel}"
                        } else {
                            "${modelStatus.activeGeminiModelLabel} • ${state.geminiTransportMode.shortLabel}$speedSuffix"
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.74f),
                            border = BorderStroke(0.9.dp, AuraViolet.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { showMemorySheet = true }
                                .testTag("mk_gemini_status_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = "Motor Gemini",
                                    tint = AuraViolet,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    item(key = "gemini_transport_toggle") {
                        val nextMode = state.geminiTransportMode.nextMode()
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.74f),
                            border = BorderStroke(0.9.dp, AuraCyan.copy(alpha = 0.42f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onSelectGeminiTransportMode(nextMode) }
                                .testTag("mk_gemini_transport_selector")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Hub,
                                    contentDescription = "Alternar modo de conexão Gemini",
                                    tint = AuraCyan,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Via: ${state.geminiTransportMode.shortLabel}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    item(key = "reasoning_display_mode_chip") {
                        val modes = MkReasoningDisplayMode.entries
                        val nextMode = modes[(modes.indexOf(state.reasoningDisplayMode) + 1) % modes.size]
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                            border = BorderStroke(0.9.dp, AuraCyan.copy(alpha = 0.38f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onSelectReasoningDisplayMode(nextMode) }
                                .testTag("mk_reasoning_display_mode_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Visibility,
                                    contentDescription = "Modo de visualização do pensamento",
                                    tint = AuraCyan,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = state.reasoningDisplayMode.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // 2. Chat Timeline floating over the Aura Gradient
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("mk_chat_timeline"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(
                    items = state.messages,
                    key = { it.id },
                    contentType = { if (it.isUser) "mk_user_msg" else "mk_ai_msg" }
                ) { msg ->
                    val shouldAnimateEntrance = remember(msg.id) {
                        val isNew = !seenMessageIds.contains(msg.id) && msg.id != "mk_welcome"
                        seenMessageIds.add(msg.id)
                        isNew
                    }
                    MkChatBubbleItem(
                        message = msg,
                        animateEntrance = shouldAnimateEntrance,
                        reasoningDisplayMode = state.reasoningDisplayMode,
                        favoriteIds = favoriteIds,
                        cartItemIds = cartItemIds,
                        alertOfferIds = alertOfferIds,
                        onPromptChipClick = { prompt ->
                            focusManager.clearFocus()
                            onSubmitQuery(prompt)
                        },
                        onOpenRecommendation = onOpenRecommendation,
                        onToggleFavorite = onToggleFavorite,
                        onAddToCart = onAddToCart,
                        onToggleAlert = onToggleAlert,
                        onSubmitFeedback = onSubmitMessageFeedback
                    )
                }

                if (state.isAnalyzing) {
                    item(key = "mk_analyzing_indicator", contentType = "mk_analyzing") {
                        if (state.reasoningDisplayMode == MkReasoningDisplayMode.DISCRETE_TYPING) {
                            MkDiscreteTypingIndicator(
                                currentLabel = state.currentThinkingLabel,
                                backendLabel = state.localModelStatus.activeBackend
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (state.activeExecutedTools.isNotEmpty() &&
                                    (state.reasoningDisplayMode == MkReasoningDisplayMode.ALL_INTEGRATED ||
                                        state.reasoningDisplayMode == MkReasoningDisplayMode.TOOL_CHIPS_ONLY)
                                ) {
                                    MkExecutedToolsChipsRow(tools = state.activeExecutedTools)
                                }
                                MkGeminiThinkingLiveCard(
                                    currentLabel = state.currentThinkingLabel,
                                    liveSteps = state.activeThinkingSteps
                                )
                            }
                        }
                    }
                }
            }

            // 3. Translucent Floating Input Bar
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = 6.dp,
                        bottom = if (isImeVisible) 10.dp else 94.dp
                    )
                    .navigationBarsPadding(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.84f),
                border = BorderStroke(
                    width = 1.dp,
                    brush = Brush.horizontalGradient(
                        listOf(
                            AuraBlue.copy(alpha = 0.35f),
                            AuraViolet.copy(alpha = 0.35f),
                            AuraCyan.copy(alpha = 0.35f)
                        )
                    )
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = {
                            Text(
                                text = "Converse livremente ou peça uma oferta…",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { sendCurrentPrompt() }),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mk_prompt_input")
                    )

                    AnimatedContent(
                        targetState = state.isAnalyzing || state.isStreamingResponse,
                        transitionSpec = {
                            (scaleIn(initialScale = 0.72f, animationSpec = LumeMotionTokens.iconPopSpring()) + fadeIn())
                                .togetherWith(scaleOut(targetScale = 0.72f, animationSpec = LumeMotionTokens.fastSpatial()) + fadeOut())
                        },
                        label = "mkComposerActionMorph"
                    ) { isBusy ->
                        if (isBusy) {
                            val cancelInteraction = remember { MutableInteractionSource() }
                            Surface(
                                onClick = onCancelGeneration,
                                interactionSource = cancelInteraction,
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier
                                    .size(48.dp)
                                    .frontMkElasticPress(interactionSource = cancelInteraction, pressedScale = 0.88f)
                                    .testTag("mk_cancel_generation_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Cancelar geração",
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        } else {
                            val sendInteraction = remember { MutableInteractionSource() }
                            Surface(
                                onClick = { sendCurrentPrompt() },
                                enabled = inputText.isNotBlank(),
                                interactionSource = sendInteraction,
                                shape = CircleShape,
                                color = if (inputText.isNotBlank()) {
                                    AuraBlue
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .frontMkElasticPress(interactionSource = sendInteraction, pressedScale = 0.88f)
                                    .testTag("mk_send_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Enviar pergunta",
                                        tint = if (inputText.isNotBlank()) {
                                            Color.White
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Animated fluid Blue / Violet / Cyan Aura Gradient canvas rendered behind MK Intelligence.
 * Uses smooth orbital motion and subtle breathing luminescence that intensifies slightly while
 * Gemini is actively reasoning or streaming.
 */
@Composable
private fun MkAuraGradientBackground(
    isThinking: Boolean,
    modifier: Modifier = Modifier
) {
    val baseColor = MaterialTheme.colorScheme.background
    val transition = rememberInfiniteTransition(label = "mk_aura_transition")

    // Keep State<Float> references (no `by` delegation) so reads happen ONLY in the Draw phase (0 recompositions/sec)
    val orbitPhaseState = transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = EaseInOutSine),
            repeatMode = RepeatMode.Restart
        ),
        label = "aura_orbit_phase"
    )

    val breathScaleState = transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5_800, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aura_breath_scale"
    )

    val intensity = if (isThinking) 1.38f else 1.0f

    Box(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val minDim = minOf(w, h).coerceAtLeast(1f)

            val blueRadius = minDim * 0.78f
            val violetRadius = minDim * 0.72f
            val cyanRadius = minDim * 0.74f

            // Pre-allocate radial shaders ONCE at origin; moved & scaled via pure GPU matrices each frame
            val blueBrush = Brush.radialGradient(
                colors = listOf(
                    AuraBlue.copy(alpha = (0.24f * intensity).coerceAtMost(0.42f)),
                    AuraBlue.copy(alpha = (0.09f * intensity).coerceAtMost(0.18f)),
                    Color.Transparent
                ),
                center = Offset.Zero,
                radius = blueRadius
            )
            val violetBrush = Brush.radialGradient(
                colors = listOf(
                    AuraViolet.copy(alpha = (0.22f * intensity).coerceAtMost(0.38f)),
                    AuraViolet.copy(alpha = (0.08f * intensity).coerceAtMost(0.16f)),
                    Color.Transparent
                ),
                center = Offset.Zero,
                radius = violetRadius
            )
            val cyanBrush = Brush.radialGradient(
                colors = listOf(
                    AuraCyan.copy(alpha = (0.22f * intensity).coerceAtMost(0.36f)),
                    AuraCyan.copy(alpha = (0.08f * intensity).coerceAtMost(0.15f)),
                    Color.Transparent
                ),
                center = Offset.Zero,
                radius = cyanRadius
            )

            onDrawBehind {
                drawRect(color = baseColor)

                val orbitPhase = orbitPhaseState.value
                val breathScale = breathScaleState.value
                val inverseBreath = 2.02f - breathScale

                // Orb 1: Deep Electric Blue
                withTransform({
                    translate(
                        left = w * (0.24f + 0.14f * cos(orbitPhase)),
                        top = h * (0.18f + 0.08f * sin(orbitPhase * 1.1f))
                    )
                    scale(scaleX = breathScale, scaleY = breathScale, pivot = Offset.Zero)
                }) {
                    drawCircle(brush = blueBrush, radius = blueRadius, center = Offset.Zero)
                }

                // Orb 2: Luminous Violet
                withTransform({
                    translate(
                        left = w * (0.78f + 0.12f * sin(orbitPhase + 1.2f)),
                        top = h * (0.34f + 0.12f * cos(orbitPhase * 0.85f))
                    )
                    scale(scaleX = inverseBreath, scaleY = inverseBreath, pivot = Offset.Zero)
                }) {
                    drawCircle(brush = violetBrush, radius = violetRadius, center = Offset.Zero)
                }

                // Orb 3: Fluid Cyan
                withTransform({
                    translate(
                        left = w * (0.48f + 0.18f * cos(orbitPhase + 2.4f)),
                        top = h * (0.78f + 0.08f * sin(orbitPhase))
                    )
                    scale(scaleX = breathScale, scaleY = breathScale, pivot = Offset.Zero)
                }) {
                    drawCircle(brush = cyanBrush, radius = cyanRadius, center = Offset.Zero)
                }
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MkChatBubbleItem(
    message: MkChatMessage,
    animateEntrance: Boolean,
    reasoningDisplayMode: MkReasoningDisplayMode,
    favoriteIds: Set<String>,
    cartItemIds: Set<String>,
    alertOfferIds: Set<String>,
    onPromptChipClick: (String) -> Unit,
    onOpenRecommendation: (AffiliateOffer, Boolean) -> Unit,
    onToggleFavorite: (AffiliateOffer) -> Unit,
    onAddToCart: (AffiliateOffer) -> Unit,
    onToggleAlert: (AffiliateOffer) -> Unit,
    onSubmitFeedback: (String, Boolean) -> Unit
) {
    val reducedMotion = rememberReducedMotionEnabled()
    val entranceProgress = remember(message.id) {
        Animatable(if (animateEntrance && !reducedMotion) 0f else 1f)
    }
    LaunchedEffect(message.id) {
        if (animateEntrance && !reducedMotion && entranceProgress.value < 1f) {
            entranceProgress.animateTo(
                targetValue = 1f,
                animationSpec = LumeMotionTokens.expressiveSpatial()
            )
        }
    }
    val bubbleEntranceModifier = if (entranceProgress.value < 0.999f) {
        Modifier.graphicsLayer {
            val p = entranceProgress.value
            alpha = p.coerceIn(0f, 1f)
            translationY = (1f - p) * 14.dp.toPx()
            val s = 0.96f + 0.04f * p
            scaleX = s
            scaleY = s
        }
    } else {
        Modifier
    }

    val clipboardManager = LocalClipboardManager.current
    var copiedRecently by remember(message.id) { mutableStateOf(false) }
    LaunchedEffect(copiedRecently) {
        if (copiedRecently) {
            delay(2_000L)
            copiedRecently = false
        }
    }
    val formattedTime = remember(message.timestampMillis) {
        formatMkMessageClockTime(message.timestampMillis)
    }

    if (message.isUser) {
        val userShape = RoundedCornerShape(
            topStart = 20.dp,
            topEnd = 20.dp,
            bottomStart = 20.dp,
            bottomEnd = 6.dp
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(bubbleEntranceModifier),
            horizontalArrangement = Arrangement.End
        ) {
            Surface(
                shape = userShape,
                color = Color.Transparent,
                border = BorderStroke(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.34f),
                            AuraCyan.copy(alpha = 0.18f)
                        )
                    )
                ),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .testTag("mk_user_message_card_${message.id}")
            ) {
                Column(
                    modifier = Modifier
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    AuraBlue,
                                    AuraViolet
                                )
                            )
                        )
                        .padding(horizontal = 15.dp, vertical = 11.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                        color = Color.White
                    )
                    if (formattedTime.isNotBlank()) {
                        Text(
                            text = formattedTime,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.align(Alignment.End)
                        )
                    }
                }
            }
        }
    } else {
        val assistantShape = RoundedCornerShape(
            topStart = 8.dp,
            topEnd = 22.dp,
            bottomStart = 22.dp,
            bottomEnd = 22.dp
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(bubbleEntranceModifier),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(assistantShape)
                    .mkAuraLuminanceBorder(
                        active = message.isStreaming,
                        cornerRadius = 22.dp,
                        accentColor = AuraBlue,
                        activeStrokeWidth = 1.6.dp,
                        calmStrokeWidth = 1.dp
                    )
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.86f))
                    .testTag("mk_assistant_message_card_${message.id}")
            ) {
                if (message.isStreaming) {
                    MkAuraCardBackdrop(
                        active = true,
                        accentColor = AuraBlue,
                        intensity = 0.15f,
                        modifier = Modifier.matchParentSize()
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Editorial header row with mini Aura orb + discreet status pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            MkFluidAuraOrb(
                                size = 24.dp,
                                active = message.isStreaming,
                                accentColor = AuraBlue,
                                showPulseWaves = false,
                                contentDescription = null
                            )
                            Text(
                                text = "MK Intelligence",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (message.isStreaming) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MkAuraPalette.Sapphire.copy(alpha = 0.14f),
                                    border = BorderStroke(0.75.dp, MkAuraPalette.Cyan.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = "Respondendo",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MkAuraPalette.Sapphire,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        val statusChipText = remember(
                            message.modelBackendUsed,
                            message.tokensPerSecond,
                            formattedTime
                        ) {
                            buildString {
                                if (message.tokensPerSecond > 0.0) {
                                    append("${String.format("%.0f", message.tokensPerSecond)} tok/s")
                                } else if (message.modelBackendUsed.isNotBlank()) {
                                    append(message.modelBackendUsed.take(18))
                                }
                                if (formattedTime.isNotBlank()) {
                                    if (isNotEmpty()) append(" • ")
                                    append(formattedTime)
                                }
                            }
                        }
                        if (statusChipText.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f)
                            ) {
                                Text(
                                    text = statusChipText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    HorizontalDivider(
                        thickness = 0.7.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )

                    val showToolChips = message.executedTools.isNotEmpty() &&
                        (reasoningDisplayMode == MkReasoningDisplayMode.ALL_INTEGRATED ||
                            reasoningDisplayMode == MkReasoningDisplayMode.TOOL_CHIPS_ONLY)
                    if (showToolChips) {
                        MkExecutedToolsChipsRow(tools = message.executedTools)
                    }

                    val showThinkingPanel = message.thinkingSteps.isNotEmpty() &&
                        (reasoningDisplayMode == MkReasoningDisplayMode.ALL_INTEGRATED ||
                            reasoningDisplayMode == MkReasoningDisplayMode.THINKING_PANEL_ONLY)
                    if (showThinkingPanel) {
                        MkCollapsibleThinkingPanel(
                            steps = message.thinkingSteps,
                            durationMillis = message.thinkingDurationMillis,
                            memoryHighlightsCount = message.memoryHighlightsCount
                        )
                    }

                    if (!message.contradictionResolvedNote.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(0.8.dp, AuraViolet.copy(alpha = 0.34f))
                        ) {
                            Text(
                                text = "Memória atualizada: ${message.contradictionResolvedNote}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }

                    MkStructuredResponseContent(
                        rawText = message.text,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mk_response_structured_body")
                    )

                    // Editorial footer: discreet intent status + Copy + existing feedback actions
                    val hasFooterActions = !message.isStreaming && message.text.isNotBlank()
                    if (!message.intentSummary.isNullOrBlank() || hasFooterActions) {
                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!message.intentSummary.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                                    modifier = Modifier.weight(1f, fill = false)
                                ) {
                                    Text(
                                        text = message.intentSummary,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            } else {
                                Spacer(Modifier.width(4.dp))
                            }

                            if (hasFooterActions) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    val copyInteraction = remember(message.id) { MutableInteractionSource() }
                                    Surface(
                                        onClick = {
                                            clipboardManager.setText(AnnotatedString(message.text))
                                            copiedRecently = true
                                        },
                                        interactionSource = copyInteraction,
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (copiedRecently) {
                                            MkAuraPalette.Emerald.copy(alpha = 0.16f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                        },
                                        border = BorderStroke(
                                            width = 0.75.dp,
                                            color = if (copiedRecently) {
                                                MkAuraPalette.Emerald.copy(alpha = 0.45f)
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                            }
                                        ),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .frontMkElasticPress(interactionSource = copyInteraction, pressedScale = 0.92f)
                                            .testTag("mk_copy_message_${message.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (copiedRecently) Icons.Filled.Check else Icons.Filled.ContentCopy,
                                                contentDescription = if (copiedRecently) "Texto copiado" else "Copiar resposta",
                                                tint = if (copiedRecently) {
                                                    MkAuraPalette.Emerald
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = if (copiedRecently) "Copiado" else "Copiar",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = if (copiedRecently) {
                                                    MkAuraPalette.Emerald
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                    }

                                    if (message.id != "mk_welcome") {
                                        IconButton(
                                            onClick = { onSubmitFeedback(message.id, true) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(36.dp)
                                                .testTag("mk_feedback_up_${message.id}")
                                        ) {
                                            Icon(
                                                imageVector = if (message.userFeedbackRating == 1) {
                                                    Icons.Filled.ThumbUp
                                                } else {
                                                    Icons.Filled.ThumbUpOffAlt
                                                },
                                                contentDescription = "Resposta útil",
                                                tint = if (message.userFeedbackRating == 1) {
                                                    AuraBlue
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }

                                        IconButton(
                                            onClick = { onSubmitFeedback(message.id, false) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(36.dp)
                                                .testTag("mk_feedback_down_${message.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.ThumbDownOffAlt,
                                                contentDescription = "Corrigir resposta",
                                                tint = if (message.userFeedbackRating == -1) {
                                                    MaterialTheme.colorScheme.error
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            message.recommendations.forEach { ranked ->
                val offer = ranked.offer
                val key = offer.id.ifBlank { offer.externalId }
                MkRankedProductGlassCard(
                    ranked = ranked,
                    isFavorite = favoriteIds.contains(key),
                    isInCart = cartItemIds.contains(key),
                    hasAlert = alertOfferIds.contains(key),
                    onOpenOffer = { onOpenRecommendation(offer, ranked.isFromMercadoLivreLive) },
                    onToggleFavorite = { onToggleFavorite(offer) },
                    onAddToCart = { onAddToCart(offer) },
                    onToggleAlert = { onToggleAlert(offer) }
                )
            }

            AnimatedVisibility(
                visible = message.followUpPrompts.isNotEmpty(),
                enter = fadeIn(LumeMotionTokens.gentleEffects()) + expandVertically(LumeMotionTokens.expressiveSpatial()),
                exit = fadeOut(LumeMotionTokens.gentleEffects()) + shrinkVertically(LumeMotionTokens.fastSpatial())
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    message.followUpPrompts.forEach { prompt ->
                        val chipInteraction = remember(prompt) { MutableInteractionSource() }
                        Surface(
                            onClick = { onPromptChipClick(prompt) },
                            interactionSource = chipInteraction,
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                            border = BorderStroke(
                                width = 0.9.dp,
                                color = AuraBlue.copy(alpha = 0.30f)
                            ),
                            modifier = Modifier
                                .frontMkElasticPress(interactionSource = chipInteraction, pressedScale = 0.94f)
                                .testTag("mk_followup_${prompt.hashCode()}")
                        ) {
                            Text(
                                text = prompt,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun formatMkMessageClockTime(timestampMillis: Long): String {
    if (timestampMillis <= 0L) return ""
    return runCatching {
        SimpleDateFormat("HH:mm", Locale.forLanguageTag("pt-BR")).format(Date(timestampMillis))
    }.getOrDefault("")
}

@Composable
private fun MkStructuredResponseContent(
    rawText: String,
    modifier: Modifier = Modifier
) {
    val blocks = remember(rawText) {
        MkRichResponseFormatter.parseBlocks(rawText)
    }

    val onSurface = MaterialTheme.colorScheme.onSurface

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MkResponseVisualBlock.SummaryParagraph -> {
                    Text(
                        text = remember(block.segments, onSurface) {
                            buildStyledAnnotatedString(
                                segments = block.segments,
                                boldColor = onSurface
                            )
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                        color = onSurface
                    )
                }

                is MkResponseVisualBlock.BulletItem -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
                        border = BorderStroke(
                            width = 0.7.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 11.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 3.dp)
                                    .width(3.dp)
                                    .height(16.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(MkAuraPalette.Sapphire, MkAuraPalette.Cyan)
                                        )
                                    )
                            )

                            Text(
                                text = remember(block.boldTitle, block.bodySegments, onSurface) {
                                    buildAnnotatedString {
                                        if (!block.boldTitle.isNullOrBlank()) {
                                            withStyle(
                                                SpanStyle(
                                                    fontWeight = FontWeight.Bold,
                                                    color = onSurface
                                                )
                                            ) {
                                                append(block.boldTitle)
                                                append(": ")
                                            }
                                        }
                                        block.bodySegments.forEach { seg ->
                                            if (seg.isBold) {
                                                withStyle(
                                                    SpanStyle(
                                                        fontWeight = FontWeight.Bold,
                                                        color = onSurface
                                                    )
                                                ) {
                                                    append(seg.text)
                                                }
                                            } else {
                                                append(seg.text)
                                            }
                                        }
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                                color = onSurface.copy(alpha = 0.92f),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                is MkResponseVisualBlock.ClosingQuestion -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MkAuraPalette.Sapphire.copy(alpha = 0.08f),
                        border = BorderStroke(0.75.dp, MkAuraPalette.Sapphire.copy(alpha = 0.22f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = remember(block.segments) {
                                buildStyledAnnotatedString(
                                    segments = block.segments,
                                    boldColor = AuraBlue
                                )
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 20.sp
                            ),
                            color = onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun buildStyledAnnotatedString(
    segments: List<MkStyledTextSegment>,
    boldColor: Color
): AnnotatedString = buildAnnotatedString {
    segments.forEach { seg ->
        if (seg.isBold) {
            withStyle(
                SpanStyle(
                    fontWeight = FontWeight.Bold,
                    color = boldColor
                )
            ) {
                append(seg.text)
            }
        } else {
            append(seg.text)
        }
    }
}
