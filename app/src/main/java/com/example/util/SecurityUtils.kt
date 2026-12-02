package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import java.security.MessageDigest
import java.text.NumberFormat
import java.util.Locale

object AdminPinHasher {
    private const val SALT = "lumeofertas_admin_v1:"
    const val EXPECTED_PIN_DIGEST =
        "75909dede1abea4b18a98770494d55871996839da970a54065de9dbd1a09674e"

    fun computeDigest(pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest((SALT + pin.trim()).toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun isValidPin(pin: String): Boolean {
        if (pin.length != 6 || !pin.all { it.isDigit() }) return false
        return MessageDigest.isEqual(
            computeDigest(pin).toByteArray(Charsets.UTF_8),
            EXPECTED_PIN_DIGEST.toByteArray(Charsets.UTF_8)
        )
    }
}

object AffiliateUrlValidator {
    fun isSafeHttpsUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.length < 10 || trimmed.length > 800) return false
        return try {
            val uri = Uri.parse(trimmed)
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    fun openSafeAffiliateLink(context: Context, rawUrl: String): Boolean {
        if (!isSafeHttpsUrl(rawUrl)) return false
        val uri = Uri.parse(rawUrl.trim())
        return try {
            val customTabs = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
            customTabs.launchUrl(context, uri)
            true
        } catch (_: Exception) {
            try {
                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            } catch (_: Exception) {
                false
            }
        }
    }
}

object Formatters {
    private val brlFormatLocal: ThreadLocal<NumberFormat> = ThreadLocal.withInitial {
        NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR"))
    }

    fun formatBrl(value: Double): String = brlFormatLocal.get()!!.format(value)

    fun formatPercent(value: Double): String = String.format(Locale.forLanguageTag("pt-BR"), "%.1f%%", value)

    fun formatCountdown(endsAtMillis: Long, nowMillis: Long): String {
        val diff = (endsAtMillis - nowMillis).coerceAtLeast(0L)
        if (diff == 0L) return "Encerrada"
        val totalSeconds = diff / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%02dh %02dm %02ds", hours, minutes, seconds)
    }
}
