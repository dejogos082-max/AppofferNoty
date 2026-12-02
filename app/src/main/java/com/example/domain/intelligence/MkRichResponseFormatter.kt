package com.example.domain.intelligence

/**
 * A single styled span of text (free of any raw Markdown asterisks or backticks).
 */
data class MkStyledTextSegment(
    val text: String,
    val isBold: Boolean = false
)

/**
 * Visual blocks that organize every MK Intelligence response into:
 * 1. Direct summary at the top ([SummaryParagraph])
 * 2. Short, scannable bullet points ([BulletItem])
 * 3. Final follow-up question ([ClosingQuestion])
 */
sealed interface MkResponseVisualBlock {
    data class SummaryParagraph(
        val segments: List<MkStyledTextSegment>
    ) : MkResponseVisualBlock

    data class BulletItem(
        val bulletSymbol: String,
        val boldTitle: String?,
        val bodySegments: List<MkStyledTextSegment>
    ) : MkResponseVisualBlock

    data class ClosingQuestion(
        val segments: List<MkStyledTextSegment>
    ) : MkResponseVisualBlock
}

/**
 * Formats and sanitizes MK Intelligence responses:
 * - Removes all raw asterisks (`*`, `**`, `******`) and backticks (`` ` ``) from visible text.
 * - Converts `**highlighted phrases**`, BRL prices (`R$ 1.999,00`), and discounts (`-35% OFF`) into
 *   real visual bold segments ([MkStyledTextSegment] with `isBold = true`).
 * - Hides internal snake_case tool names (`pesquisar_ofertas`, `comparar_produtos`, etc.) and
 *   low-level code jargon (`C++17`, `Room`, `RAG`, `.jsonl`) from conversational text so they
 *   appear only in the dedicated visual tool chips.
 * - Organizes responses into clean visual blocks (Direct Summary + Short Bullet Topics + Closing Question).
 */
object MkRichResponseFormatter {

    private val TECHNICAL_PHRASE_REPLACEMENTS: List<Pair<Regex, String>> = listOf(
        Regex("""`?pesquisar_ofertas`?""", RegexOption.IGNORE_CASE) to "busca inteligente de ofertas",
        Regex("""`?comparar_produtos`?""", RegexOption.IGNORE_CASE) to "comparativo lado a lado",
        Regex("""`?consultar_preco`?""", RegexOption.IGNORE_CASE) to "verificação de preço",
        Regex("""`?consultar_historico`?""", RegexOption.IGNORE_CASE) to "análise de histórico",
        Regex("""`?consultar_memoria`?""", RegexOption.IGNORE_CASE) to "memória de preferências",
        Regex("""`?ensinar_mk`?""", RegexOption.IGNORE_CASE) to "registro de aprendizado",
        Regex("""`?consultar_preferencias`?""", RegexOption.IGNORE_CASE) to "consulta ao seu perfil",
        Regex("""`?consultar_data_hora`?""", RegexOption.IGNORE_CASE) to "relógio do aparelho",
        Regex("""`?consultar_catalogo`?""", RegexOption.IGNORE_CASE) to "mapa do catálogo",
        Regex("""`?pesquisar_internet`?""", RegexOption.IGNORE_CASE) to "pesquisa na internet",
        Regex("""\s*\(`?consultar_memoria`?\)""", RegexOption.IGNORE_CASE) to "",
        Regex("""\s*\(`?consultar_preferencias`?\)""", RegexOption.IGNORE_CASE) to "",
        Regex("""\s*\(`?consultar_preco`?\s*e\s*`?consultar_historico`?\)""", RegexOption.IGNORE_CASE) to "",
        Regex("""no meu motor nativo C\+\+17""", RegexOption.IGNORE_CASE) to "na minha análise local",
        Regex("""no avaliador C\+\+17""", RegexOption.IGNORE_CASE) to "na avaliação de custo-benefício",
        Regex("""o meu motor C\+\+17""", RegexOption.IGNORE_CASE) to "a minha análise local",
        Regex("""Score C\+\+17""", RegexOption.IGNORE_CASE) to "Nota técnica",
        Regex("""C\+\+17""", RegexOption.IGNORE_CASE) to "análise local",
        Regex("""\(Room\)""", RegexOption.IGNORE_CASE) to "",
        Regex("""\(RAG\)""", RegexOption.IGNORE_CASE) to "",
        Regex("""dataset\s*`?\.jsonl`?\s*para\s*fine-tuning\s*LoRA\s*futuro""", RegexOption.IGNORE_CASE) to "histórico de evolução contínua",
        Regex("""`?\.jsonl`?""", RegexOption.IGNORE_CASE) to "histórico de aprendizado",
        Regex("""fine-tuning\s*LoRA""", RegexOption.IGNORE_CASE) to "evolução contínua"
    )

