package com.example.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.work.WorkManager
import com.example.R
import com.example.data.remote.MercadoLivreApi
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.remoteConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideFirebaseAuth(): FirebaseAuth = Firebase.auth

    @Provides
    @Singleton
    fun provideFirebaseFirestore(
        @ApplicationContext context: Context
    ): FirebaseFirestore {
        val databaseId = context.getString(R.string.firestore_database_id)
        return FirebaseFirestore.getInstance(databaseId)
    }

    @Provides
    @Singleton
    fun provideFirebaseRemoteConfig(): FirebaseRemoteConfig = Firebase.remoteConfig

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
        explicitNulls = false
    }

    @Provides
    @Singleton
    fun providePreferencesDataStore(
        @ApplicationContext context: Context
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        produceFile = { context.preferencesDataStoreFile("lume_ofertas_prefs") }
    )

    @Provides
    @Singleton
    fun provideWorkManager(
        @ApplicationContext context: Context
    ): WorkManager = WorkManager.getInstance(context)

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        return OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("Accept", "application/json")
                    .header("User-Agent", "FrontMKOffersAndroid/2.0")
                    .build()
                chain.proceed(req)
            }
            .addInterceptor(logging)
            .build()
    }

    @Provides
    @Singleton
    fun provideMercadoLivreApi(
        okHttpClient: OkHttpClient,
        json: Json
    ): MercadoLivreApi = Retrofit.Builder()
        .baseUrl("https://api.mercadolibre.com/")
        .client(okHttpClient)
        .addConverterFactory(json.asConverterFactory("application/json; charset=UTF-8".toMediaType()))
        .build()
        .create(MercadoLivreApi::class.java)

    @Provides
    @Singleton
    fun provideParseOfferDeepLinkUseCase(): com.example.domain.usecases.ParseOfferDeepLinkUseCase =
        com.example.domain.usecases.ParseOfferDeepLinkUseCase()

    @Provides
    @Singleton
    fun provideBuildSearchSuggestionsUseCase(): com.example.domain.usecases.BuildSearchSuggestionsUseCase =
        com.example.domain.usecases.BuildSearchSuggestionsUseCase()

    @Provides
    @Singleton
    fun provideAnalyzePriceHistoryUseCase(): com.example.domain.usecases.AnalyzePriceHistoryUseCase =
        com.example.domain.usecases.AnalyzePriceHistoryUseCase()

    @Provides
    @Singleton
    fun provideRankPersonalizedFeedUseCase(): com.example.domain.usecases.RankPersonalizedFeedUseCase =
        com.example.domain.usecases.RankPersonalizedFeedUseCase()

    @Provides
    @Singleton
    fun provideEvaluateTargetPriceAlertsUseCase(): com.example.domain.usecases.EvaluateTargetPriceAlertsUseCase =
        com.example.domain.usecases.EvaluateTargetPriceAlertsUseCase()

    @Provides
    @Singleton
    fun provideMergePriceHistoryWithPrecedenceUseCase(): com.example.domain.usecases.MergePriceHistoryWithPrecedenceUseCase =
        com.example.domain.usecases.MergePriceHistoryWithPrecedenceUseCase()
}
