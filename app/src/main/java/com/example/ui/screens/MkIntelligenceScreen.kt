package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ThumbDownOffAlt
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.ThumbUpOffAlt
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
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
import kotlin.math.roundToInt
import kotlin.math.sin

// Aura Gradient palette (Blue / Violet / Cyan fluid aurora behind MK Intelligence)
private val AuraBlue = Color(0xFF2563EB)
private val AuraViolet = Color(0xFF7C3AED)
private val AuraCyan = Color(0xFF06B6D4)

internal enum class MkAuraDockStage {
    HERO,
    HEADER,
    THINKING,
    ACTIVE_MESSAGE
}

internal fun resolveMkAuraDockStage(
    isHeroMode: Boolean,
    isAnalyzing: Boolean,
    hasActiveStreamingText: Boolean
): MkAuraDockStage = when {
    isHeroMode -> MkAuraDockStage.HERO
    hasActiveStreamingText -> MkAuraDockStage.ACTIVE_MESSAGE
    isAnalyzing -> MkAuraDockStage.THINKING
    else -> MkAuraDockStage.HEADER
}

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
    var hasPromotedToHeader by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val reducedMotion = rememberReducedMotionEnabled()
    val seenMessageIds = remember { HashSet<String>() }

    val hasUserMessages = remember(state.messages) { state.messages.any { it.isUser } }
    val isHeroMode = !hasUserMessages && !state.isAnalyzing && !state.isStreamingResponse && !hasPromotedToHeader

    val settledMessages = remember(state.messages, state.isAnalyzing) {
        if (state.isAnalyzing) {
            state.messages.filterNot { msg -> !msg.isUser && msg.isStreaming }
        } else {
            state.messages
        }
    }
    val activeStreamingMessage = remember(state.messages, state.isAnalyzing) {
        if (state.isAnalyzing) {
            state.messages.lastOrNull { msg ->
                !msg.isUser && msg.isStreaming && msg.text.isNotBlank()
            }
        } else {
            null
        }
    }
    val heroQuickPrompts = remember(state.messages) {
        state.messages
            .firstOrNull { it.id == "mk_welcome" }
            ?.followUpPrompts
            ?.takeIf { it.isNotEmpty() }
            ?: listOf(
                "Quero o melhor notebook em promoção",
                "Celular custo-benefício até R$ 2.000",
                "O que tem de melhor no catálogo hoje?",
                "Olá, tudo bem?"
            )
    }

    // Coordinate anchors for smooth Aura choreography (Hero -> Header -> Thinking -> Message -> Header)
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    var heroAuraRect by remember { mutableStateOf<Rect?>(null) }
    var headerAuraRect by remember { mutableStateOf<Rect?>(null) }
    var thinkingAuraRect by remember { mutableStateOf<Rect?>(null) }
    var activeMessageAuraRect by remember { mutableStateOf<Rect?>(null) }

    val targetAuraStage = resolveMkAuraDockStage(
        isHeroMode = isHeroMode,
        isAnalyzing = state.isAnalyzing,
        hasActiveStreamingText = activeStreamingMessage != null
    )

    var settledAuraStage by remember { mutableStateOf(targetAuraStage) }
    var lastKnownAuraRect by remember { mutableStateOf<Rect?>(null) }
    var flightStartRect by remember { mutableStateOf<Rect?>(null) }
    var flightEndRect by remember { mutableStateOf<Rect?>(null) }
    var isAuraInFlight by remember { mutableStateOf(false) }
    val flightProgress = remember { Animatable(1f) }

    val currentTargetRect: Rect? = when (targetAuraStage) {
        MkAuraDockStage.HERO -> heroAuraRect
        MkAuraDockStage.HEADER -> headerAuraRect
        MkAuraDockStage.THINKING -> thinkingAuraRect
        MkAuraDockStage.ACTIVE_MESSAGE -> activeMessageAuraRect
    }

    LaunchedEffect(targetAuraStage, currentTargetRect, reducedMotion) {
        if (targetAuraStage == settledAuraStage) {
            if (currentTargetRect != null) {
                lastKnownAuraRect = currentTargetRect
            }
            return@LaunchedEffect
        }

        if (reducedMotion) {
            settledAuraStage = targetAuraStage
            isAuraInFlight = false
            flightProgress.snapTo(1f)
            if (currentTargetRect != null) {
                lastKnownAuraRect = currentTargetRect
            }
            return@LaunchedEffect
        }

        val startRect = lastKnownAuraRect ?: when (settledAuraStage) {
            MkAuraDockStage.HERO -> heroAuraRect
            MkAuraDockStage.HEADER -> headerAuraRect
            MkAuraDockStage.THINKING -> thinkingAuraRect
            MkAuraDockStage.ACTIVE_MESSAGE -> activeMessageAuraRect
        }
        val endRect = currentTargetRect

        if (startRect != null && endRect != null) {
            flightStartRect = startRect
            flightEndRect = endRect
            isAuraInFlight = true
            flightProgress.snapTo(0f)
            flightProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.84f,
                    stiffness = 240f
                )
            )
            settledAuraStage = targetAuraStage
            lastKnownAuraRect = endRect
            isAuraInFlight = false
        } else if (endRect != null) {
            settledAuraStage = targetAuraStage
            lastKnownAuraRect = endRect
            isAuraInFlight = false
        }
    }

    val headerBrandProgress by animateFloatAsState(
        targetValue = if (isHeroMode) 0f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 320f
        ),
        label = "mk_header_brand_rise"
    )
    val headerAuraVisible = !isHeroMode &&
        targetAuraStage == MkAuraDockStage.HEADER &&
        !isAuraInFlight
    val heroAuraVisible = isHeroMode &&
        targetAuraStage == MkAuraDockStage.HERO &&
        !isAuraInFlight
    val thinkingAuraVisible = targetAuraStage == MkAuraDockStage.THINKING && !isAuraInFlight
    val activeMessageAuraVisible = targetAuraStage == MkAuraDockStage.ACTIVE_MESSAGE && !isAuraInFlight

    val totalTimelineItems = settledMessages.size +
        (if (state.isAnalyzing) 1 else 0) +
        (if (activeStreamingMessage != null) 1 else 0)

    LaunchedEffect(
        isHeroMode,
        totalTimelineItems,
        state.isAnalyzing,
        state.activeThinkingSteps.size,
        activeStreamingMessage?.text?.length ?: 0
    ) {
        if (!isHeroMode) {
            val targetIndex = totalTimelineItems - 1
            if (targetIndex >= 0) {
                listState.animateScrollToItem(targetIndex)
            }
        }
    }

    fun submitPromptFromUi(rawPrompt: String) {
        val clean = rawPrompt.trim()
        if (clean.isBlank() || state.isAnalyzing) return
        hasPromotedToHeader = true
        inputText = ""
        focusManager.clearFocus()
        onSubmitQuery(clean)
    }

    fun sendCurrentPrompt() {
        submitPromptFromUi(inputText)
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
            .onGloballyPositioned { coords ->
                rootOrigin = coords.positionInRoot()
            }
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
            // 1. Minimalist Single-Row Aura Header (pre-measured even in Hero mode for seamless rise)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, top = 12.dp, end = 12.dp, bottom = 8.dp)
                    .testTag("mk_minimal_header"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    MkFluidAuraOrb(
                        size = 40.dp,
                        active = true,
                        accentColor = MaterialTheme.colorScheme.primary,
                        showPulseWaves = state.isAnalyzing || state.isStreamingResponse,
                        contentDescription = if (headerAuraVisible) "MK Intelligence" else null,
                        modifier = Modifier
                            .onGloballyPositioned { coords ->
                                headerAuraRect = coords.boundsInRoot()
                            }
                            .alpha(if (headerAuraVisible) 1f else 0f)
                    )

                    Column(
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                        modifier = Modifier.graphicsLayer {
                            alpha = headerBrandProgress
                            translationY = (1f - headerBrandProgress) * 18.dp.toPx()
                        }
                    ) {
                        Text(
                            text = "MK Intelligence",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                state.isAnalyzing -> state.currentThinkingLabel.ifBlank { "Pensando na resposta…" }
                                state.isDeviceOffline -> "Sem conexão"
                                else -> "Assistente de ofertas"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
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
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                        border = BorderStroke(
                            width = 0.9.dp,
                            color = AuraBlue.copy(alpha = 0.28f)
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(38.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { showMemorySheet = true }
                            .testTag("mk_open_memory_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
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
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            focusManager.clearFocus()
                            hasPromotedToHeader = false
                            thinkingAuraRect = null
                            activeMessageAuraRect = null
                            onResetConversation()
                        },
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

            // 2. Centered Hero Welcome Stage OR Active Chat Timeline
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = isHeroMode,
                    enter = fadeIn(tween(260)) + scaleIn(initialScale = 0.95f, animationSpec = LumeMotionTokens.expressiveSpatial()),
                    exit = fadeOut(tween(200)) + scaleOut(targetScale = 0.94f, animationSpec = LumeMotionTokens.fastSpatial()),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp)
                            .testTag("mk_hero_welcome_stage"),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        MkFluidAuraOrb(
                            size = 92.dp,
                            active = true,
                            accentColor = MaterialTheme.colorScheme.primary,
                            showPulseWaves = true,
                            contentDescription = "Aura do MK Inteligente",
                            modifier = Modifier
                                .onGloballyPositioned { coords ->
                                    heroAuraRect = coords.boundsInRoot()
                                }
                                .alpha(if (heroAuraVisible) 1f else 0f)
                        )

                        Spacer(Modifier.height(14.dp))

                        Text(
                            text = "MK Intelligence",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(Modifier.height(6.dp))

                        Text(
                            text = if (state.isDeviceOffline) {
                                "Sem conexão no momento"
                            } else {
                                "Como posso ajudar nas suas ofertas hoje?"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        Spacer(Modifier.height(22.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 520.dp)
                                .testTag("mk_hero_suggestions_row")
                        ) {
                            heroQuickPrompts.forEach { prompt ->
                                val chipInteraction = remember(prompt) { MutableInteractionSource() }
                                Surface(
                                    onClick = { submitPromptFromUi(prompt) },
                                    interactionSource = chipInteraction,
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
                                    border = BorderStroke(
                                        width = 0.9.dp,
                                        color = AuraBlue.copy(alpha = 0.28f)
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .frontMkElasticPress(interactionSource = chipInteraction, pressedScale = 0.94f)
                                        .testTag("mk_hero_prompt_${prompt.hashCode()}")
                                ) {
                                    Text(
                                        text = prompt,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = !isHeroMode,
                    enter = fadeIn(tween(240)),
                    exit = fadeOut(tween(180)),
                    modifier = Modifier.fillMaxSize()
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("mk_chat_timeline"),
                        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = settledMessages,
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
                                suppressInlineThinking = false,
                                auraVisible = true,
                                onAuraBoundsChanged = null,
                                favoriteIds = favoriteIds,
                                cartItemIds = cartItemIds,
                                alertOfferIds = alertOfferIds,
                                onPromptChipClick = { prompt ->
                                    submitPromptFromUi(prompt)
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
                                        backendLabel = state.localModelStatus.activeBackend,
                                        auraVisible = thinkingAuraVisible,
                                        onAuraBoundsChanged = { rect ->
                                            thinkingAuraRect = rect
                                        }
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
                                            liveSteps = state.activeThinkingSteps,
                                            auraVisible = thinkingAuraVisible,
                                            onAuraBoundsChanged = { rect ->
                                                thinkingAuraRect = rect
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        if (activeStreamingMessage != null) {
                            item(key = activeStreamingMessage.id, contentType = "mk_ai_streaming_msg") {
                                val shouldAnimateEntrance = remember(activeStreamingMessage.id) {
                                    val isNew = !seenMessageIds.contains(activeStreamingMessage.id)
                                    seenMessageIds.add(activeStreamingMessage.id)
                                    isNew
                                }
                                MkChatBubbleItem(
                                    message = activeStreamingMessage,
                                    animateEntrance = shouldAnimateEntrance,
                                    reasoningDisplayMode = state.reasoningDisplayMode,
                                    suppressInlineThinking = true,
                                    auraVisible = activeMessageAuraVisible,
                                    onAuraBoundsChanged = { rect ->
                                        activeMessageAuraRect = rect
                                    },
                                    favoriteIds = favoriteIds,
                                    cartItemIds = cartItemIds,
                                    alertOfferIds = alertOfferIds,
                                    onPromptChipClick = { prompt ->
                                        submitPromptFromUi(prompt)
                                    },
                                    onOpenRecommendation = onOpenRecommendation,
                                    onToggleFavorite = onToggleFavorite,
                                    onAddToCart = onAddToCart,
                                    onToggleAlert = onToggleAlert,
                                    onSubmitFeedback = onSubmitMessageFeedback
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
                        onValueChange = {
                            if (isHeroMode && it.isNotEmpty()) {
                                hasPromotedToHeader = true
                            }
                            inputText = it
                        },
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
                            .onFocusChanged { focusState ->
                                if (focusState.isFocused) {
                                    hasPromotedToHeader = true
                                }
                            }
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

        // 4. Traveling High-Definition Aura Overlay gliding smoothly between Hero, Header, Thinking & Active Message
        val startRect = flightStartRect
        val endRect = flightEndRect
        if (isAuraInFlight && startRect != null && endRect != null) {
            val p = flightProgress.value.coerceIn(0f, 1f)
            val startCenterX = startRect.center.x - rootOrigin.x
            val startCenterY = startRect.center.y - rootOrigin.y
            val endCenterX = endRect.center.x - rootOrigin.x
            val endCenterY = endRect.center.y - rootOrigin.y

            val arcSwingPx = with(density) { 16.dp.toPx() } * sin(p * PI.toFloat())
            val currentCenterX = startCenterX + (endCenterX - startCenterX) * p + arcSwingPx
            val currentCenterY = startCenterY + (endCenterY - startCenterY) * p

            val startSizePx = startRect.width.coerceAtLeast(1f)
            val endSizePx = endRect.width.coerceAtLeast(1f)
            val currentSizePx = startSizePx + (endSizePx - startSizePx) * p
            val currentSizeDp = with(density) { currentSizePx.toDp() }.coerceIn(22.dp, 96.dp)

            MkFluidAuraOrb(
                size = currentSizeDp,
                active = true,
                accentColor = MaterialTheme.colorScheme.primary,
                showPulseWaves = true,
                contentDescription = null,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (currentCenterX - currentSizePx * 0.5f).roundToInt(),
                            y = (currentCenterY - currentSizePx * 0.5f).roundToInt()
                        )
                    }
                    .testTag("mk_traveling_aura_overlay")
            )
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
    suppressInlineThinking: Boolean,
    auraVisible: Boolean = true,
    onAuraBoundsChanged: ((Rect) -> Unit)? = null,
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
                .padding(start = 44.dp)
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
                    .widthIn(max = 360.dp)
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
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.align(Alignment.End)
                        )
                    }
                }
            }
        }
    } else {
        val assistantShape = RoundedCornerShape(20.dp)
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
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f))
                    .mkAuraLuminanceBorder(
                        active = message.isStreaming,
                        cornerRadius = 20.dp,
                        accentColor = AuraBlue,
                        activeStrokeWidth = 1.6.dp,
                        calmStrokeWidth = 1.dp
                    )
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
                    // Editorial header row: title on the left, non-wrapping status pill on the right
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            MkFluidAuraOrb(
                                size = 24.dp,
                                active = message.isStreaming,
                                accentColor = AuraBlue,
                                showPulseWaves = message.isStreaming,
                                contentDescription = null,
                                modifier = Modifier
                                    .onGloballyPositioned { coords ->
                                        onAuraBoundsChanged?.invoke(coords.boundsInRoot())
                                    }
                                    .alpha(if (auraVisible) 1f else 0f)
                            )
                            Text(
                                text = "MK Intelligence",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (message.isStreaming) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MkAuraPalette.Sapphire.copy(alpha = 0.14f),
                                border = BorderStroke(0.75.dp, MkAuraPalette.Cyan.copy(alpha = 0.45f)),
                                modifier = Modifier.testTag("mk_streaming_badge_${message.id}")
                            ) {
                                Text(
                                    text = "Respondendo",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MkAuraPalette.Sapphire,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        } else {
                            val statusChipText = remember(formattedTime) {
                                formatMkBubbleStatusLabel(
                                    modelBackendUsed = message.modelBackendUsed,
                                    tokensPerSecond = message.tokensPerSecond,
                                    formattedTime = formattedTime
                                )
                            }
                            if (statusChipText.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                ) {
                                    Text(
                                        text = statusChipText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }

                    val showToolChips = !suppressInlineThinking &&
                        message.executedTools.isNotEmpty() &&
                        (reasoningDisplayMode == MkReasoningDisplayMode.ALL_INTEGRATED ||
                            reasoningDisplayMode == MkReasoningDisplayMode.TOOL_CHIPS_ONLY)

                    val showThinkingPanel = !suppressInlineThinking &&
                        message.thinkingSteps.isNotEmpty() &&
                        (reasoningDisplayMode == MkReasoningDisplayMode.ALL_INTEGRATED ||
                            reasoningDisplayMode == MkReasoningDisplayMode.THINKING_PANEL_ONLY)

                    val hasContradictionNote = !message.contradictionResolvedNote.isNullOrBlank()
                    val hasBodyContent = showToolChips || showThinkingPanel || hasContradictionNote || message.text.isNotBlank()

                    if (hasBodyContent) {
                        HorizontalDivider(
                            thickness = 0.7.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                        )
                    }

                    if (showToolChips) {
                        MkExecutedToolsChipsRow(tools = message.executedTools)
                    }

                    if (showThinkingPanel) {
                        MkCollapsibleThinkingPanel(
                            steps = message.thinkingSteps,
                            durationMillis = message.thinkingDurationMillis,
                            memoryHighlightsCount = message.memoryHighlightsCount
                        )
                    }

                    if (hasContradictionNote) {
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

                    if (message.text.isNotBlank()) {
                        MkStructuredResponseContent(
                            rawText = message.text,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mk_response_structured_body")
                        )
                    }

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

internal fun formatMkBubbleStatusLabel(
    modelBackendUsed: String,
    tokensPerSecond: Double,
    formattedTime: String
): String = formattedTime.trim()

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
