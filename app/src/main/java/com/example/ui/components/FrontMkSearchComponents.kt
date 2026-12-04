package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.database.SearchHistoryEntity
import com.example.core.designsystem.FrontMkMotionMath
import com.example.core.designsystem.LumeMotionTokens
import com.example.core.designsystem.RollingNumericText
import com.example.core.designsystem.frontMkElasticPress
import com.example.core.model.SearchSuggestion
import com.example.core.model.SearchSuggestionType
import com.example.data.model.AffiliatePlatform
import com.example.data.model.OfferCategory
import com.example.util.Formatters
import com.example.viewmodel.OfferSortOption
import com.example.viewmodel.SearchFilterState

enum class FrontMkActiveFilterKind {
    CATEGORY,
    PLATFORM,
    PRICE_RANGE,
    MIN_DISCOUNT,
    FLASH_ONLY,
    SORT
}

data class FrontMkActiveFilterChip(
    val id: String,
    val label: String,
    val kind: FrontMkActiveFilterKind
)

/**
 * Pure JVM-testable filter summary builder powering the Search filter badge count
 * and one-tap removable active filter pills.
 */
object FrontMkSearchFilterSummary {
    fun buildActiveChips(filters: SearchFilterState): List<FrontMkActiveFilterChip> {
        val list = mutableListOf<FrontMkActiveFilterChip>()
        filters.selectedCategory?.takeIf { it.isNotBlank() }?.let { cat ->
            list.add(FrontMkActiveFilterChip("cat_$cat", cat, FrontMkActiveFilterKind.CATEGORY))
        }
        filters.selectedPlatform?.let { platform ->
            list.add(
                FrontMkActiveFilterChip(
                    id = "plat_${platform.name}",
                    label = platform.displayName,
                    kind = FrontMkActiveFilterKind.PLATFORM
                )
            )
        }
        if (filters.minPrice > 0f || filters.maxPrice < 10000f) {
            list.add(
                FrontMkActiveFilterChip(
                    id = "price",
                    label = "R$ ${filters.minPrice.toInt()}–${filters.maxPrice.toInt()}",
                    kind = FrontMkActiveFilterKind.PRICE_RANGE
                )
            )
        }
        if (filters.minDiscount > 0) {
            list.add(
                FrontMkActiveFilterChip(
                    id = "disc_${filters.minDiscount}",
                    label = "${filters.minDiscount}%+ OFF",
                    kind = FrontMkActiveFilterKind.MIN_DISCOUNT
                )
            )
        }
        if (filters.flashOnly) {
            list.add(
                FrontMkActiveFilterChip(
                    id = "flash",
                    label = "Relâmpago",
                    kind = FrontMkActiveFilterKind.FLASH_ONLY
                )
            )
        }
        if (filters.sortOption != OfferSortOption.HOTTEST) {
            list.add(
                FrontMkActiveFilterChip(
                    id = "sort_${filters.sortOption.name}",
                    label = filters.sortOption.label,
                    kind = FrontMkActiveFilterKind.SORT
                )
            )
        }
        return list
    }

    fun countActiveFilters(filters: SearchFilterState): Int = buildActiveChips(filters).size
}

private val SearchBarCapsuleShape = RoundedCornerShape(22.dp)
private val SearchSwitcherShape = RoundedCornerShape(18.dp)
private val SearchSwitcherPillShape = RoundedCornerShape(14.dp)
private val DiscoveryCardShape = RoundedCornerShape(16.dp)

