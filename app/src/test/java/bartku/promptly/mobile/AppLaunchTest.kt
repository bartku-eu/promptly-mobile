package bartku.promptly.mobile

import android.app.Application
import androidx.test.core.app.ActivityScenario
import bartku.promptly.mobile.feature.chat.ChatViewModel
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppLaunchTest {

    @Test
    fun chatViewModelKeepsApplicationConstructor() {
        assertNotNull(ChatViewModel::class.java.getConstructor(Application::class.java))
    }

    @Test
    fun mainActivityStartsWithoutCrashing() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertNotNull(activity)
            }
        }
    }
}
