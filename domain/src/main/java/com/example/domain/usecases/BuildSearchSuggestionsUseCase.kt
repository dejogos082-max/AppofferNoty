package com.example.domain.usecases

import com.example.core.model.SearchSuggestion
import com.example.core.model.SearchSuggestionType

/**
 * Pure domain use case that builds real-time smart search suggestions
 * combining persisted Room search history, categories, and cached catalog titles.
 */
class BuildSearchSuggestionsUseCase {

    data class CatalogSuggestionInput(
        val id: String,
        val title: String,
        val category: String,
        val platformLabel: String,
        val discountPercent: Int
    )

    fun build(
        query: String,
        recentQueries: List<String>,
        categories: List<String>,
        catalogItems: List<CatalogSuggestionInput>,
        maxResults: Int = 8
    ): List<SearchSuggestion> {
        val needle = query.trim().lowercase()
        val results = mutableListOf<SearchSuggestion>()
        val seenKeys = mutableSetOf<String>()

        // 1. Matching recent queries first
        recentQueries
            .filter { needle.isEmpty() || it.lowercase().contains(needle) }
            .take(if (needle.isEmpty()) 4 else 3)
            .forEach { recent ->
                val key = "h:${recent.lowercase()}"
                if (seenKeys.add(key)) {
                    results.add(
                        SearchSuggestion(
                            label = recent,
                            subtitle = "Busca recente",
                            type = SearchSuggestionType.HISTORY
                        )
                    )
                }
            }

        // 2. Matching categories
        categories
            .filter { it != "Todas" && (needle.isEmpty() || it.lowercase().contains(needle)) }
            .take(if (needle.isEmpty()) 3 else 3)
            .forEach { cat ->
                val key = "c:${cat.lowercase()}"
                if (seenKeys.add(key)) {
                    results.add(
                        SearchSuggestion(
                            label = cat,
                            subtitle = "Categoria verificada",
                            type = SearchSuggestionType.CATEGORY
                        )
                    )
                }
            }

        // 3. Matching catalog products (sorted by discount)
        if (needle.isNotEmpty()) {
            catalogItems
                .filter {
                    it.title.lowercase().contains(needle) ||
                        it.category.lowercase().contains(needle) ||
                        it.platformLabel.lowercase().contains(needle)
                }
                .sortedByDescending { it.discountPercent }
                .take(4)
                .forEach { item ->
                    val key = "o:${item.id}"
                    if (seenKeys.add(key)) {
                        results.add(
                            SearchSuggestion(
                                label = item.title,
                                subtitle = "${item.platformLabel} • ${item.category} • -${item.discountPercent}%",
                                type = SearchSuggestionType.OFFER,
                                offerId = item.id
                            )
                        )
                    }
                }
        }

        return results.take(maxResults)
    }
}
