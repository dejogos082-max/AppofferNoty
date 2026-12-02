package com.example

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.WorkManager
import com.example.core.model.AppCheckStatusInfo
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
class LumeOfertasApp : Application(), Configuration.Provider {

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

    override fun onCreate() {
        super.onCreate()
        LinkPhotoExtractor.attachGlobal(linkPhotoExtractor)
        CloudflareR2MediaRepository.attachGlobal(cloudflareR2MediaRepository)
        OfferCutoutRepository.attachGlobal(offerCutoutRepository)
        notificationHelper.ensureChannels()
        DealsSyncWorker.schedulePeriodic(WorkManager.getInstance(this))
    }

    companion object {
        private val _appCheckStatus = MutableStateFlow(AppCheckStatusInfo())
        val appCheckStatus: StateFlow<AppCheckStatusInfo> = _appCheckStatus.asStateFlow()

        fun updateAppCheckStatus(status: AppCheckStatusInfo) {
            _appCheckStatus.value = status
        }
    }
}
