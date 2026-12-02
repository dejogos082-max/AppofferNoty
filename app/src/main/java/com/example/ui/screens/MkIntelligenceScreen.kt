package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.ThumbDownOffAlt
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.ThumbUpOffAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import kotlin.math.roundToInt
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
import androidx.compose.ui.graphics.Color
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
import com.example.core.designsystem.FrostedGlassCard
import com.example.data.model.AffiliateOffer
import com.example.data.model.OfferCategory
import com.example.domain.intelligence.MkChatMessage
import com.example.domain.intelligence.MkGuidedFilterState
import com.example.domain.intelligence.MkIntelligenceUiState
import com.example.domain.intelligence.MkKnowledgePackTier
import com.example.domain.intelligence.MkLocalModelId
import com.example.domain.intelligence.MkPerformanceProfile
import com.example.domain.intelligence.MkReasoningDisplayMode
import com.example.domain.intelligence.MkResponseVisualBlock
import com.example.domain.intelligence.MkRichResponseFormatter
import com.example.domain.intelligence.MkSourceMode
import com.example.domain.intelligence.MkStyledTextSegment
import com.example.ui.components.resolveAuthContrastForeground

private enum class MkDisplayTab(val label: String) {
    CHAT("Conversa"),
    GUIDED("Assistente Guiado")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MkIntelligenceScreen(
    state: MkIntelligenceUiState,
    availableCategories: List<OfferCategory>,
    favoriteIds: Set<String>,
    cartItemIds: Set<String>,
    alertOfferIds: Set<String>,
    onSubmitQuery: (String) -> Unit,
    onSelectSourceMode: (MkSourceMode) -> Unit,
    onToggleQuickChip: (String) -> Unit,
    onClearQuickChips: () -> Unit,
    onTeachPreference: (String) -> Unit,
    onDeletePersonalMemory: (String) -> Unit,
    onSelectKnowledgePackTier: (MkKnowledgePackTier) -> Unit,
    onClearKnowledgePack: () -> Unit,
    onUpdateGuidedFilter: ((MkGuidedFilterState) -> MkGuidedFilterState) -> Unit,
    onRunGuidedAssistant: () -> Unit,
    onResetConversation: () -> Unit,
    onOpenRecommendation: (AffiliateOffer, Boolean) -> Unit,
    onToggleFavorite: (AffiliateOffer) -> Unit,
    onAddToCart: (AffiliateOffer) -> Unit,
    onToggleAlert: (AffiliateOffer) -> Unit,
    onCancelGeneration: () -> Unit = {},
    onSelectReasoningDisplayMode: (MkReasoningDisplayMode) -> Unit = {},
    onSubmitMessageFeedback: (String, Boolean) -> Unit = { _, _ -> },
    onSelectLocalModel: (MkLocalModelId) -> Unit = {},
    onEnableAutoLocalModel: () -> Unit = {},
    onDownloadLocalModel: (MkLocalModelId) -> Unit = {},
    onCancelModelDownload: () -> Unit = {},
    onDeleteLocalModel: (MkLocalModelId) -> Unit = {},
    onSelectPerformanceProfile: (MkPerformanceProfile) -> Unit = {},
    onReleaseModelMemory: () -> Unit = {},
    onEnsureAutoDownload: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    var activeTab by rememberSaveable { mutableStateOf(MkDisplayTab.CHAT) }
    var showMemorySheet by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0

    val primaryBg = MaterialTheme.colorScheme.primary
    val primaryFg = resolveAuthContrastForeground(primaryBg, MaterialTheme.colorScheme.onPrimary)

    LaunchedEffect(Unit) {
        onEnsureAutoDownload()
    }

    LaunchedEffect(state.messages.size, state.isAnalyzing, state.activeThinkingSteps.size) {
        if (activeTab == MkDisplayTab.CHAT) {
            val targetIndex = state.messages.size + (if (state.isAnalyzing) 0 else -1)
            if (targetIndex >= 0) {
                listState.animateScrollToItem(targetIndex)
            }
        }
    }

    fun sendCurrentPrompt() {
        val clean = inputText.trim()
        if (clean.isBlank() || state.isAnalyzing) return
        inputText = ""
        focusManager.clearFocus()
        activeTab = MkDisplayTab.CHAT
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
            onSelectLocalModel = onSelectLocalModel,
            onEnableAutoLocalModel = onEnableAutoLocalModel,
            onDownloadLocalModel = onDownloadLocalModel,
            onCancelModelDownload = onCancelModelDownload,
            onDeleteLocalModel = onDeleteLocalModel,
            onSelectPerformanceProfile = onSelectPerformanceProfile,
            onReleaseModelMemory = onReleaseModelMemory,
            onDismiss = { showMemorySheet = false }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .testTag("mk_intelligence_screen")
    ) {
        // 1. Clean Header (Zero technical jargon)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    if (state.isAnalyzing) {
                        MkGeminiSpinningHalo(size = 40.dp)
                    } else {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(primaryBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = "MK Intelligence",
                                tint = primaryFg,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }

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
                                "Conversa inteligente & ofertas"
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
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.62f),
                        border = BorderStroke(
                            width = 0.9.dp,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { showMemorySheet = true }
                            .testTag("mk_open_memory_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.BookmarkAdded,
                                contentDescription = "Abrir memória",
                                tint = MaterialTheme.colorScheme.primary,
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

            // 1B. Hybrid AI Status (Real LiteRT-LM Local / Gemini 3.8 Flash Cloud) & Display Mode Bar
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("mk_local_status_row")
            ) {
                item(key = "offline_badge") {
                    val modelStatus = state.localModelStatus
                    val hybridModeLabel = when {
                        modelStatus.isEngineInitialized -> "LiteRT-LM • 0 tokens"
                        modelStatus.isDownloading && modelStatus.isReconnectingDownload -> "Reconectando (${modelStatus.reconnectAttempt}/4)…"
                        modelStatus.isDownloading -> "Baixando Local • ${(modelStatus.downloadProgress * 100f).roundToInt()}%"
                        !state.isDeviceOffline -> "${modelStatus.activeGeminiModelLabel} • Híbrido"
                        else -> "Offline • Baixe .litertlm"
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { showMemorySheet = true }
                            .testTag("mk_offline_ready_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (modelStatus.isDownloading) Icons.Filled.CloudDownload else Icons.Filled.OfflineBolt,
                                contentDescription = "Status da IA híbrida",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = hybridModeLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                item(key = "loaded_model_badge") {
                    val modelStatus = state.localModelStatus
                    val speedSuffix = if (modelStatus.lastTokensPerSecond > 0.0) {
                        " • ${String.format("%.0f", modelStatus.lastTokensPerSecond)} tok/s"
                    } else ""
                    val savedSuffix = if (modelStatus.estimatedTokensSavedLocally > 0) {
                        " • ${modelStatus.estimatedTokensSavedLocally} tok salvos"
                    } else ""
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.62f),
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { showMemorySheet = true }
                            .testTag("mk_loaded_model_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Memory,
                                contentDescription = "Modelo ativo",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "${modelStatus.activeBackend}$speedSuffix$savedSuffix",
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
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.62f),
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.32f)),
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
                                tint = MaterialTheme.colorScheme.primary,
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

            // 1C. Live Auto-Download Progress Card for real .litertlm weights
            AnimatedVisibility(
                visible = state.localModelStatus.isDownloading,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                val modelStatus = state.localModelStatus
                val downloadingModel = MkLocalModelId.entries.firstOrNull {
                    it.id == modelStatus.downloadingModelId
                } ?: modelStatus.selectedModel
                val pct = (modelStatus.downloadProgress * 100f).roundToInt()
                val dlMb = modelStatus.downloadedBytes / (1024L * 1024L)
                val totalMb = (modelStatus.totalDownloadBytes.takeIf { it > 0L } ?: downloadingModel.approxSizeBytes) / (1024L * 1024L)

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mk_auto_download_progress_card")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CloudDownload,
                                    contentDescription = "Baixando modelo local",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (modelStatus.isReconnectingDownload) {
                                        "Reconectando (${modelStatus.reconnectAttempt}/4) • ${downloadingModel.shortName}"
                                    } else {
                                        "Baixando IA Local (${downloadingModel.shortName}) • $pct%"
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = onCancelModelDownload,
                                modifier = Modifier
                                    .height(30.dp)
                                    .testTag("mk_cancel_auto_download_button"),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "Pausar",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { modelStatus.downloadProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )

                        Text(
                            text = if (modelStatus.isReconnectingDownload) {
                                "$dlMb / $totalMb MB preservados • Retomando automaticamente de onde parou…"
                            } else {
                                "$dlMb / $totalMb MB • Enquanto baixa, ${modelStatus.activeGeminiModelLabel} responde e ensina a MK."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 2. Mode Switcher (Conversa vs Assistente Guiado)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MkDisplayTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) primaryBg else MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) primaryBg else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { activeTab = tab }
                            .testTag("mk_tab_${tab.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (tab == MkDisplayTab.CHAT) Icons.Filled.ChatBubbleOutline else Icons.Filled.Tune,
                                contentDescription = null,
                                tint = if (selected) primaryFg else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) primaryFg else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // 3. Automatic Quick-Filter Chips in Natural Language (Melhores Preços, Notebooks Gamer, Ofertas do Dia...)
            if (activeTab == MkDisplayTab.CHAT) {
                MkQuickAutoFilterChipsRow(
                    activeChipIds = state.activeQuickChipIds,
                    isAnalyzing = state.isAnalyzing,
                    onToggleChip = { chipId ->
                        focusManager.clearFocus()
                        onToggleQuickChip(chipId)
                    },
                    onClearChips = onClearQuickChips
                )
            }

            // 4. Source Selector (Todas as Fontes / Maior Desconto / Catálogo + ML)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.testTag("mk_source_mode_row")
            ) {
                items(MkSourceMode.entries) { mode ->
                    val selected = state.sourceMode == mode
                    val icon = when (mode) {
                        MkSourceMode.ALL_SOURCES -> Icons.Filled.AutoAwesome
                        MkSourceMode.CATALOG_MAX_DISCOUNT -> Icons.Filled.LocalOffer
                        MkSourceMode.CATALOG_PLUS_ML -> Icons.Filled.Storefront
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectSourceMode(mode) },
                        leadingIcon = {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                        },
                        label = {
                            Text(
                                text = mode.shortLabel,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        modifier = Modifier.testTag("mk_source_${mode.name.lowercase()}")
                    )
                }
            }
        }

        // 5. Main Area (Chat Timeline OR Guided Assistant)
        if (activeTab == MkDisplayTab.GUIDED) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, top = 6.dp, end = 16.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    MkGuidedAssistantCard(
                        guidedState = state.guidedState,
                        availableCategories = availableCategories,
                        onUpdateGuided = onUpdateGuidedFilter,
                        onRunGuidedSearch = {
                            activeTab = MkDisplayTab.CHAT
                            onRunGuidedAssistant()
                        }
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("mk_chat_timeline"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(state.messages, key = { it.id }) { msg ->
                    MkChatBubbleItem(
                        message = msg,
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
                    item(key = "mk_analyzing_indicator") {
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

            // 6. Natural Language Input Bar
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
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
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

                    if (state.isAnalyzing || state.isStreamingResponse) {
                        Surface(
                            onClick = onCancelGeneration,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .size(48.dp)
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
                        Surface(
                            onClick = { sendCurrentPrompt() },
                            enabled = inputText.isNotBlank(),
                            shape = CircleShape,
                            color = if (inputText.isNotBlank()) {
                                primaryBg
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("mk_send_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Enviar pergunta",
                                    tint = if (inputText.isNotBlank()) {
                                        primaryFg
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MkChatBubbleItem(
    message: MkChatMessage,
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
    val primaryBg = MaterialTheme.colorScheme.primary
    val primaryFg = resolveAuthContrastForeground(primaryBg, MaterialTheme.colorScheme.onPrimary)

    if (message.isUser) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 18.dp,
                    topEnd = 18.dp,
                    bottomStart = 18.dp,
                    bottomEnd = 4.dp
                ),
                color = primaryBg,
                modifier = Modifier.fillMaxWidth(0.84f)
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = primaryFg,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FrostedGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(
                    topStart = 4.dp,
                    topEnd = 18.dp,
                    bottomStart = 18.dp,
                    bottomEnd = 18.dp
                ),
                accentColor = MaterialTheme.colorScheme.primary
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "MK Intelligence",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        if (!message.modelBackendUsed.isNullOrBlank()) {
                            Text(
                                text = buildString {
                                    append(message.modelBackendUsed)
                                    if (message.tokensPerSecond > 0.0) {
                                        append(" • ${String.format("%.0f", message.tokensPerSecond)} tok/s")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Visible chips for each real tool consulted (when enabled by display mode)
                    val showToolChips = message.executedTools.isNotEmpty() &&
                        (reasoningDisplayMode == MkReasoningDisplayMode.ALL_INTEGRATED ||
                            reasoningDisplayMode == MkReasoningDisplayMode.TOOL_CHIPS_ONLY)
                    if (showToolChips) {
                        MkExecutedToolsChipsRow(tools = message.executedTools)
                    }

                    // Collapsible "Pensamento 💭" panel for this response (when enabled by display mode)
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
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = "Memória atualizada: ${message.contradictionResolvedNote}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    MkStructuredResponseContent(
                        rawText = message.text,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mk_response_structured_body")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!message.intentSummary.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Text(
                                    text = message.intentSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        } else {
                            Spacer(Modifier.width(4.dp))
                        }

                        if (!message.isStreaming && message.id != "mk_welcome") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                IconButton(
                                    onClick = { onSubmitFeedback(message.id, true) },
                                    modifier = Modifier
                                        .size(34.dp)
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
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                IconButton(
                                    onClick = { onSubmitFeedback(message.id, false) },
                                    modifier = Modifier
                                        .size(34.dp)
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

            // Ranked Product Recommendations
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

            // Contextual Quick Suggestions / Follow-Up Refinements
            AnimatedVisibility(
                visible = message.followUpPrompts.isNotEmpty(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    message.followUpPrompts.forEach { prompt ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.52f),
                            border = BorderStroke(
                                width = 0.9.dp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onPromptChipClick(prompt) }
                                .testTag("mk_followup_${prompt.hashCode()}")
                        ) {
                            Text(
                                text = prompt,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Renders an MK Intelligence response organized into clean visual blocks:
 * 1. Direct summary at the top
 * 2. Short, scannable bullet points with real visual bold titles and highlights
 * 3. Final follow-up question
 * Guaranteed to never display raw Markdown asterisks (`******`, `**`, `*`) or technical function names.
 */
@Composable
private fun MkStructuredResponseContent(
    rawText: String,
    modifier: Modifier = Modifier
) {
    val blocks = remember(rawText) {
        MkRichResponseFormatter.parseBlocks(rawText)
    }

    val onSurface = MaterialTheme.colorScheme.onSurface
    val primary = MaterialTheme.colorScheme.primary

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                        style = MaterialTheme.typography.bodyMedium,
                        color = onSurface
                    )
                }

                is MkResponseVisualBlock.BulletItem -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                        border = BorderStroke(
                            width = 0.7.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(primary)
                            )

                            Text(
                                text = remember(block.boldTitle, block.bodySegments, onSurface, primary) {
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
                                style = MaterialTheme.typography.bodySmall,
                                color = onSurface.copy(alpha = 0.92f),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                is MkResponseVisualBlock.ClosingQuestion -> {
                    Text(
                        text = remember(block.segments, primary) {
                            buildStyledAnnotatedString(
                                segments = block.segments,
                                boldColor = primary
                            )
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = onSurface,
                        modifier = Modifier.padding(top = 2.dp)
                    )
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