    // Matches paired **bold** or ***bold*** spans
    private val PAIRED_BOLD_REGEX = Regex("""\*{2,}([^*\n]+?)\*{2,}""")

    // Matches paired single *italic/emphasis* spans (converted to bold or clean text without asterisks)
    private val PAIRED_SINGLE_ASTERISK_REGEX = Regex("""(?<!\*)\*([^*\n]+?)\*(?!\*)""")

    // Matches auto-highlighted price/discount tokens inside plain text
    private val AUTO_HIGHLIGHT_TOKEN_REGEX = Regex(
        """(R\$\s*\d{1,3}(?:\.\d{3})*(?:,\d{2})?|-\d+%\s*OFF|\d+%\s*OFF)""",
        RegexOption.IGNORE_CASE
    )

    // Bullet line prefix: "• ", "- ", "* ", or "1. ", "2. ", "3. "
    private val BULLET_LINE_REGEX = Regex("""^\s*(?:[•\-*]|\d+\.)\s+(.+)$""")
    private val NUMBERED_PREFIX_REGEX = Regex("""^\s*(\d+\.)\s+""")

    /**
     * Cleans technical jargon and normalizes raw markdown noise while keeping paired `**...**`
     * ready for segment extraction.
     */
    fun sanitizeConversationalJargon(rawText: String): String {
        if (rawText.isBlank()) return ""
        var cleaned = rawText
            .replace("`", "")
            .replace(Regex("""#{1,6}\s*"""), "")

        for ((pattern, replacement) in TECHNICAL_PHRASE_REPLACEMENTS) {
            cleaned = pattern.replace(cleaned, replacement)
        }

        // Collapse sequences of 3 or more asterisks (e.g. ******) into standard ** or remove if stand-alone
        cleaned = cleaned.replace(Regex("""^\s*\*{3,}\s*$""", RegexOption.MULTILINE), "")
        cleaned = cleaned.replace(Regex("""\*{3,}"""), "**")
        return cleaned.trim()
    }

    /**
     * Strips all asterisks, backticks, and technical code names, returning 100% clean plain text.
     */
    fun toCleanPlainText(rawText: String): String {
        val sanitized = sanitizeConversationalJargon(rawText)
        return sanitized
            .replace(PAIRED_BOLD_REGEX, "$1")
            .replace(PAIRED_SINGLE_ASTERISK_REGEX, "$1")
            .replace("*", "")
            .replace(Regex("""[ \t]{2,}"""), " ")
            .trim()
    }

    /**
     * Parses any MK Intelligence response into structured visual blocks:
     * - [MkResponseVisualBlock.SummaryParagraph] at the top
     * - [MkResponseVisualBlock.BulletItem] for each short topic
     * - [MkResponseVisualBlock.ClosingQuestion] at the bottom
     * Guaranteed to contain zero raw `*` characters in any segment.
     */
    fun parseBlocks(rawText: String): List<MkResponseVisualBlock> {
        val sanitized = sanitizeConversationalJargon(rawText)
        if (sanitized.isBlank()) return emptyList()

        val rawLines = sanitized
            .lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val blocks = mutableListOf<MkResponseVisualBlock>()

        for ((index, line) in rawLines.withIndex()) {
            val bulletMatch = BULLET_LINE_REGEX.matchEntire(line)
            if (bulletMatch != null) {
                val numberedPrefix = NUMBERED_PREFIX_REGEX.find(line)?.groupValues?.getOrNull(1)
                val symbol = numberedPrefix ?: "•"
                val content = bulletMatch.groupValues[1].trim()
                blocks += parseBulletBlock(symbol, content)
            } else {
                val isLastLine = index == rawLines.lastIndex && rawLines.size > 1
                val plainLine = stripAllAsterisks(line)
                if (isLastLine && plainLine.endsWith("?")) {
                    blocks += MkResponseVisualBlock.ClosingQuestion(
                        segments = parseStyledSegments(line)
                    )
                } else {
                    // Check if a single paragraph ends with a question after multiple sentences and we already have bullets
                    val hasBulletsAlready = blocks.any { it is MkResponseVisualBlock.BulletItem }
                    if (isLastLine && hasBulletsAlready) {
                        blocks += MkResponseVisualBlock.ClosingQuestion(
                            segments = parseStyledSegments(line)
                        )
                    } else {
                        blocks += MkResponseVisualBlock.SummaryParagraph(
                            segments = parseStyledSegments(line)
                        )
                    }
                }
            }
        }

        return blocks
    }

