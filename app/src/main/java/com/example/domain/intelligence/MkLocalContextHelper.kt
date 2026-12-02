package com.example.domain.intelligence

import com.example.data.model.AffiliateOffer
import com.example.data.model.OfferCategory
import com.example.util.Formatters
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class MkDateTimeSnapshot(
    val dateFullPtBr: String,
    val shortDateBr: String,
    val time24h: String,
    val periodOfDayPtBr: String,
    val timezoneId: String,
    val epochMillis: Long
) {
    val compactHeaderLine: String
        get() = "$dateFullPtBr ($shortDateBr), $time24h ($periodOfDayPtBr) • Fuso: $timezoneId"
}

data class MkCatalogMapSummary(
    val totalActiveOffers: Int,
    val flashDealsCount: Int,
    val categoriesCount: Int,
    val activeStores: List<String>,
    val categorySummaryLines: List<String>,
    val topHighlightLines: List<String>,
    val compactContextBlock: String
)

/**
 * Helper providing real-time device date/time snapshots, compact full-catalog category maps
 * (so on-device LLMs see the entire catalog without overflowing their context window), and
 * real-time anti-repetition / `<think>` extraction guards.
 */
object MkLocalContextHelper {

    private val PT_BR = Locale("pt", "BR")

    fun captureCurrentDateTime(nowMillis: Long = System.currentTimeMillis()): MkDateTimeSnapshot {
        val date = Date(nowMillis)
        val tz = TimeZone.getDefault()
        val cal = Calendar.getInstance(tz, PT_BR).apply { timeInMillis = nowMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)

        val period = when (hour) {
            in 0..5 -> "madrugada"
            in 6..11 -> "manhã"
            in 12..17 -> "tarde"
            else -> "noite"
        }

        val fullFmt = SimpleDateFormat("EEEE, d 'de' MMMM 'de' yyyy", PT_BR).apply { timeZone = tz }
        val shortFmt = SimpleDateFormat("dd/MM/yyyy", PT_BR).apply { timeZone = tz }
        val timeFmt = SimpleDateFormat("HH:mm", PT_BR).apply { timeZone = tz }

        return MkDateTimeSnapshot(
            dateFullPtBr = fullFmt.format(date),
            shortDateBr = shortFmt.format(date),
            time24h = timeFmt.format(date),
            periodOfDayPtBr = period,
            timezoneId = tz.id,
            epochMillis = nowMillis
        )
    }

    fun isDateOrTimeQuestion(normalizedQuery: String): Boolean {
        return normalizedQuery.contains("que horas") ||
            normalizedQuery.contains("que hora") ||
            normalizedQuery.contains("horario atual") ||
            normalizedQuery.contains("horario agora") ||
            normalizedQuery.contains("hora agora") ||
            normalizedQuery.contains("que dia e hoje") ||
            normalizedQuery.contains("qual o dia de hoje") ||
            normalizedQuery.contains("qual a data") ||
            normalizedQuery.contains("data de hoje") ||
            normalizedQuery.contains("dia da semana") ||
            normalizedQuery.contains("que mes estamos") ||
            normalizedQuery.contains("em que ano estamos") ||
            normalizedQuery.contains("que ano estamos") ||
            normalizedQuery == "horas" ||
            normalizedQuery == "data"
    }

    fun isCatalogExplorationQuestion(normalizedQuery: String): Boolean {
        return normalizedQuery.contains("catalogo") ||
            normalizedQuery.contains("categorias") ||
            normalizedQuery.contains("categoria") ||
            normalizedQuery.contains("quantas ofertas") ||
            normalizedQuery.contains("o que tem no app") ||
            normalizedQuery.contains("o que voces tem") ||
            normalizedQuery.contains("o que voce tem") ||
            normalizedQuery.contains("o que tem disponivel") ||
            normalizedQuery.contains("o que tem de bom") ||
            normalizedQuery.contains("quais lojas") ||
            normalizedQuery.contains("melhores ofertas") ||
            normalizedQuery.contains("ofertas do dia") ||
            normalizedQuery.contains("destaques") ||
            normalizedQuery.contains("todos os produtos") ||
            normalizedQuery.contains("tudo que tem")
    }

