package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LaptopMac
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import com.example.core.designsystem.FrostedGlassCard
import com.example.core.designsystem.LumeMotionTokens
import com.example.core.designsystem.frontMkElasticPress
import com.example.domain.intelligence.MkDefaultQuickFilterChips
import com.example.domain.intelligence.MkExecutedToolCall
import com.example.domain.intelligence.MkLocalToolType
import com.example.domain.intelligence.MkQuickFilterChip
import com.example.domain.intelligence.MkThinkingStep
import com.example.ui.components.resolveAuthContrastForeground

/**
 * Gemini-style luminous spinning circular ring orbiting around a gently pulsing sparkle.
 */
@Composable
fun MkGeminiSpinningHalo(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp
) {
    val transition = rememberInfiniteTransition(label = "mk_gemini_thinking_halo")
    val rotationAngleState = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "halo_rotation"
    )
    val counterRotationState = transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "halo_counter_rotation"
    )
    val sparkleScaleState = transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sparkle_pulse"
    )

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawWithCache {
                    val strokePx = 3.dp.toPx()
                    val outerStroke = Stroke(width = strokePx * 1.4f, cap = StrokeCap.Round)
                    val innerStroke = Stroke(width = strokePx, cap = StrokeCap.Round)
                    val outerBrush = Brush.sweepGradient(
                        colors = listOf(
                            primary.copy(alpha = 0.06f),
                            secondary.copy(alpha = 0.35f),
                            tertiary.copy(alpha = 0.08f),
                            primary.copy(alpha = 0.06f)
                        )
                    )
                    val innerBrush = Brush.sweepGradient(
                        0.0f to Color.Transparent,
                        0.28f to primary.copy(alpha = 0.25f),
                        0.62f to secondary,
                        0.85f to tertiary,
                        1.0f to primary
                    )
                    val outerRadius = (this.size.minDimension - strokePx) / 2f

                    onDrawBehind {
                        rotate(degrees = counterRotationState.value) {
                            drawCircle(
                                brush = outerBrush,
                                radius = outerRadius,
                                style = outerStroke
                            )
                        }
                        rotate(degrees = rotationAngleState.value) {
                            drawArc(
                                brush = innerBrush,
                                startAngle = 0f,
                                sweepAngle = 305f,
                                useCenter = false,
                                style = innerStroke
                            )
                        }
                    }
                }
        )

        Icon(
            imageVector = Icons.Filled.AutoAwesome,
            contentDescription = "Pensando",
            tint = primary,
            modifier = Modifier
                .size(size * 0.46f)
                .graphicsLayer {
                    val s = sparkleScaleState.value
                    scaleX = s
                    scaleY = s
                }
        )
    }
}

/**
 * Live Thinking card displayed while MK Intelligence is reasoning.
 * Shows the Gemini-style spinning ring, current human-readable status, and expandable live steps.
 */
@Composable
fun MkGeminiThinkingLiveCard(
    currentLabel: String,
    liveSteps: List<MkThinkingStep>,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable { mutableStateOf(true) }
    val chevronAngle by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = LumeMotionTokens.fastSpatial(),
        label = "live_thinking_chevron"
    )

    FrostedGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = LumeMotionTokens.expressiveSpatial())
            .testTag("mk_live_thinking_card"),
        shape = RoundedCornerShape(18.dp),
        accentColor = MaterialTheme.colorScheme.primary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MkGeminiSpinningHalo(size = 38.dp)

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Pensando 💭",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = currentLabel.ifBlank { "Analisando as melhores opções para você…" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    imageVector = Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Recolher pensamento" else "Expandir pensamento",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(chevronAngle)
                )
            }

            AnimatedVisibility(
                visible = expanded && liveSteps.isNotEmpty(),
                enter = fadeIn(LumeMotionTokens.gentleEffects()) + expandVertically(LumeMotionTokens.expressiveSpatial()),
                exit = fadeOut(LumeMotionTokens.gentleEffects()) + shrinkVertically(LumeMotionTokens.fastSpatial())
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.36f))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    liveSteps.forEach { step ->
                        MkThinkingStepRow(step = step)
                    }
                }
            }
        }
    }
}

/**
 * Collapsible "Pensamento 💭" panel attached to every completed AI response.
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
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.44f),
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Pensamento 💭",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = buildString {
                            append("• ${steps.size} etapas • $durationLabel")
                            if (memoryHighlightsCount > 0) append(" • com memória")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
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
                        .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    steps.forEach { step ->
                        MkThinkingStepRow(step = step)
                    }
                }
            }
        }
    }
}

@Composable
private fun MkThinkingStepRow(step: MkThinkingStep) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
            modifier = Modifier
                .padding(top = 2.dp)
                .size(14.dp)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = step.title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = step.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
 * Discrete real-time typing / generation indicator showing active local engine without bulky steps.
 */
@Composable
fun MkDiscreteTypingIndicator(
    currentLabel: String,
    backendLabel: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mk_discrete_typing_indicator"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.62f),
        border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.32f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MkGeminiSpinningHalo(size = 24.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = currentLabel.ifBlank { "Analisando sua pergunta com Firebase AI Logic…" },
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "MK Intelligence • $backendLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Visible horizontal rail of chips showing each real on-device tool consulted during response formulation.
 */
@Composable
fun MkExecutedToolsChipsRow(
    tools: List<MkExecutedToolCall>,
    modifier: Modifier = Modifier
) {
    if (tools.isEmpty()) return

    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mk_executed_tools_chips_row"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(vertical = 2.dp)
    ) {
        items(tools, key = { "${it.tool.id}_${it.summaryResult.hashCode()}" }) { call ->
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
                        contentDescription = call.tool.displayLabel,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "${call.tool.id} (${call.durationMs}ms)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private fun iconForTool(tool: MkLocalToolType): ImageVector = when (tool) {
    MkLocalToolType.PESQUISAR_OFERTAS -> Icons.Filled.Search
    MkLocalToolType.COMPARAR_PRODUTOS -> Icons.Filled.CompareArrows
    MkLocalToolType.CONSULTAR_PRECO -> Icons.Filled.AttachMoney
    MkLocalToolType.CONSULTAR_HISTORICO -> Icons.Filled.History
    MkLocalToolType.CONSULTAR_MEMORIA -> Icons.Filled.Memory
    MkLocalToolType.ENSINAR_MK -> Icons.Filled.School
    MkLocalToolType.CONSULTAR_PREFERENCIAS -> Icons.Filled.Psychology
    MkLocalToolType.CONSULTAR_DATA_HORA -> Icons.Filled.Schedule
    MkLocalToolType.CONSULTAR_CATALOGO -> Icons.Filled.Inventory2
    MkLocalToolType.PESQUISAR_INTERNET -> Icons.Filled.Public
}

