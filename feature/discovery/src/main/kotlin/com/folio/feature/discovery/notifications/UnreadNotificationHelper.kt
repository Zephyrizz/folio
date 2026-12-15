package com.folio.feature.discovery.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object UnreadNotificationHelper {
    const val CHANNEL_ID = "folio_interact"
    private const val CHANNEL_NAME = "消息与互动提醒"
    private const val CHANNEL_DESC = "低功耗周期同步 @我、评论、赞与新粉丝提醒"
    private const val NOTIFICATION_ID = 50_101

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = CHANNEL_DESC
                setShowBadge(true)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun notifyUnreadSummary(
        context: Context,
        accountName: String,
        summaryText: String,
    ) {
        if (summaryText.isBlank() || !canPostNotifications(context)) return
        ensureChannel(context)
        val pendingIntent = createOpenMessagesPendingIntent(context)
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("微博新互动提醒 · $accountName")
            .setContentText(summaryText)
            .setAutoCancel(true)
            .apply {
                if (pendingIntent != null) setContentIntent(pendingIntent)
            }
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notif)
        }
    }

    private fun createOpenMessagesPendingIntent(context: Context): PendingIntent? {
        val activityClass = UnreadRuntimeBridge.launcherActivityClass ?: return null
        val intent = Intent(context, activityClass).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(UnreadRuntimeBridge.openTabExtraKey, 1)
        }
        return PendingIntent.getActivity(
            context,
            50_102,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
