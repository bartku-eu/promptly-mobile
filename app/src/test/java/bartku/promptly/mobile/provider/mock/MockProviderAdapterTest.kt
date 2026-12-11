package bartku.promptly.mobile.provider.mock

import bartku.promptly.mobile.core.domain.Capability
import bartku.promptly.mobile.core.domain.ChatMessage
import bartku.promptly.mobile.core.domain.ChatRequest
import bartku.promptly.mobile.core.domain.ChatStreamEvent
import bartku.promptly.mobile.core.domain.DomainChatRole
import bartku.promptly.mobile.core.domain.EffortLevel
import bartku.promptly.mobile.core.domain.ProviderCredentials
import bartku.promptly.mobile.core.domain.ProviderFailure
import bartku.promptly.mobile.core.domain.ProviderResult
import bartku.promptly.mobile.core.domain.Support
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MockProviderAdapterTest {
    private val adapter = MockProviderAdapter { "Hello mock world" }
    private val credentials = ProviderCredentials.ApiKey("valid-key")
    private fun request(modelId: String, effort: EffortLevel? = null) = ChatRequest(
        requestId = "r1",
        modelId = modelId,
        messages = listOf(ChatMessage.text(DomainChatRole.USER, "Hi")),
        effort = effort,
    )

    @Test
    fun validatesKeysAndMapsAuthFailures() = runTest {
        assertTrue(adapter.validate(credentials) is ProviderResult.Success)
        assertEquals(
            ProviderFailure.AuthInvalid,
            (adapter.validate(ProviderCredentials.ApiKey("invalid")) as ProviderResult.Failure).failure,
        )
        assertEquals(
            ProviderFailure.AuthExpired,
            (adapter.validate(ProviderCredentials.ApiKey("expired")) as ProviderResult.Failure).failure,
        )
        assertEquals(
            ProviderFailure.RateLimited(30),
            (adapter.validate(ProviderCredentials.ApiKey("ratelimit")) as ProviderResult.Failure).failure,
        )
        assertEquals(
            ProviderFailure.QuotaExceeded,
            (adapter.validate(ProviderCredentials.ApiKey("quota")) as ProviderResult.Failure).failure,
        )
    }

    @Test
    fun listsModelsWithCapabilities() = runTest {
        val result = adapter.listModels(credentials)
        assertTrue(result is ProviderResult.Success)
        val models = (result as ProviderResult.Success).value
        assertEquals(3, models.size)
        val vision = models.first { it.modelId == "mock-vision" }
        assertEquals(Support.SUPPORTED, vision.support(Capability.VISION))
        assertEquals(Support.UNSUPPORTED, vision.support(Capability.REASONING))
        assertEquals(Support.SUPPORTED, vision.support(Capability.STREAMING))
    }

    @Test
    fun streamsTextAndReasoningEvents() = runTest {
        val events = adapter.stream(
            request("mock-fast", EffortLevel.HIGH),
            credentials,
        ).toList()

        assertTrue(events.first() is ChatStreamEvent.Started)
        assertTrue(events.last() is ChatStreamEvent.Completed)
        assertTrue(events.any { it is ChatStreamEvent.ReasoningDelta })
        val text = events.filterIsInstance<ChatStreamEvent.TextDelta>()
            .joinToString("") { it.text }
        assertEquals("Hello mock world", text)
    }

    @Test
    fun nonStreamingModelEmitsSingleTextDelta() = runTest {
        val events = adapter.stream(request("mock-batch"), credentials).toList()
        assertEquals(1, events.filterIsInstance<ChatStreamEvent.TextDelta>().size)
        assertTrue(events.last() is ChatStreamEvent.Completed)
    }

    @Test
    fun invalidKeyFailsStream() = runTest {
        val events = adapter.stream(
            request("mock-fast"),
            ProviderCredentials.ApiKey("invalid"),
        ).toList()
        assertEquals(
            ChatStreamEvent.Failed(ProviderFailure.AuthInvalid),
            events.single(),
        )
    }

    @Test
    fun unknownModelFails() = runTest {
        val events = adapter.stream(request("missing"), credentials).toList()
        assertTrue(events.single() is ChatStreamEvent.Failed)
    }

    @Test
    fun streamErrorKeyInterruptsResponse() = runTest {
        val events = adapter.stream(
            request("mock-fast"),
            ProviderCredentials.ApiKey("stream-error"),
        ).toList()
        assertEquals(
            ChatStreamEvent.Failed(ProviderFailure.StreamInterrupted),
            events.last(),
        )
    }
}
