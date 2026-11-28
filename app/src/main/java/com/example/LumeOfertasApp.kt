package com.example

import android.app.Application
import android.util.Log
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.WorkManager
import com.example.core.model.AppCheckStatusInfo
import com.example.data.remote.LinkPhotoExtractor
import com.example.data.repository.CloudflareR2MediaRepository
import com.example.data.repository.OfferCutoutRepository
import com.example.worker.DealsSyncWorker
import com.example.worker.PromoNotificationHelper
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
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
        initFirebaseAppCheck()
        notificationHelper.ensureChannels()
        DealsSyncWorker.schedulePeriodic(WorkManager.getInstance(this))
    }

    private fun initFirebaseAppCheck() {
        runCatching {
            FirebaseApp.initializeApp(this)
            val appCheck = Firebase.appCheck
            if (BuildConfig.DEBUG) {
                appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                _appCheckStatus.value = AppCheckStatusInfo(
                    providerName = "Debug Provider (Desenvolvimento/Emulador)",
                    isDebugProvider = true,
                    initialized = true
                )
            } else {
                appCheck.installAppCheckProviderFactory(
                    PlayIntegrityAppCheckProviderFactory.getInstance()
                )
                _appCheckStatus.value = AppCheckStatusInfo(
                    providerName = "Play Integrity (Produção)",
                    isDebugProvider = false,
                    initialized = true
                )
            }
        }.onFailure { err ->
            Log.d(TAG, "Firebase App Check fallback (${err.javaClass.simpleName})")
            _appCheckStatus.value = AppCheckStatusInfo(
                providerName = "Fallback seguro (${err.javaClass.simpleName})",
                isDebugProvider = BuildConfig.DEBUG,
                initialized = false
            )
        }
    }

    companion object {
        private const val TAG = "LumeOfertasApp"
        private val _appCheckStatus = MutableStateFlow(AppCheckStatusInfo())
        val appCheckStatus: StateFlow<AppCheckStatusInfo> = _appCheckStatus.asStateFlow()
    }
}
