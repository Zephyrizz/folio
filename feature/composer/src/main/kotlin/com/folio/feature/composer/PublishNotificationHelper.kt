package com.folio.feature.composer

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ForegroundInfo

object PublishNotificationHelper {
    const val CHANNEL_ID = "folio_publish"
    private const val CHANNEL_NAME = "发博上传与定时发布"
    private const val CHANNEL_DESC = "展示后台多图上传进度、定时发博结果及失败重试"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = CHANNEL_DESC
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun notificationIdForDraft(draftId: Long): Int {
        return 40_000 + (draftId % 10_000L).toInt()
    }

    fun buildProgressNotification(
        context: Context,
        draftId: Long,
        title: String,
        contentText: String,
        progress: Int,
        max: Int,
        indeterminate: Boolean,
    ): Notification {
        ensureChannel(context)
        val openDraftsIntent = createOpenDraftsPendingIntent(context, draftId)
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(title)
            .setContentText(contentText)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(max, progress, indeterminate)
            .apply {
                if (openDraftsIntent != null) setContentIntent(openDraftsIntent)
            }
            .build()
    }

    fun buildForegroundInfo(
        context: Context,
        draftId: Long,
        notification: Notification,
    ): ForegroundInfo {
        val id = notificationIdForDraft(draftId)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(id, notification)
        }
    }

    fun notifyProgress(
        context: Context,
        draftId: Long,
        title: String,
        contentText: String,
        progress: Int,
        max: Int,
        indeterminate: Boolean,
    ) {
        if (!canPostNotifications(context)) return
        val notif = buildProgressNotification(
            context = context,
            draftId = draftId,
            title = title,
            contentText = contentText,
            progress = progress,
            max = max,
            indeterminate = indeterminate,
        )
        runCatching {
            NotificationManagerCompat.from(context).notify(notificationIdForDraft(draftId), notif)
        }
    }

    fun notifySuccess(
        context: Context,
        draftId: Long,
        title: String,
        snippet: String,
    ) {
        if (!canPostNotifications(context)) return
        ensureChannel(context)
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle(title)
            .setContentText(snippet.ifBlank { "已成功发送至微博" })
            .setAutoCancel(true)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(notificationIdForDraft(draftId), notif)
        }
    }

    fun notifyFailure(
        context: Context,
        draftId: Long,
        errorMessage: String,
    ) {
        if (!canPostNotifications(context)) return
        ensureChannel(context)

        val retryIntent = Intent(context, PublishActionReceiver::class.java).apply {
            action = PublishActionReceiver.ACTION_RETRY_DRAFT
            putExtra(PublishActionReceiver.EXTRA_DRAFT_ID, draftId)
        }
        val retryPendingIntent = PendingIntent.getBroadcast(
            context,
            (draftId % Int.MAX_VALUE).toInt() + 10_000,
            retryIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val openDraftsIntent = createOpenDraftsPendingIntent(context, draftId)

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("微博发送失败，已保存至草稿箱")
            .setContentText(errorMessage)
            .setStyle(NotificationCompat.BigTextStyle().bigText(errorMessage))
            .setAutoCancel(true)
            .addAction(
                android.R.drawable.ic_menu_rotate,
                "一键重试",
                retryPendingIntent,
            )
            .apply {
                if (openDraftsIntent != null) setContentIntent(openDraftsIntent)
            }
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationIdForDraft(draftId), notif)
        }
    }

    private fun createOpenDraftsPendingIntent(context: Context, draftId: Long): PendingIntent? {
        val activityClass = ComposerRuntimeBridge.launcherActivityClass ?: return null
        val intent = Intent(context, activityClass).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(ComposerRuntimeBridge.openDraftsExtraKey, true)
        }
        return PendingIntent.getActivity(
            context,
            (draftId % Int.MAX_VALUE).toInt() + 20_000,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }
}
