package bartku.promptly.mobile.provider.openrouter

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
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class OpenRouterAdapterTest {
    private lateinit var server: MockWebServer
    private lateinit var adapter: OpenRouterAdapter

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        adapter = OpenRouterAdapter(
            client = OkHttpClient(),
            baseUrl = server.url("/api/v1/"),
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private val credentials = ProviderCredentials.ApiKey("sk-or-v1-test-key")

    private fun request(
        modelId: String = "openai/gpt-test",
        effort: EffortLevel? = EffortLevel.HIGH,
        parts: List<ContentPart> = listOf(ContentPart.Text("Hello")),
        webSearch: Boolean = false,
    ) = ChatRequest(
        requestId = "r1",
        modelId = modelId,
        messages = listOf(ChatMessage(DomainChatRole.USER, parts)),
        effort = effort,
        webSearch = webSearch,
    )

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
        assertTrue(requestBody.contains("openrouter:web_search"))
    }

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
                    """{"error":{"code":400,"message":"Function tools with reasoning_effort are not supported for this model."}}""",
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
        assertTrue(firstBody.contains("\"reasoning\""))
        assertFalse(secondBody.contains("\"reasoning\""))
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
                modelId = "openai/gpt-test",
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
    fun generatesImageThroughImageApi() = runTest {
        val encoded = java.util.Base64.getEncoder().encodeToString(byteArrayOf(1, 2, 3))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"data":[{"b64_json":"$encoded","media_type":"image/png"}],"usage":{"cost":0.04}}""",
            ),
        )

        val result = adapter.generateImage(
            request = ImageGenerationRequest(
                requestId = "image-1",
                modelId = "google/gemini-nano-banana-2.1",
                prompt = "A red bicycle",
                aspectRatio = "1:1",
                resolution = "1K",
            ),
            credentials = credentials,
        )

        assertTrue(result is ProviderResult.Success)
        val value = (result as ProviderResult.Success).value
        assertEquals(3, value.images.single().bytes.size)
        assertEquals(0.04, value.costUsd!!, 0.0001)
        val recorded = server.takeRequest()
        assertEquals("/api/v1/images", recorded.path)
        assertTrue(recorded.body.readUtf8().contains("gemini-nano-banana-2.1"))
    }

    @Test
    fun validateUsesAuthenticatedKeyEndpoint() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"data":{"label":"Test key"}}"""),
        )

        val result = adapter.validate(credentials)

        assertTrue(result is ProviderResult.Success)
        val recorded = server.takeRequest()
        assertEquals("/api/v1/key", recorded.path)
        assertEquals("Bearer sk-or-v1-test-key", recorded.getHeader("Authorization"))
    }

    @Test
    fun validateMapsInvalidAndExpiredKeys() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setBody("""{"error":{"code":401,"message":"User not found."}}"""),
        )
        assertEquals(
            ProviderFailure.AuthInvalid,
            (adapter.validate(credentials) as ProviderResult.Failure).failure,
        )

        server.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setBody("""{"error":{"code":401,"message":"API key expired"}}"""),
        )
        assertEquals(
            ProviderFailure.AuthExpired,
            (adapter.validate(credentials) as ProviderResult.Failure).failure,
        )
    }

    @Test
    fun listModelsParsesPerTokenPricingAsPerMillion() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"data":[{"id":"openai/gpt-test","name":"GPT Test","pricing":{"prompt":"0.0000015","completion":"0.000006"}}]}""",
            ),
        )

        val result = adapter.listModels(credentials)

        assertTrue(result is ProviderResult.Success)
        val model = (result as ProviderResult.Success).value.single()
        assertEquals(1.5, model.inputCostPerMillionUsd!!, 1e-9)
        assertEquals(6.0, model.outputCostPerMillionUsd!!, 1e-9)
    }

    @Test
    fun listModelsMapsCapabilitiesModalitiesAndEffortLevels() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody(MODELS_JSON))

        val result = adapter.listModels(credentials)

        assertTrue(result is ProviderResult.Success)
        val models = (result as ProviderResult.Success).value
        assertEquals(3, models.size)
        assertFalse(models.any { it.modelId == "image/only" })

        val gpt = models.first { it.modelId == "openai/gpt-test" }
        assertEquals("GPT Test", gpt.displayName)
        assertEquals(128_000L, gpt.contextWindow)
        assertEquals(8_192L, gpt.maxOutputTokens)
        assertEquals(Support.SUPPORTED, gpt.support(Capability.VISION))
        assertEquals(Support.SUPPORTED, gpt.support(Capability.REASONING))
        assertEquals(Support.SUPPORTED, gpt.support(Capability.TOOLS))
        assertEquals(
            setOf(EffortLevel.LOW, EffortLevel.MEDIUM, EffortLevel.HIGH),
            gpt.supportedEfforts,
        )
        assertEquals(EffortLevel.MEDIUM, gpt.defaultEffort)
        assertEquals("high", gpt.effortValues?.get(EffortLevel.HIGH))

        val claude = models.first { it.modelId == "anthropic/claude-test" }
        assertEquals(Support.UNSUPPORTED, claude.support(Capability.VISION))
        assertEquals(Support.UNSUPPORTED, claude.support(Capability.REASONING))
        assertEquals(Support.SUPPORTED, claude.support(Capability.TOOLS))
        assertNull(claude.supportedEfforts)

        val gemini = models.first { it.modelId == "google/gemini-test" }
        assertEquals(Support.SUPPORTED, gemini.support(Capability.FILES))
        assertEquals(Support.UNKNOWN, gemini.support(Capability.PDF))
        assertEquals(
            setOf(EffortLevel.MINIMAL, EffortLevel.MEDIUM),
            gemini.supportedEfforts,
        )
        assertEquals("minimal", gemini.effortValues?.get(EffortLevel.MINIMAL))
    }

    @Test
    fun listImageModelsUsesDedicatedCatalogueAndParsesCapabilitiesAndPricing() = runTest {
        val requestedPaths = mutableListOf<String>()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                synchronized(requestedPaths) { requestedPaths += path }
                return when {
                    path == "/api/v1/images/models" ->
                        MockResponse().setResponseCode(200).setBody(IMAGES_MODELS_JSON)
                    path.endsWith("/openai/gpt-image-test/endpoints") ->
                        MockResponse().setResponseCode(200).setBody(
                            """{"endpoints":[{"pricing":[{"billable":"output_image","unit":"token","cost_usd":0.00003}]}]}""",
                        )
                    path.endsWith("/recraft/edit-only/endpoints") ->
                        MockResponse().setResponseCode(200).setBody(
                            """{"endpoints":[{"pricing":[{"billable":"output_image","unit":"image","cost_usd":0.01}]}]}""",
                        )
                    path.endsWith("/krea/no-references/endpoints") ->
                        MockResponse().setResponseCode(200).setBody(
                            """{"endpoints":[{"pricing":[{"billable":"output_image","unit":"image","cost_usd":0.02,"variant":"1k"},{"billable":"output_image","unit":"image","cost_usd":0.04,"variant":"2k"}]}]}""",
                        )
                    path.endsWith("/black-forest-labs/flux-3-1-image/endpoints") ->
                        MockResponse().setResponseCode(200).setBody(
                            """{"endpoints":[{"pricing":[
                                {"billable":"output_image","unit":"image","cost_usd":0.0075,"variant":"low_1k"},
                                {"billable":"output_image","unit":"image","cost_usd":0.02,"variant":"low_2k"},
                                {"billable":"output_image","unit":"image","cost_usd":0.015,"variant":"high_1k"},
                                {"billable":"output_image","unit":"image","cost_usd":0.03,"variant":"high_2k"}
                            ]}]}""",
                        )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val result = adapter.listImageModels(credentials)

        assertTrue(result is ProviderResult.Success)
        val models = (result as ProviderResult.Success).value
        assertEquals(4, models.size)

        val gpt = models.first { it.modelId == "openai/gpt-image-test" }
        assertEquals("GPT Image Test", gpt.displayName)
        assertEquals(listOf("1:1", "16:9"), gpt.aspectRatios)
        assertTrue(gpt.resolutions.isEmpty())
        assertEquals(listOf("low", "medium", "high"), gpt.qualities)
        assertEquals(4, gpt.maxImages)
        assertTrue(gpt.supportsReferenceImages)
        assertEquals(0, gpt.minReferenceImages)
        assertEquals(0.0132, gpt.estimateCost("medium", null)!!, 0.0001)
        assertEquals(0.05271, gpt.estimateCost("high", null)!!, 0.0001)

        val editor = models.first { it.modelId == "recraft/edit-only" }
        assertTrue(editor.supportsReferenceImages)
        assertEquals(1, editor.minReferenceImages)
        assertTrue(editor.aspectRatios.isEmpty())
        assertTrue(editor.resolutions.isEmpty())
        assertEquals(1, editor.maxImages)
        assertEquals(0.01, editor.estimateCost(null, null)!!, 0.0001)

        val noReferences = models.first { it.modelId == "krea/no-references" }
        assertFalse(noReferences.supportsReferenceImages)
        assertEquals(0, noReferences.minReferenceImages)
        assertEquals(0.02, noReferences.estimateCost(null, "1K")!!, 0.0001)
        assertEquals(0.04, noReferences.estimateCost(null, "2K")!!, 0.0001)

        val flux = models.first { it.modelId == "black-forest-labs/flux-3-1-image" }
        assertEquals(listOf("low", "high"), flux.qualities)
        assertEquals(0.0075, flux.estimateCost("low", "1K")!!, 0.0001)
        assertEquals(0.02, flux.estimateCost("low", "2K")!!, 0.0001)
        assertEquals(0.015, flux.estimateCost("high", "1K")!!, 0.0001)
        assertEquals(0.03, flux.estimateCost("high", "2K")!!, 0.0001)

        assertTrue("/api/v1/images/models" in requestedPaths)
        assertEquals(5, requestedPaths.size)
        assertTrue(
            requestedPaths.any { it.endsWith("/black-forest-labs/flux-3-1-image/endpoints") },
        )
    }

    @Test
    fun generatesImageSendsSelectedOptionsAndReferences() = runTest {
        val encoded = java.util.Base64.getEncoder().encodeToString(byteArrayOf(4, 5, 6))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"data":[{"b64_json":"$encoded","media_type":"image/png"}]}""",
            ),
        )

        val result = adapter.generateImage(
            request = ImageGenerationRequest(
                requestId = "image-2",
                modelId = "google/gemini-test-image",
                prompt = "Edit this",
                aspectRatio = "16:9",
                resolution = "2K",
                size = "2048x2048",
                quality = "high",
                referenceImages = listOf(
                    ContentPart.Image(byteArrayOf(1, 2, 3), "image/png"),
                ),
            ),
            credentials = credentials,
        )

        assertTrue(result is ProviderResult.Success)
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"aspect_ratio\":\"16:9\""))
        assertTrue(body.contains("\"resolution\":\"2K\""))
        assertTrue(body.contains("\"size\":\"2048x2048\""))
        assertTrue(body.contains("\"quality\":\"high\""))
        assertTrue(body.contains("\"input_references\""))
        assertTrue(body.contains("data:image/png;base64,AQID"))
    }

    @Test
    fun streamParsesTextReasoningUsageAndCompletion() = runTest {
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
            "Let me think",
            events.filterIsInstance<ChatStreamEvent.ReasoningDelta>()
                .joinToString("") { it.text },
        )
        assertEquals(
            listOf(ChatStreamEvent.Usage(4, 2)),
            events.filterIsInstance<ChatStreamEvent.Usage>(),
        )
        assertTrue(events.last() is ChatStreamEvent.Completed)

        val recorded = server.takeRequest()
        assertEquals("/api/v1/chat/completions", recorded.path)
        assertEquals("Bearer sk-or-v1-test-key", recorded.getHeader("Authorization"))
        val body = recorded.body.readUtf8()
        assertTrue(body.contains("\"model\":\"openai/gpt-test\""))
        assertTrue(body.contains("\"stream\":true"))
        assertTrue(body.contains("\"reasoning\":{\"effort\":\"high\""))
        assertTrue(body.contains("\"exclude\":true"))
    }

    @Test
    fun streamMapsRateLimitAndQuotaFailures() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(429)
                .setHeader("Retry-After", "12")
                .setBody("""{"error":{"code":429,"message":"Rate limit exceeded"}}"""),
        )
        val rateLimited = adapter.stream(request(), credentials).toList().last()
        assertEquals(
            ChatStreamEvent.Failed(ProviderFailure.RateLimited(12)),
            rateLimited,
        )

        server.enqueue(
            MockResponse()
                .setResponseCode(402)
                .setBody("""{"error":{"code":402,"message":"Insufficient credits"}}"""),
        )
        val quota = adapter.stream(request(), credentials).toList().last()
        assertEquals(
            ChatStreamEvent.Failed(ProviderFailure.QuotaExceeded),
            quota,
        )
    }

    @Test
    fun streamMapsErrorPayload() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    """data: {"error":{"code":402,"message":"Insufficient credits"}}""" + "\n\n",
                ),
        )

        val events = adapter.stream(request(), credentials).toList()

        assertEquals(
            ChatStreamEvent.Failed(ProviderFailure.QuotaExceeded),
            events.last(),
        )
    }

    @Test
    fun usesProviderSpecificEffortValue() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(STREAM_BODY),
        )

        adapter.stream(
            request(effort = EffortLevel.LOW).copy(providerEffort = "minimal"),
            credentials,
        ).toList()

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"effort\":\"minimal\""))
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
        assertFalse(events.any { it is ChatStreamEvent.Started })
    }

    companion object {
        private const val MODELS_JSON = """
        {
          "data": [
            {
              "id": "openai/gpt-test",
              "name": "GPT Test",
              "description": "Test model",
              "context_length": 128000,
              "architecture": {
                "input_modalities": ["text", "image"],
                "output_modalities": ["text"]
              },
              "top_provider": { "max_completion_tokens": 8192 },
              "supported_parameters": ["tools", "reasoning"],
              "reasoning": {
                "supported_efforts": ["high", "medium", "low"],
                "default_effort": "medium",
                "mandatory": false
              }
            },
            {
              "id": "anthropic/claude-test",
              "name": "Claude Test",
              "context_length": 200000,
              "architecture": {
                "input_modalities": ["text"],
                "output_modalities": ["text"]
              },
              "supported_parameters": ["tools"]
            },
            {
              "id": "google/gemini-test",
              "name": "Gemini Test",
              "context_length": 1000000,
              "architecture": {
                "input_modalities": ["text", "file"],
                "output_modalities": ["text"]
              },
              "supported_parameters": [],
              "reasoning": {
                "supported_efforts": ["minimal", "medium"],
                "mandatory": false
              }
            },
            {
              "id": "image/only",
              "name": "Image Only",
              "architecture": {
                "input_modalities": ["text"],
                "output_modalities": ["image"]
              }
            }
          ]
        }
        """

        private const val IMAGES_MODELS_JSON = """
        {
          "data": [
            {
              "id": "openai/gpt-image-test",
              "name": "OpenAI: GPT Image Test",
              "description": "Test image model with long description.",
              "architecture": {
                "input_modalities": ["text", "image"],
                "output_modalities": ["image"]
              },
              "supported_parameters": {
                "aspect_ratio": { "type": "enum", "values": ["1:1", "16:9"] },
                "quality": { "type": "enum", "values": ["low", "medium", "high"] },
                "n": { "type": "range", "min": 1, "max": 4 },
                "input_references": { "type": "range", "min": 0, "max": 16 }
              }
            },
            {
              "id": "recraft/edit-only",
              "name": "Recraft: Edit Only",
              "architecture": {
                "input_modalities": ["text", "image"],
                "output_modalities": ["image"]
              },
              "supported_parameters": {
                "n": { "type": "range", "min": 1, "max": 1 },
                "input_references": { "type": "range", "min": 1, "max": 1 }
              }
            },
            {
              "id": "krea/no-references",
              "name": "Krea: No References",
              "architecture": {
                "input_modalities": ["text", "image"],
                "output_modalities": ["image"]
              },
              "supported_parameters": {
                "resolution": { "type": "enum", "values": ["1K", "2K"] },
                "aspect_ratio": { "type": "enum", "values": ["1:1", "3:2"] }
              }
            },
            {
              "id": "black-forest-labs/flux-3-1-image",
              "name": "Black Forest Labs: FLUX 3.1",
              "architecture": {
                "input_modalities": ["text", "image"],
                "output_modalities": ["image"]
              },
              "supported_parameters": {
                "resolution": { "type": "enum", "values": ["1K", "2K"] },
                "aspect_ratio": { "type": "enum", "values": ["1:1", "16:9"] },
                "quality": { "type": "enum", "values": ["low", "high"] },
                "n": { "type": "range", "min": 1, "max": 1 },
                "input_references": { "type": "range", "min": 0, "max": 10 }
              }
            }
          ]
        }
        """

        private const val STREAM_BODY = """
data: {"choices":[{"delta":{"content":"Hello"}}]}

data: {"choices":[{"delta":{"content":" world"}}]}

data: {"choices":[{"delta":{"reasoning":"Let me think"}}]}

data: {"choices":[{"delta":{},"finish_reason":"stop"}],"usage":{"prompt_tokens":4,"completion_tokens":2}}

data: [DONE]

"""
    }
}
