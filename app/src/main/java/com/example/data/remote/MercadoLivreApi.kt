package com.example.data.remote

import com.example.core.model.MlCategoryDto
import com.example.core.model.MlSearchResponseDto
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query

interface MercadoLivreApi {

    @GET("sites/MLB/categories")
    suspend fun getBrazilCategories(): Response<List<MlCategoryDto>>

    @GET("sites/MLB/search")
    suspend fun searchBrazilItems(
        @Query("q") query: String? = null,
        @Query("category") categoryId: String? = null,
        @Query("sort") sort: String? = null,
        @Query("limit") limit: Int = 20,
        @Header("Authorization") bearerToken: String? = null
    ): Response<MlSearchResponseDto>
}