    private fun parseBulletBlock(symbol: String, content: String): MkResponseVisualBlock.BulletItem {
        // Check if bullet has a "Label: detail" structure
        val colonIndex = content.indexOf(':')
        if (colonIndex in 2..58) {
            val rawTitle = content.substring(0, colonIndex).trim()
            val rawDetail = content.substring(colonIndex + 1).trim()
            val cleanTitle = stripAllAsterisks(rawTitle)
            if (cleanTitle.isNotBlank() && rawDetail.isNotBlank()) {
                return MkResponseVisualBlock.BulletItem(
                    bulletSymbol = symbol,
                    boldTitle = cleanTitle,
                    bodySegments = parseStyledSegments(rawDetail)
                )
            }
        }
        return MkResponseVisualBlock.BulletItem(
            bulletSymbol = symbol,
            boldTitle = null,
            bodySegments = parseStyledSegments(content)
        )
    }

    /**
     * Converts a line with optional `**bold**` or `*emphasis*` markers into a list of
     * [MkStyledTextSegment]s with zero literal `*` characters remaining.
     */
    fun parseStyledSegments(rawLine: String): List<MkStyledTextSegment> {
        if (rawLine.isBlank()) return emptyList()

        // Normalize single paired *word* into **word** before tokenizing, then strip any stray *
        val normalized = PAIRED_SINGLE_ASTERISK_REGEX.replace(rawLine) { match ->
            "**${match.groupValues[1]}**"
        }

        val initialSegments = mutableListOf<MkStyledTextSegment>()
        var cursor = 0
        for (match in PAIRED_BOLD_REGEX.findAll(normalized)) {
            if (match.range.first > cursor) {
                val before = stripAllAsterisks(normalized.substring(cursor, match.range.first))
                if (before.isNotEmpty()) {
                    initialSegments.addAll(splitAutoHighlightTokens(before))
                }
            }
            val boldContent = stripAllAsterisks(match.groupValues[1])
            if (boldContent.isNotEmpty()) {
                initialSegments += MkStyledTextSegment(text = boldContent, isBold = true)
            }
            cursor = match.range.last + 1
        }

        if (cursor < normalized.length) {
            val tail = stripAllAsterisks(normalized.substring(cursor))
            if (tail.isNotEmpty()) {
                initialSegments.addAll(splitAutoHighlightTokens(tail))
            }
        }

        return mergeAdjacentSegments(initialSegments)
    }

    private fun splitAutoHighlightTokens(plainText: String): List<MkStyledTextSegment> {
        val result = mutableListOf<MkStyledTextSegment>()
        var cursor = 0
        for (match in AUTO_HIGHLIGHT_TOKEN_REGEX.findAll(plainText)) {
            if (match.range.first > cursor) {
                result += MkStyledTextSegment(
                    text = plainText.substring(cursor, match.range.first),
                    isBold = false
                )
            }
            result += MkStyledTextSegment(
                text = match.value,
                isBold = true
            )
            cursor = match.range.last + 1
        }
        if (cursor < plainText.length) {
            result += MkStyledTextSegment(
                text = plainText.substring(cursor),
                isBold = false
            )
        }
        return result
    }

    private fun mergeAdjacentSegments(segments: List<MkStyledTextSegment>): List<MkStyledTextSegment> {
        if (segments.isEmpty()) return emptyList()
        val merged = mutableListOf<MkStyledTextSegment>()
        for (seg in segments) {
            if (seg.text.isEmpty()) continue
            val last = merged.lastOrNull()
            if (last != null && last.isBold == seg.isBold) {
                merged[merged.lastIndex] = last.copy(text = last.text + seg.text)
            } else {
                merged += seg
            }
        }
        return merged
    }

    private fun stripAllAsterisks(text: String): String =
        text.replace("*", "").replace("`", "")
}
