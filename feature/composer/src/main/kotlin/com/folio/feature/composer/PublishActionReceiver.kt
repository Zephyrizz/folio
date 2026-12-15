package com.folio.feature.composer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Handles notification "一键重试" action by re-enqueuing the failed draft in WorkManager.
 */
class PublishActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_RETRY_DRAFT) return
        val draftId = intent.getLongExtra(EXTRA_DRAFT_ID, -1L)
        if (draftId <= 0L) return
        ComposerWorkScheduler.enqueueNow(context.applicationContext, draftId)
    }

    companion object {
        const val ACTION_RETRY_DRAFT = "com.folio.android.ACTION_RETRY_DRAFT"
        const val EXTRA_DRAFT_ID = "extra_draft_id"
    }
}
