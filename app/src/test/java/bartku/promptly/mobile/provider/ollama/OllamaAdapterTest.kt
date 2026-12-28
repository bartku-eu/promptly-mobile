package bartku.promptly.mobile.provider.ollama

import bartku.promptly.mobile.core.domain.Capability
import bartku.promptly.mobile.core.domain.ChatMessage
import bartku.promptly.mobile.core.domain.ChatRequest
import bartku.promptly.mobile.core.domain.ChatStreamEvent
import bartku.promptly.mobile.core.domain.ContentPart
import bartku.promptly.mobile.core.domain.DomainChatRole
import bartku.promptly.mobile.core.domain.EffortLevel
import bartku.promptly.mobile.core.domain.ProviderCredentials
import bartku.promptly.mobile.core.domain.ProviderFailure
import bartku.promptly.mobile.core.domain.ProviderResult
import bartku.promptly.mobile.core.domain.Support
import bartku.promptly.mobile.core.domain.ToolDefinition
import bartku.promptly.mobile.core.domain.ToolParameter
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class OllamaAdapterTest {
    private lateinit var server: MockWebServer
    private lateinit var adapter: OllamaAdapter

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        adapter = OllamaAdapter(
            client = OkHttpClient(),
            baseUrl = server.url("/"),
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private val credentials = ProviderCredentials.ApiKey("ollama-test-key")

    private fun request(
        modelId: String = "gemma4:31b",
        effort: EffortLevel? = EffortLevel.HIGH,
        providerEffort: String? = null,
        parts: List<ContentPart> = listOf(ContentPart.Text("Hello")),
    ) = ChatRequest(
        requestId = "r1",
        modelId = modelId,
        messages = listOf(ChatMessage(DomainChatRole.USER, parts)),
        effort = effort,
        providerEffort = providerEffort,
    )

    private val imageTool = ToolDefinition(
        name = "generate_image",
        description = "Generate an image",
        parameters = listOf(
            ToolParameter("prompt", "Image prompt", required = true),
        ),
    )

    @Test
    fun validateUsesBearerKeyAndModelsEndpoint() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody("""{"object":"list","data":[]}"""),
        )
        val result = adapter.validate(credentials)
        assertTrue(result is ProviderResult.Success)
        val recorded = server.takeRequest()
        assertEquals("/v1/models", recorded.path)
        assertEquals("Bearer ollama-test-key", recorded.getHeader("Authorization"))

        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"unauthorized"}"""))
        assertEquals(
            ProviderResult.Failure(ProviderFailure.AuthInvalid),
            adapter.validate(credentials),
        )
    }

    @Test
    fun listModelsParsesCloudCapabilitiesAndSkipsNonChatModels() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "models": [
                    {
                      "name": "gemma4:31b",
                      "model": "gemma4:31b",
                      "capabilities": ["completion", "thinking", "tools", "vision"]
                    },
                    {
                      "name": "clef-2:35b-a3b",
                      "model": "clef-2:35b-a3b",
                      "capabilities": ["decision", "vision"]
                    },
                    {
                      "name": "tiny-chat",
                      "model": "tiny-chat",
                      "capabilities": ["completion"]
                    }
                  ]
                }
                """.trimIndent(),
            ),
        )
        val result = adapter.listModels(credentials)
        assertTrue(result is ProviderResult.Success)
        val models = (result as ProviderResult.Success).value
        assertEquals(listOf("gemma4:31b", "tiny-chat"), models.map { it.modelId })
        val gemma = models.first()
        assertEquals(Support.SUPPORTED, gemma.support(Capability.VISION))
        assertEquals(Support.SUPPORTED, gemma.support(Capability.TOOLS))
        assertEquals(Support.SUPPORTED, gemma.support(Capability.REASONING))
        assertEquals(Support.SUPPORTED, gemma.support(Capability.STREAMING))
        assertEquals("high", gemma.effortValues?.get(EffortLevel.HIGH))
        val tiny = models.last()
        assertEquals(Support.UNSUPPORTED, tiny.support(Capability.VISION))
        assertEquals(Support.UNSUPPORTED, tiny.support(Capability.TOOLS))
        assertEquals(Support.UNSUPPORTED, tiny.support(Capability.REASONING))
        val recorded = server.takeRequest()
        assertEquals("/api/tags", recorded.path)
        assertEquals("Bearer ollama-test-key", recorded.getHeader("Authorization"))
    }

    @Test
    fun streamParsesTextReasoningAndUsage() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    "data: {\"choices\":[{\"delta\":{\"reasoning\":\"Thinking\"}}]}\n\n" +
                        "data: {\"choices\":[{\"delta\":{\"content\":\"Hello\"}}]}\n\n" +
                        "data: {\"choices\":[{\"delta\":{\"content\":\" world\"},\"finish_reason\":\"stop\"}],\"usage\":{\"prompt_tokens\":6,\"completion_tokens\":2}}\n\n" +
                        "data: [DONE]\n\n",
                ),
        )
        val events = adapter.stream(request(), credentials).toList()
        assertTrue(events.none { it is ChatStreamEvent.Failed })
        assertEquals(
            "Hello world",
            events.filterIsInstance<ChatStreamEvent.TextDelta>().joinToString("") { it.text },
        )
        assertEquals(
            "Thinking",
            events.filterIsInstance<ChatStreamEvent.ReasoningDelta>().single().text,
        )
        assertEquals(
            listOf(ChatStreamEvent.Usage(6, 2)),
            events.filterIsInstance<ChatStreamEvent.Usage>(),
        )
        assertTrue(events.first() is ChatStreamEvent.Started)
        assertTrue(events.last() is ChatStreamEvent.Completed)
        val recorded = server.takeRequest()
        assertEquals("/v1/chat/completions", recorded.path)
        assertEquals("Bearer ollama-test-key", recorded.getHeader("Authorization"))
        val body = recorded.body.readUtf8()
        assertTrue(body.contains("\"model\":\"gemma4:31b\""))
        assertTrue(body.contains("\"reasoning_effort\":\"high\""))
        assertTrue(body.contains("\"include_usage\":true"))
    }

    @Test
    fun toolCallsAreParsedAndSchemaIsPortable() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    "data: {\"choices\":[{\"delta\":{\"tool_calls\":[{\"index\":0,\"id\":\"call_1\",\"type\":\"function\",\"function\":{\"name\":\"generate_image\",\"arguments\":\"{\\\"prompt\\\":\\\"cat\\\"}\"}}]},\"finish_reason\":\"tool_calls\"}]}\n\n" +
                        "data: [DONE]\n\n",
                ),
        )
        val events = adapter.stream(
            request().copy(tools = listOf(imageTool)),
            credentials,
        ).toList()
        val call = events.filterIsInstance<ChatStreamEvent.ToolCall>().single()
        assertEquals("call_1", call.id)
        assertEquals("generate_image", call.name)
        assertEquals("""{"prompt":"cat"}""", call.arguments)
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"tools\""))
        assertTrue(body.contains("\"generate_image\""))
        assertFalse(body.contains("additionalProperties"))
    }

    @Test
    fun imageIsSentAsOpenAiDataUrl() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    "data: {\"choices\":[{\"delta\":{\"content\":\"ok\"},\"finish_reason\":\"stop\"}]}\n\n" +
                        "data: [DONE]\n\n",
                ),
        )
        adapter.stream(
            request(parts = listOf(ContentPart.Image(byteArrayOf(1, 2, 3), "image/png"))),
            credentials,
        ).toList()
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"image_url\""))
        assertTrue(body.contains("data:image/png;base64,AQID"))
    }

    @Test
    fun mapsRateLimitQuotaAndMissingKey() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(429)
                .setHeader("Retry-After", "9")
                .setBody("""{"error":{"message":"Rate limited"}}"""),
        )
        assertEquals(
            ChatStreamEvent.Failed(ProviderFailure.RateLimited(9)),
            adapter.stream(request(), credentials).toList().last(),
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(403)
                .setBody("""{"error":"billing limit reached"}"""),
        )
        assertEquals(
            ChatStreamEvent.Failed(ProviderFailure.QuotaExceeded),
            adapter.stream(request(), credentials).toList().last(),
        )
        assertEquals(
            ChatStreamEvent.Failed(ProviderFailure.AuthInvalid),
            adapter.stream(request(), credentials = null).toList().last(),
        )
    }

    @Test
    fun modelsWithoutCapabilitiesStillLoadWithUnknownSupport() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"models":[{"name":"legacy-model","model":"legacy-model"}]}""",
            ),
        )
        val result = adapter.listModels(credentials) as ProviderResult.Success
        val model = result.value.single()
        assertEquals("legacy-model", model.modelId)
        assertEquals(Support.SUPPORTED, model.support(Capability.STREAMING))
        assertEquals(Support.UNKNOWN, model.support(Capability.VISION))
        assertEquals(Support.UNKNOWN, model.support(Capability.TOOLS))
        assertEquals(Support.UNKNOWN, model.support(Capability.REASONING))
    }
}
