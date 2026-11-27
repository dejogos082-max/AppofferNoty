package com.example.util

import android.content.Context
import android.content.Intent
import com.example.data.model.AffiliateOffer
import com.example.domain.usecases.ParseOfferDeepLinkUseCase

/**
 * Native Android Share Sheet helper formatted for WhatsApp, browsers, and messaging apps
 * with canonical `https://lumeofertas.app/oferta/{id}` deep link.
 */
object OfferShareHelper {
    private val deepLinkUseCase = ParseOfferDeepLinkUseCase()

    fun shareOffer(context: Context, offer: AffiliateOffer) {
        val shareId = offer.id.ifBlank { offer.externalId }
        val text = deepLinkUseCase.buildShareMessage(
            offerId = shareId,
            title = offer.title,
            promoPrice = offer.promoPrice,
            originalPrice = offer.originalPrice,
            discountPercent = offer.discountPercent.toInt(),
            platformLabel = offer.platformEnum().displayName,
            couponCode = offer.couponCode
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Oferta FrontMK Offers: ${offer.title}")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(sendIntent, "Compartilhar oferta")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }
}
