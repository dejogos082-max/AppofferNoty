package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.designsystem.FrostedGlassCard
import com.example.core.designsystem.frontMkElasticPress
import com.example.data.model.AffiliateOffer
import com.example.data.model.AffiliatePlatform
import com.example.data.model.CustomerSegment
import com.example.data.model.PromoCampaign
import com.example.ui.components.MkAuraCardBackdrop
import com.example.ui.components.MkAuraPalette
import com.example.ui.components.platformAccentColor
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.tabularNumbers
import com.example.util.Formatters
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Immutable
data class AdminCampaignTemplate(
    val id: String,
    val label: String,
    val title: String,
    val message: String,
    val suggestedSegment: CustomerSegment
)

val AdminCampaignTemplates: List<AdminCampaignTemplate> = listOf(
    AdminCampaignTemplate(
        id = "flash_drop",
        label = "Relâmpago",
        title = "Oferta relâmpago liberada agora",
        message = "Desconto por tempo limitado com estoque reduzido. Confira antes de esgotar!",
        suggestedSegment = CustomerSegment.ALL
    ),
    AdminCampaignTemplate(
        id = "vip_coupon",
        label = "Cupom VIP",
        title = "Seleção exclusiva para clientes VIP",
        message = "Separamos descontos especiais e cupons ativos para sua categoria favorita.",
        suggestedSegment = CustomerSegment.VIP
    ),
    AdminCampaignTemplate(
        id = "price_drop",
        label = "Baixou Preço",
        title = "Menor preço da semana detectado",
        message = "O valor acabou de cair em destaque na vitrine. Aproveite enquanto o preço mantém!",
        suggestedSegment = CustomerSegment.TECH
    ),
    AdminCampaignTemplate(
        id = "reactivation",
        label = "Volta de Estoque",
        title = "Voltou ao estoque com desconto",
        message = "Um dos itens mais procurados retornou com condição promocional no App Offer.",
        suggestedSegment = CustomerSegment.REACTIVATION
    )
)

fun estimateCampaignReach(
    segment: CustomerSegment,
    segmentCounts: Map<CustomerSegment, Int>
): Int = if (segment == CustomerSegment.ALL) {
    segmentCounts.values.sum()
} else {
    segmentCounts[segment] ?: 0
}

