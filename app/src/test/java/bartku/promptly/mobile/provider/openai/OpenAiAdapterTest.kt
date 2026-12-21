package bartku.promptly.mobile.provider.openai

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

class OpenAiAdapterTest {
    private lateinit var server: MockWebServer
    private lateinit var adapter: OpenAiAdapter

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        adapter = OpenAiAdapter(
            client = OkHttpClient(),
            baseUrl = server.url("/v1/"),
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private val credentials = ProviderCredentials.ApiKey("sk-openai-test")

    private fun request(
        modelId: String = "gpt-6.2-astra",
        effort: EffortLevel? = EffortLevel.HIGH,
        providerEffort: String? = null,
        parts: List<ContentPart> = listOf(ContentPart.Text("Hello")),
        webSearch: Boolean = false,
    ) = ChatRequest(
        requestId = "r1",
        modelId = modelId,
        messages = listOf(ChatMessage(DomainChatRole.USER, parts)),
        effort = effort,
        providerEffort = providerEffort,
        webSearch = webSearch,
    )

    @Test
    fun webSearchUsesSearchOptionsForSearchModel() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    "data: {\"choices\":[{\"delta\":{\"content\":\"Hi\"},\"finish_reason\":\"stop\"}]}\n\n" +
                        "data: [DONE]\n\n",
                ),
        )

        adapter.stream(
            request(modelId = "gpt-5-search-api", webSearch = true),
            credentials,
        ).toList()

        val requestBody = server.takeRequest().body.readUtf8()
        assertTrue(requestBody.contains("\"web_search_options\""))
    }

    @Test
    fun webSearchUsesResponsesApiForRegularModel() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    "data: {\"type\":\"response.output_text.delta\",\"delta\":\"Hello\"}\n\n" +
                        "data: {\"type\":\"response.completed\",\"response\":{\"usage\":{\"input_tokens\":4,\"output_tokens\":2},\"output\":[{\"type\":\"message\",\"content\":[{\"type\":\"output_text\",\"text\":\"Hello\",\"annotations\":[{\"type\":\"url_citation\",\"url\":\"https://example.com\",\"title\":\"Example\"}]}]}]}}\n\n",
                ),
        )

        val events = adapter.stream(
            request(
                modelId = "gpt-6-luna",
                webSearch = true,
                parts = listOf(ContentPart.Text("Look this up")),
            ),
            credentials,
        ).toList()

        assertEquals(
            "Hello",
            events.filterIsInstance<ChatStreamEvent.TextDelta>().joinToString("") { it.text },
        )
        assertEquals(
            "https://example.com",
            events.filterIsInstance<ChatStreamEvent.Sources>()
                .single().sources.single().url,
        )
        assertEquals(listOf(ChatStreamEvent.Usage(4, 2)), events.filterIsInstance<ChatStreamEvent.Usage>())
        val recorded = server.takeRequest()
        assertEquals("/v1/responses", recorded.path)
        val requestBody = recorded.body.readUtf8()
        assertTrue(requestBody.contains("\"web_search\""))
        assertTrue(requestBody.contains("\"input_text\""))
    }

    @Test
    fun webSearchDisabledKeepsChatCompletionsForRegularModel() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setHeader("Content-Type", "text/event-stream")
                .setBody("data: {\"choices\":[{\"delta\":{\"content\":\"Hi\"},\"finish_reason\":\"stop\"}]}\n\ndata: [DONE]\n\n"),
        )

        adapter.stream(request(modelId = "gpt-6-luna", webSearch = false), credentials).toList()

        assertEquals("/v1/chat/completions", server.takeRequest().path)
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
            request(modelId = "gpt-4o").copy(tools = listOf(imageTool)),
            credentials,
        ).toList()

        val call = events.filterIsInstance<ChatStreamEvent.ToolCall>().single()
        assertEquals("call_1", call.id)
        assertEquals("generate_image", call.name)
        assertEquals("""{"prompt":"cat"}""", call.arguments)
        assertTrue(events.last() is ChatStreamEvent.Completed)
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"tools\""))
        assertTrue(body.contains("\"generate_image\""))
        assertTrue(body.contains("\"parameters\""))
        assertFalse(body.contains("additionalProperties"))
    }

    @Test
    fun toolHistoryIsSerializedForChatCompletions() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody("data: {\"choices\":[{\"delta\":{\"content\":\"Done\"},\"finish_reason\":\"stop\"}]}\n\ndata: [DONE]\n\n"),
        )

        adapter.stream(
            ChatRequest(
                requestId = "r1",
                modelId = "gpt-4o",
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
        assertTrue(body.contains("Image generated"))
    }

    @Test
    fun toolsWithReasoningUseResponsesApiForRegularModel() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    "data: {\"type\":\"response.output_text.delta\",\"delta\":\"Hi\"}\n\n" +
                        "data: {\"type\":\"response.completed\",\"response\":{\"output\":[{\"type\":\"message\",\"content\":[{\"type\":\"output_text\",\"text\":\"Hi\"}]}]}}\n\n",
                ),
        )

        val events = adapter.stream(
            request(
                modelId = "gpt-6-luna",
                effort = EffortLevel.HIGH,
                webSearch = false,
            ).copy(tools = listOf(imageTool)),
            credentials,
        ).toList()

        assertTrue(events.none { it is ChatStreamEvent.Failed })
        assertTrue(events.last() is ChatStreamEvent.Completed)
        val recorded = server.takeRequest()
        assertEquals("/v1/responses", recorded.path)
        val body = recorded.body.readUtf8()
        assertTrue(body.contains("\"type\":\"function\""))
        assertTrue(body.contains("\"generate_image\""))
        assertTrue(body.contains("\"effort\":\"high\""))
        assertFalse(body.contains("additionalProperties"))
    }

    @Test
    fun responsesApiParsesFunctionCallAndSendsTools() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    "data: {\"type\":\"response.completed\",\"response\":{\"output\":[{\"type\":\"function_call\",\"call_id\":\"call_r1\",\"name\":\"generate_image\",\"arguments\":\"{\\\"prompt\\\":\\\"cat\\\"}\"}]}}\n\n",
                ),
        )

        val events = adapter.stream(
            request(modelId = "gpt-6-luna", webSearch = true)
                .copy(tools = listOf(imageTool)),
            credentials,
        ).toList()

        val call = events.filterIsInstance<ChatStreamEvent.ToolCall>().single()
        assertEquals("call_r1", call.id)
        assertEquals("generate_image", call.name)
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"type\":\"function\""))
        assertTrue(body.contains("\"generate_image\""))
        assertTrue(body.contains("\"web_search\""))
    }

    @Test
    fun responsesApiSerializesToolHistory() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    "data: {\"type\":\"response.completed\",\"response\":{\"output\":[{\"type\":\"message\",\"content\":[{\"type\":\"output_text\",\"text\":\"Done\"}]}]}}\n\n",
                ),
        )

        adapter.stream(
            ChatRequest(
                requestId = "r1",
                modelId = "gpt-6-luna",
                webSearch = true,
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
        assertTrue(body.contains("\"type\":\"function_call\""))
        assertTrue(body.contains("\"type\":\"function_call_output\""))
        assertTrue(body.contains("\"call_id\":\"call_1\""))
    }

    @Test
    fun generatesImageFromBase64Response() = runTest {
        val encoded = java.util.Base64.getEncoder().encodeToString(byteArrayOf(1, 2, 3))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"data":[{"b64_json":"$encoded","media_type":"image/png"}]}""",
            ),
        )

        val result = adapter.generateImage(
            request = ImageGenerationRequest(
                requestId = "image-1",
                modelId = "gpt-image-2.5-flare",
                prompt = "A red bicycle",
                size = "1024x1024",
                quality = "medium",
            ),
            credentials = credentials,
        )

        assertTrue(result is ProviderResult.Success)
        val image = (result as ProviderResult.Success).value.images.single()
        assertEquals("image/png", image.mimeType)
        assertEquals(3, image.bytes.size)
        val recorded = server.takeRequest()
        assertEquals("/v1/images/generations", recorded.path)
        assertTrue(recorded.body.readUtf8().contains("gpt-image-2.5-flare"))
    }

    @Test
    fun editsImageWithMultipartReference() = runTest {
        val encoded = java.util.Base64.getEncoder().encodeToString(byteArrayOf(4, 5))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"data":[{"b64_json":"$encoded"}]}""",
            ),
        )

        val result = adapter.generateImage(
            request = ImageGenerationRequest(
                requestId = "image-2",
                modelId = "gpt-image-2.5-flare",
                prompt = "Change the background",
                referenceImages = listOf(
                    ContentPart.Image(byteArrayOf(9, 8), "image/png", "ref.png"),
                ),
            ),
            credentials = credentials,
        )

        assertTrue(result is ProviderResult.Success)
        val recorded = server.takeRequest()
        assertEquals("/v1/images/edits", recorded.path)
        assertTrue(recorded.body.readUtf8().contains("name=\"image\""))
    }

    @Test
    fun imageEditRetriesWithMinimalFieldsWhenRejected() = runTest {
        val encoded = java.util.Base64.getEncoder().encodeToString(byteArrayOf(6, 7))
        server.enqueue(
            MockResponse().setResponseCode(400).setBody(
                """{"error":{"message":"quality is not supported for edits"}}""",
            ),
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"data":[{"b64_json":"$encoded"}]}""",
            ),
        )

        val result = adapter.generateImage(
            request = ImageGenerationRequest(
                requestId = "image-3",
                modelId = "gpt-image-2.6-sunburst",
                prompt = "Keep the boy, add realism",
                size = "1024x1024",
                quality = "medium",
                referenceImages = listOf(
                    ContentPart.Image(byteArrayOf(9, 8), "image/png", "ref.png"),
                ),
            ),
            credentials = credentials,
        )

        assertTrue(result is ProviderResult.Success)
        val first = server.takeRequest()
        val retry = server.takeRequest()
        assertEquals("/v1/images/edits", first.path)
        assertEquals("/v1/images/edits", retry.path)
        val firstBody = first.body.readUtf8()
        val retryBody = retry.body.readUtf8()
        assertTrue(firstBody.contains("quality"))
        assertTrue(firstBody.contains("size"))
        assertFalse(retryBody.contains("quality"))
        assertFalse(retryBody.contains("size"))
        assertTrue(retryBody.contains("image[]"))
    }

    @Test
    fun imageFailureKeepsProviderMessage() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(400).setBody(
                """{"error":{"message":"Image generation is not enabled for this model"}}""",
            ),
        )

        val result = adapter.generateImage(
            request = ImageGenerationRequest(
                requestId = "image-4",
                modelId = "gpt-image-2.6-sunburst",
                prompt = "A red bicycle",
            ),
            credentials = credentials,
        )

        val failure = (result as ProviderResult.Failure).failure
        assertTrue(failure is ProviderFailure.InvalidRequest)
        val detail = (failure as ProviderFailure.InvalidRequest).detail
        assertTrue(detail?.contains("not enabled") == true)
    }

    @Test
    fun validateUsesAuthenticatedModelsEndpoint() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":[]}"""))

        val result = adapter.validate(credentials)

        assertTrue(result is ProviderResult.Success)
        val recorded = server.takeRequest()
        assertEquals("/v1/models", recorded.path)
        assertEquals("Bearer sk-openai-test", recorded.getHeader("Authorization"))
    }

    @Test
    fun validateMapsUnauthorizedKey() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setBody(
                    """{"error":{"message":"Incorrect API key provided","type":"invalid_request_error","code":"invalid_api_key"}}""",
                ),
        )

        assertEquals(
            ProviderFailure.AuthInvalid,
            (adapter.validate(credentials) as ProviderResult.Failure).failure,
        )
    }

    @Test
    fun listImageModelsDiscoversGptImageAndDallE() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody(MODELS_JSON))

        val result = adapter.listImageModels(credentials)

        assertTrue(result is ProviderResult.Success)
        val models = (result as ProviderResult.Success).value
        assertEquals(3, models.size)
        assertFalse(models.any { it.modelId == "gpt-6.2-astra" })

        val gptImage = models.first { it.modelId == "gpt-image-2" }
        assertTrue(gptImage.supportsReferenceImages)
        assertTrue("16:9" in gptImage.aspectRatios)
        assertTrue("1024x1024" in gptImage.resolutions)
        assertTrue("high" in gptImage.qualities)
        assertFalse("xhigh" in gptImage.qualities)
        assertEquals(0.0132, gptImage.estimateCost("medium", "1024x1024")!!, 0.0001)

        val chatgpt = models.first { it.modelId == "chatgpt-image-latest" }
        assertTrue(chatgpt.supportsReferenceImages)
        assertEquals(listOf("1024x1024", "1536x1024", "1024x1536"), chatgpt.resolutions)
        assertEquals(listOf("low", "medium", "high"), chatgpt.qualities)

        val legacy = models.first { it.modelId == "dall-e-3" }
        assertEquals("DALL-E 3", legacy.displayName)
        assertFalse(legacy.supportsReferenceImages)
        assertEquals(listOf("1:1", "16:9", "9:16"), legacy.aspectRatios)
        assertEquals(
            listOf("1024x1024", "1792x1024", "1024x1792"),
            legacy.resolutions,
        )
        assertEquals(listOf("standard", "hd"), legacy.qualities)
        assertEquals(0.04, legacy.estimateCost("standard", "1024x1024")!!, 0.0001)
        assertEquals(0.16, legacy.estimateCost("hd", "1792x1024")!!, 0.0001)

        val recorded = server.takeRequest()
        assertEquals("/v1/models", recorded.path)
        assertEquals("Bearer sk-openai-test", recorded.getHeader("Authorization"))
    }

    @Test
    fun dallE3GenerationSendsSelectedSizeAndQuality() = runTest {
        val encoded = java.util.Base64.getEncoder().encodeToString(byteArrayOf(1, 2))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"data":[{"b64_json":"$encoded"}]}""",
            ),
        )

        val result = adapter.generateImage(
            request = ImageGenerationRequest(
                requestId = "image-dalle",
                modelId = "dall-e-3",
                prompt = "A landscape",
                size = "1792x1024",
                quality = "hd",
            ),
            credentials = credentials,
        )

        assertTrue(result is ProviderResult.Success)
        val recorded = server.takeRequest()
        assertEquals("/v1/images/generations", recorded.path)
        val body = recorded.body.readUtf8()
        assertTrue(body.contains("\"model\":\"dall-e-3\""))
        assertTrue(body.contains("\"size\":\"1792x1024\""))
        assertTrue(body.contains("\"quality\":\"hd\""))
    }

    @Test
    fun listModelsKeepsChatModelsAndMapsReasoning() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody(MODELS_JSON))

        val result = adapter.listModels(credentials)

        assertTrue(result is ProviderResult.Success)
        val models = (result as ProviderResult.Success).value
        assertEquals(4, models.size)
        assertFalse(models.any { it.modelId == "text-embedding-3-large" })
        assertFalse(models.any { it.modelId == "gpt-4o-audio-preview" })
        assertFalse(models.any { it.modelId == "whisper-1" })
        assertFalse(models.any { it.modelId == "gpt-image-2" })
        assertFalse(models.any { it.modelId == "dall-e-3" })

        val gpt6 = models.first { it.modelId == "gpt-6.2-astra" }
        assertEquals(Support.SUPPORTED, gpt6.support(Capability.REASONING))
        assertEquals(Support.SUPPORTED, gpt6.support(Capability.VISION))
        assertEquals(
            setOf(EffortLevel.LOW, EffortLevel.MEDIUM, EffortLevel.HIGH),
            gpt6.supportedEfforts,
        )
        assertEquals("high", gpt6.effortValues?.get(EffortLevel.HIGH))

        val gpt5 = models.first { it.modelId == "gpt-5.5" }
        assertEquals(Support.SUPPORTED, gpt5.support(Capability.REASONING))

        val gpt4o = models.first { it.modelId == "gpt-4o" }
        assertEquals(Support.UNSUPPORTED, gpt4o.support(Capability.REASONING))
        assertEquals(Support.SUPPORTED, gpt4o.support(Capability.VISION))
        assertEquals(null, gpt4o.effortValues)

        val o3 = models.first { it.modelId == "o3-mini" }
        assertEquals(Support.SUPPORTED, o3.support(Capability.REASONING))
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
            listOf(ChatStreamEvent.Usage(5, 2)),
            events.filterIsInstance<ChatStreamEvent.Usage>(),
        )
        assertTrue(events.last() is ChatStreamEvent.Completed)

        val recorded = server.takeRequest()
        assertEquals("/v1/chat/completions", recorded.path)
        assertEquals("Bearer sk-openai-test", recorded.getHeader("Authorization"))
        val body = recorded.body.readUtf8()
        assertTrue(body.contains("\"model\":\"gpt-6.2-astra\""))
        assertTrue(body.contains("\"stream\":true"))
        assertTrue(body.contains("\"reasoning_effort\":\"high\""))
        assertFalse(body.contains("\"reasoning\":{"))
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
            request(effort = EffortLevel.LOW, providerEffort = "low"),
            credentials,
        ).toList()

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"reasoning_effort\":\"low\""))
    }

    @Test
    fun streamMapsRateLimitAndContextErrors() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(429)
                .setHeader("Retry-After", "8")
                .setBody("""{"error":{"message":"Rate limit reached"}}"""),
        )
        assertEquals(
            ChatStreamEvent.Failed(ProviderFailure.RateLimited(8)),
            adapter.stream(request(), credentials).toList().last(),
        )

        server.enqueue(
            MockResponse().setResponseCode(400).setBody(
                """{"error":{"message":"This model's maximum context length is exceeded","type":"invalid_request_error"}}""",
            ),
        )
        assertEquals(
            ChatStreamEvent.Failed(ProviderFailure.ContextTooLarge),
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
            { "id": "gpt-6.2-astra", "object": "model", "owned_by": "openai", "shutdown_date": null },
            { "id": "gpt-5.5", "object": "model", "owned_by": "openai", "shutdown_date": null },
            { "id": "gpt-4o", "object": "model", "owned_by": "openai", "shutdown_date": null },
            { "id": "o3-mini", "object": "model", "owned_by": "openai", "shutdown_date": null },
            { "id": "text-embedding-3-large", "object": "model", "owned_by": "openai", "shutdown_date": null },
            { "id": "gpt-4o-audio-preview", "object": "model", "owned_by": "openai", "shutdown_date": null },
            { "id": "whisper-1", "object": "model", "owned_by": "openai", "shutdown_date": null },
            { "id": "gpt-image-2", "object": "model", "owned_by": "openai", "shutdown_date": null },
            { "id": "dall-e-3", "object": "model", "owned_by": "openai", "shutdown_date": null },
            { "id": "chatgpt-image-latest", "object": "model", "owned_by": "openai", "shutdown_date": null }
          ]
        }
        """

        private const val STREAM_BODY = """
data: {"choices":[{"delta":{"content":"Hello"}}]}

data: {"choices":[{"delta":{"content":" world"}}]}

data: {"choices":[{"delta":{},"finish_reason":"stop"}],"usage":{"prompt_tokens":5,"completion_tokens":2}}

data: [DONE]

"""
    }
}
