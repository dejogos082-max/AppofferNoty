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
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.FrostedGlassCard
import com.example.data.model.AffiliateOffer
import com.example.data.model.OfferCategory
import com.example.domain.intelligence.MkChatMessage
import com.example.domain.intelligence.MkGuidedFilterState
import com.example.domain.intelligence.MkIntelligenceUiState
import com.example.domain.intelligence.MkKnowledgePackTier
import com.example.domain.intelligence.MkSourceMode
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
            onTeachPreference = onTeachPreference,
            onDeletePersonalMemory = onDeletePersonalMemory,
            onSelectKnowledgePackTier = onSelectKnowledgePackTier,
            onClearKnowledgePack = onClearKnowledgePack,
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
                                "Pensando nas melhores opções…"
                            } else {
                                "Sua assistente de ofertas"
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
                        onToggleAlert = onToggleAlert
                    )
                }

                if (state.isAnalyzing) {
                    item(key = "mk_analyzing_indicator") {
                        MkGeminiThinkingLiveCard(
                            currentLabel = state.currentThinkingLabel,
                            liveSteps = state.activeThinkingSteps
                        )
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
                                text = "Ex: Quero o melhor notebook em promoção…",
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

                    Surface(
                        onClick = { sendCurrentPrompt() },
                        enabled = inputText.isNotBlank() && !state.isAnalyzing,
                        shape = CircleShape,
                        color = if (inputText.isNotBlank() && !state.isAnalyzing) {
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
                                tint = if (inputText.isNotBlank() && !state.isAnalyzing) {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MkChatBubbleItem(
    message: MkChatMessage,
    favoriteIds: Set<String>,
    cartItemIds: Set<String>,
    alertOfferIds: Set<String>,
    onPromptChipClick: (String) -> Unit,
    onOpenRecommendation: (AffiliateOffer, Boolean) -> Unit,
    onToggleFavorite: (AffiliateOffer) -> Unit,
    onAddToCart: (AffiliateOffer) -> Unit,
    onToggleAlert: (AffiliateOffer) -> Unit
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

                    // Collapsible "Pensamento 💭" panel for this response
                    if (message.thinkingSteps.isNotEmpty()) {
                        MkCollapsibleThinkingPanel(
                            steps = message.thinkingSteps,
                            durationMillis = message.thinkingDurationMillis,
                            memoryHighlightsCount = message.memoryHighlightsCount
                        )
                    }

                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    if (!message.intentSummary.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
                        ) {
                            Text(
                                text = message.intentSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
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