    /**
     * Builds a compact, information-dense overview of the ENTIRE active catalog:
     * - Total active offers, flash deals, and active stores
     * - Every category with offer count, price range, and top discount
     * - Top headline deals across the catalog for quick reference
     */
    fun buildFullCatalogMap(
        catalogOffers: List<AffiliateOffer>,
        availableCategories: List<OfferCategory>
    ): MkCatalogMapSummary {
        val activeOffers = catalogOffers.filter { it.active }
        val flashCount = activeOffers.count { it.flashDeal }
        val stores = activeOffers.map { it.platformEnum().displayName }.distinct()

        val grouped = activeOffers.groupBy { it.category.ifBlank { "Geral" } }
        val allCategoryNames = (availableCategories.map { it.name } + grouped.keys)
            .filter { it.isNotBlank() }
            .distinct()

        val categoryLines = grouped.entries
            .sortedByDescending { it.value.size }
            .map { (cat, list) ->
                val minPrice = list.minOf { it.promoPrice }
                val maxPrice = list.maxOf { it.promoPrice }
                val bestDiscount = list.maxOf { it.discountPercent }
                "$cat (${list.size} itens, ${Formatters.formatBrl(minPrice)}–${Formatters.formatBrl(maxPrice)}, até $bestDiscount% OFF)"
            }

        val topHighlights = activeOffers
            .sortedWith(compareByDescending<AffiliateOffer> { it.flashDeal }.thenByDescending { it.discountPercent })
            .take(4)
            .map { o ->
                "${o.title} (${o.category}) por ${Formatters.formatBrl(o.promoPrice)}" +
                    if (o.discountPercent > 0) " (-${o.discountPercent}% OFF, ${o.platformEnum().displayName})" else " (${o.platformEnum().displayName})"
            }

        val compactBlock = buildString {
            appendLine("Total ativo no catálogo: ${activeOffers.size} ofertas ($flashCount relâmpago) em ${allCategoryNames.size} categorias.")
            if (stores.isNotEmpty()) {
                appendLine("Lojas disponíveis: ${stores.joinToString(", ")}.")
            }
            if (categoryLines.isNotEmpty()) {
                appendLine("Mapa de categorias: ${categoryLines.take(10).joinToString(" | ")}.")
            }
            if (topHighlights.isNotEmpty()) {
                appendLine("Destaques gerais do catálogo: ${topHighlights.joinToString("; ")}.")
            }
        }.trim()

        return MkCatalogMapSummary(
            totalActiveOffers = activeOffers.size,
            flashDealsCount = flashCount,
            categoriesCount = allCategoryNames.size,
            activeStores = stores,
            categorySummaryLines = categoryLines,
            topHighlightLines = topHighlights,
            compactContextBlock = compactBlock
        )
    }
}

/**
 * Real-time output guard for on-device LiteRT-LM models:
 * - Extracts native `<think>...</think>` blocks (e.g., DeepSeek R1) into the Pensamento panel
 * - Detects degenerate mid-stream repetition loops so the engine cancels and recovers cleanly
 * - Detects excessive echo/similarity against previous assistant replies to trigger a fresh retry
 */
object MkLocalOutputGuard {

