package com.example.domain.intelligence

import com.example.data.model.AffiliatePlatform
import java.text.Normalizer

/**
 * 100% on-device Brazilian Portuguese NLP parser for MK Inteligence.
 * Understands product concepts, brand & synonym expansion, price/budget extraction,
 * platform & category inference, priority classification, and conversational follow-up refinements.
 */
object MkIntelligenceIntentParser {

    private val stopWords = setOf(
        "quero", "queria", "preciso", "procuro", "busco", "buscar", "achar", "encontrar",
        "mostra", "mostre", "mostrar", "indica", "indique", "recomenda", "recomende",
        "qual", "quais", "onde", "como", "para", "pra", "com", "sem", "uma", "uns", "umas",
        "que", "esta", "este", "esse", "essa", "isso", "aqui", "agora", "hoje", "muito",
        "mais", "menos", "melhor", "melhores", "bom", "boa", "otimo", "otima", "top",
        "promocao", "promocoes", "oferta", "ofertas", "desconto", "descontos", "off",
        "barato", "barata", "baratos", "baratas", "baratinho", "preco", "valor", "reais",
        "ate", "abaixo", "acima", "entre", "custo", "beneficio", "custo-beneficio",
        "relampago", "urgente", "acabando", "por", "favor", "pelo", "pela", "dos", "das",
        "nos", "nas", "tem", "algum", "alguma", "produto", "produtos", "item", "itens",
        "so", "apenas", "somente", "pode", "ser", "faz", "ver", "mim", "meu", "minha",
        "loja", "site", "comprar", "compra", "vale", "pena", "super", "hiper", "mega",
        "tipo", "igual", "outro", "outra", "opcoes", "opcao",
        "de", "do", "da", "em", "no", "na", "ao", "os", "as", "um", "ou", "se", "ja", "eu", "me", "te"
    )

    private data class ConceptGroup(
        val canonicalCategory: String,
        val triggers: Set<String>,
        val expansions: Set<String>
    )

