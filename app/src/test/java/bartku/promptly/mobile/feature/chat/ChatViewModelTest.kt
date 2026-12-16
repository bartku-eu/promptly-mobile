package bartku.promptly.mobile.feature.chat

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import bartku.promptly.mobile.PromptlyApplication
import bartku.promptly.mobile.R
import bartku.promptly.mobile.application.ChatService
import bartku.promptly.mobile.application.attachment.AttachmentKind
import bartku.promptly.mobile.core.domain.ChatMessage
import bartku.promptly.mobile.core.domain.ChatStreamEvent
import bartku.promptly.mobile.core.domain.ContentPart
import bartku.promptly.mobile.core.domain.DomainChatRole
import bartku.promptly.mobile.core.domain.EffortLevel
import bartku.promptly.mobile.core.domain.ModelInfo
import bartku.promptly.mobile.core.domain.ProviderFailure
import bartku.promptly.mobile.core.domain.ProviderRegistry
import bartku.promptly.mobile.data.conversation.StoredAttachmentInput
import bartku.promptly.mobile.data.conversation.StoredMessageRole
import bartku.promptly.mobile.data.conversation.StoredMessageStatus
import bartku.promptly.mobile.data.settings.ComposerMode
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChatViewModelTest {
    private class RetryChatService(
        private val failuresBeforeSuccess: Int,
        private val reply: String,
    ) : ChatService(ProviderRegistry(emptyList()), { null }) {
        var attempts = 0

        override fun stream(
            selection: ModelSelection,
            model: ModelInfo,
            messages: List<ChatMessage>,
            effort: EffortLevel,
            webSearch: Boolean,
        ): Flow<ChatStreamEvent> = flow {
            attempts++
            if (attempts <= failuresBeforeSuccess) {
                emit(ChatStreamEvent.Failed(ProviderFailure.NoNetwork))
                return@flow
            }
            emit(ChatStreamEvent.Started)
            reply.chunked(4).forEach { chunk ->
                emit(ChatStreamEvent.TextDelta(chunk))
                delay(16)
            }
            emit(ChatStreamEvent.Completed)
        }
    }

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
                webSearch: Boolean,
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
        awaitGenerationsEmpty(viewModel)
    }

    private suspend fun awaitGenerationsEmpty(viewModel: ChatViewModel) {
        withTimeout(15_000) {
            while (viewModel.state.value.generatingConversationIds.isNotEmpty()) {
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
    fun retriesTransientFailureBeforeFirstToken() = runBlocking {
        val reply = application.getString(R.string.mock_reply)
        val retryService = RetryChatService(failuresBeforeSuccess = 1, reply = reply)
        val viewModel = ChatViewModel(application, retryService)
        awaitModel(viewModel)

        viewModel.onDraftChange("Hello")
        viewModel.onSend()
        awaitIdle(viewModel)

        val state = viewModel.state.value
        assertEquals(2, retryService.attempts)
        assertEquals(2, state.messages.size)
        assertNull(state.messages.last().errorText)
        assertEquals(reply, state.messages.last().text)
    }

    @Test
    fun manualRetryReusesTheSameUserMessage() = runBlocking {
        val reply = application.getString(R.string.mock_reply)
        val retryService = RetryChatService(failuresBeforeSuccess = 2, reply = reply)
        val viewModel = ChatViewModel(application, retryService)
        awaitModel(viewModel)

        viewModel.onDraftChange("Hello")
        viewModel.onSend()
        awaitIdle(viewModel)

        val failed = viewModel.state.value
        assertEquals(2, failed.messages.size)
        assertTrue(failed.messages.last().errorText != null)

        viewModel.onRetryMessage(failed.messages.last().id)
        awaitIdle(viewModel)

        val completed = viewModel.state.value
        assertEquals(3, retryService.attempts)
        assertEquals(2, completed.messages.size)
        assertEquals("Hello", completed.messages.first().text)
        assertNull(completed.messages.last().errorText)
        assertEquals(reply, completed.messages.last().text)
    }

    @Test
    fun doesNotRetryAfterPartialText() = runBlocking {
        val partialService = object : ChatService(ProviderRegistry(emptyList()), { null }) {
            var attempts = 0

            override fun stream(
                selection: ModelSelection,
                model: ModelInfo,
                messages: List<ChatMessage>,
                effort: EffortLevel,
                webSearch: Boolean,
            ): Flow<ChatStreamEvent> = flow {
                attempts++
                emit(ChatStreamEvent.Started)
                emit(ChatStreamEvent.TextDelta("partial"))
                emit(ChatStreamEvent.Failed(ProviderFailure.StreamInterrupted))
            }
        }
        val viewModel = ChatViewModel(application, partialService)
        awaitModel(viewModel)

        viewModel.onDraftChange("Hello")
        viewModel.onSend()
        awaitIdle(viewModel)

        val state = viewModel.state.value
        assertEquals(1, partialService.attempts)
        assertEquals("partial", state.messages.last().text)
        assertTrue(state.messages.last().errorText != null)
    }

    private class CapturingChatService(private val reply: String) :
        ChatService(ProviderRegistry(emptyList()), { null }) {
        val requests = mutableListOf<List<ChatMessage>>()

        override fun stream(
            selection: ModelSelection,
            model: ModelInfo,
            messages: List<ChatMessage>,
            effort: EffortLevel,
            webSearch: Boolean,
        ): Flow<ChatStreamEvent> = flow {
            requests += messages
            emit(ChatStreamEvent.Started)
            emit(ChatStreamEvent.TextDelta(reply))
            emit(ChatStreamEvent.Completed)
        }
    }

    @Test
    fun fileRequestAddsHiddenFileInstruction() = runBlocking {
        val service = CapturingChatService("Gotowe.")
        val viewModel = ChatViewModel(application, service)
        awaitModel(viewModel)

        viewModel.onDraftChange("Utwórz plik notes.md z krótką notatką")
        viewModel.onSend()
        awaitIdle(viewModel)

        val first = service.requests.single().first()
        assertEquals(DomainChatRole.SYSTEM, first.role)
        val instruction = first.parts.filterIsInstance<ContentPart.Text>().single().text
        assertTrue(instruction.contains("filename="))
    }

    @Test
    fun normalMessageDoesNotAddFileInstruction() = runBlocking {
        val service = CapturingChatService("Cześć.")
        val viewModel = ChatViewModel(application, service)
        awaitModel(viewModel)

        viewModel.onDraftChange("Hello")
        viewModel.onSend()
        awaitIdle(viewModel)

        assertTrue(service.requests.single().none { it.role == DomainChatRole.SYSTEM })
    }

    @Test
    @Config(sdk = [32])
    fun foregroundClearsOnlyActiveConversationNotification() = runBlocking {
        val container = (application as PromptlyApplication).container
        val manager = application.getSystemService(android.app.NotificationManager::class.java)
        val visibility = (application as PromptlyApplication).appVisibility
        manager.cancelAll()

        val viewModel = ChatViewModel(application, chatService)
        awaitModel(viewModel)
        visibility.onActivityStarted()
        try {
            viewModel.onDraftChange("Hello")
            viewModel.onSend()
            awaitIdle(viewModel)
            val activeId = viewModel.state.value.selectedConversationId!!
            val otherId = "other-conversation"
            container.responseNotifier.notifyReady(
                conversationId = activeId,
                conversationTitle = "Active",
                responseText = "Ready",
                enabled = true,
                mode = bartku.promptly.mobile.data.settings.NotificationContentMode.CONVERSATION,
            )
            container.responseNotifier.notifyReady(
                conversationId = otherId,
                conversationTitle = "Other",
                responseText = "Ready",
                enabled = true,
                mode = bartku.promptly.mobile.data.settings.NotificationContentMode.CONVERSATION,
            )
            assertEquals(2, shadowOf(manager).size())

            viewModel.onAppForeground()

            assertEquals(1, shadowOf(manager).size())
            assertEquals(
                "Other",
                shadowOf(manager).allNotifications.single()
                    .extras.getString(android.app.Notification.EXTRA_TITLE),
            )
            container.responseNotifier.cancel(otherId)
            assertEquals(0, shadowOf(manager).size())
        } finally {
            visibility.onActivityStopped()
        }
    }

    @Test
    fun appendsWebSourcesToAssistantMessage() = runBlocking {
        val service = object : ChatService(ProviderRegistry(emptyList()), { null }) {
            override fun stream(
                selection: ModelSelection,
                model: ModelInfo,
                messages: List<ChatMessage>,
                effort: EffortLevel,
                webSearch: Boolean,
            ): Flow<ChatStreamEvent> = flow {
                emit(ChatStreamEvent.Started)
                emit(ChatStreamEvent.TextDelta("Aktualny wynik"))
                emit(ChatStreamEvent.Sources(listOf(bartku.promptly.mobile.core.domain.WebSource("Example", "https://example.com"))))
                emit(ChatStreamEvent.Completed)
            }
        }
        val viewModel = ChatViewModel(application, service)
        awaitModel(viewModel)

        viewModel.onDraftChange("Sprawdź internecie")
        viewModel.onSend()
        awaitIdle(viewModel)

        val text = viewModel.state.value.messages.last().text
        assertTrue(text.contains("https://example.com"))
        assertTrue(text.contains(application.getString(R.string.sources_title)))
    }

    @Test
    fun defaultChatModelOverridesLastActiveModelWhenEnabled() = runBlocking {
        val container = (application as PromptlyApplication).container
        val defaultSelection = ModelSelection(
            providerId = "default-provider",
            modelId = "default-model",
            accountId = null,
        )
        container.settingsRepository.setDefaultChatModel(defaultSelection)
        container.settingsRepository.setDefaultChatModelEnabled(true)
        try {
            val viewModel = ChatViewModel(application, chatService)
            withTimeout(10_000) {
                while (viewModel.state.value.activeSelection != defaultSelection) {
                    delay(10)
                }
            }
            assertEquals(defaultSelection, viewModel.state.value.activeSelection)
            assertTrue(viewModel.state.value.hasDefaultChatModel)
        } finally {
            container.settingsRepository.setDefaultChatModelEnabled(false)
            container.settingsRepository.setActiveModel(
                ModelSelection(providerId = "test", modelId = "test-model", accountId = null),
            )
        }
    }

    @Test
    fun newChatUsesDefaultWebSearchSetting() = runBlocking {
        val container = (application as PromptlyApplication).container
        container.settingsRepository.setDefaultWebSearchEnabled(true)
        try {
            val viewModel = ChatViewModel(application, chatService)
            withTimeout(10_000) {
                while (!viewModel.state.value.webSearchEnabled) {
                    delay(10)
                }
            }
            viewModel.onNewChat()
            assertTrue(viewModel.state.value.webSearchEnabled)
        } finally {
            container.settingsRepository.setDefaultWebSearchEnabled(false)
        }
    }

    @Test
    fun openingConversationRestoresItsWebSearchState() = runBlocking {
        val container = (application as PromptlyApplication).container
        val conversationId = container.conversationRepository.createConversation(
            title = "Web history",
            providerId = null,
            accountId = null,
            modelId = null,
        )
        container.conversationRepository.updateConversationWebSearch(conversationId, true)
        val viewModel = ChatViewModel(application, chatService)
        withTimeout(10_000) {
            while (viewModel.state.value.history.none { it.id == conversationId }) {
                delay(10)
            }
        }

        viewModel.onSelectConversation(conversationId)

        assertTrue(viewModel.state.value.webSearchEnabled)
    }

    @Test
    fun backgroundGenerationContinuesAfterNewChat() = runBlocking {
        val viewModel = ChatViewModel(application, chatService)
        awaitModel(viewModel)

        viewModel.onDraftChange("First")
        viewModel.onSend()
        val firstConversationId = viewModel.state.value.selectedConversationId
        assertTrue(firstConversationId != null)

        viewModel.onNewChat()
        val switched = viewModel.state.value
        assertFalse(switched.isGenerating)
        assertTrue(firstConversationId in switched.generatingConversationIds)

        viewModel.onDraftChange("Second")
        viewModel.onSend()
        val secondConversationId = viewModel.state.value.selectedConversationId
        assertTrue(secondConversationId != null)
        assertTrue(secondConversationId != firstConversationId)

        awaitGenerationsEmpty(viewModel)

        val finished = viewModel.state.value
        assertFalse(finished.isGenerating)
        assertTrue(finished.generatingConversationIds.isEmpty())

        viewModel.onSelectConversation(firstConversationId!!)
        withTimeout(10_000) {
            while (
                viewModel.state.value.messages.lastOrNull()?.text !=
                application.getString(R.string.mock_reply)
            ) {
                delay(10)
            }
        }
        assertEquals(
            application.getString(R.string.mock_reply),
            viewModel.state.value.messages.last().text,
        )
    }

    @Test
    fun textModelAfterGraphicsConversationGetsPlaceholderInsteadOfGeneratedImage() = runBlocking {
        val service = CapturingChatService("OK")
        val container = (application as PromptlyApplication).container
        val conversationId = container.conversationRepository.createConversation(
            title = "Grafika",
            providerId = "openai",
            accountId = null,
            modelId = "gpt-image-2.6-flare",
        )
        container.conversationRepository.markImageTurn(conversationId)
        container.conversationRepository.appendMessage(
            conversationId = conversationId,
            role = StoredMessageRole.USER,
            text = "Narysuj kota",
            status = StoredMessageStatus.COMPLETE,
        )
        val assistant = container.conversationRepository.appendMessage(
            conversationId = conversationId,
            role = StoredMessageRole.ASSISTANT,
            text = "",
            status = StoredMessageStatus.STREAMING,
        )
        container.conversationRepository.completeMessageWithAttachments(
            conversationId = conversationId,
            messageId = assistant.id,
            attachments = listOf(
                StoredAttachmentInput(
                    id = "generated-image",
                    kind = AttachmentKind.IMAGE,
                    displayName = "generated-1.png",
                    mimeType = "image/png",
                    sizeBytes = 3,
                    imageBytes = byteArrayOf(1, 2, 3),
                ),
            ),
        )

        val viewModel = ChatViewModel(application, service)
        awaitModel(viewModel)
        withTimeout(10_000) {
            while (viewModel.state.value.history.none { it.id == conversationId }) {
                delay(10)
            }
        }
        viewModel.onSelectConversation(conversationId)
        withTimeout(10_000) {
            while (viewModel.state.value.messages.size < 2) {
                delay(10)
            }
        }
        assertEquals(ComposerMode.IMAGE, viewModel.state.value.mode)
        assertTrue(viewModel.state.value.hasConversationImages)

        viewModel.onModelSelected(
            ModelChoice(
                providerId = "test",
                modelId = "test-model",
                accountId = null,
                displayName = "Test",
                providerName = "Test",
                accountLabel = null,
            ),
        )
        assertEquals(ComposerMode.CHAT, viewModel.state.value.mode)
        assertTrue(viewModel.state.value.visionUnsupported)

        viewModel.onDraftChange("Co dalej?")
        viewModel.onSend()
        awaitIdle(viewModel)

        val sent = service.requests.single()
        assertTrue(sent.flatMap { it.parts }.none { it is ContentPart.Image })
        val assistantMessage = sent.first { it.role == DomainChatRole.ASSISTANT }
        assertEquals(
            listOf(ContentPart.Text("[Generated image]")),
            assistantMessage.parts,
        )
        assertEquals(
            listOf("Narysuj kota", "Co dalej?"),
            sent.filter { it.role == DomainChatRole.USER }
                .map { message -> message.parts.filterIsInstance<ContentPart.Text>().single().text },
        )
    }

    @Test
    fun newGraphicsChatSwitchesModeWithoutChangingChatModel() = runBlocking {
        val viewModel = ChatViewModel(application, chatService)
        awaitModel(viewModel)
        val chatSelection = viewModel.state.value.activeSelection

        viewModel.onNewGraphicsChat()
        val graphics = viewModel.state.value
        assertEquals(ComposerMode.IMAGE, graphics.mode)
        assertTrue(graphics.messages.isEmpty())
        assertEquals(chatSelection, graphics.activeSelection)

        viewModel.onNewChat()
        assertEquals(ComposerMode.CHAT, viewModel.state.value.mode)
    }

    @Test
    fun newChatClearsImageValidationError() = runBlocking {
        val viewModel = ChatViewModel(application, chatService)
        awaitModel(viewModel)

        viewModel.onGenerateImage()
        assertEquals(
            application.getString(R.string.image_prompt_required),
            viewModel.state.value.imageError,
        )

        viewModel.onNewChat()
        assertNull(viewModel.state.value.imageError)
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
