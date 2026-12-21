package bartku.promptly.mobile.provider.opencode

import bartku.promptly.mobile.core.domain.Capability
import bartku.promptly.mobile.core.domain.ChatMessage
import bartku.promptly.mobile.core.domain.ChatRequest
import bartku.promptly.mobile.core.domain.ChatStreamEvent
import bartku.promptly.mobile.core.domain.ContentPart
import bartku.promptly.mobile.core.domain.DomainChatRole
import bartku.promptly.mobile.core.domain.EffortLevel
import bartku.promptly.mobile.core.domain.ImageGenerationRequest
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

class OpenCodeAdapterTest {
    private lateinit var server: MockWebServer
    private lateinit var adapter: OpenCodeAdapter

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        adapter = OpenCodeAdapter(
            client = OkHttpClient(),
            inferenceBaseUrl = server.url("/inference/"),
            consoleBaseUrl = server.url("/console/"),
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private val credentials = ProviderCredentials.ApiKey("oc_sk_test")

    private fun request(
        modelId: String = "paid-chat",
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
    fun toolCallIsParsedAndToolDefinitionsAreSent() = runTest {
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
        assertTrue(body.contains("\"parameters\""))
        assertFalse(body.contains("additionalProperties"))
    }

    @Test
    fun retriesToolsRequestWithoutReasoningWhenProviderRejectsCombination() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(400)
                .setBody(
                    """{"error":{"message":"Function tools with reasoning_effort are not supported for gpt-6-luna in /v1/chat/completions. To use function tools, use /v1/responses or set reasoning_effort to 'none'."}}""",
                ),
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(STREAM_BODY),
        )

        val events = adapter.stream(
            request(effort = EffortLevel.HIGH).copy(tools = listOf(imageTool)),
            credentials,
        ).toList()

        assertTrue(events.none { it is ChatStreamEvent.Failed })
        assertEquals(1, events.count { it is ChatStreamEvent.Started })
        assertTrue(events.last() is ChatStreamEvent.Completed)
        val firstBody = server.takeRequest().body.readUtf8()
        val secondBody = server.takeRequest().body.readUtf8()
        assertTrue(firstBody.contains("\"reasoning_effort\":\"high\""))
        assertTrue(secondBody.contains("\"reasoning_effort\":\"none\""))
        assertTrue(secondBody.contains("\"generate_image\""))
    }