@Composable
fun FrontMkSearchHeader(
    resultCount: Int,
    isGridLayout: Boolean,
    showLayoutToggle: Boolean,
    onToggleLayout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Explorar",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                RollingNumericText(
                    text = resultCount.toString(),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = if (resultCount == 1) "oferta encontrada" else "ofertas encontradas",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        AnimatedVisibility(
            visible = showLayoutToggle,
            enter = fadeIn(LumeMotionTokens.gentleEffects()) + scaleIn(initialScale = 0.85f, animationSpec = LumeMotionTokens.fastSpatial()),
            exit = fadeOut(LumeMotionTokens.gentleEffects()) + scaleOut(targetScale = 0.85f, animationSpec = LumeMotionTokens.fastSpatial())
        ) {
            val toggleInteraction = remember { MutableInteractionSource() }
            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleLayout()
                },
                interactionSource = toggleInteraction,
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                modifier = Modifier
                    .height(42.dp)
                    .minimumInteractiveComponentSize()
                    .frontMkElasticPress(interactionSource = toggleInteraction, pressedScale = 0.92f)
                    .testTag("search_layout_toggle_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AnimatedContent(
                        targetState = isGridLayout,
                        transitionSpec = {
                            (scaleIn(initialScale = 0.72f, animationSpec = LumeMotionTokens.iconPopSpring()) +
                                fadeIn(LumeMotionTokens.gentleEffects()))
                                .togetherWith(
                                    scaleOut(targetScale = 0.72f, animationSpec = LumeMotionTokens.fastSpatial()) +
                                        fadeOut(LumeMotionTokens.gentleEffects())
                                )
                        },
                        label = "search_layout_mode_icon"
                    ) { grid ->
                        Icon(
                            imageVector = if (grid) Icons.Rounded.GridView else Icons.AutoMirrored.Rounded.ViewList,
                            contentDescription = if (grid) "Alternar para lista" else "Alternar para grade",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = if (isGridLayout) "Grade" else "Lista",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
fun FrontMkReactiveSearchBar(
    query: String,
    activeFilterCount: Int,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onOpenFilters: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var isFocused by remember { mutableStateOf(false) }

    val borderColor by animateColorAsState(
        targetValue = if (isFocused) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)
        },
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "search_bar_border"
    )
    val containerColor by animateColorAsState(
        targetValue = if (isFocused) {
            MaterialTheme.colorScheme.surface
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "search_bar_bg"
    )
    val focusBorderWidth by animateDpAsState(
        targetValue = if (isFocused) 1.6.dp else 1.dp,
        animationSpec = LumeMotionTokens.fastSpatial(),
        label = "search_bar_border_width"
    )
    val searchIconTint by animateColorAsState(
        targetValue = if (isFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "search_icon_tint"
    )
    val searchIconScale by animateFloatAsState(
        targetValue = if (isFocused) 1.08f else 1f,
        animationSpec = LumeMotionTokens.iconPopSpring(),
        label = "search_icon_scale"
    )

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier
                .weight(1f)
                .height(54.dp),
            shape = SearchBarCapsuleShape,
            color = containerColor,
            border = BorderStroke(focusBorderWidth, borderColor),
            tonalElevation = if (isFocused) 3.dp else 0.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = searchIconTint,
                    modifier = Modifier
                        .size(21.dp)
                        .graphicsLayer {
                            scaleX = searchIconScale
                            scaleY = searchIconScale
                        }
                )
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Buscar produto, marca ou cupom…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { isFocused = it.isFocused }
                            .testTag("search_query_input")
                    )
                }

                AnimatedVisibility(
                    visible = query.isNotBlank(),
                    enter = scaleIn(initialScale = 0.65f, animationSpec = LumeMotionTokens.iconPopSpring()) +
                        fadeIn(LumeMotionTokens.gentleEffects()),
                    exit = scaleOut(targetScale = 0.65f, animationSpec = LumeMotionTokens.fastSpatial()) +
                        fadeOut(LumeMotionTokens.gentleEffects())
                ) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onQueryChange("")
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Limpar busca",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        val filterBtnInteraction = remember { MutableInteractionSource() }
        val hasActiveFilters = activeFilterCount > 0
        val filterBg by animateColorAsState(
            targetValue = if (hasActiveFilters) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.primaryContainer
            },
            animationSpec = LumeMotionTokens.gentleEffects(),
            label = "filter_btn_bg"
        )
        val filterTint by animateColorAsState(
            targetValue = if (hasActiveFilters) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.primary
            },
            animationSpec = LumeMotionTokens.gentleEffects(),
            label = "filter_btn_tint"
        )

        val badgePop = remember { Animatable(1f) }
        var lastCount by remember { mutableStateOf(activeFilterCount) }
        LaunchedEffect(activeFilterCount) {
            if (activeFilterCount != lastCount && activeFilterCount > 0) {
                lastCount = activeFilterCount
                badgePop.snapTo(1.32f)
                badgePop.animateTo(1f, animationSpec = LumeMotionTokens.badgePopSpring())
            } else {
                lastCount = activeFilterCount
            }
        }

        Box(contentAlignment = Alignment.TopEnd) {
            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOpenFilters()
                },
                interactionSource = filterBtnInteraction,
                modifier = Modifier
                    .size(54.dp)
                    .frontMkElasticPress(interactionSource = filterBtnInteraction, pressedScale = 0.90f)
                    .testTag("open_filters_button"),
                shape = SearchBarCapsuleShape,
                color = filterBg,
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = if (hasActiveFilters) 0.9f else 0.35f)
                )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Abrir filtros avançados",
                        tint = filterTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = hasActiveFilters,
                enter = scaleIn(initialScale = 0.5f, animationSpec = LumeMotionTokens.badgePopSpring()) +
                    fadeIn(LumeMotionTokens.gentleEffects()),
                exit = scaleOut(targetScale = 0.5f, animationSpec = LumeMotionTokens.fastSpatial()) +
                    fadeOut(LumeMotionTokens.gentleEffects())
            ) {
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = badgePop.value
                            scaleY = badgePop.value
                            translationX = 3.dp.toPx()
                            translationY = (-3).dp.toPx()
                        }
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.tertiary)
                        .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    RollingNumericText(
                        text = activeFilterCount.coerceAtMost(9).toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onTertiary
                    )
                }
            }
        }
    }
}

