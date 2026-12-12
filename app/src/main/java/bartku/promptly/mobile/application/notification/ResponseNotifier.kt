package bartku.promptly.mobile.application.notification

import android.Manifest
import android.app.Notification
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
import bartku.promptly.mobile.MainActivity
import bartku.promptly.mobile.R
import bartku.promptly.mobile.data.settings.NotificationContentMode

class ResponseNotifier(private val context: Context) {

    init {
        createChannel()
    }

    fun notifyReady(
        conversationId: String,
        conversationTitle: String,
        responseText: String,
        enabled: Boolean,
        mode: NotificationContentMode,
    ) {
        if (!enabled || !canPostNotifications(context)) return

        val appName = context.getString(R.string.app_name)
        val generic = context.getString(R.string.response_notification_generic)
        val title = if (mode == NotificationContentMode.GENERIC) {
            appName
        } else {
            conversationTitle.ifBlank { appName }
        }
        val body = when (mode) {
            NotificationContentMode.GENERIC -> generic
            NotificationContentMode.CONVERSATION -> context.getString(
                R.string.response_notification_ready,
            )
            NotificationContentMode.PREVIEW -> preview(responseText).ifBlank { generic }
            NotificationContentMode.FULL -> responseText.ifBlank { generic }
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_promptly)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(contentIntent(conversationId))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicNotification(conversationId, appName, generic))

        if (mode == NotificationContentMode.FULL) {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(body))
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(
                notificationId(conversationId),
                builder.build(),
            )
        }
    }

    fun cancel(conversationId: String) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(notificationId(conversationId))
        }
    }

    fun cancelAll() {
        runCatching {
            NotificationManagerCompat.from(context).cancelAll()
        }
    }

    private fun publicNotification(
        conversationId: String,
        appName: String,
        generic: String,
    ): Notification = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_stat_promptly)
        .setContentTitle(appName)
        .setContentText(generic)
        .setContentIntent(contentIntent(conversationId))
        .setAutoCancel(true)
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .build()

    private fun contentIntent(conversationId: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra(EXTRA_CONVERSATION_ID, conversationId)
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(
            context,
            notificationId(conversationId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.response_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.response_channel_description)
        }
        manager.createNotificationChannel(channel)
    }

    private fun notificationId(conversationId: String): Int =
        conversationId.hashCode() and 0x7fffffff

    private fun preview(text: String): String = text
        .trim()
        .replace(Regex("\\s+"), " ")
        .take(PREVIEW_LIMIT)

    companion object {
        const val EXTRA_CONVERSATION_ID = "bartku.promptly.mobile.extra.CONVERSATION_ID"
        private const val CHANNEL_ID = "response_ready"
        private const val PREVIEW_LIMIT = 120
        private val POST_NOTIFICATIONS = Manifest.permission.POST_NOTIFICATIONS

        fun canPostNotifications(context: Context): Boolean {
            if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }
            return NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }
}