    private val conceptGroups = listOf(
        ConceptGroup(
            canonicalCategory = "Tecnologia",
            triggers = setOf("notebook", "notebok", "laptop", "ultrabook", "macbook", "chromebook", "computador", "pc", "ideapad", "inspiron", "vivobook", "thinkpad", "acer", "nitro", "dell", "lenovo", "asus"),
            expansions = setOf("notebook", "laptop", "ultrabook", "macbook", "ssd", "ram", "ryzen", "intel", "core", "dell", "lenovo", "acer", "asus", "samsung", "book")
        ),
        ConceptGroup(
            canonicalCategory = "Tecnologia",
            triggers = setOf("celular", "celuar", "smartphone", "telefone", "iphone", "galaxy", "samsung", "motorola", "moto", "xiaomi", "redmi", "poco", "pixel", "android"),
            expansions = setOf("smartphone", "celular", "iphone", "galaxy", "samsung", "xiaomi", "redmi", "poco", "motorola", "5g", "amoled")
        ),
        ConceptGroup(
            canonicalCategory = "Tecnologia",
            triggers = setOf("fone", "fones", "headset", "headphone", "earbud", "earbuds", "airpods", "buds", "jbl", "som", "caixa", "audio", "bluetooth", "microfone"),
            expansions = setOf("fone", "headset", "headphone", "earbuds", "airpods", "buds", "bluetooth", "anc", "jbl", "sony", "qcy", "audio", "som")
        ),
        ConceptGroup(
            canonicalCategory = "Tecnologia",
            triggers = setOf("tv", "smarttv", "televisao", "televisor", "oled", "qled", "4k", "monitor", "tela"),
            expansions = setOf("smart", "tv", "4k", "oled", "qled", "uhd", "monitor", "lg", "samsung", "tcl", "philips")
        ),
        ConceptGroup(
            canonicalCategory = "Tecnologia",
            triggers = setOf("tablet", "ipad", "kindle", "e-reader", "smartwatch", "relogio", "apple", "watch", "mi", "band", "ssd", "hd", "teclado", "mouse", "camera", "gopro", "drone", "impressora", "roteador", "wifi"),
            expansions = setOf("tablet", "ipad", "smartwatch", "watch", "ssd", "teclado", "mouse", "mecanico", "gamer", "camera", "roteador", "tecnologia")
        ),
        ConceptGroup(
            canonicalCategory = "Games",
            triggers = setOf("game", "games", "gamer", "console", "ps5", "playstation", "xbox", "nintendo", "switch", "controle", "joystick", "rtx", "placa", "video", "cadeira", "setup", "rgb"),
            expansions = setOf("gamer", "games", "ps5", "playstation", "xbox", "nintendo", "switch", "controle", "rtx", "monitor", "headset", "teclado", "mouse", "cadeira")
        ),
        ConceptGroup(
            canonicalCategory = "Casa",
            triggers = setOf("casa", "cozinha", "airfryer", "fryer", "fritadeira", "cafeteira", "nespresso", "aspirador", "robo", "geladeira", "microondas", "liquidificador", "panela", "ar", "condicionado", "ventilador", "tv", "sofa", "colchao", "cama", "mesa", "eletrodomestico", "eletrodomesticos", "lavadora", "maquina"),
            expansions = setOf("casa", "cozinha", "air", "fryer", "fritadeira", "cafeteira", "aspirador", "robo", "eletrodomestico", "panela", "geladeira", "ar-condicionado", "ventilador")
        ),
        ConceptGroup(
            canonicalCategory = "Moda",
            triggers = setOf("moda", "roupa", "roupas", "tenis", "sapato", "calcado", "camiseta", "jaqueta", "casaco", "moletom", "bolsa", "mochila", "oculos", "nike", "adidas", "puma", "vans", "converse"),
            expansions = setOf("moda", "tenis", "nike", "adidas", "puma", "mochila", "bolsa", "camiseta", "jaqueta", "calcado", "estilo")
        ),
        ConceptGroup(
            canonicalCategory = "Beleza",
            triggers = setOf("beleza", "perfume", "perfumes", "skincare", "creme", "maquiagem", "secador", "chapinha", "escova", "shampoo", "protetor", "solar", "barbeador", "depilador"),
            expansions = setOf("beleza", "perfume", "skincare", "secador", "escova", "maquiagem", "cuidados", "barbeador")
        ),
        ConceptGroup(
            canonicalCategory = "Esportes",
            triggers = setOf("esporte", "esportes", "academia", "fitness", "whey", "creatina", "suplemento", "bicicleta", "bike", "esteira", "corrida", "bola", "halter", "mochila", "garrafa", "termica", "stanley"),
            expansions = setOf("esportes", "fitness", "academia", "whey", "creatina", "corrida", "bicicleta", "bike", "stanley", "termica")
        ),
        ConceptGroup(
            canonicalCategory = "Livros",
            triggers = setOf("livro", "livros", "leitura", "ebook", "kindle", "manga", "hq", "box", "estudo"),
            expansions = setOf("livro", "livros", "kindle", "box", "leitura", "literatura")
        )
    )

    private val knownBrands = setOf(
        "apple", "samsung", "xiaomi", "motorola", "dell", "lenovo", "acer", "asus", "hp",
        "sony", "lg", "jbl", "philips", "philco", "mondial", "arno", "electrolux", "brastemp",
        "consul", "nike", "adidas", "puma", "nintendo", "playstation", "xbox", "logitech",
        "razer", "hyperx", "corsair", "kingston", "sandisk", "qcy", "anker", "baseus",
        "stanley", "nespresso", "tramontina", "wap", "tcl", "positivo", "vaio", "avell", "msi"
    )

    private val rangeBudgetRegex = Regex(
        """(?:entre|de)\s*(?:r\$\s*)?(\d+(?:[.,]\d{1,3})?)\s*(k|mil)?\s*(?:e|a|ate)\s*(?:r\$\s*)?(\d+(?:[.,]\d{1,3})?)\s*(k|mil)?"""
    )
    private val maxBudgetRegex = Regex(
        """(?:ate|abaixo\s+de|menos\s+de|no\s+maximo|maximo\s+de|por\s+ate|<=)\s*(?:r\$\s*)?(\d+(?:[.,]\d{1,3})?)\s*(k|mil)?"""
    )
    private val minBudgetRegex = Regex(
        """(?:acima\s+de|mais\s+de|a\s+partir\s+de|minimo\s+de|>=)\s*(?:r\$\s*)?(\d+(?:[.,]\d{1,3})?)\s*(k|mil)?"""
    )
    private val currencyAloneRegex = Regex(
        """r\$\s*(\d+(?:[.,]\d{1,3})?)\s*(k|mil)?"""
    )
    private val discountRegex = Regex(
        """(\d{1,2})\s*%\s*(?:off|de\s+desconto|desconto)?"""
    )

