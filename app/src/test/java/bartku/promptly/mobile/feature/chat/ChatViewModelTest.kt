package bartku.promptly.mobile.feature.chat

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import bartku.promptly.mobile.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChatViewModelTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        application = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private suspend fun awaitIdle(viewModel: ChatViewModel) {
        withTimeout(10_000) {
            while (viewModel.state.value.isGenerating) {
                delay(10)
            }
        }
    }

    @Test
    fun sendAppendsUserAndCompletedAssistantMessage() = runBlocking {
        val viewModel = ChatViewModel(application)

        viewModel.onDraftChange("Hello")
        viewModel.onSend()

        val initial = viewModel.state.value
        assertEquals(2, initial.messages.size)
        assertEquals(ChatRole.USER, initial.messages.first().role)
        assertTrue(initial.isGenerating)

        awaitIdle(viewModel)

        val completed = viewModel.state.value
        assertFalse(completed.isGenerating)
        assertEquals(application.getString(R.string.mock_reply), completed.messages.last().text)
        assertFalse(completed.messages.last().isStreaming)
    }

    @Test
    fun stopKeepsPartialReplyAndEndsGeneration() = runBlocking {
        val viewModel = ChatViewModel(application)

        viewModel.onDraftChange("Hello")
        viewModel.onSend()
        withTimeout(10_000) {
            while (viewModel.state.value.messages.lastOrNull()?.text.isNullOrEmpty()) {
                delay(10)
            }
        }
        viewModel.onStop()

        val state = viewModel.state.value
        assertFalse(state.isGenerating)
        val last = state.messages.last()
        assertTrue(last.isStopped)
        assertFalse(last.isStreaming)
        assertTrue(last.text.length < application.getString(R.string.mock_reply).length)
    }

    @Test
    fun newChatClearsMessagesAndDraft() = runBlocking {
        val viewModel = ChatViewModel(application)

        viewModel.onDraftChange("Draft")
        viewModel.onSend()
        awaitIdle(viewModel)
        viewModel.onNewChat()

        val state = viewModel.state.value
        assertTrue(state.messages.isEmpty())
        assertEquals("", state.draft)
        assertFalse(state.isGenerating)
    }
}
