package com.example.domain.usecases

import com.example.core.model.OfferDeepLinkTarget
import java.util.Locale

/**
 * Pure domain use case for parsing incoming deep links
 * (`https://lumeofertas.app/oferta/{id}` and `lumeofertas://oferta/{id}`)
 * and generating canonical share links & WhatsApp-friendly copy.
 */
class ParseOfferDeepLinkUseCase {

    fun parse(rawUri: String?): OfferDeepLinkTarget? {
        if (rawUri.isNullOrBlank()) return null
        val trimmed = rawUri.trim()

        // Custom scheme: lumeofertas://oferta/{offerId}
        val customMatch = Regex("^lumeofertas://oferta/([a-zA-Z0-9_\\-]{1,128})(?:[/?#].*)?$", RegexOption.IGNORE_CASE)
            .find(trimmed)
        if (customMatch != null) {
            return OfferDeepLinkTarget(
                offerId = customMatch.groupValues[1],
                sourceScheme = "lumeofertas"
            )
        }

        // HTTPS App Link: https://lumeofertas.app/oferta/{offerId}
        val httpsMatch = Regex("^https?://(?:www\\.)?lumeofertas\\.app/oferta/([a-zA-Z0-9_\\-]{1,128})(?:[/?#].*)?$", RegexOption.IGNORE_CASE)
            .find(trimmed)
        if (httpsMatch != null) {
            return OfferDeepLinkTarget(
                offerId = httpsMatch.groupValues[1],
                sourceScheme = "https"
            )
        }

        return null
    }

    fun buildHttpsShareUrl(offerId: String): String =
        "https://lumeofertas.app/oferta/${offerId.trim()}"

    fun buildAppSchemeUrl(offerId: String): String =
        "lumeofertas://oferta/${offerId.trim()}"

    fun buildShareMessage(
        offerId: String,
        title: String,
        promoPrice: Double,
        originalPrice: Double,
        discountPercent: Int,
        platformLabel: String,
        couponCode: String = ""
    ): String {
        val brlLocale = Locale.forLanguageTag("pt-BR")
        val promoFormatted = String.format(brlLocale, "R$ %,.2f", promoPrice)
        val originalFormatted = String.format(brlLocale, "R$ %,.2f", originalPrice)
        val couponLine = if (couponCode.isNotBlank()) "\nCupom: $couponCode" else ""
        val discountLine = if (discountPercent > 0) " (-$discountPercent%)" else ""
        return buildString {
            append("🔥 Oferta FrontMK Offers ($platformLabel)\n")
            append("$title\n")
            append("De $originalFormatted por $promoFormatted$discountLine")
            append(couponLine)
            append("\n\nAbrir no FrontMK Offers:\n")
            append(buildHttpsShareUrl(offerId))
        }
    }
}
