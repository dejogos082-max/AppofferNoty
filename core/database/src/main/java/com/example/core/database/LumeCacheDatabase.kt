package com.example.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Database(
    entities = [
        CachedOfferEntity::class,
        RemoteKeyEntity::class,
        CachedFavoriteEntity::class,
        SearchHistoryEntity::class,
        PriceHistorySnapshotEntity::class,
        MkMemoryEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class LumeCacheDatabase : RoomDatabase() {
    abstract fun cachedOfferDao(): CachedOfferDao
    abstract fun remoteKeyDao(): RemoteKeyDao
    abstract fun cachedFavoriteDao(): CachedFavoriteDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun priceHistoryDao(): PriceHistoryDao
    abstract fun mkMemoryDao(): MkMemoryDao
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideLumeCacheDatabase(
        @ApplicationContext context: Context
    ): LumeCacheDatabase = Room.databaseBuilder(
        context,
        LumeCacheDatabase::class.java,
        "lume_ofertas_offline_cache.db"
    )
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()

    @Provides
    @Singleton
    fun provideCachedOfferDao(db: LumeCacheDatabase): CachedOfferDao = db.cachedOfferDao()

    @Provides
    @Singleton
    fun provideRemoteKeyDao(db: LumeCacheDatabase): RemoteKeyDao = db.remoteKeyDao()

    @Provides
    @Singleton
    fun provideCachedFavoriteDao(db: LumeCacheDatabase): CachedFavoriteDao = db.cachedFavoriteDao()

    @Provides
    @Singleton
    fun provideSearchHistoryDao(db: LumeCacheDatabase): SearchHistoryDao = db.searchHistoryDao()

    @Provides
    @Singleton
    fun providePriceHistoryDao(db: LumeCacheDatabase): PriceHistoryDao = db.priceHistoryDao()

    @Provides
    @Singleton
    fun provideMkMemoryDao(db: LumeCacheDatabase): MkMemoryDao = db.mkMemoryDao()
}
