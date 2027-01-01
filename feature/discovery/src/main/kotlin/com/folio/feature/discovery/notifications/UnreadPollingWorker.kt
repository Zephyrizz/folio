package com.folio.feature.discovery.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.folio.core.database.UnreadBadgeCategory
import com.folio.core.network.LocalLikeUnreadEvaluator
import com.folio.core.network.MessageCategory
import com.folio.core.network.NetworkResult
import kotlinx.coroutines.flow.first

class UnreadPollingWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefsRepo = UnreadRuntimeBridge.preferencesRepository ?: return Result.success()
        val accountRepo = UnreadRuntimeBridge.accountRepository ?: return Result.success()
        val baseClient = UnreadRuntimeBridge.networkClient ?: return Result.success()

        val prefs = runCatching { prefsRepo.preferences.first() }.getOrNull() ?: return Result.success()
        if (!prefs.unreadPollingEnabled) return Result.success()

        val activeAccount = runCatching { accountRepo.activeAccount.first() }.getOrNull() ?: return Result.success()
        val creds = accountRepo.loadCredentialsForAccount(activeAccount.uid) ?: return Result.success()
        val isolated = baseClient.newIsolatedClient(creds)

        return when (val res = isolated.fetchUnreadCounts(allowRiskRetry = false, notifyOnExpired = false)) {
            is NetworkResult.Success -> {
                var effectiveSummary = res.data
                if (UnreadBadgeCategory.LIKE.key in prefs.unreadBadgeCategories && effectiveSummary.attitude == 0) {
                    val likeRes = isolated.fetchMessageNotices(category = MessageCategory.LIKES, page = 1)
                    if (likeRes is NetworkResult.Success) {
                        val likeEval = LocalLikeUnreadEvaluator.evaluate(
                            items = likeRes.data.items,
                            lastSeenLikeId = prefs.lastSeenLikeIdForAccount(activeAccount.uid),
                        )
                        likeEval.baselineIdToPersist?.let { baselineId ->
                            prefsRepo.setLastSeenLikeId(activeAccount.uid, baselineId)
                        }
                        if (likeEval.unreadCount > 0) {
                            effectiveSummary = effectiveSummary.copy(
                                attitude = maxOf(effectiveSummary.attitude, likeEval.unreadCount),
                            )
                        }
                    }
                }
                val decision = UnreadDeltaEvaluator.evaluate(
                    summary = effectiveSummary,
                    previousFingerprint = prefs.lastNotifiedUnreadFingerprint,
                    includeDm = prefs.dmUnreadPollingEnabled,
                )
                if (decision.nextFingerprint != prefs.lastNotifiedUnreadFingerprint) {
                    prefsRepo.setLastNotifiedUnreadFingerprint(decision.nextFingerprint)
                }
                if (decision.shouldNotify) {
                    UnreadNotificationHelper.notifyUnreadSummary(
                        context = applicationContext,
                        accountName = activeAccount.screenName,
                        summaryText = decision.summaryText,
                    )
                }
                Result.success()
            }
            is NetworkResult.Failure -> Result.success()
        }
    }
}
