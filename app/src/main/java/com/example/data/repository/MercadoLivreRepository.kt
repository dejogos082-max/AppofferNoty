package com.example.data.repository

import com.example.data.local.ThemePreferencesRepository
import com.example.data.model.LiveMercadoLivreItem
import com.example.data.model.MercadoLivreCategory
import com.example.data.remote.MercadoLivreApi
import kotlinx.coroutines.CancellationException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

@Singleton
class MercadoLivreRepository @Inject constructor(
    private val api: MercadoLivreApi,
    private val prefs: ThemePreferencesRepository
) {
    suspend fun fetchCategories(): Result<List<MercadoLivreCategory>> {
        return try {
            val response = api.getBrazilCategories()
            if (response.isSuccessful) {
                val list = response.body().orEmpty()
                    .filter { it.id.isNotBlank() && it.name.isNotBlank() }
                    .map { MercadoLivreCategory(id = it.id, name = it.name) }
                Result.success(list)
            } else {
                Result.failure(IllegalStateException("Mercado Livre HTTP ${response.code()}"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun searchOffers(
        query: String,
        categoryId: String? = null,
        sort: String? = null
    ): Result<List<LiveMercadoLivreItem>> {
        return try {
            val token = prefs.getMercadoLivreToken().takeIf { it.isNotBlank() }?.let { "Bearer $it" }
            val safeQuery = query.trim().ifBlank { if (categoryId.isNullOrBlank()) "ofertas tecnologia" else null }
            val response = api.searchBrazilItems(
                query = safeQuery,
                categoryId = categoryId?.takeIf { it.isNotBlank() },
                sort = sort,
                limit = 20,
                bearerToken = token
            )
            if (response.isSuccessful) {
                val mapped = response.body()?.results.orEmpty()
                    .filter { it.price > 0.0 && it.permalink.startsWith("https://") }
                    .map { dto ->
                        val original = dto.originalPrice?.takeIf { it > dto.price } ?: dto.price
                        val discount = if (original > dto.price) {
                            (((original - dto.price) / original) * 100.0).roundToInt().coerceIn(0, 99)
                        } else {
                            0
                        }
                        val secureThumb = dto.thumbnail
                            .replace("http://", "https://")
                            .replace("-I.jpg", "-O.jpg")
                        LiveMercadoLivreItem(
                            id = dto.id,
                            title = dto.title,
                            price = dto.price,
                            originalPrice = original,
                            discountPercent = discount,
                            thumbnailUrl = secureThumb,
                            permalink = dto.permalink,
                            categoryId = dto.categoryId,
                            availableQuantity = dto.availableQuantity.coerceAtLeast(1),
                            freeShipping = dto.shipping?.freeShipping == true
                        )
                    }
                Result.success(mapped)
            } else {
                val msg = when (response.code()) {
                    401, 403 -> "A busca pública do Mercado Livre atingiu o limite temporário de acesso (HTTP ${response.code()}). Continue explorando as ofertas do catálogo curado."
                    429 -> "Limite de requisições do Mercado Livre atingido (HTTP 429). Tente novamente em instantes."
                    else -> "Erro ao consultar Mercado Livre (HTTP ${response.code()})."
                }
                Result.failure(IllegalStateException(msg))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