    private val CLOSED_THINK_REGEX = Regex("""<think>(.*?)</think>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val UNCLOSED_THINK_START_REGEX = Regex("""<think>(.*)$""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

    /**
     * Separates any `<think>...</think>` internal reasoning block from the visible answer text.
     * Returns `(extractedThinkTextOrNull, cleanVisibleAnswer)`.
     */
    fun splitThinkAndAnswer(rawOutput: String): Pair<String?, String> {
        if (!rawOutput.contains("<think>", ignoreCase = true)) {
            return null to rawOutput
        }
        val thinkParts = mutableListOf<String>()
        var visible = CLOSED_THINK_REGEX.replace(rawOutput) { match ->
            val inner = match.groupValues[1].trim()
            if (inner.isNotBlank()) thinkParts += inner
            ""
        }
        // If still streaming inside an unclosed <think> tag, hold it out of the visible chat bubble
        val unclosed = UNCLOSED_THINK_START_REGEX.find(visible)
        if (unclosed != null) {
            val partialThink = unclosed.groupValues[1].trim()
            if (partialThink.isNotBlank()) thinkParts += partialThink
            visible = visible.substring(0, unclosed.range.first)
        }
        val combinedThink = thinkParts.joinToString("\n").trim().takeIf { it.isNotBlank() }
        return combinedThink to visible.trimStart()
    }

    /**
     * Detects degenerate token/phrase/sentence loops during local LLM streaming.
     */
    fun detectStreamingLoop(accumulatedText: String): Boolean {
        val text = accumulatedText.trim()
        if (text.length < 70) return false

        // 1. Check immediate consecutive phrase repeat (18..75 chars repeated twice back-to-back)
        val tailWindow = text.takeLast(240)
        for (len in 20..75) {
            if (tailWindow.length >= len * 2) {
                val a = tailWindow.substring(tailWindow.length - len)
                val b = tailWindow.substring(tailWindow.length - len * 2, tailWindow.length - len)
                if (a.trim().length >= 16 && a.equals(b, ignoreCase = true)) {
                    return true
                }
            }
        }

        // 2. Check sentence duplication (same non-trivial sentence appearing >= 2 times)
        val sentences = text
            .split(Regex("""[.!?\n]+"""))
            .map { normalizeForCompare(it) }
            .filter { it.length >= 24 }
        if (sentences.size >= 2) {
            val counts = HashMap<String, Int>()
            for (s in sentences) {
                val c = (counts[s] ?: 0) + 1
                if (c >= 2) return true
                counts[s] = c
            }
        }

        // 3. Check 4-word n-gram loop (same 4-gram appearing >= 3 times in a single answer)
        val words = normalizeForCompare(text).split(" ").filter { it.isNotBlank() }
        if (words.size >= 16) {
            val ngramCounts = HashMap<String, Int>()
            for (i in 0..(words.size - 4)) {
                val ng = "${words[i]} ${words[i + 1]} ${words[i + 2]} ${words[i + 3]}"
                val c = (ngramCounts[ng] ?: 0) + 1
                if (c >= 3) return true
                ngramCounts[ng] = c
            }
        }

        return false
    }

    /**
     * Trims duplicated sentences or trailing looping fragments cleanly without breaking valid prose.
     */
    fun trimRepetitiveTail(text: String): String {
        val clean = text.trim()
        if (clean.isBlank()) return ""
        val lines = clean.lines()
        val seenNormLines = HashSet<String>()
        val keptLines = mutableListOf<String>()
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isBlank()) continue
            val norm = normalizeForCompare(trimmed)
            if (norm.length >= 20 && !seenNormLines.add(norm)) {
                continue
            }
            keptLines += trimmed
        }
        return keptLines.joinToString("\n").trim()
    }

    /**
     * Checks whether a newly generated local reply is an excessive repeat/echo of one of the
     * immediately preceding assistant replies (Jaccard word similarity >= 0.68 or identical text).
     */
    fun isExcessiveEchoOfPreviousReply(
        candidate: String,
        previousAssistantReplies: List<String>
    ): Boolean {
        val normCandidate = normalizeForCompare(candidate)
        if (normCandidate.length < 18) return false

        val candidateWords = normCandidate.split(" ").filter { it.length >= 3 }.toSet()
        if (candidateWords.size < 4) return false

        for (prev in previousAssistantReplies.takeLast(3)) {
            val normPrev = normalizeForCompare(prev)
            if (normPrev.isBlank()) continue
            if (normCandidate == normPrev) return true
            if (normCandidate.length >= 40 && normPrev.startsWith(normCandidate.take(45))) return true

            val prevWords = normPrev.split(" ").filter { it.length >= 3 }.toSet()
            if (prevWords.size < 4) continue
            val intersection = candidateWords.intersect(prevWords).size.toDouble()
            val union = candidateWords.union(prevWords).size.toDouble().coerceAtLeast(1.0)
            val jaccard = intersection / union
            if (jaccard >= 0.68) return true
        }
        return false
    }

    private fun normalizeForCompare(text: String): String {
        return MkIntelligenceIntentParser.normalizeText(text)
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }
}
