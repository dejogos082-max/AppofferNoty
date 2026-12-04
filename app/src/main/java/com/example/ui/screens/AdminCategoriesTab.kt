package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.designsystem.FrostedGlassCard
import com.example.core.designsystem.LumeMotionTokens
import com.example.core.designsystem.frontMkElasticPress
import com.example.data.model.AffiliateOffer
import com.example.data.model.DefaultCategorySpecs
import com.example.data.model.OfferCategory
import com.example.ui.components.CategoryIconGroup
import com.example.ui.components.CategoryIconOptions
import com.example.ui.components.MkAuraCardBackdrop
import com.example.ui.components.MkAuraPalette
import com.example.ui.components.categoryIconFor
import com.example.ui.components.categoryIconOptionFor
import com.example.ui.components.filterCategoryIconOptions
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.tabularNumbers

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AdminCategoriesTab(
    cloudCategories: List<OfferCategory>,
    offers: List<AffiliateOffer>,
    onCreateCategory: () -> Unit,
    onEditCategory: (OfferCategory) -> Unit,
    onToggleActive: (String, Boolean) -> Unit,
    onReorderCategory: (OfferCategory, Long) -> Unit,
    onDeleteCategory: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var pendingDeleteCategory by remember { mutableStateOf<OfferCategory?>(null) }

    val cloudNamesLower = remember(cloudCategories) {
        cloudCategories.map { it.name.trim().lowercase() }.toSet()
    }
    val uncustomizedDefaults = remember(cloudNamesLower) {
        DefaultCategorySpecs.filter { it.name.trim().lowercase() !in cloudNamesLower }
    }
    val offerCountByCategory = remember(offers) {
        offers.groupingBy { it.category.trim().lowercase() }.eachCount()
    }
    val filteredCloudCategories = remember(cloudCategories, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) cloudCategories
        else cloudCategories.filter { cat ->
            cat.name.lowercase().contains(q) || cat.iconKey.lowercase().contains(q)
        }
    }

    if (pendingDeleteCategory != null) {
        val target = pendingDeleteCategory!!
        AlertDialog(
            onDismissRequest = { pendingDeleteCategory = null },
            title = { Text("Excluir categoria?") },
            text = {
                Text("A categoria \"${target.name}\" será removida da nuvem. As ofertas vinculadas continuarão no catálogo.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCategory(target.id)
                        pendingDeleteCategory = null
                    }
                ) {
                    Text("Excluir")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteCategory = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_categories_tab"),
        contentPadding = PaddingValues(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Upgraded Categories Hero Summary + Primary CTA
        item(key = "categories_header") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .border(
                        width = 1.dp,
                        color = MkAuraPalette.Sapphire.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(22.dp)
                    )
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.86f))
            ) {
                MkAuraCardBackdrop(
                    active = true,
                    accentColor = MkAuraPalette.Violet,
                    intensity = 0.14f,
                    modifier = Modifier.matchParentSize()
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(MkAuraPalette.Sapphire, MkAuraPalette.Violet)
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Category,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "Categorias do Aplicativo",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "Sincronizadas em Vitrine, Busca, Perfil e Ofertas",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CategorySummaryPill(
                            value = cloudCategories.size.toString(),
                            label = "Na nuvem",
                            modifier = Modifier.weight(1f)
                        )
                        CategorySummaryPill(
                            value = uncustomizedDefaults.size.toString(),
                            label = "Padrões",
                            modifier = Modifier.weight(1f)
                        )
                        CategorySummaryPill(
                            value = "${CategoryIconOptions.size}",
                            label = "Ícones",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    val createInteraction = remember { MutableInteractionSource() }
                    Button(
                        onClick = onCreateCategory,
                        interactionSource = createInteraction,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .frontMkElasticPress(interactionSource = createInteraction, pressedScale = 0.97f)
                            .testTag("admin_create_category_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = "Criar Nova Categoria",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }

        // 2. Quick search filter for existing categories
        if (cloudCategories.isNotEmpty()) {
            item(key = "categories_search") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Filtrar categorias na nuvem…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Limpar busca")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_categories_search_input")
                )
            }

            item(key = "categories_cloud_label") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudDone,
                        contentDescription = null,
                        tint = MkAuraPalette.Emerald,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Categorias Sincronizadas (${filteredCloudCategories.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            items(filteredCloudCategories, key = { it.id }) { cat ->
                val linkedCount = offerCountByCategory[cat.name.trim().lowercase()] ?: 0
                val iconOption = remember(cat.iconKey) { categoryIconOptionFor(cat.iconKey) }
                FrostedGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_category_card_${cat.id}"),
                    shape = RoundedCornerShape(18.dp),
                    accentColor = if (cat.active) MkAuraPalette.Sapphire else MaterialTheme.colorScheme.outline
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (cat.active) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = categoryIconFor(cat.iconKey, cat.name),
                                        contentDescription = cat.name,
                                        tint = if (cat.active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(23.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = cat.name,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                        ) {
                                            Text(
                                                text = "#${cat.displayOrder}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold).tabularNumbers(),
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                        Text(
                                            text = "${iconOption.label} • $linkedCount oferta(s)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Switch(
                                checked = cat.active,
                                onCheckedChange = { onToggleActive(cat.id, it) }
                            )
                        }

                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                IconButton(
                                    onClick = { onReorderCategory(cat, -5L) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        Icons.Filled.ArrowUpward,
                                        contentDescription = "Subir prioridade",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onReorderCategory(cat, 5L) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        Icons.Filled.ArrowDownward,
                                        contentDescription = "Descer prioridade",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { onEditCategory(cat) },
                                    modifier = Modifier.height(38.dp),
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 0.dp)
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.size(5.dp))
                                    Text("Editar", style = MaterialTheme.typography.labelMedium)
                                }
                                IconButton(
                                    onClick = { pendingDeleteCategory = cat },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = "Excluir categoria",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Built-in default categories (1-tap cloud customization)
        if (uncustomizedDefaults.isNotEmpty()) {
            item(key = "categories_defaults") {
                FrostedGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    accentColor = MaterialTheme.colorScheme.outline
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Categorias Padrão Integradas",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Toque em qualquer categoria padrão para personalizar ícone, ordem ou visibilidade na nuvem.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            uncustomizedDefaults.forEach { def ->
                                Surface(
                                    onClick = { onEditCategory(def) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = categoryIconFor(def.iconKey, def.name),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(def.name, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategorySummaryPill(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = OutfitFontFamily,
                    fontWeight = FontWeight.Bold
                ).tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Full-screen Category Creation & Editing experience featuring:
 * - Live Vitrine chip & Search card preview reacting in real time
 * - Ergonomic priority order stepper
 * - Searchable & group-filtered 39-icon picker
 */
@Composable
internal fun CategoryEditorDialog(
    initial: OfferCategory,
    onDismiss: () -> Unit,
    onConfirm: (OfferCategory) -> Unit
) {
    val isNew = initial.id.isBlank() || initial.id.startsWith("default_")
    var name by remember { mutableStateOf(initial.name) }
    var selectedIconKey by remember { mutableStateOf(initial.iconKey.ifBlank { "LOCAL_OFFER" }) }
    var orderText by remember { mutableStateOf(initial.displayOrder.toString()) }
    var active by remember { mutableStateOf(initial.active) }
    var iconQuery by remember { mutableStateOf("") }
    var selectedIconGroup by remember { mutableStateOf(CategoryIconGroup.ALL) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val selectedOption = remember(selectedIconKey) { categoryIconOptionFor(selectedIconKey) }
    val filteredIcons = remember(iconQuery, selectedIconGroup) {
        filterCategoryIconOptions(iconQuery, selectedIconGroup)
    }
    val previewTitle = name.trim().ifBlank { "Nova Categoria" }

    fun adjustOrder(delta: Long) {
        val current = orderText.toLongOrNull() ?: 50L
        orderText = (current + delta).coerceIn(0L, 1000L).toString()
    }

    fun submitCategory() {
        val trimmed = name.trim()
        if (trimmed.length < 2) {
            errorText = "Informe um nome com ao menos 2 caracteres."
        } else {
            val order = (orderText.toLongOrNull() ?: 50L).coerceIn(0L, 1000L)
            onConfirm(
                initial.copy(
                    name = trimmed,
                    iconKey = selectedIconKey,
                    displayOrder = order,
                    active = active
                )
            )
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Scaffold(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .imePadding(),
                topBar = {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        shadowElevation = 2.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Fechar criador de categoria")
                                }
                                Column {
                                    Text(
                                        text = if (isNew) "Criar Categoria" else "Editar Categoria",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = "${CategoryIconOptions.size} ícones prontos para nuvem",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (active) MkAuraPalette.Emerald.copy(alpha = 0.14f)
                                else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = if (active) "Ativa" else "Oculta",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (active) MkAuraPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                },
                bottomBar = {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        shadowElevation = 8.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .weight(0.4f)
                                    .height(48.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Cancelar")
                            }
                            Button(
                                onClick = { submitCategory() },
                                modifier = Modifier
                                    .weight(0.6f)
                                    .height(48.dp)
                                    .testTag("category_save_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isNew) "Salvar Categoria" else "Atualizar")
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // 1. Live Preview Card (Vitrine Chip + Search Tile)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .border(
                                width = 1.dp,
                                color = MkAuraPalette.Sapphire.copy(alpha = 0.25f),
                                shape = RoundedCornerShape(20.dp)
                            )
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f))
                            .testTag("category_live_preview_card")
                    ) {
                        MkAuraCardBackdrop(
                            active = true,
                            accentColor = MkAuraPalette.Sapphire,
                            intensity = 0.14f,
                            modifier = Modifier.matchParentSize()
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Pré-visualização ao Vivo",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MkAuraPalette.Sapphire
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Preview A: Search Category Tile
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(MkAuraPalette.Sapphire, MkAuraPalette.Violet)
                                                    )
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = selectedOption.icon,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(21.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = previewTitle,
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Cartão na Busca",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                // Preview B: Vitrine Filter Chip
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = selectedOption.icon,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = previewTitle.take(14),
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 2. Name, Order Stepper & Visibility Card
                    FrostedGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        accentColor = MaterialTheme.colorScheme.primary
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Identidade e Prioridade",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )

                            OutlinedTextField(
                                value = name,
                                onValueChange = {
                                    name = it.take(40)
                                    errorText = null
                                },
                                label = { Text("Nome da categoria*") },
                                placeholder = { Text("Ex.: Cozinha Smart, Pet Shop, Escritório") },
                                supportingText = { Text("${name.length}/40 caracteres") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("category_name_input")
                            )

                            if (errorText != null) {
                                Text(
                                    text = errorText!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { adjustOrder(-10L) },
                                    modifier = Modifier.height(48.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp)
                                ) {
                                    Icon(Icons.Filled.Remove, contentDescription = "Diminuir ordem", modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(2.dp))
                                    Text("10")
                                }

                                OutlinedTextField(
                                    value = orderText,
                                    onValueChange = { orderText = it.filter { ch -> ch.isDigit() }.take(4) },
                                    label = { Text("Ordem (0–1000)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                )

                                OutlinedButton(
                                    onClick = { adjustOrder(10L) },
                                    modifier = Modifier.height(48.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp)
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = "Aumentar ordem", modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(2.dp))
                                    Text("10")
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = if (active) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                            contentDescription = null,
                                            tint = if (active) MkAuraPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column {
                                            Text(
                                                text = "Visível em todo o app",
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                            )
                                            Text(
                                                text = if (active) "Exibida na Vitrine e na Busca" else "Oculta temporariamente para clientes",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Switch(checked = active, onCheckedChange = { active = it })
                                }
                            }
                        }
                    }

                    // 3. 39-Icon Picker with Instant Search & Thematic Group Filters
                    FrostedGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        accentColor = MkAuraPalette.Violet
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Biblioteca de Ícones (${CategoryIconOptions.size})",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = "Selecionado: ${selectedOption.label}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MkAuraPalette.Sapphire
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MkAuraPalette.Sapphire.copy(alpha = 0.12f)
                                ) {
                                    Text(
                                        text = "${filteredIcons.size} exibidos",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MkAuraPalette.Sapphire,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = iconQuery,
                                onValueChange = { iconQuery = it },
                                placeholder = { Text("Buscar ícone (ex.: café, cozinha, bike, relógio)…") },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (iconQuery.isNotBlank()) {
                                        IconButton(onClick = { iconQuery = "" }) {
                                            Icon(Icons.Filled.Close, contentDescription = "Limpar busca de ícone")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("category_icon_search_input")
                            )

                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(CategoryIconGroup.entries, key = { it.name }) { group ->
                                    FilterChip(
                                        selected = selectedIconGroup == group,
                                        onClick = { selectedIconGroup = group },
                                        label = { Text(group.label) },
                                        modifier = Modifier.testTag("category_icon_group_${group.name}")
                                    )
                                }
                            }

                            if (filteredIcons.isEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                ) {
                                    Text(
                                        text = "Nenhum ícone encontrado para \"$iconQuery\". Tente outro termo ou toque em \"Todos\".",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp)
                                    )
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    filteredIcons.chunked(4).forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            rowItems.forEach { option ->
                                                val isSelected = selectedIconKey == option.key
                                                val tileScale by animateFloatAsState(
                                                    targetValue = if (isSelected) 1.03f else 1f,
                                                    animationSpec = LumeMotionTokens.iconPopSpring(),
                                                    label = "cat_icon_scale_${option.key}"
                                                )
                                                val tileBg by animateColorAsState(
                                                    targetValue = if (isSelected) {
                                                        MaterialTheme.colorScheme.primaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                                    },
                                                    animationSpec = LumeMotionTokens.gentleEffects(),
                                                    label = "cat_icon_bg_${option.key}"
                                                )
                                                val tileBorder by animateColorAsState(
                                                    targetValue = if (isSelected) {
                                                        MkAuraPalette.Sapphire
                                                    } else {
                                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                                    },
                                                    animationSpec = LumeMotionTokens.gentleEffects(),
                                                    label = "cat_icon_border_${option.key}"
                                                )

                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .graphicsLayer {
                                                            scaleX = tileScale
                                                            scaleY = tileScale
                                                        }
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(tileBg)
                                                        .border(
                                                            width = if (isSelected) 1.8.dp else 0.9.dp,
                                                            color = tileBorder,
                                                            shape = RoundedCornerShape(14.dp)
                                                        )
                                                        .clickable { selectedIconKey = option.key }
                                                        .padding(horizontal = 6.dp, vertical = 10.dp)
                                                        .testTag("category_icon_${option.key}"),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Column(
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = option.icon,
                                                            contentDescription = option.label,
                                                            tint = if (isSelected) MkAuraPalette.Sapphire else MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(22.dp)
                                                        )
                                                        Text(
                                                            text = option.label,
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                            ),
                                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            textAlign = TextAlign.Center
                                                        )
                                                    }
                                                }
                                            }
                                            repeat(4 - rowItems.size) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}