    @Test
    fun toolHistoryIsSerialized() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(STREAM_BODY),
        )

        adapter.stream(
            ChatRequest(
                requestId = "r1",
                modelId = "paid-chat",
                messages = listOf(
                    ChatMessage.text(DomainChatRole.USER, "Draw a cat"),
                    ChatMessage(
                        DomainChatRole.ASSISTANT,
                        listOf(
                            ContentPart.ToolCall(
                                id = "call_1",
                                name = "generate_image",
                                arguments = """{"prompt":"cat"}""",
                            ),
                        ),
                    ),
                    ChatMessage(
                        DomainChatRole.USER,
                        listOf(
                            ContentPart.ToolResult(
                                callId = "call_1",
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
        assertTrue(body.contains("\"tool_calls\""))
        assertTrue(body.contains("\"tool_call_id\":\"call_1\""))
        assertTrue(body.contains("\"role\":\"tool\""))
    }

    @Test
    fun generatesImageThroughOpenAiImageEndpoint() = runTest {
        val encoded = java.util.Base64.getEncoder().encodeToString(byteArrayOf(4, 5))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"data":[{"b64_json":"$encoded"}]}""",
            ),
        )

        val result = adapter.generateImage(
            request = ImageGenerationRequest(
                requestId = "image-1",
                modelId = "gpt-image-2.5-sunburst",
                prompt = "A red bicycle",
                size = "1024x1024",
                quality = "medium",
            ),
            credentials = credentials,
        )

        assertTrue(result is ProviderResult.Success)
        assertEquals(2, (result as ProviderResult.Success).value.images.single().bytes.size)
        val recorded = server.takeRequest()
        assertEquals("/inference/openai/v1/images/generations", recorded.path)
        assertEquals("Bearer oc_sk_test", recorded.getHeader("Authorization"))
    }

    @Test
    fun generatesGeminiImageThroughConsole() = runTest {
        val encoded = java.util.Base64.getEncoder().encodeToString(byteArrayOf(6, 7))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"candidates":[{"content":{"parts":[{"inlineData":{"mimeType":"image/png","data":"$encoded"}}]}}]}""",
            ),
        )

        val result = adapter.generateImage(
            request = ImageGenerationRequest(
                requestId = "image-2",
                modelId = "gemini-nano-banana-2.1",
                prompt = "A red bicycle",
                aspectRatio = "1:1",
                resolution = "1K",
            ),
            credentials = credentials,
        )

        assertTrue(result is ProviderResult.Success)
        val recorded = server.takeRequest()
        assertEquals(
            "/inference/google/v1beta/models/gemini-nano-banana-2.1:generateContent",
            recorded.path,
        )
    }

    @Test
    fun grokGenerationUsesXaiGenerationEndpoint() = runTest {
        val encoded = java.util.Base64.getEncoder().encodeToString(byteArrayOf(1, 2))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"data":[{"b64_json":"$encoded"}]}""",
            ),
        )

        val result = adapter.generateImage(
            request = ImageGenerationRequest(
                requestId = "grok-1",
                modelId = "grok-imagine-image-2.0",
                prompt = "A red bicycle",
                aspectRatio = "16:9",
                resolution = "1K",
                quality = "medium",
            ),
            credentials = credentials,
        )

        assertTrue(result is ProviderResult.Success)
        val recorded = server.takeRequest()
        assertEquals("/inference/xai/v1/images/generations", recorded.path)
        val body = recorded.body.readUtf8()
        assertTrue(body.contains("\"response_format\":\"b64_json\""))
        assertTrue(body.contains("\"resolution\":\"1k\""))
        assertFalse(body.contains("input_references"))
    }

    @Test
    fun grokSingleReferenceUsesXaiEditEndpoint() = runTest {
        val encoded = java.util.Base64.getEncoder().encodeToString(byteArrayOf(3, 4))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"data":[{"b64_json":"$encoded"}]}""",
            ),
        )

        val result = adapter.generateImage(
            request = ImageGenerationRequest(
                requestId = "grok-2",
                modelId = "grok-imagine-image-2.0",
                prompt = "Make it watercolor",
                aspectRatio = "1:1",
                resolution = "1K",
                referenceImages = listOf(
                    ContentPart.Image(byteArrayOf(9, 8), "image/png", "ref.png"),
                ),
            ),
            credentials = credentials,
        )

        assertTrue(result is ProviderResult.Success)
        val recorded = server.takeRequest()
        assertEquals("/inference/xai/v1/images/edits", recorded.path)
        val body = recorded.body.readUtf8()
        assertTrue(body.contains("\"image\""))
        assertTrue(body.contains("data:image/png;base64,"))
        assertFalse(body.contains("input_references"))
    }

    @Test
    fun grokMultipleReferencesUseImagesArray() = runTest {
        val encoded = java.util.Base64.getEncoder().encodeToString(byteArrayOf(5, 6))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"data":[{"b64_json":"$encoded"}]}""",
            ),
        )

        adapter.generateImage(
            request = ImageGenerationRequest(
                requestId = "grok-3",
                modelId = "grok-imagine-image-2.0",
                prompt = "Blend these images",
                referenceImages = listOf(
                    ContentPart.Image(byteArrayOf(1), "image/png", "a.png"),
                    ContentPart.Image(byteArrayOf(2), "image/png", "b.png"),
                ),
            ),
            credentials = credentials,
        )

        val recorded = server.takeRequest()
        assertEquals("/inference/xai/v1/images/edits", recorded.path)
        val body = recorded.body.readUtf8()
        assertTrue(body.contains("\"images\""))
        assertFalse(body.contains("\"image\":"))
        assertFalse(body.contains("input_references"))
    }

    @Test
    fun validateUsesConsoleModelsEndpoint() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":[]}"""))

        val result = adapter.validate(credentials)

        assertTrue(result is ProviderResult.Success)
        val recorded = server.takeRequest()
        assertEquals("/console/api/v1/models", recorded.path)
        assertEquals("Bearer oc_sk_test", recorded.getHeader("Authorization"))
    }

    @Test
    fun validatesUnauthorizedKey() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(401).setBody(
                """{"error":{"message":"Invalid API key"}}""",
            ),
        )
        assertEquals(
            ProviderFailure.AuthInvalid,
            (adapter.validate(credentials) as ProviderResult.Failure).failure,
        )
    }

    @Test
    fun listImageModelsDiscoversOutputImageModelsAndMapsProfiles() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody(MODELS_JSON))

        val result = adapter.listImageModels(credentials)

        assertTrue(result is ProviderResult.Success)
        val models = (result as ProviderResult.Success).value
        assertEquals(2, models.size)
        assertFalse(models.any { it.modelId == "paid-chat" })

        val gpt = models.first { it.modelId == "gpt-image-2.5-sunburst" }
        assertTrue(gpt.supportsReferenceImages)
        assertEquals(listOf("1:1", "3:2", "2:3"), gpt.aspectRatios)
        assertEquals(
            listOf("1024x1024", "1536x1024", "1024x1536"),
            gpt.resolutions,
        )
        assertEquals(listOf("low", "medium", "high"), gpt.qualities)
        assertEquals(1, gpt.maxImages)

        val gemini = models.first { it.modelId == "gemini-3.1-flash-image" }
        assertTrue(gemini.supportsReferenceImages)
        assertTrue("16:9" in gemini.aspectRatios)
        assertEquals(listOf("1K", "2K", "4K"), gemini.resolutions)
        assertEquals(0.0336, gemini.estimateCost(null, "1K")!!, 0.0001)

        val recorded = server.takeRequest()
        assertEquals("/inference/v1/models", recorded.path)
        assertEquals("Bearer oc_sk_test", recorded.getHeader("Authorization"))
    }

    @Test
    fun listModelsKeepsPaidChatModelsAndMapsCapabilities() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody(MODELS_JSON))

        val result = adapter.listModels(credentials)

        assertTrue(result is ProviderResult.Success)
        val models = (result as ProviderResult.Success).value
        assertEquals(2, models.size)
        assertFalse(models.any { it.modelId == "free-chat-free" })
        assertFalse(models.any { it.modelId == "decision-model" })
        assertFalse(models.any { it.modelId == "gemini-3.1-flash-image" })
        assertFalse(models.any { it.modelId == "gpt-image-2.5-sunburst" })

        val paid = models.first { it.modelId == "paid-chat" }
        assertEquals("Paid Chat", paid.displayName)
        assertEquals(200_000L, paid.contextWindow)
        assertEquals(32_000L, paid.maxOutputTokens)
        assertEquals(Support.SUPPORTED, paid.support(Capability.VISION))
        assertEquals(Support.SUPPORTED, paid.support(Capability.PDF))
        assertEquals(Support.SUPPORTED, paid.support(Capability.TOOLS))
        assertEquals(
            setOf(EffortLevel.LOW, EffortLevel.MEDIUM, EffortLevel.HIGH),
            paid.supportedEfforts,
        )
        assertEquals("high", paid.effortValues?.get(EffortLevel.HIGH))

        val toggle = models.first { it.modelId == "toggle-chat" }
        assertEquals(Support.UNSUPPORTED, toggle.support(Capability.REASONING))
        assertEquals(null, toggle.effortValues)
    }

    @Test
    fun streamParsesTextUsageAndCompletion() = runTest {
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
            listOf(ChatStreamEvent.Usage(6, 2)),
            events.filterIsInstance<ChatStreamEvent.Usage>(),
        )
        assertTrue(events.last() is ChatStreamEvent.Completed)

        val recorded = server.takeRequest()
        assertEquals("/inference/openai/v1/chat/completions", recorded.path)
        assertEquals("Bearer oc_sk_test", recorded.getHeader("Authorization"))
        val body = recorded.body.readUtf8()
        assertTrue(body.contains("\"model\":\"paid-chat\""))
        assertTrue(body.contains("\"stream\":true"))
        assertTrue(body.contains("\"reasoning_effort\":\"high\""))
    }

    @Test
    fun usesProviderEffortValue() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(STREAM_BODY),
        )

        adapter.stream(
            request(effort = EffortLevel.LOW, providerEffort = "low"),
            credentials,
        ).toList()

        assertTrue(server.takeRequest().body.readUtf8().contains("\"reasoning_effort\":\"low\""))
    }

    @Test
    fun mapsRateLimitAndQuotaErrors() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(429)
                .setHeader("Retry-After", "7")
                .setBody("""{"error":{"message":"Rate limited"}}"""),
        )
        assertEquals(
            ChatStreamEvent.Failed(ProviderFailure.RateLimited(7)),
            adapter.stream(request(), credentials).toList().last(),
        )

        server.enqueue(
            MockResponse().setResponseCode(403).setBody(
                """{"error":{"message":"Free models require OpenCode"}}""",
            ),
        )
        assertEquals(
            ChatStreamEvent.Failed(ProviderFailure.QuotaExceeded),
            adapter.stream(request(), credentials).toList().last(),
        )
    }

    @Test
    fun imageIsSentAsOpenAiDataUrl() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(STREAM_BODY),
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
    fun missingKeyIsRejected() = runTest {
        val events = adapter.stream(request(), credentials = null).toList()
        assertEquals(ChatStreamEvent.Failed(ProviderFailure.AuthInvalid), events.single())
    }

    companion object {
        private const val MODELS_JSON = """
        {
          "object": "list",
          "data": [
            {
              "id": "paid-chat",
              "name": "Paid Chat",
              "type": "chat",
              "modalities": {
                "input": ["text", "image/png", "application/pdf"],
                "output": ["text"]
              },
              "capabilities": {
                "tools": { "supported": true },
                "reasoning": { "supported": true, "effort": ["low", "medium", "high"] }
              },
              "limit": { "context": 200000, "output": 32000 },
              "cost": {
                "text": {
                  "input": { "price": 0.5 },
                  "output": { "price": 1.5 }
                }
              }
            },
            {
              "id": "free-chat-free",
              "name": "Free Chat",
              "type": "chat",
              "modalities": { "input": ["text"], "output": ["text"] },
              "capabilities": {
                "reasoning": { "supported": true, "effort": ["low", "high"] }
              },
              "limit": { "context": 200000, "output": 32000 },
              "cost": {
                "text": {
                  "input": { "price": 0 },
                  "output": { "price": 0 }
                }
              }
            },
            {
              "id": "toggle-chat",
              "name": "Toggle Chat",
              "type": "chat",
              "modalities": { "input": ["text"], "output": ["text"] },
              "capabilities": {
                "reasoning": { "supported": true, "toggle": true }
              },
              "limit": { "context": 64000, "output": 8000 },
              "cost": {
                "text": {
                  "input": { "price": 1.0 },
                  "output": { "price": 2.0 }
                }
              }
            },
            {
              "id": "decision-model",
              "name": "Decision",
              "type": "decision",
              "modalities": { "input": ["text"], "output": ["decision"] },
              "cost": {
                "text": {
                  "input": { "price": 1.0 },
                  "output": { "price": 1.0 }
                }
              }
            },
            {
              "id": "gpt-image-2.5-sunburst",
              "name": "GPT Image 2.5 Sunburst",
              "type": "image",
              "modalities": {
                "input": ["text", "image/png"],
                "output": ["image/png"]
              },
              "cost": {
                "text": {
                  "input": { "price": 1.0 },
                  "output": { "price": 1.0 }
                }
              }
            },
            {
              "id": "gemini-3.1-flash-image",
              "name": "Gemini 3.1 Flash Image",
              "type": "chat",
              "modalities": {
                "input": ["text", "image/png"],
                "output": ["text", "image/png"]
              },
              "cost": {
                "text": {
                  "input": { "price": 0.0 },
                  "output": { "price": 0.0 }
                }
              }
            }
          ]
        }
        """

        private const val STREAM_BODY = """
data: {"choices":[{"delta":{"content":"Hello"}}]}

data: {"choices":[{"delta":{"content":" world"}}]}

data: {"choices":[{"delta":{},"finish_reason":"stop"}],"usage":{"prompt_tokens":6,"completion_tokens":2}}

data: [DONE]

"""
    }
}