fun filterAdminCampaigns(
    campaigns: List<PromoCampaign>,
    query: String,
    segmentFilter: CustomerSegment?,
    platformFilter: AffiliatePlatform?
): List<PromoCampaign> {
    val cleanQuery = query.trim().lowercase()
    return campaigns.filter { camp ->
        val matchesQuery = cleanQuery.isBlank() ||
            camp.title.lowercase().contains(cleanQuery) ||
            camp.message.lowercase().contains(cleanQuery)
        val matchesSegment = segmentFilter == null || camp.targetSegmentEnum() == segmentFilter
        val matchesPlatform = platformFilter == null || camp.platformEnum() == platformFilter
        matchesQuery && matchesSegment && matchesPlatform
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AdminCampaignsTab(
    campaigns: List<PromoCampaign>,
    offers: List<AffiliateOffer>,
    segmentCounts: Map<CustomerSegment, Int>,
    onSendCampaign: (String, String, CustomerSegment, String, AffiliatePlatform) -> Unit,
    onDeleteCampaign: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedSegmentFilter by remember { mutableStateOf<CustomerSegment?>(null) }
    var selectedPlatformFilter by remember { mutableStateOf<AffiliatePlatform?>(null) }
    var showComposer by remember { mutableStateOf(false) }
    var composerDraft by remember { mutableStateOf<PromoCampaign?>(null) }
    var pendingDeleteCampaign by remember { mutableStateOf<PromoCampaign?>(null) }

    val totalAudience = remember(segmentCounts) { segmentCounts.values.sum() }
    val offersById = remember(offers) { offers.associateBy { it.id } }
    val dateFormatter = remember { SimpleDateFormat("dd/MM HH:mm", Locale.forLanguageTag("pt-BR")) }

    val filteredCampaigns = remember(campaigns, searchQuery, selectedSegmentFilter, selectedPlatformFilter) {
        filterAdminCampaigns(
            campaigns = campaigns,
            query = searchQuery,
            segmentFilter = selectedSegmentFilter,
            platformFilter = selectedPlatformFilter
        )
    }

    if (showComposer) {
        AdminCampaignComposerDialog(
            initialDraft = composerDraft,
            offers = offers,
            segmentCounts = segmentCounts,
            onDismiss = {
                showComposer = false
                composerDraft = null
            },
            onPublish = { title, message, segment, offerId, platform ->
                onSendCampaign(title, message, segment, offerId, platform)
                showComposer = false
                composerDraft = null
            }
        )
    }

    if (pendingDeleteCampaign != null) {
        val target = pendingDeleteCampaign!!
        AlertDialog(
            onDismissRequest = { pendingDeleteCampaign = null },
            title = { Text("Remover campanha?") },
            text = {
                Text("A campanha \"${target.title}\" será removida do histórico administrativo.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCampaign(target.id)
                        pendingDeleteCampaign = null
                    }
                ) {
                    Text("Remover")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteCampaign = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_campaigns_tab"),
        contentPadding = PaddingValues(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Campaigns Executive Summary Card + Primary CTA
        item(key = "campaigns_hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .border(
                        width = 1.dp,
                        color = MkAuraPalette.Sapphire.copy(alpha = 0.26f),
                        shape = RoundedCornerShape(22.dp)
                    )
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.86f))
            ) {
                MkAuraCardBackdrop(
                    active = true,
                    accentColor = MaterialTheme.colorScheme.tertiary,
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
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(MkAuraPalette.Sapphire, MkAuraPalette.Cyan)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Campaign,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Central de Campanhas & Push",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Disparos segmentados com prévia ao vivo e oferta vinculada",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CampaignStatPill(
                            value = campaigns.size.toString(),
                            label = "Publicadas",
                            modifier = Modifier.weight(1f)
                        )
                        CampaignStatPill(
                            value = totalAudience.toString(),
                            label = "Base total",
                            modifier = Modifier.weight(1f)
                        )
                        CampaignStatPill(
                            value = "${offers.count { it.active }}",
                            label = "Ofertas prontas",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    val createInteraction = remember { MutableInteractionSource() }
                    Button(
                        onClick = {
                            composerDraft = null
                            showComposer = true
                        },
                        interactionSource = createInteraction,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .frontMkElasticPress(interactionSource = createInteraction, pressedScale = 0.97f)
                            .testTag("admin_open_campaign_composer_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Criar Nova Campanha",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }

        // 2. Search & Segment / Platform Filters
        item(key = "campaigns_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Buscar campanhas por título ou mensagem…") },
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
                        .testTag("admin_campaigns_search_input")
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item(key = "seg_all") {
                        FilterChip(
                            selected = selectedSegmentFilter == null && selectedPlatformFilter == null,
                            onClick = {
                                selectedSegmentFilter = null
                                selectedPlatformFilter = null
                            },
                            label = { Text("Todas (${campaigns.size})") }
                        )
                    }
                    items(CustomerSegment.entries, key = { "seg_${it.name}" }) { seg ->
                        FilterChip(
                            selected = selectedSegmentFilter == seg,
                            onClick = {
                                selectedSegmentFilter = if (selectedSegmentFilter == seg) null else seg
                            },
                            label = { Text(seg.displayName) }
                        )
                    }
                    items(AffiliatePlatform.entries, key = { "plat_${it.name}" }) { plat ->
                        FilterChip(
                            selected = selectedPlatformFilter == plat,
                            onClick = {
                                selectedPlatformFilter = if (selectedPlatformFilter == plat) null else plat
                            },
                            label = { Text(plat.displayName) }
                        )
                    }
                }
            }
        }

        // 3. History List or Empty State
        if (filteredCampaigns.isEmpty()) {
            item(key = "campaigns_empty") {
                FrostedGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    accentColor = MaterialTheme.colorScheme.outline
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = if (campaigns.isEmpty()) "Nenhuma campanha publicada ainda" else "Nenhuma campanha encontrada com esse filtro",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Use o botão \"Criar Nova Campanha\" acima para montar e disparar uma notificação segmentada.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredCampaigns, key = { it.id }) { camp ->
                val platform = camp.platformEnum()
                val segment = camp.targetSegmentEnum()
                val accent = platformAccentColor(platform)
                val linkedOffer = remember(camp.offerId, offersById) { offersById[camp.offerId] }
                val dateText = remember(camp.createdAt) {
                    camp.createdAt?.toDate()?.let { dateFormatter.format(it) } ?: "Recente"
                }

                FrostedGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_campaign_card_${camp.id}"),
                    shape = RoundedCornerShape(18.dp),
                    accentColor = accent
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = accent.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = platform.displayName,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = accent,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                ) {
                                    Text(
                                        text = segment.displayName,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                text = dateText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = camp.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = camp.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (linkedOffer != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Link,
                                        contentDescription = null,
                                        tint = MkAuraPalette.Sapphire,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "${linkedOffer.title} • ${Formatters.formatBrl(linkedOffer.promoPrice)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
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
                            OutlinedButton(
                                onClick = {
                                    composerDraft = camp
                                    showComposer = true
                                },
                                modifier = Modifier.height(36.dp),
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Reutilizar", style = MaterialTheme.typography.labelMedium)
                            }

                            IconButton(
                                onClick = { pendingDeleteCampaign = camp },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = "Remover campanha",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CampaignStatPill(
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
 * Full-screen Campaign Composer featuring:
 * - Live Mobile Push Notification preview banner
 * - 1-tap promotional templates
 * - Audience segmentation with live reach count
 * - Full searchable offer linker
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminCampaignComposerDialog(
    initialDraft: PromoCampaign?,
    offers: List<AffiliateOffer>,
    segmentCounts: Map<CustomerSegment, Int>,
    onDismiss: () -> Unit,
    onPublish: (String, String, CustomerSegment, String, AffiliatePlatform) -> Unit
) {
    var title by remember { mutableStateOf(initialDraft?.title.orEmpty()) }
    var message by remember { mutableStateOf(initialDraft?.message.orEmpty()) }
    var targetSegment by remember {
        mutableStateOf(initialDraft?.targetSegmentEnum() ?: CustomerSegment.ALL)
    }
    var platform by remember {
        mutableStateOf(initialDraft?.platformEnum() ?: AffiliatePlatform.MERCADO_LIVRE)
    }
    var linkedOfferId by remember { mutableStateOf(initialDraft?.offerId.orEmpty()) }
    var offerQuery by remember { mutableStateOf("") }

    val estimatedReach = remember(targetSegment, segmentCounts) {
        estimateCampaignReach(targetSegment, segmentCounts)
    }
    val selectedOffer = remember(linkedOfferId, offers) {
        offers.firstOrNull { it.id == linkedOfferId }
    }
    val filteredOffers = remember(offers, offerQuery) {
        val q = offerQuery.trim().lowercase()
        val activePool = offers.filter { it.active }.ifEmpty { offers }
        if (q.isBlank()) activePool.take(6)
        else activePool.filter {
            it.title.lowercase().contains(q) || it.category.lowercase().contains(q)
        }.take(8)
    }
    val canPublish = title.trim().length >= 2 && message.trim().length >= 2
    val platformAccent = platformAccentColor(platform)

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
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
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
                                    Icon(Icons.Filled.Close, contentDescription = "Fechar criador de campanha")
                                }
                                Column {
                                    Text(
                                        text = if (initialDraft != null) "Reutilizar Campanha" else "Nova Campanha Push",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = "Segmento ${targetSegment.displayName} • ${platform.displayName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MkAuraPalette.Sapphire.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "$estimatedReach clientes",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold).tabularNumbers(),
                                    color = MkAuraPalette.Sapphire,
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
                                    .weight(0.36f)
                                    .height(50.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Cancelar")
                            }
                            Button(
                                onClick = {
                                    if (canPublish) {
                                        onPublish(
                                            title.trim(),
                                            message.trim(),
                                            targetSegment,
                                            linkedOfferId,
                                            platform
                                        )
                                    }
                                },
                                enabled = canPublish,
                                modifier = Modifier
                                    .weight(0.64f)
                                    .height(50.dp)
                                    .testTag("send_campaign_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(7.dp))
                                Text("Publicar e Disparar Push")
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
                    // 1. Realistic Live Push Notification Preview Banner
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .border(
                                width = 1.dp,
                                color = platformAccent.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(20.dp)
                            )
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.90f))
                            .testTag("campaign_live_push_preview")
                    ) {
                        MkAuraCardBackdrop(
                            active = true,
                            accentColor = platformAccent,
                            intensity = 0.14f,
                            modifier = Modifier.matchParentSize()
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(15.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(MkAuraPalette.Sapphire, MkAuraPalette.Violet)
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AutoAwesome,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    Text(
                                        text = "App Offer • agora",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = platformAccent.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "Prévia Push",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = platformAccent,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = title.trim().ifBlank { "Título da sua notificação promocional" },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = message.trim().ifBlank {
                                        "Digite uma mensagem envolvente para aparecer aqui em tempo real."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                ) {
                                    Text(
                                        text = "${targetSegment.displayName} ($estimatedReach)",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                if (selectedOffer != null) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MkAuraPalette.Emerald.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = "Oferta: ${selectedOffer.title.take(18)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MkAuraPalette.Emerald,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 2. Quick 1-Tap Templates
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Modelos Rápidos (1 toque)",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(AdminCampaignTemplates, key = { it.id }) { tpl ->
                                Surface(
                                    onClick = {
                                        title = tpl.title
                                        message = tpl.message
                                        targetSegment = tpl.suggestedSegment
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    border = BorderStroke(0.9.dp, MkAuraPalette.Sapphire.copy(alpha = 0.28f)),
                                    modifier = Modifier.testTag("campaign_template_${tpl.id}")
                                ) {
                                    Text(
                                        text = tpl.label,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }

                    // 3. Copy Fields Card
                    FrostedGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        accentColor = MkAuraPalette.Sapphire
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Conteúdo da Notificação",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )

                            OutlinedTextField(
                                value = title,
                                onValueChange = { title = it.take(80) },
                                label = { Text("Título da Notificação*") },
                                placeholder = { Text("Ex.: Cupom relâmpago liberado agora!") },
                                supportingText = { Text("${title.length}/80 caracteres") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("campaign_title_input")
                            )

                            OutlinedTextField(
                                value = message,
                                onValueChange = { message = it.take(240) },
                                label = { Text("Mensagem promocional*") },
                                placeholder = { Text("Descreva o benefício, cupom ou urgência da oferta…") },
                                supportingText = { Text("${message.length}/240 caracteres") },
                                minLines = 3,
                                maxLines = 5,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("campaign_message_input")
                            )
                        }
                    }

                    // 4. Audience Segment & Platform Card
                    FrostedGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        accentColor = MkAuraPalette.Violet
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Segmentação e Plataforma",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )

                            Text(
                                text = "Grupo de clientes (alcance estimado)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CustomerSegment.entries.forEach { seg ->
                                    val count = estimateCampaignReach(seg, segmentCounts)
                                    FilterChip(
                                        selected = targetSegment == seg,
                                        onClick = { targetSegment = seg },
                                        label = { Text("${seg.displayName} ($count)") },
                                        modifier = Modifier.testTag("campaign_segment_${seg.name}")
                                    )
                                }
                            }

                            HorizontalDivider(
                                thickness = 0.6.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            )

                            Text(
                                text = "Loja em destaque",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AffiliatePlatform.entries.forEach { p ->
                                    val dotColor = platformAccentColor(p)
                                    FilterChip(
                                        selected = platform == p,
                                        onClick = { platform = p },
                                        leadingIcon = {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(dotColor)
                                            )
                                        },
                                        label = { Text(p.displayName) },
                                        modifier = Modifier.testTag("campaign_platform_${p.name}")
                                    )
                                }
                            }
                        }
                    }

                    // 5. Searchable Linked Offer Picker
                    if (offers.isNotEmpty()) {
                        FrostedGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            accentColor = MkAuraPalette.Emerald
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "Vincular Oferta (opcional)",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                        )
                                        Text(
                                            text = "Abre direto o produto quando o cliente tocar no push",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (linkedOfferId.isNotBlank()) {
                                        TextButton(onClick = { linkedOfferId = "" }) {
                                            Text("Remover")
                                        }
                                    }
                                }

                                AnimatedVisibility(visible = selectedOffer != null) {
                                    if (selectedOffer != null) {
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = MkAuraPalette.Emerald.copy(alpha = 0.12f),
                                            border = BorderStroke(1.dp, MkAuraPalette.Emerald.copy(alpha = 0.4f))
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(10.dp),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.CheckCircle,
                                                    contentDescription = null,
                                                    tint = MkAuraPalette.Emerald,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = selectedOffer.title,
                                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = "${selectedOffer.category} • ${Formatters.formatBrl(selectedOffer.promoPrice)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = offerQuery,
                                    onValueChange = { offerQuery = it },
                                    placeholder = { Text("Buscar oferta por nome ou categoria…") },
                                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                    trailingIcon = {
                                        if (offerQuery.isNotBlank()) {
                                            IconButton(onClick = { offerQuery = "" }) {
                                                Icon(Icons.Filled.Close, contentDescription = "Limpar busca de oferta")
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    filteredOffers.forEach { offer ->
                                        val isPicked = linkedOfferId == offer.id
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    if (isPicked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                                                )
                                                .clickable {
                                                    linkedOfferId = if (isPicked) "" else offer.id
                                                    platform = offer.platformEnum()
                                                }
                                                .padding(horizontal = 12.dp, vertical = 9.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = offer.title,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${offer.category} • ${Formatters.formatBrl(offer.promoPrice)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (offer.discountPercent > 0) {
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = MkAuraPalette.Sapphire.copy(alpha = 0.14f)
                                                ) {
                                                    Text(
                                                        text = "-${offer.discountPercent}%",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                        color = MkAuraPalette.Sapphire,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                    )
                                                }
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
