package com.example.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.ThemePreferencesRepository
import com.example.data.model.CustomerSegment
import com.example.data.repository.LumeFirestoreRepository
import com.example.domain.usecases.EvaluateTargetPriceAlertsUseCase
import com.example.util.Formatters
import com.google.firebase.auth.FirebaseAuth
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

@HiltWorker
class DealsSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val auth: FirebaseAuth,
    private val firestoreRepository: LumeFirestoreRepository,
    private val prefsRepository: ThemePreferencesRepository,
    private val notificationHelper: PromoNotificationHelper,
    private val evaluateTargetPriceAlerts: EvaluateTargetPriceAlertsUseCase
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val uid = auth.currentUser?.uid ?: return Result.success()
        val appPrefs = prefsRepository.getPreferencesOnce()
        val nowMs = System.currentTimeMillis()
        if (!appPrefs.notificationsMasterEnabled) return Result.success()

        val profile = firestoreRepository.fetchUserProfileOnce(uid)
        val userSegment = profile?.segmentEnum() ?: CustomerSegment.GENERAL
        val lastNotifiedMs = appPrefs.lastNotifiedTimestampMillis

        val snapshot = firestoreRepository.fetchWorkerSyncSnapshot()
        val activeOffers = snapshot.activeOffers
        val flashOffers = activeOffers.filter { it.flashDeal }
        val campaigns = snapshot.campaigns
        val orders = snapshot.orders
        val productAlerts = snapshot.productAlerts
        var dispatchedAny = false

        // Check watched product alerts (target price reached, price drop, flash deal, or low stock)
        if (productAlerts.isNotEmpty() && appPrefs.priceDropAlertsEnabled && appPrefs.shouldDispatchNotification(isUrgent = true, nowMillis = nowMs)) {
            val offerById = activeOffers.associateBy { it.id }
            val triggeredPair = productAlerts.firstNotNullOfOrNull { alert ->
                val live = offerById[alert.offerId] ?: return@firstNotNullOfOrNull null
                val eval = evaluateTargetPriceAlerts.evaluate(
                    EvaluateTargetPriceAlertsUseCase.AlertCheckInput(
                        offerId = alert.offerId,
                        watchedPrice = alert.watchedPrice,
                        targetPrice = alert.effectiveTargetPrice(),
                        currentPrice = live.promoPrice,
                        notifyPriceDrop = alert.notifyPriceDrop,
                        notifyFlashDeal = alert.notifyFlashDeal,
                        notifyLowStock = alert.notifyLowStock,
                        isFlashDeal = live.flashDeal,
                        stockCount = live.stockCount.toInt()
                    )
                )
                val reason = eval.triggeredReason ?: return@firstNotNullOfOrNull null
                Triple(live, eval, reason)
            }
            if (triggeredPair != null) {
                val (live, _, reason) = triggeredPair
                notificationHelper.showNotification(
                    channelId = PromoNotificationHelper.CHANNEL_FLASH_DEALS,
                    notificationId = 2004,
                    title = "Alerta de Preço • ${live.platformEnum().displayName}",
                    body = "${live.title}: $reason"
                )
                dispatchedAny = true
            }
        }

        if (profile?.flashAlertsEnabled != false && appPrefs.shouldDispatchNotification(isUrgent = true, nowMillis = nowMs)) {
            val newestFlash = flashOffers
                .filter { offer ->
                    val createdMs = offer.createdAt?.toDate()?.time ?: 0L
                    createdMs > lastNotifiedMs &&
                        (offer.targetSegment == CustomerSegment.ALL.name || offer.targetSegment == userSegment.name)
                }
                .maxByOrNull { it.discountPercent }

            if (newestFlash != null) {
                notificationHelper.showNotification(
                    channelId = PromoNotificationHelper.CHANNEL_FLASH_DEALS,
                    notificationId = 2001,
                    title = "Relâmpago ${newestFlash.discountPercent}% OFF • ${newestFlash.platformEnum().displayName}",
                    body = "${newestFlash.title} por ${Formatters.formatBrl(newestFlash.promoPrice)} (${newestFlash.stockCount} un. restantes)"
                )
                dispatchedAny = true
            }
        }

        if (profile?.promoAlertsEnabled != false && appPrefs.shouldDispatchNotification(isUrgent = false, nowMillis = nowMs)) {
            val matchingCampaign = campaigns.firstOrNull { campaign ->
                val createdMs = campaign.createdAt?.toDate()?.time ?: 0L
                createdMs > lastNotifiedMs &&
                    (campaign.targetSegment == CustomerSegment.ALL.name || campaign.targetSegment == userSegment.name)
            }
            if (matchingCampaign != null) {
                notificationHelper.showNotification(
                    channelId = PromoNotificationHelper.CHANNEL_CAMPAIGNS,
                    notificationId = 2002,
                    title = matchingCampaign.title,
                    body = matchingCampaign.message
                )
                dispatchedAny = true
            }
        }

        if (profile?.orderAlertsEnabled != false && appPrefs.shouldDispatchNotification(isUrgent = false, nowMillis = nowMs)) {
            val updatedOrder = orders.firstOrNull { order ->
                val updatedMs = order.updatedAt?.toDate()?.time ?: 0L
                updatedMs > lastNotifiedMs
            }
            if (updatedOrder != null) {
                notificationHelper.showNotification(
                    channelId = PromoNotificationHelper.CHANNEL_ORDERS,
                    notificationId = 2003,
                    title = "Pedido ${updatedOrder.statusEnum().displayName}",
                    body = "${updatedOrder.offerTitle}: ${updatedOrder.trackingNote.ifBlank { updatedOrder.statusEnum().displayName }}"
                )
                dispatchedAny = true
            }
        }

        if (dispatchedAny) {
            prefsRepository.updateLastNotifiedMillis(nowMs)
        }
        return Result.success()
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "lume_deals_periodic_sync"
        private const val IMMEDIATE_WORK_NAME = "lume_deals_immediate_sync"

        fun schedulePeriodic(workManager: WorkManager) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<DealsSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            workManager.enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun enqueueImmediateCheck(workManager: WorkManager) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<DealsSyncWorker>()
                .setConstraints(constraints)
                .build()
            workManager.enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
