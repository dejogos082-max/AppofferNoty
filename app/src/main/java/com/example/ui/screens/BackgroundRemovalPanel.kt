package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.domain.imaging.BackgroundRemovalUiState
import java.io.File
import kotlin.math.ceil

internal enum class OfferImageSelectionChoice {
    ORIGINAL,
    CUTOUT
}

/**
 * Crisp transparency checkerboard canvas behind cutout previews so admins can verify
 * genuine PNG transparency immediately.
 */
@Composable
internal fun TransparencyCheckerboard(
    modifier: Modifier = Modifier,
    squareSize: Dp = 10.dp
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.45f
    val lightTile = if (isDark) Color(0xFF2D333B) else Color(0xFFF3F5F8)
    val darkTile = if (isDark) Color(0xFF21262D) else Color(0xFFDDE3EC)

    Canvas(modifier = modifier) {
        val stepPx = squareSize.toPx().coerceAtLeast(6f)
        val cols = ceil(size.width / stepPx).toInt()
        val rows = ceil(size.height / stepPx).toInt()
        for (row in 0 until rows) {
            val top = row * stepPx
            val tileH = (size.height - top).coerceAtMost(stepPx)
            for (col in 0 until cols) {
                val left = col * stepPx
                val tileW = (size.width - left).coerceAtMost(stepPx)
                drawRect(
                    color = if ((row + col) % 2 == 0) lightTile else darkTile,
                    topLeft = Offset(left, top),
                    size = Size(tileW, tileH)
                )
            }
        }
    }
}

/**
 * Optional on-device background removal control & side-by-side comparison panel
 * integrated into the Admin product creation and editing flow.
 */
