package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.AffiliateOffer
import com.example.data.model.AffiliatePlatform
import com.example.data.model.CustomerSegment
import com.example.data.model.DefaultCategorySpecs
import com.example.data.model.OfferCategory
import com.example.data.remote.LinkPhotoExtractor
import com.example.data.remote.LinkPreviewUiState
import com.example.ui.components.PlatformBadge
import com.example.ui.components.categoryIconFor
import com.example.util.AffiliateUrlValidator
import kotlinx.coroutines.delay
import java.util.Locale

private const val DEFAULT_ORIG_PRICE = "999.90"
private const val DEFAULT_PROMO_PRICE = "699.90"

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OfferEditorDialog(
    initial: AffiliateOffer,
    linkPreviewState: LinkPreviewUiState,
    onPreviewLink: (String, Boolean) -> Unit,
    onClearPreview: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (AffiliateOffer) -> Unit,
    availableCategories: List<OfferCategory> = DefaultCategorySpecs,
    onQuickCreateCategory: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val isNewOffer = initial.id.isBlank()

    var affiliateUrl by remember { mutableStateOf(initial.affiliateUrl.ifBlank { "" }) }
    var title by remember { mutableStateOf(initial.title) }
    var description by remember { mutableStateOf(initial.description) }
    var platform by remember { mutableStateOf(initial.platformEnum()) }
    var category by remember { mutableStateOf(initial.category.ifBlank { "Tecnologia" }) }
    var originalPriceText by remember {
        mutableStateOf(if (initial.originalPrice > 0) formatDecimalInput(initial.originalPrice) else "")
    }
    var promoPriceText by remember {
        mutableStateOf(if (initial.promoPrice > 0) formatDecimalInput(initial.promoPrice) else "")
    }
    var selectedAutoImageUrl by remember { mutableStateOf(initial.imageUrl) }
    var manualImageUrl by remember { mutableStateOf("") }
    var showManualImageField by remember { mutableStateOf(false) }
    var autoFilledSummary by remember { mutableStateOf<String?>(null) }

    var couponCode by remember { mutableStateOf(initial.couponCode) }
    var stockText by remember { mutableStateOf(initial.stockCount.coerceAtLeast(1L).toString()) }
    var commissionText by remember {
        mutableStateOf(((initial.commissionRate * 100.0).toInt().coerceIn(1, 50)).toString())
    }
    var flashDeal by remember { mutableStateOf(initial.flashDeal) }
    var targetSegment by remember { mutableStateOf(initial.targetSegmentEnum()) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var lastAutoAppliedUrl by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose { onClearPreview() }
    }

    // Immediate platform hint + debounced automatic featured photo & metadata extraction
    LaunchedEffect(affiliateUrl) {
        val trimmed = affiliateUrl.trim()
        LinkPhotoExtractor.detectPlatform(trimmed)?.let { detected ->
            platform = detected
        }
        if (AffiliateUrlValidator.isSafeHttpsUrl(trimmed)) {
            delay(550L)
            onPreviewLink(trimmed, false)
        } else {
            onClearPreview()
        }
    }

    // Apply auto-detected featured photo, platform, and empty title/price suggestions
    LaunchedEffect(linkPreviewState) {
        when (linkPreviewState) {
            is LinkPreviewUiState.Ready -> {
                val res = linkPreviewState.result
                res.detectedPlatform?.let { platform = it }

                val linkChanged = res.sourceUrl != lastAutoAppliedUrl
                if (linkChanged) {
                    lastAutoAppliedUrl = res.sourceUrl
                    val filledParts = mutableListOf<String>()

                    if (!res.featuredImageUrl.isNullOrBlank() && manualImageUrl.isBlank()) {
                        selectedAutoImageUrl = res.featuredImageUrl
                        filledParts.add("foto")
                    }
                    if (title.isBlank() && !res.suggestedTitle.isNullOrBlank()) {
                        title = res.suggestedTitle
                        filledParts.add("título")
                    }
                    if (promoPriceText.isBlank() && res.suggestedPromoPrice != null) {
                        promoPriceText = formatDecimalInput(res.suggestedPromoPrice)
                        val suggestedOrig = res.suggestedOriginalPrice
                            ?.takeIf { it >= res.suggestedPromoPrice }
                            ?: res.suggestedPromoPrice
                        if (originalPriceText.isBlank()) {
                            originalPriceText = formatDecimalInput(suggestedOrig)
                        }
                        filledParts.add("preço")
                    }
                    autoFilledSummary = if (filledParts.isNotEmpty()) {
                        "Detectado automaticamente: ${filledParts.joinToString(", ")}"
                    } else null
                }
            }

            is LinkPreviewUiState.Unavailable -> {
                linkPreviewState.detectedPlatform?.let { platform = it }
            }

            else -> Unit
        }
    }

    val candidateImages = (linkPreviewState as? LinkPreviewUiState.Ready)?.result?.candidateImages.orEmpty()
    val effectivePreviewUrl = manualImageUrl.trim().takeIf { it.startsWith("https://") }
        ?: selectedAutoImageUrl.trim().takeIf { it.startsWith("https://") }
        ?: candidateImages.firstOrNull()
    val isManualOverrideActive = manualImageUrl.trim().startsWith("https://")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (isNewOffer) "Nova Oferta Afiliada" else "Editar Oferta")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. Affiliate Link at the very top — drives automatic photo & metadata extraction
                OutlinedTextField(
                    value = affiliateUrl,
                    onValueChange = { affiliateUrl = it },
                    label = { Text("Link do Produto / Afiliado (https://)*") },
                    placeholder = { Text("Cole o link do Mercado Livre, Amazon, Shopee ou Magalu") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Link,
                            contentDescription = "Link da oferta",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = {
                        if (linkPreviewState is LinkPreviewUiState.Loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else if (AffiliateUrlValidator.isSafeHttpsUrl(affiliateUrl)) {
                            IconButton(
                                onClick = {
                                    lastAutoAppliedUrl = ""
                                    onPreviewLink(affiliateUrl.trim(), true)
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("refresh_link_preview_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Detectar foto novamente",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("offer_affiliate_url_input")
                )

                // 2. Automatic Featured Photo Preview Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (effectivePreviewUrl != null) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auto_photo_preview_card")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(152.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            if (effectivePreviewUrl != null) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(effectivePreviewUrl)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = "Prévia da foto de destaque detectada",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )

                                // Top-left source badge + platform badge
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    PlatformBadge(platform = platform)
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color.Black.copy(alpha = 0.68f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.AutoAwesome,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = if (isManualOverrideActive) "URL manual" else "Foto do link",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }

                                if (candidateImages.size > 1 && !isManualOverrideActive) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color.Black.copy(alpha = 0.68f),
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.PhotoLibrary,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = "${candidateImages.size} fotos",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            } else if (linkPreviewState is LinkPreviewUiState.Loading) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(16.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(26.dp),
                                        strokeWidth = 2.5.dp
                                    )
                                    Text(
                                        text = "Carregando foto de destaque do link…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(16.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PhotoLibrary,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Text(
                                        text = if (linkPreviewState is LinkPreviewUiState.Unavailable) {
                                            linkPreviewState.message
                                        } else {
                                            "Cole o link acima para detectar a foto de destaque automaticamente"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // Auto-fill confirmation pill
                        if (autoFilledSummary != null) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = autoFilledSummary!!,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // 3. Multi-photo gallery selector strip when link yields multiple product photos
                        if (candidateImages.size > 1) {
                            Text(
                                text = "Toque para escolher outra foto detectada:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(vertical = 2.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("detected_gallery_strip")
                            ) {
                                itemsIndexed(candidateImages) { index, photoUrl ->
                                    val isChosen = !isManualOverrideActive && effectivePreviewUrl == photoUrl
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .border(
                                                width = if (isChosen) 2.5.dp else 1.dp,
                                                color = if (isChosen) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.outlineVariant
                                                },
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                            .clickable {
                                                manualImageUrl = ""
                                                selectedAutoImageUrl = photoUrl
                                            }
                                            .testTag("detected_photo_option_$index")
                                    ) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(photoUrl)
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = "Foto detectada ${index + 1}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        if (isChosen) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(3.dp)
                                                    .size(18.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = "Selecionada",
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 4. Collapsed optional manual image URL override
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showManualImageField = !showManualImageField }
                                .padding(vertical = 4.dp, horizontal = 2.dp)
                                .testTag("toggle_manual_image_url"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isManualOverrideActive) {
                                    "Foto manual ativa (toque para editar)"
                                } else {
                                    "Alterar foto manualmente (opcional)"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = if (showManualImageField) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (showManualImageField) "Ocultar opção manual" else "Mostrar opção manual",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        AnimatedVisibility(
                            visible = showManualImageField,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                OutlinedTextField(
                                    value = manualImageUrl,
                                    onValueChange = { manualImageUrl = it },
                                    label = { Text("URL da imagem (https:// opcional)") },
                                    placeholder = { Text("Deixe vazio para usar a foto automática do link") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("manual_image_url_input")
                                )
                                if (manualImageUrl.isNotBlank()) {
                                    TextButton(
                                        onClick = { manualImageUrl = "" },
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                    ) {
                                        Text("Voltar para foto automática do link")
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. Product Details (auto-filled when empty from link)
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Título da oferta*") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Descrição editorial") },
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Plataforma", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AffiliatePlatform.entries.forEach { p ->
                        FilterChip(
                            selected = platform == p,
                            onClick = { platform = p },
                            label = { Text(p.displayName) }
                        )
                    }
                }

                Text("Categoria", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    availableCategories.forEach { cat ->
                        FilterChip(
                            selected = category.equals(cat.name, ignoreCase = true),
                            onClick = { category = cat.name },
                            leadingIcon = {
                                Icon(
                                    imageVector = categoryIconFor(cat.iconKey, cat.name),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(cat.name) }
                        )
                    }
                    if (onQuickCreateCategory != null) {
                        FilterChip(
                            selected = false,
                            onClick = onQuickCreateCategory,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "Criar nova categoria",
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("Nova") },
                            modifier = Modifier.testTag("offer_dialog_quick_new_category")
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = originalPriceText,
                        onValueChange = { originalPriceText = it },
                        label = { Text("Preço De (R$)*") },
                        placeholder = { Text(DEFAULT_ORIG_PRICE) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = promoPriceText,
                        onValueChange = { promoPriceText = it },
                        label = { Text("Preço Por (R$)*") },
                        placeholder = { Text(DEFAULT_PROMO_PRICE) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = stockText,
                        onValueChange = { stockText = it },
                        label = { Text("Estoque*") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = commissionText,
                        onValueChange = { commissionText = it },
                        label = { Text("Comissão (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = couponCode,
                    onValueChange = { couponCode = it },
                    label = { Text("Cupom (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Público-Alvo", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CustomerSegment.entries.forEach { seg ->
                        FilterChip(
                            selected = targetSegment == seg,
                            onClick = { targetSegment = seg },
                            label = { Text(seg.displayName) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Oferta Relâmpago (6h + Push)", style = MaterialTheme.typography.titleSmall)
                    Switch(checked = flashDeal, onCheckedChange = { flashDeal = it })
                }

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val orig = originalPriceText.replace(",", ".").toDoubleOrNull()
                    val promo = promoPriceText.replace(",", ".").toDoubleOrNull()
                    val stock = stockText.toLongOrNull() ?: 0L
                    val comm = (commissionText.toDoubleOrNull() ?: 8.0).coerceIn(0.0, 50.0) / 100.0
                    val manualClean = manualImageUrl.trim()
                    when {
                        !AffiliateUrlValidator.isSafeHttpsUrl(affiliateUrl) ->
                            validationError = "Informe um link afiliado válido começando com https://."
                        manualClean.isNotBlank() && !AffiliateUrlValidator.isSafeHttpsUrl(manualClean) ->
                            validationError = "A URL manual da imagem deve começar com https:// válido."
                        title.trim().length < 2 ->
                            validationError = "Informe um título com pelo menos 2 caracteres."
                        orig == null || promo == null || promo <= 0.0 || promo > orig ->
                            validationError = "Verifique os preços: 'Por' deve ser positivo e menor ou igual a 'De'."
                        else -> {
                            validationError = null
                            val flashEnds = if (flashDeal) {
                                initial.flashEndsAtMillis.takeIf { it > System.currentTimeMillis() }
                                    ?: (System.currentTimeMillis() + 6L * 3_600_000L)
                            } else 0L
                            val finalImage = manualClean.takeIf { it.startsWith("https://") }
                                ?: effectivePreviewUrl.orEmpty()
                            onConfirm(
                                initial.copy(
                                    title = title.trim(),
                                    description = description.trim(),
                                    platform = platform.name,
                                    category = category,
                                    originalPrice = orig,
                                    promoPrice = promo,
                                    affiliateUrl = affiliateUrl.trim(),
                                    imageUrl = finalImage,
                                    couponCode = couponCode.trim().uppercase(),
                                    stockCount = stock.coerceAtLeast(0L),
                                    flashDeal = flashDeal,
                                    flashEndsAtMillis = flashEnds,
                                    targetSegment = targetSegment.name,
                                    commissionRate = comm
                                )
                            )
                        }
                    }
                }
            ) {
                Text("Salvar Oferta")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

private fun formatDecimalInput(value: Double): String =
    String.format(Locale.US, "%.2f", value)