@Composable
fun FrontMkSlidingSourceSwitcher(
    selectedTab: Int,
    catalogCount: Int,
    liveSearchEnabled: Boolean,
    liveSearchLabel: String,
    onSelectCatalog: () -> Unit,
    onSelectLive: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val flightProgress = remember { Animatable(0f) }
    var lastTab by remember { mutableStateOf(selectedTab) }
    LaunchedEffect(selectedTab) {
        if (selectedTab != lastTab) {
            lastTab = selectedTab
            flightProgress.snapTo(0f)
            flightProgress.animateTo(1f, tween(durationMillis = 260, easing = FastOutSlowInEasing))
            flightProgress.snapTo(0f)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(SearchSwitcherShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), SearchSwitcherShape)
            .padding(4.dp)
    ) {
        val halfWidth = (maxWidth - 4.dp) / 2f
        val targetOffset = if (selectedTab == 0) 0.dp else halfWidth + 4.dp
        val animatedOffset by animateDpAsState(
            targetValue = targetOffset,
            animationSpec = LumeMotionTokens.navPillSpring(),
            label = "search_source_pill_x"
        )

        Box(
            modifier = Modifier
                .graphicsLayer {
                    val stretchX = FrontMkMotionMath.navPillStretchFactor(flightProgress.value, maxStretch = 0.10f)
                    translationX = animatedOffset.toPx()
                    scaleX = stretchX
                    scaleY = 1f - ((stretchX - 1f) * 0.3f)
                }
                .width(halfWidth)
                .height(42.dp)
                .clip(SearchSwitcherPillShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                    SearchSwitcherPillShape
                )
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val catalogColor by animateColorAsState(
                targetValue = if (selectedTab == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = LumeMotionTokens.gentleEffects(),
                label = "src_catalog_color"
            )
            val liveColor by animateColorAsState(
                targetValue = when {
                    !liveSearchEnabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    selectedTab == 1 -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = LumeMotionTokens.gentleEffects(),
                label = "src_live_color"
            )

            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(SearchSwitcherPillShape)
                    .clickable(role = Role.Tab) {
                        if (selectedTab != 0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectCatalog()
                    }
                    .testTag("source_tab_catalog"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Catálogo",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Medium,
                    color = catalogColor
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(catalogColor.copy(alpha = 0.14f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    RollingNumericText(
                        text = catalogCount.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = catalogColor
                    )
                }
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(SearchSwitcherPillShape)
                    .clickable(enabled = liveSearchEnabled, role = Role.Tab) {
                        if (selectedTab != 1) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectLive()
                    }
                    .testTag("source_tab_ml_api"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = liveColor,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = liveSearchLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Medium,
                    color = liveColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private data class QuickShortcutSpec(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val isActive: Boolean,
    val onClick: () -> Unit
)

@Composable
fun FrontMkSearchQuickShortcutsRow(
    filters: SearchFilterState,
    onUpdateFilters: ((SearchFilterState) -> SearchFilterState) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val shortcuts = listOf(
        QuickShortcutSpec(
            id = "flash",
            label = "Relâmpago",
            icon = Icons.Rounded.Bolt,
            isActive = filters.flashOnly,
            onClick = { onUpdateFilters { it.copy(flashOnly = !it.flashOnly) } }
        ),
        QuickShortcutSpec(
            id = "disc30",
            label = "30%+ OFF",
            icon = Icons.Rounded.Percent,
            isActive = filters.minDiscount >= 30,
            onClick = {
                onUpdateFilters {
                    it.copy(minDiscount = if (it.minDiscount >= 30) 0 else 30)
                }
            }
        ),
        QuickShortcutSpec(
            id = "lowest",
            label = "Menor preço",
            icon = Icons.AutoMirrored.Rounded.TrendingDown,
            isActive = filters.sortOption == OfferSortOption.LOWEST_PRICE,
            onClick = {
                onUpdateFilters {
                    it.copy(
                        sortOption = if (it.sortOption == OfferSortOption.LOWEST_PRICE) {
                            OfferSortOption.HOTTEST
                        } else {
                            OfferSortOption.LOWEST_PRICE
                        }
                    )
                }
            }
        ),
        QuickShortcutSpec(
            id = "popular",
            label = "Em alta",
            icon = Icons.Rounded.LocalFireDepartment,
            isActive = filters.sortOption == OfferSortOption.MOST_CLICKED,
            onClick = {
                onUpdateFilters {
                    it.copy(
                        sortOption = if (it.sortOption == OfferSortOption.MOST_CLICKED) {
                            OfferSortOption.HOTTEST
                        } else {
                            OfferSortOption.MOST_CLICKED
                        }
                    )
                }
            }
        )
    )

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(shortcuts, key = { it.id }) { item ->
            val interaction = remember { MutableInteractionSource() }
            val bgColor by animateColorAsState(
                targetValue = if (item.isActive) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                animationSpec = LumeMotionTokens.gentleEffects(),
                label = "shortcut_bg_${item.id}"
            )
            val contentColor by animateColorAsState(
                targetValue = if (item.isActive) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = LumeMotionTokens.gentleEffects(),
                label = "shortcut_fg_${item.id}"
            )
            val borderColor by animateColorAsState(
                targetValue = if (item.isActive) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                },
                animationSpec = LumeMotionTokens.gentleEffects(),
                label = "shortcut_border_${item.id}"
            )

            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    item.onClick()
                },
                interactionSource = interaction,
                shape = RoundedCornerShape(999.dp),
                color = bgColor,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier
                    .height(38.dp)
                    .frontMkElasticPress(interactionSource = interaction, pressedScale = 0.93f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (item.isActive) FontWeight.Bold else FontWeight.Medium,
                        color = contentColor
                    )
                }
            }
        }
    }
}

@Composable
fun FrontMkActiveFilterStrip(
    activeChips: List<FrontMkActiveFilterChip>,
    onRemoveChip: (FrontMkActiveFilterKind) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    AnimatedVisibility(
        visible = activeChips.isNotEmpty(),
        enter = expandVertically(animationSpec = LumeMotionTokens.expressiveSpatial()) +
            fadeIn(LumeMotionTokens.gentleEffects()),
        exit = shrinkVertically(animationSpec = LumeMotionTokens.fastSpatial()) +
            fadeOut(LumeMotionTokens.gentleEffects()),
        modifier = modifier
    ) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(activeChips, key = { it.id }) { chip ->
                val chipInteraction = remember { MutableInteractionSource() }
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onRemoveChip(chip.kind)
                    },
                    interactionSource = chipInteraction,
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .height(32.dp)
                        .frontMkElasticPress(interactionSource = chipInteraction, pressedScale = 0.93f)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 11.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = chip.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1
                        )
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remover filtro ${chip.label}",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
            item(key = "clear_all_filters") {
                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClearAll()
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text(
                        text = "Limpar tudo",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun FrontMkSearchDiscoveryPanel(
    visible: Boolean,
    searchHistory: List<SearchHistoryEntity>,
    availableCategories: List<OfferCategory>,
    selectedCategory: String?,
    onSelectHistoryQuery: (String) -> Unit,
    onDeleteHistoryQuery: (String) -> Unit,
    onClearHistory: () -> Unit,
    onSelectCategory: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(animationSpec = LumeMotionTokens.expressiveSpatial()) +
            fadeIn(LumeMotionTokens.gentleEffects()),
        exit = shrinkVertically(animationSpec = LumeMotionTokens.fastSpatial()) +
            fadeOut(LumeMotionTokens.gentleEffects()),
        modifier = modifier
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AnimatedVisibility(
                visible = searchHistory.isNotEmpty(),
                enter = expandVertically(animationSpec = LumeMotionTokens.expressiveSpatial()) +
                    fadeIn(LumeMotionTokens.gentleEffects()),
                exit = shrinkVertically(animationSpec = LumeMotionTokens.fastSpatial()) +
                    fadeOut(LumeMotionTokens.gentleEffects())
            ) {
                Column(
                    modifier = Modifier.testTag("search_history_section"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Buscas recentes",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = onClearHistory,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text("Limpar", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(searchHistory, key = { it.normalizedQuery }) { entry ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectHistoryQuery(entry.displayQuery)
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.History,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = entry.displayQuery,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { onDeleteHistoryQuery(entry.displayQuery) },
                                        modifier = Modifier.size(20.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Remover busca recente",
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Highlighted category cards strip
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Categorias em destaque",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    item(key = "cat_all") {
                        FrontMkDiscoveryCategoryCard(
                            label = "Todas",
                            icon = Icons.Rounded.GridView,
                            selected = selectedCategory == null,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectCategory(null)
                            }
                        )
                    }
                    items(availableCategories, key = { it.name }) { cat ->
                        val isSelected = selectedCategory.equals(cat.name, ignoreCase = true)
                        FrontMkDiscoveryCategoryCard(
                            label = cat.name,
                            icon = categoryIconFor(cat.iconKey, cat.name),
                            selected = isSelected,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectCategory(if (isSelected) null else cat.name)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FrontMkDiscoveryCategoryCard(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val bgColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "disc_cat_bg_$label"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        },
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "disc_cat_border_$label"
    )
    val iconContainer by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
        },
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "disc_cat_icon_bg_$label"
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.primary
        },
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "disc_cat_icon_tint_$label"
    )

    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = DiscoveryCardShape,
        color = bgColor,
        border = BorderStroke(if (selected) 1.4.dp else 1.dp, borderColor),
        modifier = Modifier
            .frontMkElasticPress(interactionSource = interaction, pressedScale = 0.93f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(iconContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (selected) Icons.Rounded.Check else icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
fun FrontMkSearchSuggestionsCard(
    visible: Boolean,
    suggestions: List<SearchSuggestion>,
    onSelectSuggestion: (SearchSuggestion) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    AnimatedVisibility(
        visible = visible && suggestions.isNotEmpty(),
        enter = expandVertically(animationSpec = LumeMotionTokens.expressiveSpatial()) +
            fadeIn(LumeMotionTokens.gentleEffects()) +
            scaleIn(initialScale = 0.96f, animationSpec = LumeMotionTokens.expressiveSpatial()),
        exit = shrinkVertically(animationSpec = LumeMotionTokens.fastSpatial()) +
            fadeOut(LumeMotionTokens.gentleEffects()),
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("search_suggestions_card"),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
            tonalElevation = 2.dp
        ) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                val visibleList = suggestions.take(5)
                visibleList.forEachIndexed { idx, suggestion ->
                    val icon = when (suggestion.type) {
                        SearchSuggestionType.HISTORY -> Icons.Filled.History
                        SearchSuggestionType.CATEGORY -> Icons.Filled.Category
                        SearchSuggestionType.OFFER -> Icons.Filled.LocalOffer
                    }
                    val rowInteraction = remember { MutableInteractionSource() }
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectSuggestion(suggestion)
                        },
                        interactionSource = rowInteraction,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.frontMkElasticPress(interactionSource = rowInteraction, pressedScale = 0.985f)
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
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = suggestion.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (suggestion.subtitle.isNotBlank()) {
                                    Text(
                                        text = suggestion.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    if (idx < visibleList.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FrontMkSearchFilterSheet(
    filters: SearchFilterState,
    activeFilterCount: Int,
    onUpdateFilters: ((SearchFilterState) -> SearchFilterState) -> Unit,
    onResetFilters: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Filtros avançados",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (activeFilterCount == 0) {
                            "Personalize preço, desconto e ordenação"
                        } else {
                            "$activeFilterCount filtro(s) ativo(s)"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onResetFilters()
                    },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("Limpar", fontWeight = FontWeight.SemiBold)
                }
            }

            // Price range card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Faixa de preço",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            RollingNumericText(
                                text = Formatters.formatBrl(filters.minPrice.toDouble()),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text("–", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            RollingNumericText(
                                text = Formatters.formatBrl(filters.maxPrice.toDouble()),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    RangeSlider(
                        value = filters.minPrice..filters.maxPrice,
                        onValueChange = { range ->
                            onUpdateFilters { it.copy(minPrice = range.start, maxPrice = range.endInclusive) }
                        },
                        valueRange = 0f..10000f
                    )
                }
            }

            // Platform selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Loja parceira", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AffiliatePlatform.entries.forEach { platform ->
                        FilterChip(
                            selected = filters.selectedPlatform == platform,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onUpdateFilters {
                                    it.copy(selectedPlatform = if (it.selectedPlatform == platform) null else platform)
                                }
                            },
                            label = { Text(platform.displayName) }
                        )
                    }
                }
            }

            // Minimum discount
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Desconto mínimo", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 15, 30, 50).forEach { pct ->
                        FilterChip(
                            selected = filters.minDiscount == pct,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onUpdateFilters { it.copy(minDiscount = pct) }
                            },
                            label = { Text(if (pct == 0) "Qualquer" else "${pct}%+") }
                        )
                    }
                }
            }

            // Sort option
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Ordenação", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OfferSortOption.entries.forEach { opt ->
                        FilterChip(
                            selected = filters.sortOption == opt,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onUpdateFilters { it.copy(sortOption = opt) }
                            },
                            label = { Text(opt.label) }
                        )
                    }
                }
            }

            // Highlighted flash only toggle
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (filters.flashOnly) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                border = BorderStroke(
                    1.dp,
                    if (filters.flashOnly) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text("Apenas ofertas relâmpago", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text("Destaca promoções por tempo limitado", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Switch(
                        checked = filters.flashOnly,
                        onCheckedChange = { checked ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUpdateFilters { it.copy(flashOnly = checked) }
                        }
                    )
                }
            }

            val applyInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDismiss()
                },
                interactionSource = applyInteraction,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .frontMkElasticPress(interactionSource = applyInteraction, pressedScale = 0.97f),
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = if (activeFilterCount > 0) "Aplicar filtros ($activeFilterCount)" else "Aplicar",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
