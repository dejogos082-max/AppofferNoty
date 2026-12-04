package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LaptopMac
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.LumeMotionTokens
import com.example.core.designsystem.frontMkElasticPress
import com.example.core.designsystem.rememberReducedMotionEnabled
import com.example.domain.intelligence.MkDefaultQuickFilterChips
import com.example.domain.intelligence.MkExecutedToolCall
import com.example.domain.intelligence.MkLocalToolType
import com.example.domain.intelligence.MkQuickFilterChip
import com.example.domain.intelligence.MkThinkingStep
import com.example.ui.components.MkAuraCardBackdrop
import com.example.ui.components.MkAuraPalette
import com.example.ui.components.MkFluidAuraOrb
import com.example.ui.components.mkAuraLuminanceBorder
import com.example.ui.components.resolveAuthContrastForeground

/**
 * Luminous 5-lobe GPU-blurred Aura Orb used during MK Intelligence thinking and streaming states.
 * Preserves the public function signature for all existing callers across the app.
 */
@Composable
fun MkGeminiSpinningHalo(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp
) {
    MkFluidAuraOrb(
        modifier = modifier,
        size = size,
        active = true,
        accentColor = MaterialTheme.colorScheme.primary,
        showPulseWaves = size >= 30.dp
    )
}

/**
 * Live Thinking panel displayed while MK Intelligence is reasoning.
 * Intentionally renders ZERO Aura orbs inside itself so the Aura appears in only ONE place
 * (beside the "MK Intelligence" title in the active message card while thinking).
 */
