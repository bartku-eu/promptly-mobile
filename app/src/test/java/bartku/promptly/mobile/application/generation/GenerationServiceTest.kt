package bartku.promptly.mobile.application.generation

import android.app.NotificationManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GenerationServiceTest {

    @Test
    fun createsALowImportanceGenerationChannel() {
        val controller = Robolectric.buildService(GenerationService::class.java).create()
        val service = controller.get()
        val manager = service.getSystemService(NotificationManager::class.java)

        val channel = manager.getNotificationChannel("generation_progress")
        assertNotNull(channel)
        assertEquals(NotificationManager.IMPORTANCE_LOW, channel.importance)

        controller.destroy()
    }
}
