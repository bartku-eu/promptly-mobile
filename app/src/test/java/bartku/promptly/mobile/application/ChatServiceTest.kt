package bartku.promptly.mobile.application

import bartku.promptly.mobile.core.domain.AccountIdentity
import bartku.promptly.mobile.core.domain.AuthMethod
import bartku.promptly.mobile.core.domain.Capability
import bartku.promptly.mobile.core.domain.ChatMessage
import bartku.promptly.mobile.core.domain.ChatRequest
import bartku.promptly.mobile.core.domain.ChatStreamEvent
import bartku.promptly.mobile.core.domain.ContentModality
import bartku.promptly.mobile.core.domain.ContentPart
import bartku.promptly.mobile.core.domain.DomainChatRole
import bartku.promptly.mobile.core.domain.EffortLevel
import bartku.promptly.mobile.core.domain.ModelInfo
import bartku.promptly.mobile.core.domain.ProviderAdapter
import bartku.promptly.mobile.core.domain.ProviderCredentials
import bartku.promptly.mobile.core.domain.ProviderDescriptor
import bartku.promptly.mobile.core.domain.ProviderFailure
import bartku.promptly.mobile.core.domain.ProviderRegistry
import bartku.promptly.mobile.core.domain.ProviderResult
import bartku.promptly.mobile.core.domain.Support
import bartku.promptly.mobile.data.settings.ModelSelection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatServiceTest {
    private class RecordingAdapter : ProviderAdapter {
        override val descriptor = ProviderDescriptor(
            id = "recording",
            displayName = "Recording",
            description = "Test adapter",
            authMethods = listOf(AuthMethod.API_KEY),
        )

        var lastRequest: ChatRequest? = null

        override suspend fun validate(credentials: ProviderCredentials?): ProviderResult<AccountIdentity> =
            ProviderResult.Success(AccountIdentity("recording-account", "Recording"))

        override suspend fun listModels(credentials: ProviderCredentials?): ProviderResult<List<ModelInfo>> =
            ProviderResult.Success(emptyList())

        override fun stream(
            request: ChatRequest,
            credentials: ProviderCredentials?,
        ): Flow<ChatStreamEvent> = flow {
            lastRequest = request
            emit(ChatStreamEvent.Completed)
        }
    }

    private val adapter = RecordingAdapter()
    private val registry = ProviderRegistry(listOf(adapter))
    private val credentialsProvider: suspend (String) -> ProviderCredentials? = { accountId ->
        if (accountId == "account") ProviderCredentials.ApiKey("key") else null
    }
    private val service = ChatService(registry, credentialsProvider)

    private fun model(reasoning: Support) = ModelInfo(
        providerId = "recording",
        modelId = "model-1",
        displayName = "Model 1",
        inputModalities = setOf(ContentModality.TEXT),
        capabilities = mapOf(
            Capability.STREAMING to Support.SUPPORTED,
            Capability.REASONING to reasoning,
        ),
    )

    private fun messages() = listOf(ChatMessage.text(DomainChatRole.USER, "Hello"))

    @Test
    fun passesEffortWhenModelSupportsReasoning() = runTest {
        service.stream(
            selection = ModelSelection("recording", "model-1", "account"),
            model = model(Support.SUPPORTED),
            messages = messages(),
            effort = EffortLevel.HIGH,
        ).toList()

        assertEquals(EffortLevel.HIGH, adapter.lastRequest?.effort)
    }

    @Test
    fun removesEffortWhenModelDoesNotSupportReasoning() = runTest {
        service.stream(
            selection = ModelSelection("recording", "model-1", "account"),
            model = model(Support.UNSUPPORTED),
            messages = messages(),
            effort = EffortLevel.HIGH,
        ).toList()

        assertNull(adapter.lastRequest?.effort)
    }

    @Test
    fun rejectsEffortOutsideModelAllowlist() = runTest {
        val restricted = model(Support.SUPPORTED).copy(
            effortValues = mapOf(
                EffortLevel.LOW to "low",
                EffortLevel.MEDIUM to "medium",
            ),
        )
        val events = service.stream(
            selection = ModelSelection("recording", "model-1", "account"),
            model = restricted,
            messages = messages(),
            effort = EffortLevel.HIGH,
        ).toList()

        assertEquals(
            ChatStreamEvent.Failed(ProviderFailure.UnsupportedEffort(EffortLevel.HIGH)),
            events.single(),
        )
        assertNull(adapter.lastRequest)
    }

    @Test
    fun passesProviderSpecificEffortValue() = runTest {
        val model = model(Support.SUPPORTED).copy(
            effortValues = mapOf(EffortLevel.HIGH to "high"),
        )
        service.stream(
            selection = ModelSelection("recording", "model-1", "account"),
            model = model,
            messages = messages(),
            effort = EffortLevel.HIGH,
        ).toList()

        assertEquals("high", adapter.lastRequest?.providerEffort)
    }

    @Test
    fun rejectsImagesForModelWithoutVision() = runTest {
        val imageMessages = listOf(
            ChatMessage(
                DomainChatRole.USER,
                listOf(ContentPart.Image(byteArrayOf(1, 2, 3), "image/png")),
            ),
        )
        val events = service.stream(
            selection = ModelSelection("recording", "model-1", "account"),
            model = model(Support.SUPPORTED),
            messages = imageMessages,
            effort = EffortLevel.MEDIUM,
        ).toList()

        assertEquals(
            ChatStreamEvent.Failed(
                ProviderFailure.UnsupportedCapability(Capability.VISION),
            ),
            events.single(),
        )
        assertNull(adapter.lastRequest)
    }

    @Test
    fun assistantImagesAreRemovedBeforeVisionCheckAndProviderRequest() = runTest {
        val history = listOf(
            ChatMessage(
                DomainChatRole.ASSISTANT,
                listOf(
                    ContentPart.Text("Earlier answer"),
                    ContentPart.Image(byteArrayOf(1, 2, 3), "image/png"),
                ),
            ),
            ChatMessage.text(DomainChatRole.USER, "Hello"),
        )
        val events = service.stream(
            selection = ModelSelection("recording", "model-1", "account"),
            model = model(Support.SUPPORTED),
            messages = history,
            effort = EffortLevel.MEDIUM,
        ).toList()

        assertEquals(ChatStreamEvent.Completed, events.single())
        val sent = adapter.lastRequest?.messages.orEmpty()
        val assistant = sent.first()
        assertEquals(DomainChatRole.ASSISTANT, assistant.role)
        assertEquals(listOf(ContentPart.Text("Earlier answer")), assistant.parts)
        assertTrue(
            sent.flatMap { it.parts }.none { it is ContentPart.Image },
        )
    }

    @Test
    fun passesUserImageToVisionModel() = runTest {
        val visionModel = model(Support.SUPPORTED).copy(
            capabilities = mapOf(
                Capability.STREAMING to Support.SUPPORTED,
                Capability.VISION to Support.SUPPORTED,
            ),
        )
        val messages = listOf(
            ChatMessage(
                DomainChatRole.USER,
                listOf(
                    ContentPart.Text("Describe this"),
                    ContentPart.Image(byteArrayOf(7, 8, 9), "image/png"),
                ),
            ),
        )

        val events = service.stream(
            selection = ModelSelection("recording", "model-1", "account"),
            model = visionModel,
            messages = messages,
            effort = EffortLevel.MEDIUM,
        ).toList()

        assertEquals(ChatStreamEvent.Completed, events.single())
        val sentImage = adapter.lastRequest?.messages
            ?.flatMap { it.parts }
            ?.filterIsInstance<ContentPart.Image>()
            ?.single()
        assertTrue(sentImage != null)
        assertEquals("image/png", sentImage?.mimeType)
    }

    @Test
    fun missingCredentialsProduceAuthenticationFailure() = runTest {
        val events = service.stream(
            selection = ModelSelection("recording", "model-1", "missing-account"),
            model = model(Support.SUPPORTED),
            messages = messages(),
            effort = EffortLevel.MEDIUM,
        ).toList()

        assertEquals(ChatStreamEvent.Failed(ProviderFailure.AuthInvalid), events.single())
    }

    @Test
    fun unknownProviderFailsWithoutCallingAdapter() = runTest {
        val events = service.stream(
            selection = ModelSelection("unknown", "model-1", null),
            model = model(Support.SUPPORTED),
            messages = messages(),
            effort = EffortLevel.MEDIUM,
        ).toList()

        assertTrue(events.single() is ChatStreamEvent.Failed)
        assertNull(adapter.lastRequest)
    }

    @Test
    fun emptySelectionFailsWithoutCallingAdapter() = runTest {
        val events = service.stream(
            selection = ModelSelection(),
            model = model(Support.SUPPORTED),
            messages = messages(),
            effort = EffortLevel.MEDIUM,
        ).toList()

        assertTrue(events.single() is ChatStreamEvent.Failed)
        assertNull(adapter.lastRequest)
    }
}
