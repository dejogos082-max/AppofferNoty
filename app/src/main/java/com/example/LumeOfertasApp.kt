package com.example

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.WorkManager
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.core.model.AppCheckStatusInfo
import com.example.data.ads.FrontMkAdNetworkManager
import com.example.data.remote.LinkPhotoExtractor
import com.example.data.repository.CloudflareR2MediaRepository
import com.example.data.repository.OfferCutoutRepository
import com.example.worker.DealsSyncWorker
import com.example.worker.PromoNotificationHelper
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

@HiltAndroidApp
class LumeOfertasApp : Application(), Configuration.Provider, ImageLoaderFactory {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var notificationHelper: PromoNotificationHelper

    @Inject
    lateinit var linkPhotoExtractor: LinkPhotoExtractor

    @Inject
    lateinit var cloudflareR2MediaRepository: CloudflareR2MediaRepository

    @Inject
    lateinit var offerCutoutRepository: OfferCutoutRepository

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.30)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("frontmk_offer_image_cache"))
                    .maxSizeBytes(250L * 1024L * 1024L)
                    .build()
            }
            .allowHardware(true)
            .allowRgb565(false)
            .respectCacheHeaders(false)
            .crossfade(false)
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        LinkPhotoExtractor.attachGlobal(linkPhotoExtractor)
        CloudflareR2MediaRepository.attachGlobal(cloudflareR2MediaRepository)
        OfferCutoutRepository.attachGlobal(offerCutoutRepository)
        notificationHelper.ensureChannels()
        DealsSyncWorker.schedulePeriodic(WorkManager.getInstance(this))
        FrontMkAdNetworkManager.initialize(this)
    }

    companion object {
        private val _appCheckStatus = MutableStateFlow(AppCheckStatusInfo())
        val appCheckStatus: StateFlow<AppCheckStatusInfo> = _appCheckStatus.asStateFlow()

        fun updateAppCheckStatus(status: AppCheckStatusInfo) {
            _appCheckStatus.value = status
        }
    }
}
