package bartku.promptly.mobile.feature.chat

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import bartku.promptly.mobile.PromptlyApplication
import bartku.promptly.mobile.R
import bartku.promptly.mobile.application.ChatService
import bartku.promptly.mobile.application.attachment.AttachmentKind
import bartku.promptly.mobile.core.domain.Account
import bartku.promptly.mobile.core.domain.AccountStatus
import bartku.promptly.mobile.core.domain.AuthMethod
import bartku.promptly.mobile.core.domain.ChatMessage
import bartku.promptly.mobile.core.domain.ChatStreamEvent
import bartku.promptly.mobile.core.domain.ContentPart
import bartku.promptly.mobile.core.domain.DomainChatRole
import bartku.promptly.mobile.core.domain.EffortLevel
import bartku.promptly.mobile.core.domain.GeneratedImage
import bartku.promptly.mobile.core.domain.GeneratedImages
import bartku.promptly.mobile.core.domain.ImageGenerationAdapter
import bartku.promptly.mobile.core.domain.ImageGenerationRequest
import bartku.promptly.mobile.core.domain.ImageModelInfo
import bartku.promptly.mobile.core.domain.ModelInfo
import bartku.promptly.mobile.core.domain.ProviderCredentials
import bartku.promptly.mobile.core.domain.ProviderFailure
import bartku.promptly.mobile.core.domain.ProviderRegistry
import bartku.promptly.mobile.core.domain.ProviderResult
import bartku.promptly.mobile.core.domain.ToolDefinition
import bartku.promptly.mobile.data.conversation.ConversationExportFormat
import bartku.promptly.mobile.data.conversation.ConversationKind
import bartku.promptly.mobile.data.conversation.StoredAttachmentInput
import bartku.promptly.mobile.data.conversation.StoredMessageRole
import bartku.promptly.mobile.data.conversation.StoredMessageStatus
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import bartku.promptly.mobile.data.settings.ComposerMode
import bartku.promptly.mobile.data.settings.DraftRecord
import bartku.promptly.mobile.data.settings.DraftRepository
import bartku.promptly.mobile.data.settings.ModelSelection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertArrayEquals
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
            tools: List<ToolDefinition>,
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
                tools: List<ToolDefinition>,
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
                tools: List<ToolDefinition>,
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
        var lastTools: List<ToolDefinition> = emptyList()

        override fun stream(
            selection: ModelSelection,
            model: ModelInfo,
            messages: List<ChatMessage>,
            effort: EffortLevel,
            webSearch: Boolean,
            tools: List<ToolDefinition>,
        ): Flow<ChatStreamEvent> = flow {
            requests += messages
            lastTools = tools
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
                tools: List<ToolDefinition>,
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

    private class FakeImageAdapter(
        private val models: List<ImageModelInfo>,
        private val bytes: ByteArray = byteArrayOf(1, 2, 3),
        private val bytesForRequest: ((ImageGenerationRequest) -> ByteArray)? = null,
        override val providerId: String = "fake-image",
        private val imageCount: Int = 1,
    ) : ImageGenerationAdapter {
        val requests = mutableListOf<ImageGenerationRequest>()

        override fun imageModels(): List<ImageModelInfo> = models

        override suspend fun generateImage(
            request: ImageGenerationRequest,
            credentials: ProviderCredentials?,
        ): ProviderResult<GeneratedImages> {
            requests += request
            val payload = bytesForRequest?.invoke(request) ?: bytes
            return ProviderResult.Success(
                GeneratedImages(
                    images = List(imageCount) { GeneratedImage(payload, "image/png") },
                ),
            )
        }
    }

    private class RouterChatService(
        private val arguments: String? = null,
        private val fail: Boolean = false,
    ) : ChatService(ProviderRegistry(emptyList()), { null }) {
        val calls = mutableListOf<Pair<List<ChatMessage>, List<ToolDefinition>>>()
        val selections = mutableListOf<ModelSelection>()

        override fun stream(
            selection: ModelSelection,
            model: ModelInfo,
            messages: List<ChatMessage>,
            effort: EffortLevel,
            webSearch: Boolean,
            tools: List<ToolDefinition>,
        ): Flow<ChatStreamEvent> = flow {
            calls += messages to tools
            selections += selection
            emit(ChatStreamEvent.Started)
            if (fail) {
                emit(ChatStreamEvent.Failed(ProviderFailure.NoNetwork))
            } else if (arguments != null) {
                emit(
                    ChatStreamEvent.ToolCall(
                        id = "route-1",
                        name = ImageIntentRouter.TOOL_NAME,
                        arguments = arguments,
                    ),
                )
            }
            emit(ChatStreamEvent.Completed)
        }
    }

    private fun fakeAccount(
        id: String = "fake-account",
        providerId: String = "fake-image",
        providerName: String = "Fake Image",
    ) = Account(
        id = id,
        providerId = providerId,
        providerName = providerName,
        label = "Fake",
        authMethod = AuthMethod.API_KEY,
        status = AccountStatus.CONNECTED,
        createdAt = 1L,
        lastValidatedAt = 1L,
    )

    private class ImageToolChatService(
        private val arguments: String,
    ) : ChatService(ProviderRegistry(emptyList()), { null }) {
        val calls = mutableListOf<List<ChatMessage>>()
        var firstTools: List<ToolDefinition> = emptyList()
        private var round = 0

        override fun stream(
            selection: ModelSelection,
            model: ModelInfo,
            messages: List<ChatMessage>,
            effort: EffortLevel,
            webSearch: Boolean,
            tools: List<ToolDefinition>,
        ): Flow<ChatStreamEvent> = flow {
            calls += messages
            round++
            if (round == 1) {
                firstTools = tools
                emit(ChatStreamEvent.Started)
                emit(
                    ChatStreamEvent.ToolCall(
                        id = "call-1",
                        name = ImageGenerationTool.NAME,
                        arguments = arguments,
                    ),
                )
                emit(ChatStreamEvent.Completed)
            } else {
                emit(ChatStreamEvent.Started)
                emit(ChatStreamEvent.TextDelta("Gotowe."))
                emit(ChatStreamEvent.Completed)
            }
        }
    }

    private fun fakeImageSelection() = ModelSelection(
        providerId = "fake-image",
        modelId = "fake-image-model",
        accountId = "fake-account",
    )

    private suspend fun configureFakeGraphics(application: Application) {
        val settings = (application as PromptlyApplication).container.settingsRepository
        settings.setDefaultImageModelEnabled(false)
        settings.setDefaultImageModel(ModelSelection())
        settings.setActiveImageModel(fakeImageSelection())
        settings.setImageIntentLlmRouterEnabled(false)
    }

    private suspend fun clearFakeGraphics(application: Application) {
        val settings = (application as PromptlyApplication).container.settingsRepository
        settings.setDefaultImageModelEnabled(false)
        settings.setDefaultImageModel(ModelSelection())
        settings.setActiveImageModel(ModelSelection())
        settings.setImageIntentLlmRouterEnabled(false)
    }

    private suspend fun awaitActiveImageModel(viewModel: ChatViewModel) {
        withTimeout(10_000) {
            while (viewModel.state.value.activeImageSelection != fakeImageSelection()) {
                delay(10)
            }
        }
    }

    private suspend fun awaitCondition(
        timeoutMs: Long = 10_000,
        condition: () -> Boolean,
    ) {
        withTimeout(timeoutMs) {
            while (!condition()) delay(10)
        }
    }

    private class ToolLoopChatService(
        private val thoughtSignature: String? = null,
    ) : ChatService(ProviderRegistry(emptyList()), { null }) {
        val calls = mutableListOf<Pair<List<ChatMessage>, List<ToolDefinition>>>()
        private var round = 0

        override fun stream(
            selection: ModelSelection,
            model: ModelInfo,
            messages: List<ChatMessage>,
            effort: EffortLevel,
            webSearch: Boolean,
            tools: List<ToolDefinition>,
        ): Flow<ChatStreamEvent> = flow {
            calls += messages to tools
            round++
            emit(ChatStreamEvent.Started)
            if (round == 1) {
                emit(ChatStreamEvent.TextDelta("Generuję obraz."))
                emit(
                    ChatStreamEvent.ToolCall(
                        id = "call-1",
                        name = ImageGenerationTool.NAME,
                        arguments = """{"prompt":"kot","aspect_ratio":"16:9"}""",
                        thoughtSignature = thoughtSignature,
                    ),
                )
            } else {
                emit(ChatStreamEvent.TextDelta("Gotowe."))
            }
            emit(ChatStreamEvent.Completed)
        }
    }

    private fun fakeImageModel(costUsd: Double = 0.02) = ImageModelInfo(
        providerId = "fake-image",
        modelId = "fake-image-model",
        displayName = "Fake Image Model",
        supportsReferenceImages = true,
        aspectRatios = listOf("1:1", "16:9"),
        resolutions = listOf("1K", "2K"),
        qualities = listOf("medium", "high"),
        costs = mapOf("medium" to costUsd, "high" to costUsd),
    )

    private suspend fun configureFakeImageTool(application: Application) {
        val settings = (application as PromptlyApplication).container.settingsRepository
        settings.setDefaultImageModelEnabled(true)
        settings.setDefaultImageModel(
            ModelSelection(
                providerId = "fake-image",
                modelId = "fake-image-model",
                accountId = null,
            ),
        )
        settings.setChatImageToolsEnabled(true)
    }

    private suspend fun clearFakeImageTool(application: Application) {
        val settings = (application as PromptlyApplication).container.settingsRepository
        settings.setDefaultImageModelEnabled(false)
        settings.setDefaultImageModel(ModelSelection())
        settings.setChatImageToolsEnabled(true)
    }

    @Test
    fun toolCallGeneratesImageAndContinuesTheAnswer() = runBlocking {
        val service = ToolLoopChatService(thoughtSignature = "sig_round_1")
        val imageAdapter = FakeImageAdapter(listOf(fakeImageModel()))
        configureFakeImageTool(application)
        try {
            val viewModel = ChatViewModel(
                application,
                service,
                imageAdaptersOverride = listOf(imageAdapter),
            )
            awaitModel(viewModel)

            viewModel.onDraftChange("Narysuj kota w 16:9")
            viewModel.onSend()
            awaitIdle(viewModel)

            assertEquals(2, service.calls.size)
            val firstTools = service.calls[0].second
            assertEquals(listOf(ImageGenerationTool.NAME), firstTools.map { it.name })
            assertTrue(firstTools.single().parameters.any { it.name == "aspect_ratio" })

            val request = imageAdapter.requests.single()
            assertEquals("kot", request.prompt)
            assertEquals("16:9", request.aspectRatio)
            assertEquals("1K", request.resolution)

            val secondMessages = service.calls[1].first
            val assistantCall = secondMessages.last { it.role == DomainChatRole.ASSISTANT }
            val toolCallPart = assistantCall.parts.filterIsInstance<ContentPart.ToolCall>().single()
            assertEquals("sig_round_1", toolCallPart.thoughtSignature)
            val toolResult = secondMessages.last()
                .parts.filterIsInstance<ContentPart.ToolResult>()
                .single()
            assertTrue(toolResult.content.contains("Image generated successfully"))

            val state = viewModel.state.value
            assertFalse(state.isGenerating)
            val message = state.messages.last()
            assertEquals("Generuję obraz.\n\nGotowe.", message.text)
            val generatedName = message.attachments.single().displayName
            assertTrue(generatedName.startsWith("promptly_image_"))
            assertTrue(generatedName.endsWith(".png"))
            assertFalse(generatedName.startsWith("generated-"))
            assertEquals(1, message.attachments.size)
            assertEquals("Fake Image Model · fake-image", message.attachments.single().sourceLabel)
            assertNull(message.errorText)
            val conversationId = state.selectedConversationId!!
            val stored = (application as PromptlyApplication).container
                .conversationRepository.messages(conversationId)
            assertEquals(1, stored.last().attachments.size)
            assertEquals("Fake Image Model · fake-image", stored.last().attachments.single().sourceLabel)
            assertTrue(stored.last().text.contains("Gotowe."))
            awaitCondition {
                viewModel.state.value.history
                    .firstOrNull { it.id == conversationId }
                    ?.kind == ConversationKind.MIXED
            }
        } finally {
            clearFakeImageTool(application)
        }
    }

    @Test
    fun chatToolCanUseDynamicallyDiscoveredImageModel() = runBlocking {
        val discovered = ImageModelInfo(
            providerId = "openrouter",
            modelId = "bytedance-seed/seedream-4.5",
            displayName = "Seedream 4.5",
            description = "Discovered OpenRouter image model",
            supportsReferenceImages = true,
            aspectRatios = listOf("1:1", "16:9"),
            resolutions = listOf("1K", "2K"),
        )
        val imageAdapter = FakeImageAdapter(
            models = emptyList(),
            providerId = "openrouter",
        )
        val service = ImageToolChatService(
            """{"prompt":"kot","model":"Seedream 4.5","aspect_ratio":"16:9","resolution":"2K"}""",
        )
        configureFakeGraphics(application)
        try {
            val viewModel = ChatViewModel(
                application,
                service,
                imageAdaptersOverride = listOf(imageAdapter),
                accountsOverride = listOf(
                    fakeAccount("openrouter-account", "openrouter", "OpenRouter"),
                ),
                discoveredImageModelsOverride = mapOf("openrouter" to listOf(discovered)),
            )
            awaitModel(viewModel)

            val imageChoices = viewModel.state.value.modelChoices.filter { it.imageModel != null }
            assertEquals(1, imageChoices.size)
            assertEquals("Seedream 4.5", imageChoices.single().displayName)
            assertEquals(
                listOf("1:1", "16:9"),
                imageChoices.single().imageModel?.aspectRatios,
            )

            viewModel.onDraftChange("Narysuj kota Seedream")
            viewModel.onSend()
            awaitIdle(viewModel)

            val request = imageAdapter.requests.single()
            assertEquals("bytedance-seed/seedream-4.5", request.modelId)
            assertEquals("16:9", request.aspectRatio)
            assertEquals("2K", request.resolution)
            val tools = service.firstTools.single()
            val modelParam = tools.parameters.first { it.name == "model" }
            assertTrue(modelParam.enumValues.contains("openrouter::bytedance-seed/seedream-4.5"))
        } finally {
            clearFakeGraphics(application)
        }
    }

    @Test
    fun batchImageGenerationProducesDistinctPromptlyNames() = runBlocking {
        val service = ToolLoopChatService()
        val imageAdapter = FakeImageAdapter(
            models = listOf(fakeImageModel()),
            imageCount = 2,
        )
        configureFakeImageTool(application)
        try {
            val viewModel = ChatViewModel(
                application,
                service,
                imageAdaptersOverride = listOf(imageAdapter),
            )
            awaitModel(viewModel)

            viewModel.onDraftChange("Narysuj dwa koty")
            viewModel.onSend()
            awaitIdle(viewModel)

            val attachments = viewModel.state.value.messages.last().attachments
            assertEquals(2, attachments.size)
            assertTrue(attachments.all { it.displayName.startsWith("promptly_image_") })
            assertEquals(2, attachments.map { it.displayName }.distinct().size)
            assertTrue(attachments[0].displayName.endsWith(".png"))
            assertTrue(attachments[1].displayName.contains("_2.png"))
        } finally {
            clearFakeImageTool(application)
        }
    }

    @Test
    fun toolCallAboveCostThresholdWaitsForConfirmation() = runBlocking {
        val service = ToolLoopChatService()
        val imageAdapter = FakeImageAdapter(listOf(fakeImageModel(costUsd = 0.50)))
        configureFakeImageTool(application)
        try {
            val viewModel = ChatViewModel(
                application,
                service,
                imageAdaptersOverride = listOf(imageAdapter),
            )
            awaitModel(viewModel)

            viewModel.onDraftChange("Narysuj drogi obraz")
            viewModel.onSend()
            withTimeout(10_000) {
                while (viewModel.state.value.pendingImageToolConfirmation == null) {
                    delay(10)
                }
            }
            val pending = viewModel.state.value.pendingImageToolConfirmation!!
            assertEquals("kot", pending.prompt)
            assertTrue(pending.modelLabel.contains("Fake Image Model"))
            assertTrue(pending.modelLabel.contains("fake-image"))
            assertTrue(imageAdapter.requests.isEmpty())

            viewModel.onConfirmImageTool()
            awaitIdle(viewModel)

            assertEquals(1, imageAdapter.requests.size)
            assertNull(viewModel.state.value.pendingImageToolConfirmation)
            assertEquals(1, viewModel.state.value.messages.last().attachments.size)
        } finally {
            clearFakeImageTool(application)
        }
    }

    @Test
    fun toolCallCancellationSkipsImageGeneration() = runBlocking {
        val service = ToolLoopChatService()
        val imageAdapter = FakeImageAdapter(listOf(fakeImageModel(costUsd = 0.50)))
        configureFakeImageTool(application)
        try {
            val viewModel = ChatViewModel(
                application,
                service,
                imageAdaptersOverride = listOf(imageAdapter),
            )
            awaitModel(viewModel)

            viewModel.onDraftChange("Narysuj drogi obraz")
            viewModel.onSend()
            withTimeout(10_000) {
                while (viewModel.state.value.pendingImageToolConfirmation == null) {
                    delay(10)
                }
            }
            viewModel.onCancelImageTool()
            awaitIdle(viewModel)

            assertTrue(imageAdapter.requests.isEmpty())
            val result = service.calls[1].first.last()
                .parts.filterIsInstance<ContentPart.ToolResult>()
                .single()
            assertTrue(result.content.contains("cancelled"))
            assertTrue(viewModel.state.value.messages.last().attachments.isEmpty())
        } finally {
            clearFakeImageTool(application)
        }
    }

    @Test
    fun imageToolIsNotOfferedWhenSettingIsDisabled() = runBlocking {
        val service = CapturingChatService("OK")
        val imageAdapter = FakeImageAdapter(listOf(fakeImageModel()))
        configureFakeImageTool(application)
        (application as PromptlyApplication).container.settingsRepository
            .setChatImageToolsEnabled(false)
        try {
            val viewModel = ChatViewModel(
                application,
                service,
                imageAdaptersOverride = listOf(imageAdapter),
            )
            awaitModel(viewModel)

            viewModel.onDraftChange("Hello")
            viewModel.onSend()
            awaitIdle(viewModel)

            assertTrue(service.lastTools.isEmpty())
            assertTrue(imageAdapter.requests.isEmpty())
        } finally {
            clearFakeImageTool(application)
        }
    }

    @Test
    fun chatToolUsesDedicatedChatGraphicsModelWhenEnabled() = runBlocking {
        val defaultAdapter = FakeImageAdapter(listOf(fakeImageModel()))
        val chatModel = fakeImageModel().copy(
            providerId = "fake-two",
            modelId = "second-image-model",
            displayName = "Second Image Model",
        )
        val chatAdapter = FakeImageAdapter(
            models = listOf(chatModel),
            providerId = "fake-two",
        )
        val service = ImageToolChatService("""{"prompt":"kot"}""")
        configureFakeGraphics(application)
        try {
            val settings = (application as PromptlyApplication).container.settingsRepository
            settings.setDefaultImageModelEnabled(true)
            settings.setDefaultImageModel(
                ModelSelection("fake-image", "fake-image-model", "fake-account"),
            )
            settings.setActiveImageModel(
                ModelSelection("fake-image", "fake-image-model", "fake-account"),
            )
            settings.setChatImageModelEnabled(true)
            settings.setChatImageModel(
                ModelSelection("fake-two", "second-image-model", "two-account"),
            )
            val viewModel = ChatViewModel(
                application,
                service,
                imageAdaptersOverride = listOf(defaultAdapter, chatAdapter),
                accountsOverride = listOf(
                    fakeAccount(),
                    fakeAccount("two-account", "fake-two", "Second Provider"),
                ),
            )
            awaitModel(viewModel)
            awaitActiveImageModel(viewModel)
            viewModel.onDraftChange("Narysuj kota")
            viewModel.onSend()
            awaitIdle(viewModel)

            assertTrue(defaultAdapter.requests.isEmpty())
            assertEquals(1, chatAdapter.requests.size)
            assertEquals("kot", chatAdapter.requests.single().prompt)
            val modelParam = service.firstTools.single().parameters.first { it.name == "model" }
            assertTrue("fake-two::second-image-model" in modelParam.enumValues)
            assertTrue("fake-image::fake-image-model" in modelParam.enumValues)
        } finally {
            val settings = (application as PromptlyApplication).container.settingsRepository
            settings.setChatImageModelEnabled(false)
            settings.setChatImageModel(ModelSelection())
            settings.setDefaultImageModelEnabled(false)
            settings.setDefaultImageModel(ModelSelection())
            clearFakeGraphics(application)
        }
    }

    @Test
    fun chatToolUsesRequestedGraphicsModelOneOff() = runBlocking {
        val defaultAdapter = FakeImageAdapter(listOf(fakeImageModel()))
        val otherModel = fakeImageModel().copy(
            providerId = "fake-two",
            modelId = "second-image-model",
            displayName = "Second Image Model",
        )
        val otherAdapter = FakeImageAdapter(
            models = listOf(otherModel),
            providerId = "fake-two",
        )
        val service = ImageToolChatService(
            """{"prompt":"kot","model":"fake-two::second-image-model"}""",
        )
        configureFakeGraphics(application)
        try {
            val settings = (application as PromptlyApplication).container.settingsRepository
            settings.setDefaultImageModelEnabled(true)
            settings.setDefaultImageModel(
                ModelSelection("fake-image", "fake-image-model", "fake-account"),
            )
            settings.setActiveImageModel(
                ModelSelection("fake-image", "fake-image-model", "fake-account"),
            )
            val viewModel = ChatViewModel(
                application,
                service,
                imageAdaptersOverride = listOf(defaultAdapter, otherAdapter),
                accountsOverride = listOf(
                    fakeAccount(),
                    fakeAccount("two-account", "fake-two", "Second Provider"),
                ),
            )
            awaitModel(viewModel)
            viewModel.onDraftChange("Narysuj kota drugim modelem")
            viewModel.onSend()
            awaitIdle(viewModel)

            assertTrue(defaultAdapter.requests.isEmpty())
            assertEquals(1, otherAdapter.requests.size)
            val result = service.calls[1].last()
                .parts.filterIsInstance<ContentPart.ToolResult>()
                .single()
            assertTrue(result.content.contains("Second Image Model"))
        } finally {
            clearFakeGraphics(application)
        }
    }

    @Test
    fun chatToolRejectsUnknownRequestedGraphicsModel() = runBlocking {
        val adapter = FakeImageAdapter(listOf(fakeImageModel()))
        val service = ImageToolChatService(
            """{"prompt":"kot","model":"unknown::model"}""",
        )
        configureFakeGraphics(application)
        try {
            val viewModel = ChatViewModel(
                application,
                service,
                imageAdaptersOverride = listOf(adapter),
                accountsOverride = listOf(fakeAccount()),
            )
            awaitModel(viewModel)
            viewModel.onDraftChange("Narysuj kota nieznanym modelem")
            viewModel.onSend()
            awaitIdle(viewModel)

            assertTrue(adapter.requests.isEmpty())
            val result = service.calls[1].last()
                .parts.filterIsInstance<ContentPart.ToolResult>()
                .single()
            assertTrue(result.isError)
            assertTrue(result.content.contains("not available"))
        } finally {
            clearFakeGraphics(application)
        }
    }

    @Test
    fun graphicsIntentRouterUsesDedicatedRouterModelWhenEnabled() = runBlocking {
        val adapter = FakeImageAdapter(listOf(fakeImageModel()))
        val router = RouterChatService("""{"action":"edit"}""")
        configureFakeGraphics(application)
        try {
            val settings = (application as PromptlyApplication).container.settingsRepository
            val overrideSelection = ModelSelection(
                providerId = "other-provider",
                modelId = "router-model",
                accountId = "router-account",
            )
            settings.setImageRouterModelEnabled(true)
            settings.setImageRouterModel(overrideSelection)
            settings.setImageIntentLlmRouterEnabled(true)
            val viewModel = ChatViewModel(
                application,
                router,
                imageAdaptersOverride = listOf(adapter),
                accountsOverride = listOf(fakeAccount()),
            )
            awaitModel(viewModel)
            awaitActiveImageModel(viewModel)
            viewModel.onNewGraphicsChat()
            viewModel.onImageDraftChange("Zielony słoń na deskorolce")
            viewModel.onGenerateImage()
            awaitIdle(viewModel)
            awaitCondition { viewModel.state.value.imageIntentLlmEnabled }

            viewModel.onImageDraftChange("zmień kolor na czerwony")
            viewModel.onGenerateImage()
            awaitCondition {
                adapter.requests.size == 2 &&
                    !viewModel.state.value.isGeneratingImage &&
                    !viewModel.state.value.isAnalyzingImageIntent
            }

            assertEquals(1, router.selections.size)
            assertEquals(overrideSelection, router.selections.single())
        } finally {
            val settings = (application as PromptlyApplication).container.settingsRepository
            settings.setImageRouterModelEnabled(false)
            settings.setImageRouterModel(ModelSelection())
            settings.setImageIntentLlmRouterEnabled(false)
            clearFakeGraphics(application)
        }
    }

    private suspend fun seedChatWithGeneratedImages(application: Application): String {
        val repository = (application as PromptlyApplication).container.conversationRepository
        val conversationId = repository.createConversation(
            title = "Rozmowa z obrazami",
            providerId = "test",
            accountId = null,
            modelId = "test-model",
        )
        repository.markChatTurn(conversationId)
        repository.appendMessage(
            conversationId = conversationId,
            role = StoredMessageRole.USER,
            text = "Pierwsza scena",
            status = StoredMessageStatus.COMPLETE,
        )
        val firstAssistant = repository.appendMessage(
            conversationId = conversationId,
            role = StoredMessageRole.ASSISTANT,
            text = "",
            status = StoredMessageStatus.STREAMING,
        )
        repository.completeMessageWithAttachments(
            conversationId = conversationId,
            messageId = firstAssistant.id,
            attachments = listOf(
                StoredAttachmentInput(
                    id = "seed-image-1",
                    kind = AttachmentKind.IMAGE,
                    displayName = "generated-1.png",
                    mimeType = "image/png",
                    sizeBytes = 2,
                    imageBytes = byteArrayOf(1, 2),
                    sourceLabel = "Nano Banana 3 · Google Gemini",
                ),
            ),
        )
        repository.appendMessage(
            conversationId = conversationId,
            role = StoredMessageRole.USER,
            text = "Druga scena",
            status = StoredMessageStatus.COMPLETE,
        )
        val secondAssistant = repository.appendMessage(
            conversationId = conversationId,
            role = StoredMessageRole.ASSISTANT,
            text = "",
            status = StoredMessageStatus.STREAMING,
        )
        repository.completeMessageWithAttachments(
            conversationId = conversationId,
            messageId = secondAssistant.id,
            attachments = listOf(
                StoredAttachmentInput(
                    id = "seed-image-2",
                    kind = AttachmentKind.IMAGE,
                    displayName = "generated-2.png",
                    mimeType = "image/png",
                    sizeBytes = 2,
                    imageBytes = byteArrayOf(3, 4),
                    sourceLabel = "FLUX.2 Pro · OpenRouter",
                ),
            ),
        )
        return conversationId
    }

    private fun nanoBananaModel(providerId: String, modelId: String) =
        fakeImageModel().copy(
            providerId = providerId,
            modelId = modelId,
            displayName = "Nano Banana 2.1",
        )

    @Test
    fun chatToolWithoutProviderPrefersNativeProviderForDuplicateModelName() = runBlocking {
        val geminiAdapter = FakeImageAdapter(
            models = listOf(nanoBananaModel("gemini", "gemini-nano-banana-2.1")),
            providerId = "gemini",
        )
        val openRouterAdapter = FakeImageAdapter(
            models = listOf(nanoBananaModel("openrouter", "google/gemini-nano-banana-2.1")),
            providerId = "openrouter",
        )
        val openCodeAdapter = FakeImageAdapter(
            models = listOf(nanoBananaModel("opencode", "gemini-nano-banana-2.1")),
            providerId = "opencode",
        )
        val service = ImageToolChatService("""{"prompt":"kot","model":"Nano Banana 2.1"}""")
        configureFakeGraphics(application)
        try {
            val viewModel = ChatViewModel(
                application,
                service,
                imageAdaptersOverride = listOf(geminiAdapter, openRouterAdapter, openCodeAdapter),
                accountsOverride = listOf(
                    fakeAccount("gemini-account", "gemini", "Google Gemini"),
                    fakeAccount("openrouter-account", "openrouter", "OpenRouter"),
                    fakeAccount("opencode-account", "opencode", "OpenCode"),
                ),
            )
            awaitModel(viewModel)
            viewModel.onDraftChange("Narysuj kota Nano Banana 2.1")
            viewModel.onSend()
            awaitIdle(viewModel)

            assertEquals(1, geminiAdapter.requests.size)
            assertTrue(openRouterAdapter.requests.isEmpty())
            assertTrue(openCodeAdapter.requests.isEmpty())
        } finally {
            clearFakeGraphics(application)
        }
    }

    @Test
    fun chatToolProviderPreferenceAndExplicitProviderSelection() = runBlocking {
        val geminiAdapter = FakeImageAdapter(
            models = listOf(nanoBananaModel("gemini", "gemini-nano-banana-2.1")),
            providerId = "gemini",
        )
        val openRouterAdapter = FakeImageAdapter(
            models = listOf(nanoBananaModel("openrouter", "google/gemini-nano-banana-2.1")),
            providerId = "openrouter",
        )
        val openCodeAdapter = FakeImageAdapter(
            models = listOf(nanoBananaModel("opencode", "gemini-nano-banana-2.1")),
            providerId = "opencode",
        )
        configureFakeGraphics(application)
        try {
            val withoutNativeService =
                ImageToolChatService("""{"prompt":"kot","model":"Nano Banana 2.1"}""")
            val withoutNative = ChatViewModel(
                application,
                withoutNativeService,
                imageAdaptersOverride = listOf(openRouterAdapter, openCodeAdapter),
                accountsOverride = listOf(
                    fakeAccount("openrouter-account", "openrouter", "OpenRouter"),
                    fakeAccount("opencode-account", "opencode", "OpenCode"),
                ),
            )
            awaitModel(withoutNative)
            withoutNative.onDraftChange("Narysuj kota")
            withoutNative.onSend()
            awaitIdle(withoutNative)
            assertEquals(1, openRouterAdapter.requests.size)
            assertTrue(openCodeAdapter.requests.isEmpty())

            val explicitGemini = FakeImageAdapter(
                models = listOf(nanoBananaModel("gemini", "gemini-nano-banana-2.1")),
                providerId = "gemini",
            )
            val explicitOpenRouter = FakeImageAdapter(
                models = listOf(nanoBananaModel("openrouter", "google/gemini-nano-banana-2.1")),
                providerId = "openrouter",
            )
            val explicitOpenCode = FakeImageAdapter(
                models = listOf(nanoBananaModel("opencode", "gemini-nano-banana-2.1")),
                providerId = "opencode",
            )
            val explicitService = ImageToolChatService(
                """{"prompt":"kot","model":"openrouter::google/gemini-nano-banana-2.1"}""",
            )
            val explicit = ChatViewModel(
                application,
                explicitService,
                imageAdaptersOverride = listOf(explicitGemini, explicitOpenRouter, explicitOpenCode),
                accountsOverride = listOf(
                    fakeAccount("gemini-account", "gemini", "Google Gemini"),
                    fakeAccount("openrouter-account", "openrouter", "OpenRouter"),
                    fakeAccount("opencode-account", "opencode", "OpenCode"),
                ),
            )
            awaitModel(explicit)
            explicit.onDraftChange("Narysuj kota przez OpenRouter")
            explicit.onSend()
            awaitIdle(explicit)
            assertEquals(1, explicitOpenRouter.requests.size)
            assertTrue(explicitGemini.requests.isEmpty())
            assertTrue(explicitOpenCode.requests.isEmpty())
        } finally {
            clearFakeGraphics(application)
        }
    }

    @Test
    fun chatToolPassesConversationReferenceImageByOrdinal() = runBlocking {
        val adapter = FakeImageAdapter(listOf(fakeImageModel()))
        val service = ImageToolChatService(
            """{"prompt":"Zmień tło na plażę","reference":"drugi"}""",
        )
        configureFakeGraphics(application)
        try {
            val conversationId = seedChatWithGeneratedImages(application)
            val viewModel = ChatViewModel(
                application,
                service,
                imageAdaptersOverride = listOf(adapter),
                accountsOverride = listOf(fakeAccount()),
            )
            awaitModel(viewModel)
            awaitCondition {
                viewModel.state.value.history.any { it.id == conversationId }
            }
            viewModel.onSelectConversation(conversationId)
            awaitCondition {
                viewModel.state.value.selectedConversationId == conversationId &&
                    viewModel.state.value.messages.size >= 4
            }

            viewModel.onDraftChange("Weź drugi obraz i zmień tło")
            viewModel.onSend()
            awaitIdle(viewModel)

            val request = adapter.requests.single()
            assertArrayEquals(byteArrayOf(3, 4), request.referenceImages.single().bytes)
            val referenceParam = service.firstTools.single().parameters
                .first { it.name == "reference" }
            assertTrue(referenceParam.description.contains("image:1"))
            assertTrue(referenceParam.description.contains("FLUX.2 Pro · OpenRouter"))
            val toolResult = service.calls[1].last()
                .parts.filterIsInstance<ContentPart.ToolResult>()
                .single()
            assertTrue(toolResult.content.contains("Reference images used: image:2"))
        } finally {
            clearFakeGraphics(application)
        }
    }

    @Test
    fun chatToolResolvesReferenceBySourceModelLabel() = runBlocking {
        val adapter = FakeImageAdapter(listOf(fakeImageModel()))
        val service = ImageToolChatService(
            """{"prompt":"Dodaj śnieg","reference":"FLUX"}""",
        )
        configureFakeGraphics(application)
        try {
            val conversationId = seedChatWithGeneratedImages(application)
            val viewModel = ChatViewModel(
                application,
                service,
                imageAdaptersOverride = listOf(adapter),
                accountsOverride = listOf(fakeAccount()),
            )
            awaitModel(viewModel)
            awaitCondition {
                viewModel.state.value.history.any { it.id == conversationId }
            }
            viewModel.onSelectConversation(conversationId)
            awaitCondition {
                viewModel.state.value.selectedConversationId == conversationId &&
                    viewModel.state.value.messages.size >= 4
            }

            viewModel.onDraftChange("Weź obraz wygenerowany przez FLUX")
            viewModel.onSend()
            awaitIdle(viewModel)

            val request = adapter.requests.single()
            assertArrayEquals(byteArrayOf(3, 4), request.referenceImages.single().bytes)
        } finally {
            clearFakeGraphics(application)
        }
    }

    @Test
    fun chatToolEditPromptWithoutReferenceFallsBackToLatestImage() = runBlocking {
        val adapter = FakeImageAdapter(listOf(fakeImageModel()))
        val service = ImageToolChatService(
            """{"prompt":"Zmien tlo na plaze"}""",
        )
        configureFakeGraphics(application)
        try {
            val conversationId = seedChatWithGeneratedImages(application)
            val viewModel = ChatViewModel(
                application,
                service,
                imageAdaptersOverride = listOf(adapter),
                accountsOverride = listOf(fakeAccount()),
            )
            awaitModel(viewModel)
            awaitCondition {
                viewModel.state.value.history.any { it.id == conversationId }
            }
            viewModel.onSelectConversation(conversationId)
            awaitCondition {
                viewModel.state.value.selectedConversationId == conversationId &&
                    viewModel.state.value.messages.size >= 4
            }

            viewModel.onDraftChange("Zmien tło na plażę")
            viewModel.onSend()
            awaitIdle(viewModel)

            val request = adapter.requests.single()
            assertArrayEquals(byteArrayOf(3, 4), request.referenceImages.single().bytes)
        } finally {
            clearFakeGraphics(application)
        }
    }

    @Test
    fun chatToolRejectsMissingConversationReference() = runBlocking {
        val adapter = FakeImageAdapter(listOf(fakeImageModel()))
        val service = ImageToolChatService(
            """{"prompt":"Edytuj","reference":"image:99"}""",
        )
        configureFakeGraphics(application)
        try {
            val conversationId = seedChatWithGeneratedImages(application)
            val viewModel = ChatViewModel(
                application,
                service,
                imageAdaptersOverride = listOf(adapter),
                accountsOverride = listOf(fakeAccount()),
            )
            awaitModel(viewModel)
            awaitCondition {
                viewModel.state.value.history.any { it.id == conversationId }
            }
            viewModel.onSelectConversation(conversationId)
            awaitCondition {
                viewModel.state.value.selectedConversationId == conversationId &&
                    viewModel.state.value.messages.size >= 4
            }

            viewModel.onDraftChange("Edytuj dziewiąty obraz")
            viewModel.onSend()
            awaitIdle(viewModel)

            assertTrue(adapter.requests.isEmpty())
            val toolResult = service.calls[1].last()
                .parts.filterIsInstance<ContentPart.ToolResult>()
                .single()
            assertTrue(toolResult.isError)
            assertTrue(toolResult.content.contains("not found"))
            assertTrue(toolResult.content.contains("image:1"))
        } finally {
            clearFakeGraphics(application)
        }
    }

    @Test
    fun graphicsFollowUpEditAutomaticallyUsesLastGeneratedImage() = runBlocking {
        val adapter = FakeImageAdapter(listOf(fakeImageModel()))
        val service = CapturingChatService("OK")
        configureFakeGraphics(application)
        try {
            val viewModel = ChatViewModel(
                application,
                service,
                imageAdaptersOverride = listOf(adapter),
                accountsOverride = listOf(fakeAccount()),
            )
            awaitModel(viewModel)
            awaitActiveImageModel(viewModel)
            viewModel.onNewGraphicsChat()

            viewModel.onImageDraftChange("Zielony słoń na deskorolce")
            viewModel.onGenerateImage()
            awaitIdle(viewModel)
            assertEquals(1, adapter.requests.size)
            assertTrue(adapter.requests[0].referenceImages.isEmpty())

            viewModel.onImageDraftChange("zmień hulajnogę na rower")
            assertEquals(ImagePromptIntent.EDIT, viewModel.state.value.imageIntentPreview)
            viewModel.onGenerateImage()
            awaitIdle(viewModel)

            assertEquals(2, adapter.requests.size)
            assertEquals(1, adapter.requests[1].referenceImages.size)
            assertArrayEquals(
                byteArrayOf(1, 2, 3),
                adapter.requests[1].referenceImages.single().bytes,
            )
            assertEquals(1, viewModel.state.value.messages.last().attachments.size)
        } finally {
            clearFakeGraphics(application)
        }
    }

    @Test
    fun graphicsNewImagePromptDoesNotUseReference() = runBlocking {
        val adapter = FakeImageAdapter(listOf(fakeImageModel()))
        configureFakeGraphics(application)
        try {
            val viewModel = ChatViewModel(
                application,
                CapturingChatService("OK"),
                imageAdaptersOverride = listOf(adapter),
                accountsOverride = listOf(fakeAccount()),
            )
            awaitModel(viewModel)
            awaitActiveImageModel(viewModel)
            viewModel.onNewGraphicsChat()

            viewModel.onImageDraftChange("Zielony słoń na deskorolce")
            viewModel.onGenerateImage()
            awaitIdle(viewModel)

            viewModel.onImageDraftChange("wygeneruj nowy obraz psa na łące")
            assertEquals(ImagePromptIntent.NEW, viewModel.state.value.imageIntentPreview)
            viewModel.onGenerateImage()
            awaitIdle(viewModel)

            assertEquals(2, adapter.requests.size)
            assertTrue(adapter.requests[1].referenceImages.isEmpty())
        } finally {
            clearFakeGraphics(application)
        }
    }

    @Test
    fun graphicsAmbiguousPromptWaitsForEditOrNewChoice() = runBlocking {
        val adapter = FakeImageAdapter(listOf(fakeImageModel()))
        configureFakeGraphics(application)
        try {
            val viewModel = ChatViewModel(
                application,
                CapturingChatService("OK"),
                imageAdaptersOverride = listOf(adapter),
                accountsOverride = listOf(fakeAccount()),
            )
            awaitModel(viewModel)
            awaitActiveImageModel(viewModel)
            viewModel.onNewGraphicsChat()

            viewModel.onImageDraftChange("Zielony słoń na deskorolce")
            viewModel.onGenerateImage()
            awaitIdle(viewModel)

            viewModel.onImageDraftChange("a teraz pies na łące")
            assertEquals(ImagePromptIntent.AMBIGUOUS, viewModel.state.value.imageIntentPreview)
            viewModel.onGenerateImage()
            assertTrue(viewModel.state.value.imageIntentNeedsChoice)
            assertEquals("a teraz pies na łące", viewModel.state.value.imageDraft)
            assertEquals(1, adapter.requests.size)
            assertTrue(viewModel.state.value.imageError != null)

            viewModel.onChooseEditImageIntent()
            viewModel.onGenerateImage()
            awaitIdle(viewModel)
            assertEquals(2, adapter.requests.size)
            assertEquals(1, adapter.requests[1].referenceImages.size)
        } finally {
            clearFakeGraphics(application)
        }
    }

    @Test
    fun graphicsLlmRouterChoosesReferencedImage() = runBlocking {
        val adapter = FakeImageAdapter(
            models = listOf(fakeImageModel()),
            bytesForRequest = { request ->
                if (request.prompt.contains("pizza", ignoreCase = true)) {
                    byteArrayOf(10)
                } else {
                    byteArrayOf(20)
                }
            },
        )
        val router = RouterChatService(
            arguments = """{"action":"edit","reference":"image:1"}""",
        )
        configureFakeGraphics(application)
        try {
            val viewModel = ChatViewModel(
                application,
                router,
                imageAdaptersOverride = listOf(adapter),
                accountsOverride = listOf(fakeAccount()),
            )
            awaitModel(viewModel)
            awaitActiveImageModel(viewModel)
            viewModel.onNewGraphicsChat()

            viewModel.onImageDraftChange("pizza")
            viewModel.onGenerateImage()
            awaitIdle(viewModel)
            viewModel.onImageDraftChange("wygeneruj nowy obraz burgera")
            viewModel.onGenerateImage()
            awaitIdle(viewModel)
            assertEquals(2, adapter.requests.size)

            val settings = (application as PromptlyApplication).container.settingsRepository
            settings.setImageIntentLlmRouterEnabled(true)
            awaitCondition { viewModel.state.value.imageIntentLlmEnabled }

            viewModel.onImageDraftChange("zmień kolor na czerwony")
            viewModel.onGenerateImage()
            awaitCondition {
                adapter.requests.size == 3 &&
                    !viewModel.state.value.isGeneratingImage &&
                    !viewModel.state.value.isAnalyzingImageIntent
            }

            assertEquals(1, router.calls.size)
            assertEquals(
                ImageIntentRouter.TOOL_NAME,
                router.calls.single().second.single().name,
            )
            val sent = adapter.requests[2]
            assertEquals("zmień kolor na czerwony", sent.prompt)
            assertEquals(1, sent.referenceImages.size)
            assertArrayEquals(byteArrayOf(10), sent.referenceImages.single().bytes)
        } finally {
            clearFakeGraphics(application)
        }
    }

    @Test
    fun graphicsLlmRouterFailureFallsBackToLocalRules() = runBlocking {
        val adapter = FakeImageAdapter(listOf(fakeImageModel()))
        val router = RouterChatService(fail = true)
        configureFakeGraphics(application)
        try {
            val viewModel = ChatViewModel(
                application,
                router,
                imageAdaptersOverride = listOf(adapter),
                accountsOverride = listOf(fakeAccount()),
            )
            awaitModel(viewModel)
            awaitActiveImageModel(viewModel)
            viewModel.onNewGraphicsChat()

            viewModel.onImageDraftChange("Zielony słoń na deskorolce")
            viewModel.onGenerateImage()
            awaitIdle(viewModel)

            val settings = (application as PromptlyApplication).container.settingsRepository
            settings.setImageIntentLlmRouterEnabled(true)
            awaitCondition { viewModel.state.value.imageIntentLlmEnabled }

            viewModel.onImageDraftChange("zmień tło na plażę")
            viewModel.onGenerateImage()
            awaitCondition {
                adapter.requests.size == 2 &&
                    !viewModel.state.value.isGeneratingImage &&
                    !viewModel.state.value.isAnalyzingImageIntent
            }

            assertEquals(1, router.calls.size)
            assertEquals(1, adapter.requests[1].referenceImages.size)
            assertNull(viewModel.state.value.imageError)
        } finally {
            clearFakeGraphics(application)
        }
    }

    @Test
    fun graphicsExplicitEditReferenceOverridesIntentRouting() = runBlocking {
        val adapter = FakeImageAdapter(listOf(fakeImageModel()))
        val router = RouterChatService("""{"action":"new"}""")
        configureFakeGraphics(application)
        try {
            val viewModel = ChatViewModel(
                application,
                router,
                imageAdaptersOverride = listOf(adapter),
                accountsOverride = listOf(fakeAccount()),
            )
            awaitModel(viewModel)
            awaitActiveImageModel(viewModel)
            viewModel.onNewGraphicsChat()

            viewModel.onImageDraftChange("Zielony słoń na deskorolce")
            viewModel.onGenerateImage()
            awaitIdle(viewModel)
            val firstImage = viewModel.state.value.messages.last().attachments.single()

            val settings = (application as PromptlyApplication).container.settingsRepository
            settings.setImageIntentLlmRouterEnabled(true)
            awaitCondition { viewModel.state.value.imageIntentLlmEnabled }

            viewModel.onUseImageAsReference(firstImage)
            viewModel.onImageDraftChange("wygeneruj nowy obraz psa")
            viewModel.onGenerateImage()
            awaitIdle(viewModel)

            assertTrue(router.calls.isEmpty())
            assertEquals(2, adapter.requests.size)
            assertEquals(1, adapter.requests[1].referenceImages.size)
        } finally {
            clearFakeGraphics(application)
        }
    }

    @Test
    fun imageSettingsAreRememberedPerConversation() = runBlocking {
        val adapter = FakeImageAdapter(listOf(fakeImageModel()))
        configureFakeGraphics(application)
        try {
            val viewModel = ChatViewModel(
                application,
                CapturingChatService("OK"),
                imageAdaptersOverride = listOf(adapter),
                accountsOverride = listOf(fakeAccount()),
            )
            awaitModel(viewModel)
            awaitActiveImageModel(viewModel)
            viewModel.onNewGraphicsChat()

            viewModel.onImageDraftChange("Zielony słoń na deskorolce")
            viewModel.onGenerateImage()
            awaitIdle(viewModel)
            val conversationId = viewModel.state.value.selectedConversationId!!
            assertEquals("1:1", adapter.requests[0].aspectRatio)
            assertEquals("1K", adapter.requests[0].resolution)
            assertEquals("medium", adapter.requests[0].quality)

            viewModel.onImageAspectChange("16:9")
            viewModel.onImageResolutionChange("2K")
            viewModel.onImageQualityChange("high")
            val changed = viewModel.state.value
            assertEquals("16:9", changed.imageAspect)
            assertEquals("2K", changed.imageResolution)
            assertEquals("high", changed.imageQuality)

            val repository = (application as PromptlyApplication).container.conversationRepository
            awaitCondition {
                val summary = viewModel.state.value.history.firstOrNull { it.id == conversationId }
                summary?.imageAspect == "16:9" &&
                    summary.imageResolution == "2K" &&
                    summary.imageQuality == "high"
            }
            val stored = repository.observeConversations().first()
                .first { it.id == conversationId }
            assertEquals("16:9", stored.imageAspect)
            assertEquals("2K", stored.imageResolution)
            assertEquals("high", stored.imageQuality)

            viewModel.onImageDraftChange("wygeneruj nowy obraz w 16:9")
            viewModel.onGenerateImage()
            awaitIdle(viewModel)
            assertEquals("16:9", adapter.requests[1].aspectRatio)
            assertEquals("2K", adapter.requests[1].resolution)
            assertEquals("high", adapter.requests[1].quality)

            viewModel.onNewGraphicsChat()
            val newChat = viewModel.state.value
            assertEquals("1:1", newChat.imageAspect)
            assertEquals("1K", newChat.imageResolution)
            assertEquals("medium", newChat.imageQuality)

            awaitCondition {
                viewModel.state.value.history.any { it.id == conversationId }
            }
            viewModel.onSelectConversation(conversationId)
            awaitCondition {
                viewModel.state.value.selectedConversationId == conversationId &&
                    viewModel.state.value.messages.isNotEmpty()
            }
            val restored = viewModel.state.value
            assertEquals("16:9", restored.imageAspect)
            assertEquals("2K", restored.imageResolution)
            assertEquals("high", restored.imageQuality)
        } finally {
            clearFakeGraphics(application)
        }
    }

    @Test
    fun textModelAfterGraphicsConversationDoesNotGetInternalImageMarker() = runBlocking {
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
        assertTrue(sent.none { it.role == DomainChatRole.ASSISTANT })
        assertTrue(
            sent.flatMap { it.parts }
                .filterIsInstance<ContentPart.Text>()
                .none { it.text.contains("[Generated image]") },
        )
        assertEquals(
            listOf("Narysuj kota", "Co dalej?"),
            sent.filter { it.role == DomainChatRole.USER }
                .map { message -> message.parts.filterIsInstance<ContentPart.Text>().single().text },
        )
    }

    @Test
    fun internalGeneratedImageMarkerIsRemovedFromAssistantReply() = runBlocking {
        val service = CapturingChatService("Gotowe.\n\n[Generated image]")
        val viewModel = ChatViewModel(application, service)
        awaitModel(viewModel)

        viewModel.onDraftChange("Opisz obraz")
        viewModel.onSend()
        awaitIdle(viewModel)

        assertEquals("Gotowe.", viewModel.state.value.messages.last().text)
        val conversationId = viewModel.state.value.selectedConversationId!!
        val stored = (application as PromptlyApplication).container
            .conversationRepository.messages(conversationId)
        assertEquals("Gotowe.", stored.last().text)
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

    private class TestDraftStore(
        val scope: CoroutineScope,
        val file: java.io.File,
        val repository: DraftRepository,
    )

    private fun createTestDraftStore(): TestDraftStore {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val file = java.io.File(
            application.cacheDir,
            "test-drafts-${System.nanoTime()}.preferences_pb",
        )
        val dataStore = PreferenceDataStoreFactory.create(scope = scope) { file }
        return TestDraftStore(scope, file, DraftRepository(application, dataStore))
    }

    private suspend fun awaitDraftRecords(
        drafts: DraftRepository,
        predicate: (List<DraftRecord>) -> Boolean,
    ): List<DraftRecord> {
        var result: List<DraftRecord> = emptyList()
        withTimeout(10_000) {
            while (true) {
                result = drafts.drafts()
                if (predicate(result)) break
                delay(10)
            }
        }
        return result
    }

    @Test
    fun createsMultipleDraftsRestoresLastDraftAndConvertsOnSend() = runBlocking {
        val container = (application as PromptlyApplication).container
        container.conversationRepository.clearAll()
        val store = createTestDraftStore()
        try {
            val first = ChatViewModel(
                application,
                chatService,
                draftRepositoryOverride = store.repository,
            )
            awaitModel(first)
            delay(100)
            val firstDraftId = first.state.value.activeDraftId!!
            first.onDraftChange("Pierwszy szkic")
            val afterFirst = awaitDraftRecords(store.repository) { list ->
                list.any { it.id == firstDraftId && it.chatText == "Pierwszy szkic" }
            }
            assertEquals(1, afterFirst.size)
            assertEquals("Pierwszy szkic", afterFirst.single().title)
            withTimeout(10_000) {
                while (first.state.value.drafts.none { it.id == firstDraftId }) delay(10)
            }

            first.onNewChat()
            val secondDraftId = first.state.value.activeDraftId!!
            assertTrue(secondDraftId != firstDraftId)
            assertEquals("", first.state.value.draft)
            assertEquals(1, store.repository.drafts().size)

            first.onDraftChange("Drugi szkic")
            val afterSecond = awaitDraftRecords(store.repository) { it.size == 2 }
            assertEquals(
                setOf(firstDraftId, secondDraftId),
                afterSecond.map { it.id }.toSet(),
            )
            withTimeout(10_000) {
                while (store.repository.lastDraftId() != secondDraftId) delay(10)
            }

            first.onSelectDraft(firstDraftId)
            withTimeout(10_000) {
                while (
                    first.state.value.activeDraftId != firstDraftId ||
                    first.state.value.draft != "Pierwszy szkic"
                ) {
                    delay(10)
                }
            }
            assertNull(first.state.value.selectedConversationId)
            withTimeout(10_000) {
                while (store.repository.lastDraftId() != firstDraftId) delay(10)
            }

            val restored = ChatViewModel(
                application,
                chatService,
                draftRepositoryOverride = store.repository,
            )
            withTimeout(10_000) {
                while (
                    restored.state.value.activeDraftId != firstDraftId ||
                    restored.state.value.draft != "Pierwszy szkic"
                ) {
                    delay(10)
                }
            }

            restored.onSelectDraft(secondDraftId)
            withTimeout(10_000) {
                while (
                    restored.state.value.activeDraftId != secondDraftId ||
                    restored.state.value.draft != "Drugi szkic"
                ) {
                    delay(10)
                }
            }
            restored.onSend()
            awaitIdle(restored)
            val remaining = awaitDraftRecords(store.repository) { list ->
                list.none { it.id == secondDraftId }
            }
            assertEquals(listOf(firstDraftId), remaining.map { it.id })
            val conversationId = restored.state.value.selectedConversationId!!
            assertTrue(conversationId in restored.state.value.history.map { it.id })
            restored.onSelectDraft(firstDraftId)
            withTimeout(10_000) {
                while (restored.state.value.activeDraftId != firstDraftId) delay(10)
            }
            restored.onDeleteDraft(firstDraftId)
            awaitDraftRecords(store.repository) { it.isEmpty() }
            val freshDraftId = restored.state.value.activeDraftId
            assertTrue(freshDraftId != null && freshDraftId != firstDraftId)
            assertEquals("", restored.state.value.draft)
        } finally {
            store.scope.cancel()
            store.file.delete()
            container.conversationRepository.clearAll()
        }
    }

    @Test
    fun restartRestoresConversationDraftAndStartsNewChatWhenComposerEmpty() = runBlocking {
        val container = (application as PromptlyApplication).container
        container.conversationRepository.clearAll()
        val store = createTestDraftStore()
        try {
            val conversationId = container.conversationRepository.createConversation(
                title = "Old chat",
                providerId = "test",
                accountId = null,
                modelId = "test-model",
            )
            val first = ChatViewModel(
                application,
                chatService,
                draftRepositoryOverride = store.repository,
            )
            awaitModel(first)
            withTimeout(10_000) {
                while (first.state.value.history.none { it.id == conversationId }) delay(10)
            }
            first.onSelectConversation(conversationId)
            withTimeout(10_000) {
                while (first.state.value.selectedConversationId != conversationId) delay(10)
            }
            withTimeout(10_000) {
                while (store.repository.lastConversationId() != conversationId) delay(10)
            }

            val emptyRestart = ChatViewModel(
                application,
                chatService,
                draftRepositoryOverride = store.repository,
            )
            awaitModel(emptyRestart)
            withTimeout(10_000) {
                while (emptyRestart.state.value.history.none { it.id == conversationId }) delay(10)
            }
            delay(150)
            assertNull(emptyRestart.state.value.selectedConversationId)
            assertEquals("", emptyRestart.state.value.draft)
            assertEquals("", emptyRestart.state.value.imageDraft)
            assertTrue(emptyRestart.state.value.messages.isEmpty())
            assertEquals(ComposerMode.CHAT, emptyRestart.state.value.mode)

            first.onDraftChange("Niedokończona wiadomość")
            withTimeout(10_000) {
                while (store.repository.chatDraft(conversationId) != "Niedokończona wiadomość") {
                    delay(10)
                }
            }
            withTimeout(10_000) {
                while (conversationId !in first.state.value.conversationDraftIds) delay(10)
            }

            val draftRestart = ChatViewModel(
                application,
                chatService,
                draftRepositoryOverride = store.repository,
            )
            awaitModel(draftRestart)
            withTimeout(10_000) {
                while (
                    draftRestart.state.value.selectedConversationId != conversationId ||
                    draftRestart.state.value.draft != "Niedokończona wiadomość"
                ) {
                    delay(10)
                }
            }

            draftRestart.onDeleteConversationDraft(conversationId)
            withTimeout(10_000) {
                while (
                    draftRestart.state.value.draft.isNotBlank() ||
                    !store.repository.chatDraft(conversationId).isNullOrBlank()
                ) {
                    delay(10)
                }
            }
            assertTrue(draftRestart.state.value.history.any { it.id == conversationId })

            val afterDeleteRestart = ChatViewModel(
                application,
                chatService,
                draftRepositoryOverride = store.repository,
            )
            awaitModel(afterDeleteRestart)
            withTimeout(10_000) {
                while (afterDeleteRestart.state.value.history.none { it.id == conversationId }) {
                    delay(10)
                }
            }
            delay(150)
            assertNull(afterDeleteRestart.state.value.selectedConversationId)
            assertEquals("", afterDeleteRestart.state.value.draft)
        } finally {
            store.scope.cancel()
            store.file.delete()
            container.conversationRepository.clearAll()
        }
    }

    @Test
    fun restartRestoresConversationWithImageDraft() = runBlocking {
        val container = (application as PromptlyApplication).container
        container.conversationRepository.clearAll()
        val store = createTestDraftStore()
        try {
            val conversationId = container.conversationRepository.createConversation(
                title = "Graphics chat",
                providerId = "test",
                accountId = null,
                modelId = "test-model",
            )
            val first = ChatViewModel(
                application,
                chatService,
                draftRepositoryOverride = store.repository,
            )
            awaitModel(first)
            withTimeout(10_000) {
                while (first.state.value.history.none { it.id == conversationId }) delay(10)
            }
            first.onSelectConversation(conversationId)
            withTimeout(10_000) {
                while (first.state.value.selectedConversationId != conversationId) delay(10)
            }
            first.onImageDraftChange("Plakat na koncert")
            withTimeout(10_000) {
                while (store.repository.imageDraft(conversationId) != "Plakat na koncert") {
                    delay(10)
                }
            }
            withTimeout(10_000) {
                while (conversationId !in first.state.value.conversationDraftIds) delay(10)
            }

            val restarted = ChatViewModel(
                application,
                chatService,
                draftRepositoryOverride = store.repository,
            )
            awaitModel(restarted)
            withTimeout(10_000) {
                while (
                    restarted.state.value.selectedConversationId != conversationId ||
                    restarted.state.value.imageDraft != "Plakat na koncert"
                ) {
                    delay(10)
                }
            }
        } finally {
            store.scope.cancel()
            store.file.delete()
            container.conversationRepository.clearAll()
        }
    }

    @Test
    fun preservesConversationDraftsWhenSwitchingAndDeletesThemIndividually() = runBlocking {
        val container = (application as PromptlyApplication).container
        container.conversationRepository.clearAll()
        val store = createTestDraftStore()
        try {
            val firstId = container.conversationRepository.createConversation(
                title = "First",
                providerId = "test",
                accountId = null,
                modelId = "test-model",
            )
            val secondId = container.conversationRepository.createConversation(
                title = "Second",
                providerId = "test",
                accountId = null,
                modelId = "test-model",
            )
            val viewModel = ChatViewModel(
                application,
                chatService,
                draftRepositoryOverride = store.repository,
            )
            awaitModel(viewModel)
            withTimeout(10_000) {
                while (viewModel.state.value.history.size < 2) delay(10)
            }

            viewModel.onSelectConversation(firstId)
            withTimeout(10_000) {
                while (viewModel.state.value.selectedConversationId != firstId) delay(10)
            }
            viewModel.onDraftChange("Szkic pierwszej")
            withTimeout(10_000) {
                while (store.repository.chatDraft(firstId) != "Szkic pierwszej") delay(10)
            }
            withTimeout(10_000) {
                while (firstId !in viewModel.state.value.conversationDraftIds) delay(10)
            }
            assertTrue(firstId in viewModel.state.value.conversationDraftIds)

            viewModel.onSelectConversation(secondId)
            withTimeout(10_000) {
                while (
                    viewModel.state.value.selectedConversationId != secondId ||
                    viewModel.state.value.draft != ""
                ) {
                    delay(10)
                }
            }
            viewModel.onDraftChange("Szkic drugiej")
            withTimeout(10_000) {
                while (store.repository.chatDraft(secondId) != "Szkic drugiej") delay(10)
            }

            viewModel.onSelectConversation(firstId)
            withTimeout(10_000) {
                while (
                    viewModel.state.value.selectedConversationId != firstId ||
                    viewModel.state.value.draft != "Szkic pierwszej"
                ) {
                    delay(10)
                }
            }
            viewModel.onDeleteConversationDraft(firstId)
            withTimeout(10_000) {
                while (
                    viewModel.state.value.draft != "" ||
                    !store.repository.chatDraft(firstId).isNullOrBlank()
                ) {
                    delay(10)
                }
            }
            assertNull(store.repository.chatDraft(firstId).takeIf { it.isNotBlank() })
            assertTrue(viewModel.state.value.history.any { it.id == firstId })
            assertEquals("Szkic drugiej", store.repository.chatDraft(secondId))
        } finally {
            store.scope.cancel()
            store.file.delete()
            container.conversationRepository.clearAll()
        }
    }

    @Test
    fun regeneratesLastResponseAndEditsLastUserMessage() = runBlocking {
        val replies = ArrayDeque(listOf("First reply", "Second reply", "Third reply"))
        var calls = 0
        val service = object : ChatService(ProviderRegistry(emptyList()), { null }) {
            override fun stream(
                selection: ModelSelection,
                model: ModelInfo,
                messages: List<ChatMessage>,
                effort: EffortLevel,
                webSearch: Boolean,
                tools: List<ToolDefinition>,
            ): Flow<ChatStreamEvent> = flow {
                calls++
                emit(ChatStreamEvent.Started)
                emit(ChatStreamEvent.TextDelta(replies.removeFirstOrNull() ?: "Extra reply"))
                emit(ChatStreamEvent.Completed)
            }
        }
        val container = (application as PromptlyApplication).container
        val viewModel = ChatViewModel(application, service)
        awaitModel(viewModel)

        viewModel.onDraftChange("Hello")
        viewModel.onSend()
        awaitIdle(viewModel)
        val conversationId = viewModel.state.value.selectedConversationId!!
        assertEquals("First reply", viewModel.state.value.messages.last().text)

        viewModel.onRegenerateLastResponse()
        awaitIdle(viewModel)
        assertEquals(2, calls)
        assertEquals(2, viewModel.state.value.messages.size)
        assertEquals("Second reply", viewModel.state.value.messages.last().text)
        val regeneratedStored = container.conversationRepository.messages(conversationId)
        assertEquals(2, regeneratedStored.size)
        assertEquals("Second reply", regeneratedStored.last().text)

        val userId = viewModel.state.value.messages.first().id
        viewModel.onEditLastUserMessage(userId, "Edited question")
        awaitIdle(viewModel)
        assertEquals(3, calls)
        assertEquals("Edited question", viewModel.state.value.messages.first().text)
        assertEquals("Third reply", viewModel.state.value.messages.last().text)
        val editedStored = container.conversationRepository.messages(conversationId)
        assertEquals(2, editedStored.size)
        assertEquals("Edited question", editedStored.first().text)
        assertEquals("Third reply", editedStored.last().text)
    }

    @Test
    fun capturesUsageAndShowsReasoningOnlyWhenEnabled() = runBlocking {
        val container = (application as PromptlyApplication).container
        val service = object : ChatService(ProviderRegistry(emptyList()), { null }) {
            override fun stream(
                selection: ModelSelection,
                model: ModelInfo,
                messages: List<ChatMessage>,
                effort: EffortLevel,
                webSearch: Boolean,
                tools: List<ToolDefinition>,
            ): Flow<ChatStreamEvent> = flow {
                emit(ChatStreamEvent.Started)
                emit(ChatStreamEvent.ReasoningDelta("Analiza kroków"))
                emit(ChatStreamEvent.TextDelta("Odpowiedź"))
                emit(ChatStreamEvent.Usage(inputTokens = 120, outputTokens = 40, costUsd = 0.0015))
                emit(ChatStreamEvent.Completed)
            }
        }
        container.settingsRepository.setShowReasoning(false)
        try {
            val viewModel = ChatViewModel(application, service)
            awaitModel(viewModel)
            assertFalse(viewModel.state.value.showReasoning)

            viewModel.onDraftChange("Question")
            viewModel.onSend()
            awaitIdle(viewModel)
            val conversationId = viewModel.state.value.selectedConversationId!!
            val firstAssistant = viewModel.state.value.messages.last()
            assertEquals("", firstAssistant.reasoning)
            val usage = firstAssistant.usage
            assertTrue(usage != null)
            assertEquals(120, usage?.inputTokens)
            assertEquals(40, usage?.outputTokens)
            assertEquals(0.0015, usage?.costUsd!!, 1e-9)
            assertTrue(usage?.elapsedMs != null && usage!!.elapsedMs!! >= 0)

            container.settingsRepository.setShowReasoning(true)
            withTimeout(10_000) {
                while (!viewModel.state.value.showReasoning) delay(10)
            }
            viewModel.onNewChat()
            viewModel.onDraftChange("Second question")
            viewModel.onSend()
            awaitIdle(viewModel)
            val previewAssistant = viewModel.state.value.messages.last()
            assertEquals("Analiza kroków", previewAssistant.reasoning)

            viewModel.onSelectConversation(conversationId)
            withTimeout(10_000) {
                while (
                    viewModel.state.value.selectedConversationId != conversationId ||
                    viewModel.state.value.messages.size < 2
                ) {
                    delay(10)
                }
            }
            val persistedAssistant = viewModel.state.value.messages.last()
            assertEquals("", persistedAssistant.reasoning)
            assertEquals(120, persistedAssistant.usage?.inputTokens)
            val stored = container.conversationRepository.messages(conversationId).last()
            assertEquals(120, stored.usage.inputTokens)
            assertEquals(40, stored.usage.outputTokens)
        } finally {
            container.settingsRepository.setShowReasoning(false)
        }
    }

    @Test
    fun exportsConversationAndSavesToWorkspace() = runBlocking {
        val container = (application as PromptlyApplication).container
        container.workspaceRepository.clear()
        try {
            val service = CapturingChatService("Export reply")
            val viewModel = ChatViewModel(application, service)
            awaitModel(viewModel)
            viewModel.onDraftChange("Export question")
            viewModel.onSend()
            awaitIdle(viewModel)
            val conversationId = viewModel.state.value.selectedConversationId!!

            viewModel.onExportConversation(conversationId, ConversationExportFormat.MARKDOWN)
            withTimeout(10_000) {
                while (viewModel.state.value.pendingExport == null) delay(10)
            }
            val markdown = viewModel.state.value.pendingExport!!
            assertTrue(markdown.fileName.endsWith(".md"))
            assertTrue(markdown.content.contains("Export question"))
            assertTrue(markdown.content.contains("Export reply"))
            viewModel.onExportConsumed()
            assertTrue(viewModel.state.value.pendingExport == null)

            viewModel.onExportConversation(conversationId, ConversationExportFormat.JSON)
            withTimeout(10_000) {
                while (viewModel.state.value.pendingExport == null) delay(10)
            }
            val json = viewModel.state.value.pendingExport!!
            assertTrue(json.fileName.endsWith(".json"))
            assertTrue(json.content.contains("\"messages\""))
            assertTrue(json.content.contains("Export question"))
            viewModel.onExportConsumed()

            viewModel.onSaveToWorkspace("notes.md", "# Notatka")
            withTimeout(10_000) {
                while (container.workspaceRepository.read("notes.md") != "# Notatka") delay(10)
            }
            withTimeout(10_000) {
                while (viewModel.state.value.workspaceNotice == null) delay(10)
            }
            assertEquals(
                application.getString(R.string.file_card_saved_workspace),
                viewModel.state.value.workspaceNotice,
            )
        } finally {
            container.workspaceRepository.clear()
        }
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