@Composable
fun MkGeminiThinkingLiveCard(
    currentLabel: String,
    liveSteps: List<MkThinkingStep>,
    modifier: Modifier = Modifier,
    embedded: Boolean = false,
    auraVisible: Boolean = false,
    onAuraBoundsChanged: ((Rect) -> Unit)? = null
) {
    var expanded by rememberSaveable { mutableStateOf(true) }
    val reducedMotion = rememberReducedMotionEnabled()
    val chevronAngle by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = LumeMotionTokens.fastSpatial(),
        label = "live_thinking_chevron"
    )
    val livePulseAlpha = if (!reducedMotion) {
        val t = rememberInfiniteTransition(label = "mk_thinking_live_dot")
        t.animateFloat(
            initialValue = 0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 820, easing = EaseInOutSine),
                repeatMode = RepeatMode.Reverse
            ),
            label = "mk_thinking_live_dot_alpha"
        ).value
    } else {
        0.85f
    }
    val stepsScrollState = rememberScrollState()
    LaunchedEffect(liveSteps.size, expanded) {
        if (expanded && liveSteps.isNotEmpty()) {
            stepsScrollState.animateScrollTo(stepsScrollState.maxValue)
        }
    }
    val cornerRadius = if (embedded) 14.dp else 20.dp
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                if (embedded) {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.86f)
                }
            )
            .then(
                if (embedded) {
                    Modifier
                } else {
                    Modifier.mkAuraLuminanceBorder(
                        active = true,
                        cornerRadius = cornerRadius,
                        accentColor = MaterialTheme.colorScheme.primary
                    )
                }
            )
            .testTag("mk_live_thinking_card")
    ) {
        if (!embedded) {
            MkAuraCardBackdrop(
                active = true,
                accentColor = MaterialTheme.colorScheme.primary,
                intensity = 0.16f,
                modifier = Modifier.matchParentSize()
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = LumeMotionTokens.expressiveSpatial())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Minimal subtle status pulse dot (NOT an Aura)
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(MkAuraPalette.ThinkingCrimson.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(MkAuraPalette.ThinkingCrimson.copy(alpha = livePulseAlpha))
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Pensando",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MkAuraPalette.Sapphire.copy(alpha = 0.12f),
                            border = BorderStroke(0.75.dp, MkAuraPalette.Cyan.copy(alpha = 0.34f))
                        ) {
                            Text(
                                text = if (liveSteps.isNotEmpty()) "${liveSteps.size} etapas" else "Em andamento",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MkAuraPalette.Sapphire,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Text(
                        text = currentLabel.ifBlank { "Analisando as melhores opções para você…" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.ExpandMore,
                            contentDescription = if (expanded) "Recolher pensamento" else "Expandir pensamento",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(18.dp)
                                .rotate(chevronAngle)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = expanded && liveSteps.isNotEmpty(),
                enter = fadeIn(LumeMotionTokens.gentleEffects()) + expandVertically(LumeMotionTokens.expressiveSpatial()),
                exit = fadeOut(LumeMotionTokens.gentleEffects()) + shrinkVertically(LumeMotionTokens.fastSpatial())
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    border = BorderStroke(
                        width = 0.75.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.32f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp)
                            .verticalScroll(stepsScrollState)
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        liveSteps.forEachIndexed { idx, step ->
                            val isLatest = idx == liveSteps.lastIndex
                            MkThinkingStepRow(
                                step = step,
                                isActiveStep = isLatest,
                                isLastStep = isLatest,
                                animateEntrance = true
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Collapsible "Pensamento" panel attached to every completed AI response.
 * Displays a refined mini Aura orb and smoothly expands the step timeline.
 */
@Composable
fun MkCollapsibleThinkingPanel(
    steps: List<MkThinkingStep>,
    durationMillis: Long,
    memoryHighlightsCount: Int,
    modifier: Modifier = Modifier
) {
    if (steps.isEmpty()) return

    var expanded by rememberSaveable(steps.firstOrNull()?.id) { mutableStateOf(false) }
    val chevronAngle by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = LumeMotionTokens.fastSpatial(),
        label = "completed_thinking_chevron"
    )
    val durationLabel = if (durationMillis >= 1000L) {
        String.format("%.1fs", durationMillis / 1000.0)
    } else {
        "< 1s"
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = LumeMotionTokens.expressiveSpatial())
            .testTag("mk_thinking_panel"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(
            width = 0.85.dp,
            brush = Brush.horizontalGradient(
                listOf(
                    MkAuraPalette.Sapphire.copy(alpha = 0.30f),
                    MkAuraPalette.Cyan.copy(alpha = 0.28f),
                    MkAuraPalette.Violet.copy(alpha = 0.28f)
                )
            )
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(MkAuraPalette.Sapphire.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Psychology,
                            contentDescription = null,
                            tint = MkAuraPalette.Sapphire,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = "Raciocínio concluído",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append("${steps.size} etapas • $durationLabel")
                                if (memoryHighlightsCount > 0) append(" • com memória")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Recolher pensamento" else "Ver pensamento",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(18.dp)
                        .rotate(chevronAngle)
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(LumeMotionTokens.gentleEffects()) + expandVertically(LumeMotionTokens.expressiveSpatial()),
                exit = fadeOut(LumeMotionTokens.gentleEffects()) + shrinkVertically(LumeMotionTokens.fastSpatial())
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    steps.forEachIndexed { idx, step ->
                        MkThinkingStepRow(
                            step = step,
                            isActiveStep = false,
                            isLastStep = idx == steps.lastIndex,
                            animateEntrance = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MkThinkingStepRow(
    step: MkThinkingStep,
    isActiveStep: Boolean = false,
    isLastStep: Boolean = true,
    animateEntrance: Boolean = false
) {
    val reducedMotion = rememberReducedMotionEnabled()
    val appear = remember(step.id) {
        Animatable(if (animateEntrance && !reducedMotion) 0f else 1f)
    }
    LaunchedEffect(step.id) {
        if (animateEntrance && !reducedMotion && appear.value < 1f) {
            appear.animateTo(1f, animationSpec = LumeMotionTokens.expressiveSpatial())
        }
    }

    val pulseAlpha = if (isActiveStep && !reducedMotion) {
        val t = rememberInfiniteTransition(label = "mk_step_pulse")
        t.animateFloat(
            initialValue = 0.45f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 760, easing = EaseInOutSine),
                repeatMode = RepeatMode.Reverse
            ),
            label = "mk_step_dot_alpha"
        ).value
    } else {
        1f
    }

    val connectorColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val p = appear.value
                alpha = p.coerceIn(0f, 1f)
                translationY = (1f - p) * 10.dp.toPx()
            },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(16.dp)
        ) {
            if (isActiveStep) {
                Box(
                    modifier = Modifier
                        .padding(top = 3.dp)
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(MkAuraPalette.Cyan.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(MkAuraPalette.Sapphire.copy(alpha = pulseAlpha))
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = MkAuraPalette.Emerald.copy(alpha = 0.90f),
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(14.dp)
                )
            }

            if (!isLastStep) {
                Box(
                    modifier = Modifier
                        .padding(top = 4.dp, bottom = 2.dp)
                        .width(1.5.dp)
                        .height(22.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(connectorColor)
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = if (isLastStep) 2.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = step.title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (isActiveStep) MkAuraPalette.Sapphire else MaterialTheme.colorScheme.onSurface
            )
            if (step.detail.isNotBlank()) {
                Text(
                    text = step.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Automatic quick-filter chips rail ("Melhores Preços", "Notebooks Gamer", "Ofertas do Dia", etc.)
 * that refine natural-language catalog searches with 1 tap.
 */
@Composable
fun MkQuickAutoFilterChipsRow(
    activeChipIds: Set<String>,
    isAnalyzing: Boolean,
    onToggleChip: (String) -> Unit,
    onClearChips: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryBg = MaterialTheme.colorScheme.primary
    val primaryFg = resolveAuthContrastForeground(primaryBg, MaterialTheme.colorScheme.onPrimary)

    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mk_quick_filter_chips_row"),
        contentPadding = PaddingValues(horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (activeChipIds.isNotEmpty()) {
            item(key = "clear_quick_chips") {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                    modifier = Modifier
                        .height(36.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(enabled = !isAnalyzing) { onClearChips() }
                        .testTag("mk_quick_chip_clear")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Limpar filtros rápidos",
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Limpar",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }

        items(MkDefaultQuickFilterChips.items, key = { it.id }) { chip ->
            val selected = chip.id in activeChipIds
            val chipInteraction = remember(chip.id) { MutableInteractionSource() }
            val chipBg by animateColorAsState(
                targetValue = if (selected) primaryBg else MaterialTheme.colorScheme.surface.copy(alpha = 0.56f),
                animationSpec = LumeMotionTokens.gentleEffects(),
                label = "mkQuickChipBg"
            )
            val chipBorder by animateColorAsState(
                targetValue = if (selected) primaryBg else MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                animationSpec = LumeMotionTokens.gentleEffects(),
                label = "mkQuickChipBorder"
            )
            Surface(
                onClick = { onToggleChip(chip.id) },
                enabled = !isAnalyzing,
                interactionSource = chipInteraction,
                shape = RoundedCornerShape(999.dp),
                color = chipBg,
                border = BorderStroke(width = 1.dp, color = chipBorder),
                modifier = Modifier
                    .height(36.dp)
                    .frontMkElasticPress(interactionSource = chipInteraction, pressedScale = 0.94f)
                    .testTag("mk_quick_chip_${chip.id}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = iconForQuickChip(chip),
                        contentDescription = null,
                        tint = if (selected) primaryFg else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = chip.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) primaryFg else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private fun iconForQuickChip(chip: MkQuickFilterChip): ImageVector = when (chip.iconKey) {
    "PRICE" -> Icons.Filled.AttachMoney
    "LAPTOP" -> Icons.Filled.LaptopMac
    "TODAY" -> Icons.Filled.Today
    "DISCOUNT" -> Icons.Filled.LocalOffer
    "PHONE" -> Icons.Filled.Smartphone
    "FLASH" -> Icons.Filled.Bolt
    "AUDIO" -> Icons.Filled.Headphones
    "HOME" -> Icons.Filled.Home
    else -> Icons.Filled.AutoAwesome
}

/**
 * Discrete real-time typing / generation indicator (renders no Aura to preserve single-Aura rule).
 */
@Composable
fun MkDiscreteTypingIndicator(
    currentLabel: String,
    backendLabel: String,
    modifier: Modifier = Modifier,
    auraVisible: Boolean = false,
    onAuraBoundsChanged: ((Rect) -> Unit)? = null
) {
    val shape = RoundedCornerShape(14.dp)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mk_discrete_typing_indicator"),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(0.8.dp, MkAuraPalette.Sapphire.copy(alpha = 0.24f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(MkAuraPalette.ThinkingCrimson)
            )
            Text(
                text = currentLabel.ifBlank { "Preparando a melhor resposta…" },
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * Wrapping horizontal rail of chips showing each real tool consulted during response formulation.
 * Uses FlowRow and concise Portuguese labels so chips never clip awkwardly at the screen edge.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MkExecutedToolsChipsRow(
    tools: List<MkExecutedToolCall>,
    modifier: Modifier = Modifier
) {
    if (tools.isEmpty()) return

    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .testTag("mk_executed_tools_chips_row"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        tools.forEach { call ->
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f),
                border = BorderStroke(
                    width = 0.8.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                ),
                modifier = Modifier.testTag("mk_tool_chip_${call.tool.id}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = iconForTool(call.tool),
                        contentDescription = formatMkToolChipTitle(call.tool),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "${formatMkToolChipTitle(call.tool)} • ${call.durationMs}ms",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

internal fun formatMkToolChipTitle(tool: MkLocalToolType): String = when (tool) {
    MkLocalToolType.PESQUISAR_OFERTAS -> "Ofertas"
    MkLocalToolType.COMPARAR_PRODUTOS -> "Comparar"
    MkLocalToolType.CONSULTAR_PRECO -> "Preço"
    MkLocalToolType.CONSULTAR_HISTORICO -> "Histórico"
    MkLocalToolType.CONSULTAR_MEMORIA -> "Memória"
    MkLocalToolType.ENSINAR_MK -> "Aprender"
    MkLocalToolType.CONSULTAR_PREFERENCIAS -> "Preferências"
    MkLocalToolType.CONSULTAR_DATA_HORA -> "Data e hora"
    MkLocalToolType.CONSULTAR_CATALOGO -> "Catálogo"
    MkLocalToolType.PESQUISAR_INTERNET -> "Internet"
}

private fun iconForTool(tool: MkLocalToolType): ImageVector = when (tool) {
    MkLocalToolType.PESQUISAR_OFERTAS -> Icons.Filled.Search
    MkLocalToolType.COMPARAR_PRODUTOS -> Icons.AutoMirrored.Filled.CompareArrows
    MkLocalToolType.CONSULTAR_PRECO -> Icons.Filled.AttachMoney
    MkLocalToolType.CONSULTAR_HISTORICO -> Icons.Filled.History
    MkLocalToolType.CONSULTAR_MEMORIA -> Icons.Filled.Memory
    MkLocalToolType.ENSINAR_MK -> Icons.Filled.School
    MkLocalToolType.CONSULTAR_PREFERENCIAS -> Icons.Filled.Psychology
    MkLocalToolType.CONSULTAR_DATA_HORA -> Icons.Filled.Schedule
    MkLocalToolType.CONSULTAR_CATALOGO -> Icons.Filled.Inventory2
    MkLocalToolType.PESQUISAR_INTERNET -> Icons.Filled.Public
}
