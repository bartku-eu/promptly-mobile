package bartku.promptly.mobile.provider.anthropic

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

class AnthropicAdapterTest {
    private lateinit var server: MockWebServer
    private lateinit var adapter: AnthropicAdapter

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        adapter = AnthropicAdapter(
            client = OkHttpClient(),
            baseUrl = server.url("/v1/"),
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private val credentials = ProviderCredentials.ApiKey("sk-ant-test")

    private fun request(
        messages: List<ChatMessage> = listOf(
            ChatMessage(DomainChatRole.USER, listOf(ContentPart.Text("Hello"))),
        ),
        effort: EffortLevel? = EffortLevel.HIGH,
        providerEffort: String? = null,
        maxOutputTokens: Long? = null,
        webSearch: Boolean = false,
    ) = ChatRequest(
        requestId = "r1",
        modelId = "claude-opus-5-5",
        messages = messages,
        effort = effort,
        providerEffort = providerEffort,
        maxOutputTokens = maxOutputTokens,
        webSearch = webSearch,
    )

    @Test
    fun validateUsesModelsEndpointWithVersionHeader() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":[]}"""))

        val result = adapter.validate(credentials)

        assertTrue(result is ProviderResult.Success)
        val recorded = server.takeRequest()
        assertEquals("/v1/models?limit=1", recorded.path)
        assertEquals("Bearer sk-ant-test", recorded.getHeader("Authorization"))
        assertEquals("2026-10-21", recorded.getHeader("anthropic-version"))
    }

    @Test
    fun validateMapsAuthenticationFailure() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(401).setBody(
                """{"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}""",
            ),
        )

        assertEquals(
            ProviderFailure.AuthInvalid,
            (adapter.validate(credentials) as ProviderResult.Failure).failure,
        )
    }

    @Test
    fun listModelsMapsCapabilitiesEffortAndLimits() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody(MODELS_JSON))

        val result = adapter.listModels(credentials)

        assertTrue(result is ProviderResult.Success)
        val models = (result as ProviderResult.Success).value
        assertEquals(3, models.size)

        val opus = models.first { it.modelId == "claude-opus-5-5" }
        assertEquals("Claude Opus 5.5", opus.displayName)
        assertEquals(200_000L, opus.contextWindow)
        assertEquals(64_000L, opus.maxOutputTokens)
        assertEquals(Support.SUPPORTED, opus.support(Capability.VISION))
        assertEquals(Support.SUPPORTED, opus.support(Capability.PDF))
        assertEquals(Support.SUPPORTED, opus.support(Capability.REASONING))
        assertEquals(
            setOf(EffortLevel.LOW, EffortLevel.MEDIUM, EffortLevel.HIGH),
            opus.supportedEfforts,
        )
        assertEquals("high", opus.effortValues?.get(EffortLevel.HIGH))

        val haiku = models.first { it.modelId == "claude-haiku-4-5" }
        assertEquals(
            setOf(EffortLevel.LOW, EffortLevel.MEDIUM),
            haiku.supportedEfforts,
        )

        val claude3 = models.first { it.modelId == "claude-3-haiku" }
        assertEquals(Support.UNSUPPORTED, claude3.support(Capability.REASONING))
        assertEquals(null, claude3.effortValues)
        assertEquals(Support.UNSUPPORTED, claude3.support(Capability.PDF))
    }

    @Test
    fun webSearchAddsServerTool() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(STREAM_BODY),
        )

        adapter.stream(request(webSearch = true), credentials).toList()

        val requestBody = server.takeRequest().body.readUtf8()
        assertTrue(requestBody.contains("web_search_20250305"))
        assertTrue(requestBody.contains("\"name\":\"web_search\""))
    }

    @Test
    fun streamParsesTextThinkingUsageAndCompletion() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(STREAM_BODY),
        )

        val events = adapter.stream(request(), credentials).toList()

        assertTrue(events.first() is ChatStreamEvent.Started)
        assertEquals(
            "Hello world",
            events.filterIsInstance<ChatStreamEvent.TextDelta>()
                .joinToString("") { it.text },
        )
        assertEquals(
            "Thinking",
            events.filterIsInstance<ChatStreamEvent.ReasoningDelta>()
                .joinToString("") { it.text },
        )
        assertEquals(
            listOf(
                ChatStreamEvent.Usage(10, null),
                ChatStreamEvent.Usage(null, 5),
            ),
            events.filterIsInstance<ChatStreamEvent.Usage>(),
        )
        assertTrue(events.last() is ChatStreamEvent.Completed)

        val recorded = server.takeRequest()
        assertEquals("/v1/messages", recorded.path)
        assertEquals("Bearer sk-ant-test", recorded.getHeader("Authorization"))
        assertEquals("2026-10-21", recorded.getHeader("anthropic-version"))
        val body = recorded.body.readUtf8()
        assertTrue(body.contains("\"model\":\"claude-opus-5-5\""))
        assertTrue(body.contains("\"max_tokens\":8192"))
        assertTrue(body.contains("\"stream\":true"))
        assertTrue(body.contains("\"output_config\":{\"effort\":\"high\"}"))
    }

    @Test
    fun systemMessageMovesToTopLevelAndUsesProviderEffort() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(STREAM_BODY),
        )

        adapter.stream(
            request(
                messages = listOf(
                    ChatMessage.text(DomainChatRole.SYSTEM, "Rules"),
                    ChatMessage.text(DomainChatRole.USER, "Hello"),
                ),
                effort = EffortLevel.LOW,
                providerEffort = "low",
            ),
            credentials,
        ).toList()

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"system\":\"Rules\""))
        assertTrue(body.contains("\"output_config\":{\"effort\":\"low\"}"))
        assertFalse(body.contains("\"role\":\"system\""))
    }

    @Test
    fun usesModelMaxOutputLimitWhenProvided() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(STREAM_BODY),
        )

        adapter.stream(
            request(maxOutputTokens = 4096),
            credentials,
        ).toList()

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"max_tokens\":4096"))
    }

    @Test
    fun streamMapsRateLimitAndContextErrors() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(429)
                .setHeader("Retry-After", "15")
                .setBody("""{"type":"error","error":{"type":"rate_limit_error","message":"Rate limited"}}"""),
        )
        assertEquals(
            ChatStreamEvent.Failed(ProviderFailure.RateLimited(15)),
            adapter.stream(request(), credentials).toList().last(),
        )

        server.enqueue(
            MockResponse().setResponseCode(400).setBody(
                """{"type":"error","error":{"type":"invalid_request_error","message":"prompt is too long"}}""",
            ),
        )
        assertEquals(
            ChatStreamEvent.Failed(ProviderFailure.ContextTooLarge),
            adapter.stream(request(), credentials).toList().last(),
        )
    }

    @Test
    fun streamErrorEventIsNormalized() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    """
event: error
data: {"type":"error","error":{"type":"overloaded_error","message":"Overloaded"}}

""".trimIndent(),
                ),
        )

        assertEquals(
            ChatStreamEvent.Failed(ProviderFailure.ServerError(529)),
            adapter.stream(request(), credentials).toList().last(),
        )
    }

    private val imageTool = ToolDefinition(
        name = "generate_image",
        description = "Generate an image",
        parameters = listOf(
            ToolParameter("prompt", "Image prompt", required = true),
        ),
    )

    @Test
    fun toolUseStreamIsParsed() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    """
event: content_block_start
data: {"type":"content_block_start","index":1,"content_block":{"type":"tool_use","id":"toolu_1","name":"generate_image","input":{}}}

event: content_block_delta
data: {"type":"content_block_delta","index":1,"delta":{"type":"input_json_delta","partial_json":"{\"prompt\":\"cat\"}"}}

event: content_block_stop
data: {"type":"content_block_stop","index":1}

event: message_delta
data: {"type":"message_delta","delta":{"stop_reason":"tool_use"},"usage":{"output_tokens":5}}

event: message_stop
data: {"type":"message_stop"}
""".trimIndent() + "\n",
                ),
        )

        val events = adapter.stream(
            request().copy(tools = listOf(imageTool)),
            credentials,
        ).toList()

        val call = events.filterIsInstance<ChatStreamEvent.ToolCall>().single()
        assertEquals("toolu_1", call.id)
        assertEquals("generate_image", call.name)
        assertEquals("""{"prompt":"cat"}""", call.arguments)
        assertTrue(events.last() is ChatStreamEvent.Completed)
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"input_schema\""))
        assertTrue(body.contains("\"generate_image\""))
    }

    @Test
    fun toolUseAndToolResultAreSerialized() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(STREAM_BODY),
        )

        adapter.stream(
            request(
                messages = listOf(
                    ChatMessage.text(DomainChatRole.USER, "Draw a cat"),
                    ChatMessage(
                        DomainChatRole.ASSISTANT,
                        listOf(
                            ContentPart.ToolCall(
                                id = "toolu_1",
                                name = "generate_image",
                                arguments = """{"prompt":"cat"}""",
                            ),
                        ),
                    ),
                    ChatMessage(
                        DomainChatRole.USER,
                        listOf(
                            ContentPart.ToolResult(
                                callId = "toolu_1",
                                name = "generate_image",
                                content = "Image generated",
                            ),
                        ),
                    ),
                ),
            ),
            credentials,
        ).toList()

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"type\":\"tool_use\""))
        assertTrue(body.contains("\"type\":\"tool_result\""))
        assertTrue(body.contains("\"tool_use_id\":\"toolu_1\""))
        assertTrue(body.contains("Image generated"))
    }

    @Test
    fun imageIsSentAsBase64Block() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(STREAM_BODY),
        )

        adapter.stream(
            request(
                messages = listOf(
                    ChatMessage(
                        DomainChatRole.USER,
                        listOf(ContentPart.Image(byteArrayOf(1, 2, 3), "image/png")),
                    ),
                ),
            ),
            credentials,
        ).toList()

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"type\":\"image\""))
        assertTrue(body.contains("\"media_type\":\"image/png\""))
        assertTrue(body.contains("\"data\":\"AQID\""))
    }

    @Test
    fun assistantImagesAreNotSentAsImageBlocks() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(STREAM_BODY),
        )

        adapter.stream(
            request(
                messages = listOf(
                    ChatMessage(
                        DomainChatRole.ASSISTANT,
                        listOf(
                            ContentPart.Text("Generated"),
                            ContentPart.Image(byteArrayOf(1, 2, 3), "image/png"),
                        ),
                    ),
                    ChatMessage.text(DomainChatRole.USER, "Continue"),
                ),
            ),
            credentials,
        ).toList()

        val body = server.takeRequest().body.readUtf8()
        assertFalse(body.contains("\"type\":\"image\""))
        assertTrue(body.contains("Generated"))
        assertTrue(body.contains("Continue"))
    }

    @Test
    fun missingKeyIsRejected() = runTest {
        val events = adapter.stream(request(), credentials = null).toList()
        assertEquals(ChatStreamEvent.Failed(ProviderFailure.AuthInvalid), events.single())
    }

    companion object {
        private const val MODELS_JSON = """
        {
          "data": [
            {
              "id": "claude-opus-5-5",
              "display_name": "Claude Opus 5.5",
              "max_input_tokens": 200000,
              "max_tokens": 64000,
              "capabilities": {
                "effort": {
                  "supported": true,
                  "low": { "supported": true },
                  "medium": { "supported": true },
                  "high": { "supported": true },
                  "xhigh": { "supported": true },
                  "max": { "supported": true }
                },
                "image_input": { "supported": true },
                "pdf_input": { "supported": true }
              }
            },
            {
              "id": "claude-haiku-4-5",
              "display_name": "Claude Haiku 4.5",
              "max_input_tokens": 200000,
              "max_tokens": 32000,
              "capabilities": {
                "effort": {
                  "supported": true,
                  "low": { "supported": true },
                  "medium": { "supported": true },
                  "high": { "supported": false }
                },
                "image_input": { "supported": true },
                "pdf_input": { "supported": true }
              }
            },
            {
              "id": "claude-3-haiku",
              "display_name": "Claude 3 Haiku",
              "max_input_tokens": 200000,
              "max_tokens": 4096,
              "capabilities": {
                "effort": { "supported": false },
                "image_input": { "supported": true },
                "pdf_input": { "supported": false }
              }
            }
          ],
          "has_more": false
        }
        """

        private const val STREAM_BODY = """
event: message_start
data: {"type":"message_start","message":{"usage":{"input_tokens":10}}}

event: content_block_delta
data: {"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"Hello"}}

event: content_block_delta
data: {"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":" world"}}

event: content_block_delta
data: {"type":"content_block_delta","index":0,"delta":{"type":"thinking_delta","thinking":"Thinking"}}

event: message_delta
data: {"type":"message_delta","delta":{"stop_reason":"end_turn"},"usage":{"output_tokens":5}}

event: message_stop
data: {"type":"message_stop"}

"""
    }
}