@Composable
internal fun ProductBackgroundRemovalPanel(
    enabled: Boolean,
    hasSourceImage: Boolean,
    originalImageUrl: String?,
    savedCutoutFile: File?,
    removalState: BackgroundRemovalUiState,
    selectedChoice: OfferImageSelectionChoice,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectChoice: (OfferImageSelectionChoice) -> Unit,
    onReprocess: () -> Unit,
    onRestoreOriginal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val activeCutoutFile: File? = when {
        removalState is BackgroundRemovalUiState.Ready &&
            (originalImageUrl == null || removalState.sourceUrl == originalImageUrl) &&
            removalState.previewFile.exists() -> removalState.previewFile
        savedCutoutFile != null && savedCutoutFile.exists() -> savedCutoutFile
        else -> null
    }

    val isProcessing = removalState is BackgroundRemovalUiState.Processing
    val errorMessage = (removalState as? BackgroundRemovalUiState.Error)
        ?.takeIf { originalImageUrl == null || it.sourceUrl == originalImageUrl }
        ?.message

    val showComparison = enabled || savedCutoutFile != null

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        border = BorderStroke(
            width = 1.dp,
            color = if (enabled) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("bg_removal_panel")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Optional toggle row (OFF by default for new products)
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
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(
                                if (enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                else MaterialTheme.colorScheme.surfaceVariant
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoFixHigh,
                            contentDescription = null,
                            tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Remover fundo da imagem automaticamente",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = when {
                                enabled && isProcessing -> "Recortando produto direto no aparelho…"
                                enabled && activeCutoutFile != null -> "Compare abaixo e escolha qual imagem salvar"
                                enabled && !hasSourceImage -> "Cole o link do produto para detectar e recortar a foto"
                                savedCutoutFile != null -> "Este produto usa recorte sem fundo. Você pode restaurar ou reprocessar."
                                else -> "Opcional • gera foto com fundo transparente direto no aparelho"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("bg_removal_toggle_switch")
                )
            }

            AnimatedVisibility(
                visible = showComparison && (hasSourceImage || activeCutoutFile != null),
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Side-by-side comparison cards: Original vs. Sem fundo
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Left card: Original
                        ComparisonPreviewCard(
                            title = "Original",
                            selected = selectedChoice == OfferImageSelectionChoice.ORIGINAL,
                            enabled = !originalImageUrl.isNullOrBlank(),
                            onClick = {
                                if (!originalImageUrl.isNullOrBlank()) {
                                    onSelectChoice(OfferImageSelectionChoice.ORIGINAL)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bg_preview_original_card")
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!originalImageUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(originalImageUrl)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = "Prévia da imagem original do produto",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(6.dp)
                                    )
                                } else {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Image,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Text(
                                            text = "Original indisponível",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }

                        // Right card: Sem fundo (on checkerboard)
                        ComparisonPreviewCard(
                            title = "Sem fundo",
                            selected = selectedChoice == OfferImageSelectionChoice.CUTOUT && activeCutoutFile != null,
                            enabled = activeCutoutFile != null && !isProcessing,
                            onClick = {
                                if (activeCutoutFile != null && !isProcessing) {
                                    onSelectChoice(OfferImageSelectionChoice.CUTOUT)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bg_preview_cutout_card")
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                TransparencyCheckerboard(modifier = Modifier.fillMaxSize())

                                when {
                                    isProcessing -> {
                                        val proc = removalState as BackgroundRemovalUiState.Processing
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.80f))
                                                .padding(10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(26.dp),
                                                strokeWidth = 2.6.dp
                                            )
                                            Spacer(Modifier.height(8.dp))
                                            LinearProgressIndicator(
                                                progress = { proc.progress.coerceIn(0.08f, 1f) },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(4.dp)
                                                    .clip(RoundedCornerShape(999.dp))
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                text = proc.stepLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                textAlign = TextAlign.Center,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    activeCutoutFile != null -> {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(activeCutoutFile)
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = "Prévia da imagem com fundo removido",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(8.dp)
                                        )
                                    }

                                    errorMessage != null -> {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.88f))
                                                .padding(10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.ErrorOutline,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(22.dp)
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = "Não foi possível recortar",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }

                                    else -> {
                                        Text(
                                            text = "Aguardando recorte",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Friendly error banner when external image cannot be processed
                    if (errorMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("bg_removal_error_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Direct choice buttons: Usar original vs. Usar sem fundo
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val origSelected = selectedChoice == OfferImageSelectionChoice.ORIGINAL
                        val cutoutSelected = selectedChoice == OfferImageSelectionChoice.CUTOUT && activeCutoutFile != null

                        if (origSelected) {
                            Button(
                                onClick = { onSelectChoice(OfferImageSelectionChoice.ORIGINAL) },
                                enabled = !originalImageUrl.isNullOrBlank(),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .testTag("bg_choice_original_button")
                            ) {
                                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Usar original", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onSelectChoice(OfferImageSelectionChoice.ORIGINAL) },
                                enabled = !originalImageUrl.isNullOrBlank(),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .testTag("bg_choice_original_button")
                            ) {
                                Text("Usar original", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        if (cutoutSelected) {
                            Button(
                                onClick = { onSelectChoice(OfferImageSelectionChoice.CUTOUT) },
                                enabled = activeCutoutFile != null && !isProcessing,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .testTag("bg_choice_cutout_button")
                            ) {
                                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Usar sem fundo", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onSelectChoice(OfferImageSelectionChoice.CUTOUT) },
                                enabled = activeCutoutFile != null && !isProcessing,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .testTag("bg_choice_cutout_button")
                            ) {
                                Text("Usar sem fundo", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    // Secondary actions: Reprocessar & Restaurar original
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onReprocess,
                            enabled = !originalImageUrl.isNullOrBlank() && !isProcessing,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("bg_reprocess_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reprocessar")
                        }

                        TextButton(
                            onClick = onRestoreOriginal,
                            enabled = !originalImageUrl.isNullOrBlank() && (enabled || selectedChoice == OfferImageSelectionChoice.CUTOUT),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("bg_restore_original_button")
                        ) {
                            Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Restaurar original")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparisonPreviewCard(
    title: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(enabled = enabled, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
        ) {
            content()

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    Color.Black.copy(alpha = 0.64f)
                },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "Selecionada",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else Color.White
                    )
                }
            }
        }
    }
}
