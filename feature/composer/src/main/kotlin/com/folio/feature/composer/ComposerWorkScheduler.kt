package com.folio.feature.composer

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.UUID
import java.util.concurrent.TimeUnit

object ComposerWorkScheduler {

    private fun uniqueWorkName(draftId: Long): String = "folio_publish_draft_$draftId"

    fun enqueueNow(context: Context, draftId: Long): UUID {
        val request = OneTimeWorkRequestBuilder<PublishDraftWorker>()
            .setInputData(workDataOf(PublishDraftWorker.KEY_DRAFT_ID to draftId))
            .addTag(uniqueWorkName(draftId))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueWorkName(draftId),
            ExistingWorkPolicy.REPLACE,
            request,
        )
        return request.id
    }

    fun enqueueScheduled(context: Context, draftId: Long, scheduledAtMs: Long): UUID {
        val delayMs = ComposerLogic.computeScheduleDelayMs(scheduledAtMs)
        val request = OneTimeWorkRequestBuilder<PublishDraftWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(PublishDraftWorker.KEY_DRAFT_ID to draftId))
            .addTag(uniqueWorkName(draftId))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueWorkName(draftId),
            ExistingWorkPolicy.REPLACE,
            request,
        )
        return request.id
    }

    fun cancelDraftWork(context: Context, draftId: Long) {
        WorkManager.getInstance(context).cancelUniqueWork(uniqueWorkName(draftId))
    }
}
