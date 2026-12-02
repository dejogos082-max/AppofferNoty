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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.designsystem.FrostedGlassCard
import com.example.data.model.AffiliateOffer
import com.example.data.model.AffiliatePlatform
import com.example.data.model.CustomerSegment
import com.example.data.model.DefaultCategorySpecs
import com.example.data.model.OfferCategory
import com.example.data.remote.LinkPhotoExtractor
import com.example.data.remote.LinkPreviewUiState
import com.example.data.repository.OfferCutoutRepository
import com.example.domain.imaging.BackgroundRemovalUiState
import com.example.ui.components.PlatformBadge
import com.example.ui.components.categoryIconFor
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.tabularNumbers
import com.example.util.AffiliateUrlValidator
import com.example.util.Formatters
import com.example.util.FrontMkProductVideoParser
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

private const val DEFAULT_ORIG_PRICE = "999.90"
private const val DEFAULT_PROMO_PRICE = "699.90"

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun OfferEditorDialog(
    initial: AffiliateOffer,
    linkPreviewState: LinkPreviewUiState,
    backgroundRemovalState: BackgroundRemovalUiState,
    isSavingOffer: Boolean,
    onPreviewLink: (String, Boolean) -> Unit,
    onClearPreview: () -> Unit,
    onProcessBackgroundRemoval: (String, Boolean) -> Unit,
    onClearBackgroundRemoval: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (AffiliateOffer, File?, String) -> Unit,
    availableCategories: List<OfferCategory> = DefaultCategorySpecs,
    onQuickCreateCategory: (() -> Unit)? = null,
    onDuplicate: ((AffiliateOffer) -> Unit)? = null,
    onDelete: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val isNewOffer = initial.id.isBlank()
    val initialIsCutout = remember(initial.imageUrl) {
        OfferCutoutRepository.isCutoutUri(initial.imageUrl)
    }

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
    var selectedAutoImageUrl by remember {
        mutableStateOf(if (initialIsCutout) "" else initial.imageUrl)
    }
    var manualImageUrl by remember { mutableStateOf("") }
    var productVideoUrl by remember { mutableStateOf(initial.videoUrl) }
    var showManualImageField by remember { mutableStateOf(false) }
    var autoFilledSummary by remember { mutableStateOf<String?>(null) }

    // Optional background removal — ALWAYS disabled by default.
    var autoRemoveBgEnabled by remember { mutableStateOf(false) }
    var selectedImageChoice by remember {
        mutableStateOf(
            if (initialIsCutout) OfferImageSelectionChoice.CUTOUT
            else OfferImageSelectionChoice.ORIGINAL
        )
    }
    var existingCutoutFile by remember(initial.imageUrl) {
        mutableStateOf(
            if (initialIsCutout) OfferCutoutRepository.peekGlobalCutoutFile(initial.imageUrl) else null
        )
    }
    var resolvedOriginalFromCutout by remember(initial.imageUrl) { mutableStateOf<String?>(null) }
    var lastAutoSelectedCutoutPath by remember { mutableStateOf("") }

    var couponCode by remember { mutableStateOf(initial.couponCode) }
    var stockText by remember { mutableStateOf(initial.stockCount.coerceAtLeast(0L).toString()) }
    var commissionText by remember {
        mutableStateOf(((initial.commissionRate * 100.0).toInt().coerceIn(1, 50)).toString())
    }
    var isActive by remember { mutableStateOf(initial.active) }
    var flashDeal by remember { mutableStateOf(initial.flashDeal) }
    var targetSegment by remember { mutableStateOf(initial.targetSegmentEnum()) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var lastAutoAppliedUrl by remember { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            onClearPreview()
            onClearBackgroundRemoval()
        }
    }

    LaunchedEffect(initial.imageUrl, initialIsCutout) {
        if (initialIsCutout) {
            if (existingCutoutFile == null) {
                existingCutoutFile = OfferCutoutRepository.resolveGlobalCutoutFile(initial.imageUrl)
            }
            val origUrl = OfferCutoutRepository.resolveGlobalSourceUrl(initial.imageUrl)
            if (!origUrl.isNullOrBlank()) {
                resolvedOriginalFromCutout = origUrl
                if (selectedAutoImageUrl.isBlank()) {
                    selectedAutoImageUrl = origUrl
                }
            }
        }
    }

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
                        "Preenchido automaticamente: ${filledParts.joinToString(", ")}"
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
    val effectiveOriginalUrl = manualImageUrl.trim().takeIf { it.startsWith("https://") }
        ?: selectedAutoImageUrl.trim().takeIf { it.startsWith("https://") }
        ?: resolvedOriginalFromCutout?.takeIf { it.startsWith("https://") }
        ?: candidateImages.firstOrNull()
    val isManualOverrideActive = manualImageUrl.trim().startsWith("https://")

    val freshCutoutReady = (backgroundRemovalState as? BackgroundRemovalUiState.Ready)
        ?.takeIf {
            effectiveOriginalUrl != null &&
                it.sourceUrl == effectiveOriginalUrl &&
                it.previewFile.exists()
        }

    // Automatically run on-device background removal ONLY when the optional switch is enabled.
    LaunchedEffect(autoRemoveBgEnabled, effectiveOriginalUrl) {
        if (autoRemoveBgEnabled && !effectiveOriginalUrl.isNullOrBlank()) {
            onProcessBackgroundRemoval(effectiveOriginalUrl, false)
        }
    }

    // When a newly requested cutout finishes, highlight it in the comparison (without saving yet).
    LaunchedEffect(freshCutoutReady?.previewFile?.absolutePath, autoRemoveBgEnabled) {
        val readyFile = freshCutoutReady?.previewFile
        if (autoRemoveBgEnabled && readyFile != null && readyFile.absolutePath != lastAutoSelectedCutoutPath) {
            lastAutoSelectedCutoutPath = readyFile.absolutePath
            selectedImageChoice = OfferImageSelectionChoice.CUTOUT
        }
    }

    // If processing fails, keep the original image safely selected.
    LaunchedEffect(backgroundRemovalState) {
        if (backgroundRemovalState is BackgroundRemovalUiState.Error && existingCutoutFile == null) {
            selectedImageChoice = OfferImageSelectionChoice.ORIGINAL
        }
    }

    // Keeping existing saved cutout only if the admin hasn't switched to a different source photo.
    val canReuseInitialCutout = initialIsCutout &&
        !isManualOverrideActive &&
        (resolvedOriginalFromCutout == null || selectedAutoImageUrl == resolvedOriginalFromCutout)
    val activeSavedCutoutFile = existingCutoutFile?.takeIf { canReuseInitialCutout && it.exists() }
    val activePreviewCutoutFile = freshCutoutReady?.previewFile ?: activeSavedCutoutFile
    val showingCutoutInHero = selectedImageChoice == OfferImageSelectionChoice.CUTOUT && activePreviewCutoutFile != null

    val parsedOrig = originalPriceText.replace(",", ".").toDoubleOrNull()
    val parsedPromo = promoPriceText.replace(",", ".").toDoubleOrNull()
    val liveDiscountPercent = if (parsedOrig != null && parsedPromo != null && parsedOrig > 0.0 && parsedPromo > 0.0 && parsedOrig >= parsedPromo) {
        (((parsedOrig - parsedPromo) / parsedOrig) * 100.0).roundToInt().coerceIn(0, 99)
    } else null
    val liveSavings = if (parsedOrig != null && parsedPromo != null && parsedOrig > parsedPromo && parsedPromo > 0.0) {
        parsedOrig - parsedPromo
    } else null

    fun submitOffer() {
        if (isSavingOffer) return
        val orig = originalPriceText.replace(",", ".").toDoubleOrNull()
        val promo = promoPriceText.replace(",", ".").toDoubleOrNull()
        val stock = stockText.toLongOrNull() ?: 0L
        val comm = (commissionText.toDoubleOrNull() ?: 8.0).coerceIn(0.0, 50.0) / 100.0
        val manualClean = manualImageUrl.trim()
        val videoClean = productVideoUrl.trim()
        when {
            !AffiliateUrlValidator.isSafeHttpsUrl(affiliateUrl) ->
                validationError = "Informe um link válido começando com https://."
            manualClean.isNotBlank() && !AffiliateUrlValidator.isSafeHttpsUrl(manualClean) ->
                validationError = "O endereço manual da foto deve começar com https://."
            videoClean.isNotBlank() && !FrontMkProductVideoParser.isValidVideoLink(videoClean) ->
                validationError = "Informe um link HTTPS válido de vídeo (watch, youtu.be ou shorts) ou deixe vazio."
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

                val originalFinalUrl = manualClean.takeIf { it.startsWith("https://") }
                    ?: effectiveOriginalUrl.orEmpty()
                val canonicalVideoUrl = FrontMkProductVideoParser.normalizeCanonicalUrl(videoClean)

                val confirmedCutoutFile: File?
                val finalImageUrl: String
                when {
                    selectedImageChoice == OfferImageSelectionChoice.CUTOUT && freshCutoutReady != null -> {
                        confirmedCutoutFile = freshCutoutReady.previewFile
                        finalImageUrl = originalFinalUrl
                    }

                    selectedImageChoice == OfferImageSelectionChoice.CUTOUT && canReuseInitialCutout -> {
                        confirmedCutoutFile = null
                        finalImageUrl = initial.imageUrl
                    }

                    else -> {
                        confirmedCutoutFile = null
                        finalImageUrl = originalFinalUrl
                    }
                }

                onConfirm(
                    initial.copy(
                        title = title.trim(),
                        description = description.trim(),
                        platform = platform.name,
                        category = category,
                        originalPrice = orig,
                        promoPrice = promo,
                        affiliateUrl = affiliateUrl.trim(),
                        imageUrl = finalImageUrl,
                        videoUrl = canonicalVideoUrl,
                        couponCode = couponCode.trim().uppercase(),
                        stockCount = stock.coerceAtLeast(0L),
                        active = isActive,
                        flashDeal = flashDeal,
                        flashEndsAtMillis = flashEnds,
                        targetSegment = targetSegment.name,
                        commissionRate = comm
                    ),
                    confirmedCutoutFile,
                    originalFinalUrl
                )
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = true
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("full_screen_offer_editor"),
            color = MaterialTheme.colorScheme.background
        ) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        navigationIcon = {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("offer_editor_close_button")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Fechar editor")
                            }
                        },
                        title = {
                            Column {
                                Text(
                                    text = if (isNewOffer) "Novo Produto" else "Editar Produto",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isActive) "Ativo na vitrine" else "Pausado (oculto na vitrine)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isActive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        actions = {
                            if (!isNewOffer && onDuplicate != null) {
                                IconButton(
                                    onClick = {
                                        onDuplicate(initial)
                                        onDismiss()
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("offer_editor_duplicate_icon")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = "Duplicar produto"
                                    )
                                }
                            }
                            if (!isNewOffer && onDelete != null) {
                                IconButton(
                                    onClick = { showDeleteConfirm = true },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("offer_editor_delete_icon")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = "Excluir produto",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                            Button(
                                onClick = { submitOffer() },
                                enabled = !isSavingOffer,
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .height(38.dp)
                                    .testTag("offer_editor_top_save_button")
                            ) {
                                if (isSavingOffer) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(15.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Salvar",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    )
                },
                bottomBar = {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 3.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .imePadding()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                enabled = !isSavingOffer,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("offer_editor_cancel_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Cancelar")
                            }
                            Button(
                                onClick = { submitOffer() },
                                enabled = !isSavingOffer,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("offer_editor_save_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                if (isSavingOffer) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Salvando…")
                                } else {
                                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (isNewOffer) "Publicar Produto" else "Salvar Alterações")
                                }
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
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Quick visibility & actions card
                    FrostedGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large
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
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isActive) MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                                                else MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isActive) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                            contentDescription = null,
                                            tint = if (isActive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = if (isActive) "Produto Ativo" else "Produto Desativado",
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = if (isActive) "Visível na vitrine e nas buscas" else "Oculto para os clientes",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = isActive,
                                    onCheckedChange = { isActive = it },
                                    modifier = Modifier.testTag("offer_editor_active_switch")
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (flashDeal) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f)
                                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Bolt,
                                            contentDescription = null,
                                            tint = if (flashDeal) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column {
                                        Text("Oferta Relâmpago", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = "Destaque por 6 horas com contagem regressiva",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = flashDeal,
                                    onCheckedChange = { flashDeal = it },
                                    modifier = Modifier.testTag("offer_editor_flash_switch")
                                )
                            }

                            if (!isNewOffer && (onDuplicate != null || onDelete != null)) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (onDuplicate != null) {
                                        OutlinedButton(
                                            onClick = {
                                                onDuplicate(initial)
                                                onDismiss()
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(44.dp)
                                                .testTag("offer_editor_duplicate_button"),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Duplicar")
                                        }
                                    }
                                    if (onDelete != null) {
                                        OutlinedButton(
                                            onClick = { showDeleteConfirm = true },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(44.dp)
                                                .testTag("offer_editor_delete_button"),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = MaterialTheme.colorScheme.error
                                            ),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f))
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Excluir")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Section 1: Link & Automatic Photo Preview
                    EditorSectionCard(
                        icon = Icons.Filled.Link,
                        title = "Link e Foto de Destaque"
                    ) {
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
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("offer_affiliate_url_input")
                        )

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (effectiveOriginalUrl != null || activePreviewCutoutFile != null) {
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
                                        .height(176.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (showingCutoutInHero && activePreviewCutoutFile != null) {
                                        TransparencyCheckerboard(modifier = Modifier.fillMaxSize())
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(activePreviewCutoutFile)
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = "Prévia do produto com fundo removido",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(10.dp)
                                        )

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
                                                color = MaterialTheme.colorScheme.secondary
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.AutoAwesome,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onSecondary,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                    Text(
                                                        text = "Sem fundo selecionada",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSecondary
                                                    )
                                                }
                                            }
                                        }
                                    } else if (effectiveOriginalUrl != null) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(effectiveOriginalUrl)
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = "Prévia da foto de destaque detectada",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )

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
                                                        text = if (isManualOverrideActive) "Foto manual" else "Foto do link",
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
                                            CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp)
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
                                            val isChosen = !isManualOverrideActive && effectiveOriginalUrl == photoUrl
                                            Box(
                                                modifier = Modifier
                                                    .size(58.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .border(
                                                        width = if (isChosen) 2.5.dp else 1.dp,
                                                        color = if (isChosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                                        shape = RoundedCornerShape(10.dp)
                                                    )
                                                    .clickable {
                                                        manualImageUrl = ""
                                                        selectedAutoImageUrl = photoUrl
                                                        if (!autoRemoveBgEnabled) {
                                                            selectedImageChoice = OfferImageSelectionChoice.ORIGINAL
                                                        }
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

                                ProductBackgroundRemovalPanel(
                                    enabled = autoRemoveBgEnabled,
                                    hasSourceImage = !effectiveOriginalUrl.isNullOrBlank(),
                                    originalImageUrl = effectiveOriginalUrl,
                                    savedCutoutFile = activeSavedCutoutFile,
                                    removalState = backgroundRemovalState,
                                    selectedChoice = selectedImageChoice,
                                    onToggleEnabled = { nextEnabled ->
                                        autoRemoveBgEnabled = nextEnabled
                                        if (!nextEnabled) {
                                            onClearBackgroundRemoval()
                                            lastAutoSelectedCutoutPath = ""
                                            selectedImageChoice = if (activeSavedCutoutFile != null) {
                                                OfferImageSelectionChoice.CUTOUT
                                            } else {
                                                OfferImageSelectionChoice.ORIGINAL
                                            }
                                        } else if (!effectiveOriginalUrl.isNullOrBlank()) {
                                            onProcessBackgroundRemoval(effectiveOriginalUrl, false)
                                        }
                                    },
                                    onSelectChoice = { choice ->
                                        selectedImageChoice = choice
                                    },
                                    onReprocess = {
                                        val src = effectiveOriginalUrl
                                        if (!src.isNullOrBlank()) {
                                            autoRemoveBgEnabled = true
                                            lastAutoSelectedCutoutPath = ""
                                            onProcessBackgroundRemoval(src, true)
                                        }
                                    },
                                    onRestoreOriginal = {
                                        autoRemoveBgEnabled = false
                                        onClearBackgroundRemoval()
                                        lastAutoSelectedCutoutPath = ""
                                        selectedImageChoice = OfferImageSelectionChoice.ORIGINAL
                                    }
                                )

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
                                            label = { Text("Link da imagem (https:// opcional)") },
                                            placeholder = { Text("Deixe vazio para usar a foto automática do link") },
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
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
                    }

                    // Section 1b: Optional Product Video Link with Live Preview
                    EditorSectionCard(
                        icon = Icons.Filled.VideoLibrary,
                        title = "Vídeo do Produto (Opcional)"
                    ) {
                        val detectedVideoId = remember(productVideoUrl) {
                            FrontMkProductVideoParser.extractVideoId(productVideoUrl)
                        }
                        val hasVideoInputError = productVideoUrl.isNotBlank() && detectedVideoId == null

                        OutlinedTextField(
                            value = productVideoUrl,
                            onValueChange = { productVideoUrl = it },
                            label = { Text("Link do vídeo do produto (https://)") },
                            placeholder = { Text("Cole o link do vídeo (watch, youtu.be ou shorts)") },
                            singleLine = true,
                            isError = hasVideoInputError,
                            supportingText = {
                                Text(
                                    text = when {
                                        hasVideoInputError -> "Link inválido. Use um link HTTPS de vídeo suportado."
                                        detectedVideoId != null -> "Vídeo reconhecido! Será exibido na galeria dos detalhes."
                                        else -> "Opcional: adicione um review ou demonstração do produto."
                                    }
                                )
                            },
                            trailingIcon = {
                                if (productVideoUrl.isNotBlank()) {
                                    IconButton(
                                        onClick = { productVideoUrl = "" },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Limpar link do vídeo"
                                        )
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("offer_video_url_input")
                        )

                        AnimatedVisibility(
                            visible = detectedVideoId != null,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            val vid = detectedVideoId ?: return@AnimatedVisibility
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(148.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF0E111A))
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant,
                                        RoundedCornerShape(14.dp)
                                    )
                                    .testTag("offer_video_preview_card"),
                                contentAlignment = Alignment.Center
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(FrontMkProductVideoParser.thumbnailUrl(vid))
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = "Prévia da capa do vídeo do produto",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.28f))
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                                    shadowElevation = 4.dp
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PlayCircleFilled,
                                        contentDescription = "Vídeo válido pronto para exibição",
                                        tint = Color.White,
                                        modifier = Modifier
                                            .padding(6.dp)
                                            .size(34.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color.Black.copy(alpha = 0.72f),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(8.dp)
                                ) {
                                    Text(
                                        text = "VÍDEO PRONTO • ID $vid",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Section 2: Product Information & Classification
                    EditorSectionCard(
                        icon = Icons.Filled.LocalOffer,
                        title = "Informações do Produto"
                    ) {
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("Título do produto*") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("offer_title_input")
                        )
                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = { Text("Descrição") },
                            minLines = 2,
                            maxLines = 4,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("offer_description_input")
                        )

                        Text("Loja parceira", style = MaterialTheme.typography.labelMedium)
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
                    }

                    // Section 3: Pricing, Live Discount Calculation & Stock
                    EditorSectionCard(
                        icon = Icons.Filled.Inventory2,
                        title = "Preços, Estoque e Cupom"
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = originalPriceText,
                                onValueChange = { originalPriceText = it },
                                label = { Text("Preço De (R$)*") },
                                placeholder = { Text(DEFAULT_ORIG_PRICE) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("offer_original_price_input")
                            )
                            OutlinedTextField(
                                value = promoPriceText,
                                onValueChange = { promoPriceText = it },
                                label = { Text("Preço Por (R$)*") },
                                placeholder = { Text(DEFAULT_PROMO_PRICE) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("offer_promo_price_input")
                            )
                        }

                        if (liveDiscountPercent != null && liveDiscountPercent > 0 && liveSavings != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Desconto calculado",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = "-$liveDiscountPercent% • Economia ${Formatters.formatBrl(liveSavings)}",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = OutfitFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ).tabularNumbers(),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = stockText,
                                onValueChange = { stockText = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Estoque*") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("offer_stock_input")
                            )
                            OutlinedTextField(
                                value = commissionText,
                                onValueChange = { commissionText = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Comissão (%)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Ajuste rápido:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            listOf(-1L to "-1", 5L to "+5", 10L to "+10", 25L to "+25").forEach { (delta, label) ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        val current = stockText.toLongOrNull() ?: 0L
                                        stockText = (current + delta).coerceAtLeast(0L).toString()
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = couponCode,
                            onValueChange = { couponCode = it },
                            label = { Text("Cupom promocional (opcional)") },
                            placeholder = { Text("Ex.: OFERTA10") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("offer_coupon_input")
                        )
                    }

                    // Section 4: Audience
                    EditorSectionCard(
                        icon = Icons.Filled.Tune,
                        title = "Público-Alvo"
                    ) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CustomerSegment.entries.forEach { seg ->
                                FilterChip(
                                    selected = targetSegment == seg,
                                    onClick = { targetSegment = seg },
                                    label = { Text(seg.displayName) }
                                )
                            }
                        }
                    }

                    if (validationError != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = validationError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Button(
                        onClick = { submitOffer() },
                        enabled = !isSavingOffer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("offer_editor_inline_save_button")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (isNewOffer) "Publicar Produto na Vitrine" else "Salvar Alterações do Produto")
                    }

                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }

    if (showDeleteConfirm && !isNewOffer && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Excluir produto?") },
            text = {
                Text("Tem certeza que deseja remover \"${initial.title}\" do catálogo? Essa ação não pode ser desfeita.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(initial.id)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Excluir")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun EditorSectionCard(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit
) {
    FrostedGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium
                )
            }
            content()
        }
    }
}

private fun formatDecimalInput(value: Double): String =
    String.format(Locale.US, "%.2f", value)
