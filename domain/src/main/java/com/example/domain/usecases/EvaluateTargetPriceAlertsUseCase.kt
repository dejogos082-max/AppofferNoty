package com.example.domain.usecases

import com.example.core.model.AlertEvaluationResult
import java.util.Locale

/**
 * Pure domain use case that evaluates target-price alerts, flash deals, and low-stock triggers
 * consistently across real-time ViewModel streams and background WorkManager syncs.
 */
class EvaluateTargetPriceAlertsUseCase {

    data class AlertCheckInput(
        val offerId: String,
        val watchedPrice: Double,
        val targetPrice: Double,
        val currentPrice: Double,
        val notifyPriceDrop: Boolean,
        val notifyFlashDeal: Boolean,
        val notifyLowStock: Boolean,
        val isFlashDeal: Boolean,
        val stockCount: Int
    )

    fun evaluate(input: AlertCheckInput): AlertEvaluationResult {
        val effectiveTarget = if (input.targetPrice > 0.0) input.targetPrice else input.watchedPrice * 0.95
        val brlLocale = Locale.forLanguageTag("pt-BR")

        val isTargetReached = input.currentPrice > 0.0 && input.currentPrice <= effectiveTarget + 0.01

        // Progress from watchedPrice toward targetPrice (0f..1f)
        val progress = when {
            isTargetReached -> 1f
            input.watchedPrice <= effectiveTarget -> 0.5f
            input.currentPrice >= input.watchedPrice -> 0.12f
            else -> {
                val totalGap = (input.watchedPrice - effectiveTarget).coerceAtLeast(0.01)
                val achieved = (input.watchedPrice - input.currentPrice).coerceAtLeast(0.0)
                (achieved / totalGap).toFloat().coerceIn(0.12f, 0.99f)
            }
        }

        val reason = when {
            input.notifyPriceDrop && isTargetReached -> {
                val currentStr = String.format(brlLocale, "R$ %,.2f", input.currentPrice)
                val targetStr = String.format(brlLocale, "R$ %,.2f", effectiveTarget)
                "Preço-alvo atingido! Agora por $currentStr (alvo: $targetStr)."
            }
            input.notifyPriceDrop && input.currentPrice < input.watchedPrice - 0.01 -> {
                val currentStr = String.format(brlLocale, "R$ %,.2f", input.currentPrice)
                "Queda de preço detectada: agora por $currentStr."
            }
            input.notifyFlashDeal && input.isFlashDeal -> {
                "Entrou em Oferta Relâmpago!"
            }
            input.notifyLowStock && input.stockCount in 1..5 -> {
                "Últimas ${input.stockCount} unidades em estoque promocional!"
            }
            else -> null
        }

        return AlertEvaluationResult(
            offerId = input.offerId,
            triggeredReason = reason,
            progressToTarget = progress,
            isTargetReached = isTargetReached,
            targetPrice = effectiveTarget,
            currentPrice = input.currentPrice
        )
    }
}