    fun normalizeText(input: String): String {
        val decomposed = Normalizer.normalize(input.trim().lowercase(), Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("[^a-z0-9%$.,\\s-]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun parse(
        rawQuery: String,
        availableCategoryNames: List<String> = emptyList(),
        previousIntent: MkParsedIntent? = null
    ): MkParsedIntent {
        val normalized = normalizeText(rawQuery)
        val rawTokens = normalized
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 2 }

        // 1. Platform detection
        val detectedPlatform = when {
            normalized.contains("mercado livre") || "ml" in rawTokens || "meli" in rawTokens -> AffiliatePlatform.MERCADO_LIVRE
            "amazon" in rawTokens || "amzn" in rawTokens || "prime" in rawTokens -> AffiliatePlatform.AMAZON
            "shopee" in rawTokens -> AffiliatePlatform.SHOPEE
            "magalu" in rawTokens || normalized.contains("magazine luiza") -> AffiliatePlatform.MAGALU
            else -> null
        }

        // 2. Budget extraction (supports "2 mil", "2.5k", "R$ 3.500", "entre 1000 e 2500")
        var minBudget = 0.0
        var maxBudget = 0.0

        val rangeMatch = rangeBudgetRegex.find(normalized)
        if (rangeMatch != null) {
            val a = parseNumericAmount(rangeMatch.groupValues[1], rangeMatch.groupValues[2])
            val b = parseNumericAmount(rangeMatch.groupValues[3], rangeMatch.groupValues[4])
            minBudget = minOf(a, b)
            maxBudget = maxOf(a, b)
        } else {
            val maxMatch = maxBudgetRegex.find(normalized)
            if (maxMatch != null) {
                maxBudget = parseNumericAmount(maxMatch.groupValues[1], maxMatch.groupValues[2])
            }
            val minMatch = minBudgetRegex.find(normalized)
            if (minMatch != null) {
                minBudget = parseNumericAmount(minMatch.groupValues[1], minMatch.groupValues[2])
            }
            if (maxBudget == 0.0 && minBudget == 0.0) {
                val solo = currencyAloneRegex.find(normalized)
                if (solo != null) {
                    maxBudget = parseNumericAmount(solo.groupValues[1], solo.groupValues[2])
                }
            }
        }

        // 3. Minimum discount extraction
        val minDiscount = discountRegex.find(normalized)?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 95) ?: 0

        // 4. Flash / urgency detection
        val flashOnly = normalized.contains("relampago") ||
            normalized.contains("so flash") ||
            normalized.contains("oferta flash")

        // 5. Priority intent classification
        val hasBest = normalized.contains("melhor") || normalized.contains("top") || normalized.contains("custo")
        val hasPromo = normalized.contains("promoc") || normalized.contains("desconto") || normalized.contains("off") || normalized.contains("liquidacao")
        val hasCheap = normalized.contains("barat") || normalized.contains("economiz") || normalized.contains("menor preco") || normalized.contains("em conta")
        val hasPremium = normalized.contains("premium") || normalized.contains("profissional") || normalized.contains("pro ") || normalized.contains("potente") || normalized.contains("avancado") || normalized.contains("top de linha")
        val hasUrgent = flashOnly || normalized.contains("acabando") || normalized.contains("ultimas unidades") || normalized.contains("urgente")

        val priority = when {
            hasUrgent -> MkIntentPriority.FLASH_URGENT
            hasCheap && !hasBest -> MkIntentPriority.LOWEST_PRICE
            hasPromo && !hasBest && !hasCheap -> MkIntentPriority.HIGHEST_DISCOUNT
            hasPremium && !hasCheap -> MkIntentPriority.PREMIUM_TOP
            hasBest && hasPromo -> MkIntentPriority.BEST_VALUE
            hasPromo -> MkIntentPriority.HIGHEST_DISCOUNT
            hasCheap -> MkIntentPriority.LOWEST_PRICE
            else -> MkIntentPriority.BEST_VALUE
        }

        // 6. Core keywords (filtering stop words, platform tokens, and pure budget numbers)
        val platformTokens = setOf("mercado", "livre", "ml", "meli", "amazon", "amzn", "shopee", "magalu", "magazine", "luiza")
        val coreKeywords = rawTokens.filter { token ->
            token !in stopWords &&
                token !in platformTokens &&
                token != "mil" &&
                !token.matches(Regex("^\\d+k?$"))
        }.distinct()

        // 7. Brand detection
        val detectedBrand = coreKeywords.firstOrNull { it in knownBrands }

        // 8. Category detection (custom dynamic categories first, then concept dictionary)
        var detectedCategory: String? = availableCategoryNames.firstOrNull { catName ->
            val normCat = normalizeText(catName)
            normCat.length >= 3 && (normalized.contains(normCat) || coreKeywords.any { it == normCat })
        }

        val expandedTerms = linkedSetOf<String>()
        expandedTerms.addAll(coreKeywords)

        for (group in conceptGroups) {
            val matched = coreKeywords.any { token ->
                token in group.triggers || group.triggers.any { trig -> trig.length >= 5 && token.startsWith(trig.take(5)) }
            }
            if (matched) {
                expandedTerms.addAll(group.expansions)
                if (detectedCategory == null) {
                    detectedCategory = availableCategoryNames.firstOrNull {
                        normalizeText(it) == normalizeText(group.canonicalCategory)
                    } ?: group.canonicalCategory
                }
            }
        }

        // Special compound triggers like "air fryer" or "smart tv"
        if (normalized.contains("air fryer") || normalized.contains("airfryer")) {
            expandedTerms.addAll(listOf("air", "fryer", "fritadeira"))
            if (detectedCategory == null) detectedCategory = "Casa"
        }
        if (normalized.contains("smart tv")) {
            expandedTerms.addAll(listOf("smart", "tv", "4k", "oled", "qled"))
            if (detectedCategory == null) detectedCategory = "Tecnologia"
        }

        // 9. Follow-up refinement detection (e.g. "mais barato", "ate 2000", "so na amazon", "so relampago")
        val isRefinement = previousIntent != null &&
            coreKeywords.isEmpty() &&
            (maxBudget > 0.0 || minBudget > 0.0 || detectedPlatform != null || minDiscount > 0 || flashOnly || hasCheap || hasPromo || hasPremium)

        if (isRefinement && previousIntent != null) {
            val refinedMaxBudget = when {
                maxBudget > 0.0 -> maxBudget
                hasCheap && previousIntent.maxBudget > 0.0 -> (previousIntent.maxBudget * 0.78)
                else -> previousIntent.maxBudget
            }
            return previousIntent.copy(
                rawQuery = rawQuery,
                normalizedQuery = normalized,
                detectedPlatform = detectedPlatform ?: previousIntent.detectedPlatform,
                minBudget = if (minBudget > 0.0) minBudget else previousIntent.minBudget,
                maxBudget = refinedMaxBudget,
                minDiscountPercent = maxOf(minDiscount, previousIntent.minDiscountPercent),
                flashOnly = flashOnly || previousIntent.flashOnly,
                priority = priority,
                isFollowUpRefinement = true
            )
        }

        return MkParsedIntent(
            rawQuery = rawQuery,
            normalizedQuery = normalized,
            coreKeywords = coreKeywords,
            expandedTerms = expandedTerms,
            detectedCategory = detectedCategory,
            detectedPlatform = detectedPlatform,
            detectedBrand = detectedBrand,
            minBudget = minBudget,
            maxBudget = maxBudget,
            minDiscountPercent = minDiscount,
            flashOnly = flashOnly,
            priority = priority,
            isFollowUpRefinement = false
        )
    }

    private fun parseNumericAmount(rawNumber: String, suffix: String): Double {
        val cleaned = rawNumber.trim()
        val hasThousandSuffix = suffix.equals("k", ignoreCase = true) || suffix.equals("mil", ignoreCase = true)
        val parsed = if (hasThousandSuffix) {
            cleaned.replace(",", ".").toDoubleOrNull() ?: 0.0
        } else {
            // Brazilian format: "3.500" -> 3500.0, "3.500,50" -> 3500.50, "250,90" -> 250.90
            when {
                cleaned.contains(".") && cleaned.contains(",") -> {
                    cleaned.replace(".", "").replace(",", ".").toDoubleOrNull() ?: 0.0
                }
                cleaned.contains(".") && cleaned.substringAfterLast(".").length == 3 -> {
                    cleaned.replace(".", "").toDoubleOrNull() ?: 0.0
                }
                cleaned.contains(",") -> {
                    cleaned.replace(",", ".").toDoubleOrNull() ?: 0.0
                }
                else -> cleaned.toDoubleOrNull() ?: 0.0
            }
        }
        return if (hasThousandSuffix) parsed * 1000.0 else parsed
    }
}
