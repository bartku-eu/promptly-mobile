package bartku.promptly.mobile.provider.gemini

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

class GeminiAdapterTest {
    private lateinit var server: MockWebServer
    private lateinit var adapter: GeminiAdapter

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        adapter = GeminiAdapter(
            client = OkHttpClient(),
            baseUrl = server.url("/v1beta/"),
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private val credentials = ProviderCredentials.ApiKey("gemini-test-key")

    private fun request(
        modelId: String = "gemini-3.8-flash",
        messages: List<ChatMessage> = listOf(
            ChatMessage(DomainChatRole.USER, listOf(ContentPart.Text("Hello"))),
        ),
        effort: EffortLevel? = EffortLevel.HIGH,
        providerEffort: String? = null,
        webSearch: Boolean = false,
    ) = ChatRequest(
        requestId = "r1",
        modelId = modelId,
        messages = messages,
        effort = effort,
        providerEffort = providerEffort,
        webSearch = webSearch,
    )

    private val imageTool = ToolDefinition(
        name = "generate_image",
        description = "Generate an image",
        parameters = listOf(
            ToolParameter("prompt", "Image prompt", required = true),
        ),
    )

    @Test
    fun functionCallStreamIsParsedAndToolsAreSent() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    "data: {\"candidates\":[{\"content\":{\"parts\":[{\"thoughtSignature\":\"sig_round_1\",\"functionCall\":{\"name\":\"generate_image\",\"args\":{\"prompt\":\"cat\"}}}]},\"finishReason\":\"STOP\"}]}\n\n",
                ),
        )

        val events = adapter.stream(
            request().copy(tools = listOf(imageTool)),
            credentials,
        ).toList()

        val call = events.filterIsInstance<ChatStreamEvent.ToolCall>().single()
        assertEquals("generate_image", call.name)
        assertTrue(call.arguments.contains("\"prompt\":\"cat\""))
        assertEquals("sig_round_1", call.thoughtSignature)
        assertTrue(events.last() is ChatStreamEvent.Completed)
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"functionDeclarations\""))
        assertTrue(body.contains("\"generate_image\""))
        assertTrue(body.contains("\"properties\""))
        assertTrue(body.contains("\"required\":[\"prompt\"]"))
        assertFalse(body.contains("additionalProperties"))
    }

    @Test
    fun functionCallAndResponseAreSerialized() = runTest {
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
                                id = "gemini_1",
                                name = "generate_image",
                                arguments = """{"prompt":"cat"}""",
                                thoughtSignature = "sig_round_1",
                            ),
                        ),
                    ),
                    ChatMessage(
                        DomainChatRole.USER,
                        listOf(
                            ContentPart.ToolResult(
                                callId = "gemini_1",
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
        assertTrue(body.contains("\"functionCall\""))
        assertTrue(body.contains("\"thoughtSignature\":\"sig_round_1\""))
        assertTrue(body.contains("\"functionResponse\""))
        assertTrue(body.contains("Image generated"))
    }

    @Test
    fun generatesImageFromInlineData() = runTest {
        val encoded = java.util.Base64.getEncoder().encodeToString(byteArrayOf(7, 8, 9))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"candidates":[{"content":{"parts":[{"inlineData":{"mimeType":"image/png","data":"$encoded"}}]}}]}""",
            ),
        )

        val result = adapter.generateImage(
            request = ImageGenerationRequest(
                requestId = "image-1",
                modelId = "gemini-nano-banana-2.1",
                prompt = "A red bicycle",
                aspectRatio = "1:1",
                resolution = "1K",
            ),
            credentials = credentials,
        )

        assertTrue(result is ProviderResult.Success)
        val image = (result as ProviderResult.Success).value.images.single()
        assertEquals("image/png", image.mimeType)
        assertEquals(3, image.bytes.size)
        val recorded = server.takeRequest()
        assertEquals(
            "/v1beta/models/gemini-nano-banana-2.1:generateContent",
            recorded.path,
        )
        assertTrue(recorded.body.readUtf8().contains("responseModalities"))
    }

    @Test
    fun validateUsesModelsEndpointAndApiKeyHeader() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"models":[]}"""))

        val result = adapter.validate(credentials)

        assertTrue(result is ProviderResult.Success)
        val recorded = server.takeRequest()
        assertEquals("/v1beta/models?pageSize=1", recorded.path)
        assertEquals("gemini-test-key", recorded.getHeader("x-goog-api-key"))
    }

    @Test
    fun listImageModelsDiscoversImagenAndGeminiImageModels() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody(IMAGE_MODELS_JSON))

        val result = adapter.listImageModels(credentials)

        assertTrue(result is ProviderResult.Success)
        val models = (result as ProviderResult.Success).value
        assertEquals(3, models.size)
        assertFalse(models.any { it.modelId == "gemini-3.8-flash" })
        assertFalse(models.any { it.modelId == "text-embedding-004" })

        val nano = models.first { it.modelId == "gemini-3.1-flash-image" }
        assertTrue(nano.supportsReferenceImages)
        assertTrue("0.5K" in nano.resolutions)
        assertTrue("16:9" in nano.aspectRatios)
        assertEquals(0.067, nano.estimateCost(null, "1K")!!, 0.0001)

        val imagen = models.first { it.modelId == "imagen-4.0-generate-001" }
        assertEquals("Imagen 4", imagen.displayName)
        assertFalse(imagen.supportsReferenceImages)
        assertEquals(listOf("1:1", "3:4", "4:3", "9:16", "16:9"), imagen.aspectRatios)
        assertEquals(listOf("1K", "2K"), imagen.resolutions)
        assertEquals(4, imagen.maxImages)
        assertEquals(0.04, imagen.estimateCost(null, "1K")!!, 0.0001)
        assertEquals(0.04, imagen.estimateCost(null, "2K")!!, 0.0001)

        val ultra = models.first { it.modelId == "imagen-4.0-ultra-generate-001" }
        assertEquals(1, ultra.maxImages)
        assertEquals(0.06, ultra.estimateCost(null, "1K")!!, 0.0001)

        val recorded = server.takeRequest()
        assertEquals("/v1beta/models?pageSize=1000", recorded.path)
        assertEquals("gemini-test-key", recorded.getHeader("x-goog-api-key"))
    }

    @Test
    fun generatesImagenThroughPredictEndpoint() = runTest {
        val encoded = java.util.Base64.getEncoder().encodeToString(byteArrayOf(1, 2, 3))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"predictions":[{"bytesBase64Encoded":"$encoded","mimeType":"image/jpeg"}]}""",
            ),
        )

        val result = adapter.generateImage(
            request = ImageGenerationRequest(
                requestId = "image-imagen",
                modelId = "imagen-4.0-generate-001",
                prompt = "A red bicycle",
                count = 2,
                aspectRatio = "16:9",
                resolution = "2K",
            ),
            credentials = credentials,
        )

        assertTrue(result is ProviderResult.Success)
        val image = (result as ProviderResult.Success).value.images.single()
        assertEquals("image/jpeg", image.mimeType)
        assertEquals(3, image.bytes.size)
        val recorded = server.takeRequest()
        assertEquals(
            "/v1beta/models/imagen-4.0-generate-001:predict",
            recorded.path,
        )
        assertEquals("gemini-test-key", recorded.getHeader("x-goog-api-key"))
        val body = recorded.body.readUtf8()
        assertTrue(body.contains("\"instances\""))
        assertTrue(body.contains("A red bicycle"))
        assertTrue(body.contains("\"sampleCount\":2"))
        assertTrue(body.contains("\"aspectRatio\":\"16:9\""))
        assertTrue(body.contains("\"sampleImageSize\":\"2k\""))
    }

    @Test
    fun listModelsFiltersChatModelsAndMapsThinking() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody(MODELS_JSON))

        val result = adapter.listModels(credentials)

        assertTrue(result is ProviderResult.Success)
        val models = (result as ProviderResult.Success).value
        assertEquals(3, models.size)
        assertFalse(models.any { it.modelId.startsWith("gemma") })
        assertFalse(models.any { it.modelId.contains("embedding") })
        assertFalse(models.any { it.modelId == "gemini-3.1-flash-image" })

        val gemini3 = models.first { it.modelId == "gemini-3.8-flash" }
        assertEquals("Gemini 3.8 Flash", gemini3.displayName)
        assertEquals(1_048_576L, gemini3.contextWindow)
        assertEquals(65_536L, gemini3.maxOutputTokens)
        assertEquals(Support.SUPPORTED, gemini3.support(Capability.REASONING))
        assertEquals(Support.SUPPORTED, gemini3.support(Capability.VISION))
        assertEquals(
            setOf(EffortLevel.LOW, EffortLevel.MEDIUM, EffortLevel.HIGH),
            gemini3.supportedEfforts,
        )

        val gemini25 = models.first { it.modelId == "gemini-2.5-flash" }
        assertEquals(Support.SUPPORTED, gemini25.support(Capability.REASONING))

        val lite = models.first { it.modelId == "gemini-3.5-flash-lite" }
        assertEquals(Support.UNSUPPORTED, lite.support(Capability.REASONING))
        assertEquals(null, lite.effortValues)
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
            listOf(ChatStreamEvent.Usage(4, 2)),
            events.filterIsInstance<ChatStreamEvent.Usage>(),
        )
        assertTrue(events.last() is ChatStreamEvent.Completed)

        val recorded = server.takeRequest()
        assertEquals(
            "/v1beta/models/gemini-3.8-flash:streamGenerateContent?alt=sse",
            recorded.path,
        )
        assertEquals("gemini-test-key", recorded.getHeader("x-goog-api-key"))
        val body = recorded.body.readUtf8()
        assertTrue(body.contains("\"thinkingLevel\":\"HIGH\""))
        assertTrue(body.contains("\"includeThoughts\":false"))
        assertFalse(body.contains("\"thinkingBudget\""))
    }

    @Test
    fun webSearchAddsGoogleSearchToolAndSources() = runTest {
        val body = """
            data: {"candidates":[{"content":{"parts":[{"text":"Link"}]},"groundingMetadata":{"groundingChunks":[{"web":{"uri":"https://example.com","title":"Example"}}]},"finishReason":"STOP"}]}
        """.trimIndent() + "\n\n"
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(body),
        )

        val events = adapter.stream(request(webSearch = true), credentials).toList()

        val source = events.filterIsInstance<ChatStreamEvent.Sources>().single().sources.single()
        assertEquals("https://example.com", source.url)
        assertEquals("Example", source.title)
        val requestBody = server.takeRequest().body.readUtf8()
        assertTrue(requestBody.contains("\"google_search\""))
    }

    @Test
    fun usesThinkingBudgetForGemini25() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(STREAM_BODY),
        )

        adapter.stream(
            request(modelId = "gemini-2.5-flash", effort = EffortLevel.HIGH),
            credentials,
        ).toList()

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"thinkingBudget\":8192"))
        assertFalse(body.contains("\"thinkingLevel\""))
    }

    @Test
    fun systemMessageMovesToSystemInstruction() = runTest {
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
            ),
            credentials,
        ).toList()

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"systemInstruction\":{\"parts\":[{\"text\":\"Rules\"}]}"))
        assertFalse(body.contains("\"role\":\"system\""))
    }

    @Test
    fun mapsApiKeyAndRateLimitErrors() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(400).setBody(
                """{"error":{"code":400,"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT"}}""",
            ),
        )
        assertEquals(
            ChatStreamEvent.Failed(ProviderFailure.AuthInvalid),
            adapter.stream(request(), credentials).toList().last(),
        )

        server.enqueue(
            MockResponse()
                .setResponseCode(429)
                .setHeader("Retry-After", "9")
                .setBody("""{"error":{"code":429,"message":"Quota exceeded","status":"RESOURCE_EXHAUSTED"}}"""),
        )
        assertEquals(
            ChatStreamEvent.Failed(ProviderFailure.RateLimited(9)),
            adapter.stream(request(), credentials).toList().last(),
        )
    }

    @Test
    fun imageIsSentAsInlineData() = runTest {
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
        assertTrue(body.contains("\"inlineData\""))
        assertTrue(body.contains("\"mimeType\":\"image/png\""))
        assertTrue(body.contains("\"data\":\"AQID\""))
    }

    @Test
    fun generateImageWithoutImagePreservesSafetyReason() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"candidates":[{"finishReason":"IMAGE_SAFETY"}]}""",
            ),
        )

        val result = adapter.generateImage(
            request = ImageGenerationRequest(
                requestId = "image-1",
                modelId = "gemini-nano-banana-3",
                prompt = "blocked",
            ),
            credentials = credentials,
        )

        assertTrue(result is ProviderResult.Failure)
        val failure = (result as ProviderResult.Failure).failure
        assertTrue(failure is ProviderFailure.InvalidRequest)
        assertTrue(
            (failure as ProviderFailure.InvalidRequest).detail?.contains("IMAGE_SAFETY") == true,
        )
    }

    @Test
    fun missingKeyIsRejected() = runTest {
        val events = adapter.stream(request(), credentials = null).toList()
        assertEquals(ChatStreamEvent.Failed(ProviderFailure.AuthInvalid), events.single())
    }

    companion object {
        private const val MODELS_JSON = """
        {
          "models": [
            {
              "name": "models/gemini-3.8-flash",
              "baseModelId": "gemini-3.8-flash",
              "displayName": "Gemini 3.8 Flash",
              "description": "Flash model",
              "inputTokenLimit": 1048576,
              "outputTokenLimit": 65536,
              "supportedGenerationMethods": ["generateContent", "countTokens"],
              "thinking": true
            },
            {
              "name": "models/gemini-2.5-flash",
              "baseModelId": "gemini-2.5-flash",
              "displayName": "Gemini 2.5 Flash",
              "inputTokenLimit": 1048576,
              "outputTokenLimit": 65536,
              "supportedGenerationMethods": ["generateContent", "countTokens"],
              "thinking": true
            },
            {
              "name": "models/gemini-3.5-flash-lite",
              "baseModelId": "gemini-3.5-flash-lite",
              "displayName": "Gemini 3.5 Flash-Lite",
              "inputTokenLimit": 1048576,
              "outputTokenLimit": 65536,
              "supportedGenerationMethods": ["generateContent", "countTokens"],
              "thinking": false
            },
            {
              "name": "models/gemini-3.1-flash-image",
              "baseModelId": "gemini-3.1-flash-image",
              "displayName": "Nano Banana 2",
              "supportedGenerationMethods": ["generateContent"],
              "thinking": false
            },
            {
              "name": "models/gemma-4-26b-a4b-it",
              "baseModelId": "gemma-4-26b-a4b-it",
              "displayName": "Gemma 4",
              "supportedGenerationMethods": ["generateContent"],
              "thinking": true
            },
            {
              "name": "models/text-embedding-004",
              "baseModelId": "text-embedding-004",
              "displayName": "Embedding",
              "supportedGenerationMethods": ["embedContent"]
            }
          ]
        }
        """

        private const val IMAGE_MODELS_JSON = """
        {
          "models": [
            {
              "name": "models/gemini-3.8-flash",
              "baseModelId": "gemini-3.8-flash",
              "displayName": "Gemini 3.8 Flash",
              "supportedGenerationMethods": ["generateContent"]
            },
            {
              "name": "models/gemini-3.1-flash-image",
              "baseModelId": "gemini-3.1-flash-image",
              "displayName": "Nano Banana 2",
              "description": "Gemini image model",
              "supportedGenerationMethods": ["generateContent"]
            },
            {
              "name": "models/imagen-4.0-generate-001",
              "baseModelId": "imagen-4.0-generate-001",
              "displayName": "Imagen 4",
              "description": "Imagen image generation",
              "supportedGenerationMethods": ["predict"]
            },
            {
              "name": "models/imagen-4.0-ultra-generate-001",
              "baseModelId": "imagen-4.0-ultra-generate-001",
              "displayName": "Imagen 4 Ultra",
              "supportedGenerationMethods": ["predict"]
            },
            {
              "name": "models/text-embedding-004",
              "baseModelId": "text-embedding-004",
              "displayName": "Embedding",
              "supportedGenerationMethods": ["embedContent"]
            }
          ]
        }
        """

        private const val STREAM_BODY = """
data: {"candidates":[{"content":{"parts":[{"text":"Hello"}]}}]}

data: {"candidates":[{"content":{"parts":[{"text":" world"}]}},{"finishReason":"STOP"}],"usageMetadata":{"promptTokenCount":4,"candidatesTokenCount":2}}

"""
    }
}
