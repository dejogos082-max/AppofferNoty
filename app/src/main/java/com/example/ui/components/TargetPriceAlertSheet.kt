package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AffiliateOffer
import com.example.data.model.ProductAlert
import com.example.util.Formatters
import java.util.Locale
import kotlin.math.round

/**
 * Modal Bottom Sheet for configuring target-price alerts with quick discount presets
 * (-5%, -10%, -20%) and custom BRL price input, plus flash-deal & low-stock triggers.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TargetPriceAlertSheet(
    offer: AffiliateOffer,
    existingAlert: ProductAlert?,
    onDismiss: () -> Unit,
    onSaveAlert: (
        targetPrice: Double,
        notifyPriceDrop: Boolean,
        notifyFlashDeal: Boolean,
        notifyLowStock: Boolean
    ) -> Unit,
    onRemoveAlert: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val initialTarget = remember(offer.id, existingAlert?.targetPrice) {
        val suggested = existingAlert?.effectiveTargetPrice()
            ?: (round(offer.promoPrice * 0.90 * 100.0) / 100.0)
        suggested.coerceAtLeast(1.0)
    }

    var targetPriceText by remember(offer.id, existingAlert?.targetPrice) {
        mutableStateOf(String.format(Locale.US, "%.2f", initialTarget))
    }
    var selectedPresetPercent by remember(offer.id) { mutableStateOf<Int?>(if (existingAlert == null) 10 else null) }
    var notifyPriceDrop by remember(offer.id, existingAlert) { mutableStateOf(existingAlert?.notifyPriceDrop ?: true) }
    var notifyFlashDeal by remember(offer.id, existingAlert) { mutableStateOf(existingAlert?.notifyFlashDeal ?: true) }
    var notifyLowStock by remember(offer.id, existingAlert) { mutableStateOf(existingAlert?.notifyLowStock ?: true) }

    val parsedTarget = targetPriceText.replace(",", ".").toDoubleOrNull()
    val isValidTarget = parsedTarget != null && parsedTarget > 0.0 && parsedTarget <= 1_000_000.0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("target_price_alert_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.NotificationsActive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (existingAlert != null) "Editar Alerta de Preço" else "Criar Alerta de Preço-Alvo",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = offer.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Preço atual na Vitrine",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = Formatters.formatBrl(offer.promoPrice),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Quick discount shortcuts
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Atalhos de desconto",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(5, 10, 20).forEach { pct ->
                        val computed = (round(offer.promoPrice * (1.0 - pct / 100.0) * 100.0) / 100.0)
                            .coerceAtLeast(1.0)
                        FilterChip(
                            selected = selectedPresetPercent == pct,
                            onClick = {
                                selectedPresetPercent = pct
                                targetPriceText = String.format(Locale.US, "%.2f", computed)
                            },
                            label = { Text("-$pct% (${Formatters.formatBrl(computed)})") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("alert_preset_$pct")
                        )
                    }
                }
            }

            // Custom BRL value input
            OutlinedTextField(
                value = targetPriceText,
                onValueChange = {
                    selectedPresetPercent = null
                    targetPriceText = it
                },
                label = { Text("Avisar quando atingir ou ficar abaixo de (R$)") },
                singleLine = true,
                isError = !isValidTarget,
                supportingText = {
                    if (!isValidTarget) {
                        Text("Informe um valor válido em reais (ex.: 699.90)")
                    } else if (parsedTarget != null && parsedTarget < offer.promoPrice) {
                        val diff = offer.promoPrice - parsedTarget
                        Text("Economia adicional de ${Formatters.formatBrl(diff)} em relação ao preço atual")
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("target_price_input")
            )

            // Trigger switches
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AlertToggleRow(
                    title = "Notificar ao atingir preço-alvo",
                    checked = notifyPriceDrop,
                    onCheckedChange = { notifyPriceDrop = it }
                )
                AlertToggleRow(
                    title = "Notificar se entrar em Oferta Relâmpago",
                    checked = notifyFlashDeal,
                    onCheckedChange = { notifyFlashDeal = it }
                )
                AlertToggleRow(
                    title = "Notificar estoque baixo (≤ 5 unidades)",
                    checked = notifyLowStock,
                    onCheckedChange = { notifyLowStock = it }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (existingAlert != null) {
                    OutlinedButton(
                        onClick = onRemoveAlert,
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("remove_target_alert_button"),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Remover alerta"
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Remover")
                    }
                }
                Button(
                    onClick = {
                        if (parsedTarget != null && isValidTarget) {
                            onSaveAlert(parsedTarget, notifyPriceDrop, notifyFlashDeal, notifyLowStock)
                        }
                    },
                    enabled = isValidTarget,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("save_target_alert_button"),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = if (existingAlert != null) "Atualizar Alerta" else "Ativar Alerta de Preço",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun AlertToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
