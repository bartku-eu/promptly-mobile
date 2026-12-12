package bartku.promptly.mobile.feature.chat

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import bartku.promptly.mobile.PromptlyApplication
import bartku.promptly.mobile.R
import bartku.promptly.mobile.application.ChatService
import bartku.promptly.mobile.core.domain.ChatMessage
import bartku.promptly.mobile.core.domain.ChatStreamEvent
import bartku.promptly.mobile.core.domain.EffortLevel
import bartku.promptly.mobile.core.domain.ModelInfo
import bartku.promptly.mobile.core.domain.ProviderRegistry
import bartku.promptly.mobile.data.settings.ModelSelection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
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
    private lateinit var chatService: ChatService

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        application = ApplicationProvider.getApplicationContext()
        runBlocking {
            (application as PromptlyApplication).container.settingsRepository.setActiveModel(
                ModelSelection(
                    providerId = "test",
                    modelId = "test-model",
                    accountId = null,
                ),
            )
        }
        val reply = application.getString(R.string.mock_reply)
        chatService = object : ChatService(ProviderRegistry(emptyList()), { null }) {
            override fun stream(
                selection: ModelSelection,
                model: ModelInfo,
                messages: List<ChatMessage>,
                effort: EffortLevel,
            ): Flow<ChatStreamEvent> = flow {
                emit(ChatStreamEvent.Started)
                reply.chunked(4).forEach { chunk ->
                    emit(ChatStreamEvent.TextDelta(chunk))
                    delay(16)
                }
                emit(ChatStreamEvent.Completed)
            }
        }
    }

    private suspend fun awaitModel(viewModel: ChatViewModel) {
        withTimeout(10_000) {
            while (!viewModel.state.value.activeSelection.isSet) {
                delay(10)
            }
        }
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
        val viewModel = ChatViewModel(application, chatService)
        awaitModel(viewModel)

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
        val viewModel = ChatViewModel(application, chatService)
        awaitModel(viewModel)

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
    fun sendWithoutModelShowsNoticeAndDoesNotCreateMessages() = runBlocking {
        (application as PromptlyApplication).container.settingsRepository.setActiveModel(
            ModelSelection(),
        )
        val viewModel = ChatViewModel(application, chatService)

        viewModel.onDraftChange("Hello")
        viewModel.onSend()

        val state = viewModel.state.value
        assertTrue(state.messages.isEmpty())
        assertEquals(application.getString(R.string.model_required), state.modelNotice)
    }

    @Test
    fun newChatClearsMessagesAndDraft() = runBlocking {
        val viewModel = ChatViewModel(application, chatService)
        awaitModel(viewModel)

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
