package bartku.promptly.mobile.application.notification

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import bartku.promptly.mobile.R
import bartku.promptly.mobile.data.settings.NotificationContentMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32])
class ResponseNotifierTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager = context.getSystemService(NotificationManager::class.java)!!

    @Test
    fun createsChannelAndPostsResponseNotification() {
        val notifier = ResponseNotifier(context)
        notifier.notifyReady(
            conversationId = "conversation-1",
            conversationTitle = "Plan projektu",
            responseText = "Gotowe",
            enabled = true,
            mode = NotificationContentMode.CONVERSATION,
        )

        val channel = manager.getNotificationChannel("response_ready")
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, channel.importance)
        assertEquals(1, shadowOf(manager).size())

        val notification = shadowOf(manager).allNotifications.single()
        assertEquals("Plan projektu", notification.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(
            context.getString(R.string.response_notification_ready),
            notification.extras.getString(Notification.EXTRA_TEXT),
        )
    }

    @Test
    fun disabledNotificationsAreNotPosted() {
        val notifier = ResponseNotifier(context)
        notifier.notifyReady(
            conversationId = "conversation-2",
            conversationTitle = "Plan",
            responseText = "Gotowe",
            enabled = false,
            mode = NotificationContentMode.GENERIC,
        )

        assertEquals(0, shadowOf(manager).size())
    }

    @Test
    fun previewModeTrimsWhitespaceAndIsLimited() {
        val notifier = ResponseNotifier(context)
        val response = "  pierwsza   linia\n\ndruga linia  "
        notifier.notifyReady(
            conversationId = "conversation-3",
            conversationTitle = "Rozmowa",
            responseText = response,
            enabled = true,
            mode = NotificationContentMode.PREVIEW,
        )

        val notification = shadowOf(manager).allNotifications.single()
        val text = notification.extras.getString(Notification.EXTRA_TEXT).orEmpty()
        assertTrue(text.startsWith("pierwsza linia druga linia"))
        assertTrue(text.length <= 120)
    }

    @Test
    fun cancelRemovesNotificationForConversation() {
        val notifier = ResponseNotifier(context)
        notifier.notifyReady(
            conversationId = "conversation-4",
            conversationTitle = "Plan",
            responseText = "Gotowe",
            enabled = true,
            mode = NotificationContentMode.GENERIC,
        )
        assertEquals(1, shadowOf(manager).size())

        notifier.cancel("conversation-4")
        assertEquals(0, shadowOf(manager).size())
    }
}
