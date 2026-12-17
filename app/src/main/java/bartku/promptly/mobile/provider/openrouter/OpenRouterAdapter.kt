package bartku.promptly.mobile.provider.openrouter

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
import bartku.promptly.mobile.core.domain.GeneratedImage
import bartku.promptly.mobile.core.domain.GeneratedImages
import bartku.promptly.mobile.core.domain.ImageGenerationAdapter
import bartku.promptly.mobile.core.domain.ImageGenerationRequest
import bartku.promptly.mobile.core.domain.ImageModelInfo
import bartku.promptly.mobile.core.domain.ModelInfo
import bartku.promptly.mobile.core.domain.ProviderAdapter
import bartku.promptly.mobile.core.domain.ProviderCredentials
import bartku.promptly.mobile.core.domain.ProviderDescriptor
import bartku.promptly.mobile.core.domain.ProviderErrorMapper
import bartku.promptly.mobile.core.domain.ProviderFailure
import bartku.promptly.mobile.core.domain.ProviderResult
import bartku.promptly.mobile.core.domain.Support
import bartku.promptly.mobile.core.domain.ToolCallAccumulator
import bartku.promptly.mobile.core.domain.toJsonSchema
import java.io.IOException
import java.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

class OpenRouterAdapter(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl,
    private val appTitle: String = "Promptly Mobile",
) : ProviderAdapter, ImageGenerationAdapter {
    override val providerId: String = PROVIDER_ID

    override val descriptor = ProviderDescriptor(
        id = PROVIDER_ID,
        displayName = "OpenRouter",
        description = "Access many model providers with an OpenRouter API key.",
        authMethods = listOf(AuthMethod.API_KEY),
    )

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
        encodeDefaults = true
    }

    override suspend fun validate(credentials: ProviderCredentials?): ProviderResult<AccountIdentity> =
        withContext(Dispatchers.IO) {
            val key = apiKey(credentials)
                ?: return@withContext ProviderResult.Failure(ProviderFailure.AuthInvalid)
            val request = requestBuilder("key")
                .header("Authorization", "Bearer $key")
                .get()
                .build()
            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext ProviderResult.Failure(errorFor(response))
                    }
                    val body = runCatching {
                        json.decodeFromString<KeyEnvelope>(response.body.string())
                    }.getOrNull()
                    ProviderResult.Success(
                        AccountIdentity(
                            providerAccountId = null,
                            displayName = body?.data?.label?.takeIf { it.isNotBlank() }
                                ?: "OpenRouter",
                        ),
                    )
                }
            } catch (error: IOException) {
                ProviderResult.Failure(ProviderErrorMapper.fromThrowable(error))
            }
        }

    override suspend fun listModels(credentials: ProviderCredentials?): ProviderResult<List<ModelInfo>> =
        withContext(Dispatchers.IO) {
            val key = apiKey(credentials)
            val request = requestBuilder("models")
                .apply { if (key != null) header("Authorization", "Bearer $key") }
                .get()
                .build()
            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext ProviderResult.Failure(errorFor(response))
                    }
                    val body = runCatching {
                        json.decodeFromString<ModelsEnvelope>(response.body.string())
                    }.getOrNull()
                        ?: return@withContext ProviderResult.Failure(
                            ProviderFailure.Unknown("Invalid model catalogue response"),
                        )
                    ProviderResult.Success(body.data.mapNotNull { it.toModelInfo() })
                }
            } catch (error: IOException) {
                ProviderResult.Failure(ProviderErrorMapper.fromThrowable(error))
            }
        }

    override fun stream(
        request: ChatRequest,
        credentials: ProviderCredentials?,
    ): Flow<ChatStreamEvent> {
        val key = apiKey(credentials)
        return flow {
            if (key == null) {
                emit(ChatStreamEvent.Failed(ProviderFailure.AuthInvalid))
                return@flow
            }

            val unsupportedPart = request.messages
                .flatMap { it.parts }
                .firstOrNull { it is ContentPart.File }
            if (unsupportedPart != null) {
                emit(
                    ChatStreamEvent.Failed(
                        ProviderFailure.UnsupportedCapability(Capability.FILES),
                    ),
                )
                return@flow
            }

            val messages = chatMessages(request.messages)
            if (messages.isEmpty()) {
                emit(ChatStreamEvent.Failed(ProviderFailure.InvalidRequest()))
                return@flow
            }

            val tools = buildList {
                if (request.webSearch) {
                    add(buildJsonObject { put("type", "openrouter:web_search") })
                }
                request.tools.forEach { tool ->
                    add(
                        buildJsonObject {
                            put("type", "function")
                            putJsonObject("function") {
                                put("name", tool.name)
                                put("description", tool.description)
                                put("parameters", tool.toJsonSchema())
                            }
                        },
                    )
                }
            }
            val body = ChatRequestBody(
                model = request.modelId,
                messages = messages,
                stream = true,
                reasoning = request.effort?.let { effort ->
                    ReasoningBody(
                        effort = request.providerEffort
                            ?: effort.name.lowercase(),
                        exclude = true,
                    )
                },
                tools = tools.takeIf { it.isNotEmpty() },
            )
            val httpRequest = requestBuilder("chat", "completions")
                .header("Authorization", "Bearer $key")
                .header("Accept", "text/event-stream")
                .post(
                    json.encodeToString(body).toRequestBody(JSON_MEDIA_TYPE),
                )
                .build()

            val call = client.newCall(httpRequest)
            currentCoroutineContext().job.invokeOnCompletion { call.cancel() }

            var failed = false
            var sawDone = false
            var sawFinish = false
            val pendingToolCalls = linkedMapOf<Int, ToolCallAccumulator>()

            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        failed = true
                        emit(ChatStreamEvent.Failed(errorFor(response, request.modelId)))
                        return@use
                    }

                    emit(ChatStreamEvent.Started)
                    val source = response.body.source()
                    while (true) {
                        val line = source.readUtf8Line() ?: break
                        if (line.isBlank() || line.startsWith(":")) continue
                        if (!line.startsWith("data:")) continue
                        val payload = line.removePrefix("data:").trim()
                        if (payload == "[DONE]") {
                            sawDone = true
                            break
                        }
                        val chunk = runCatching {
                            json.decodeFromString<StreamChunk>(payload)
                        }.getOrNull() ?: continue

                        chunk.error?.let { error ->
                            failed = true
                            emit(ChatStreamEvent.Failed(apiError(error, request.modelId)))
                            return@use
                        }

                        val choice = chunk.choices?.firstOrNull()
                        val delta = choice?.delta
                        delta?.content?.takeIf { it.isNotEmpty() }?.let {
                            emit(ChatStreamEvent.TextDelta(it))
                        }
                        val reasoning = delta?.reasoning ?: delta?.reasoningContent
                        reasoning?.takeIf { it.isNotEmpty() }?.let {
                            emit(ChatStreamEvent.ReasoningDelta(it))
                        }
                        delta?.toolCalls?.forEach { toolCall ->
                            val index = toolCall.index ?: 0
                            pendingToolCalls.getOrPut(index) { ToolCallAccumulator() }
                                .update(
                                    id = toolCall.id,
                                    name = toolCall.function?.name,
                                    argumentsDelta = toolCall.function?.arguments,
                                )
                        }
                        chunk.usage?.let {
                            emit(
                                ChatStreamEvent.Usage(
                                    inputTokens = it.promptTokens,
                                    outputTokens = it.completionTokens,
                                ),
                            )
                        }
                        if (choice?.finishReason != null) {
                            sawFinish = true
                            if (choice.finishReason == "error") {
                                failed = true
                                emit(ChatStreamEvent.Failed(ProviderFailure.StreamInterrupted))
                                return@use
                            }
                        }
                    }
                }

                if (!failed) {
                    pendingToolCalls.toSortedMap().forEach { (index, accumulator) ->
                        accumulator.toEvent("call_$index")?.let {
                            emit(it)
                        }
                    }
                }
                when {
                    failed -> Unit
                    sawDone || sawFinish -> emit(ChatStreamEvent.Completed)
                    else -> emit(ChatStreamEvent.Failed(ProviderFailure.StreamInterrupted))
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: IOException) {
                if (!failed) {
                    if (sawDone || sawFinish) {
                        emit(ChatStreamEvent.Completed)
                    } else {
                        emit(ChatStreamEvent.Failed(ProviderErrorMapper.fromThrowable(error)))
                    }
                }
            }
        }.flowOn(Dispatchers.IO)
    }

    override fun supportsWebSearch(model: ModelInfo): Boolean =
        model.providerId == PROVIDER_ID &&
            model.support(Capability.TOOLS) == Support.SUPPORTED

    override fun imageModels(): List<ImageModelInfo> = OPENROUTER_IMAGE_MODELS

    override suspend fun listImageModels(
        credentials: ProviderCredentials?,
    ): ProviderResult<List<ImageModelInfo>> = withContext(Dispatchers.IO) {
        val key = apiKey(credentials)
        val request = requestBuilder("images", "models")
            .apply { if (key != null) header("Authorization", "Bearer $key") }
            .get()
            .build()
        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext ProviderResult.Failure(errorFor(response))
                }
                val body = runCatching {
                    json.decodeFromString<ImageModelsEnvelope>(response.body.string())
                }.getOrNull()
                    ?: return@withContext ProviderResult.Failure(
                        ProviderFailure.Unknown("Invalid image model catalogue response"),
                    )
                ProviderResult.Success(body.data.mapNotNull { it.toImageModelInfo() })
            }
        } catch (error: IOException) {
            ProviderResult.Failure(ProviderErrorMapper.fromThrowable(error))
        }
    }

    override suspend fun generateImage(
        request: ImageGenerationRequest,
        credentials: ProviderCredentials?,
    ): ProviderResult<GeneratedImages> = withContext(Dispatchers.IO) {
        val key = apiKey(credentials)
            ?: return@withContext ProviderResult.Failure(ProviderFailure.AuthInvalid)
        val body = buildJsonObject {
            put("model", request.modelId)
            put("prompt", request.prompt)
            put("n", request.count.coerceIn(1, 4))
            request.aspectRatio?.let { put("aspect_ratio", it) }
            request.resolution?.let { put("resolution", it) }
            request.size?.let { put("size", it) }
            request.quality?.let { put("quality", it) }
            if (request.referenceImages.isNotEmpty()) {
                putJsonArray("input_references") {
                    request.referenceImages.forEach { image ->
                        add(
                            buildJsonObject {
                                put("type", "image_url")
                                putJsonObject("image_url") {
                                    put(
                                        "url",
                                        "data:${image.mimeType};base64," +
                                            Base64.getEncoder().encodeToString(image.bytes),
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
        try {
            client.newCall(
                requestBuilder("images")
                    .header("Authorization", "Bearer $key")
                    .header("X-Title", appTitle)
                    .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build(),
            ).execute().use { response ->
                if (!response.isSuccessful) {
                    return@use ProviderResult.Failure(errorFor(response, request.modelId))
                }
                val root = runCatching {
                    json.parseToJsonElement(response.body.string()).jsonObject
                }.getOrNull()
                    ?: return@use ProviderResult.Failure(
                        ProviderFailure.Unknown("Invalid image response"),
                    )
                val images = root["data"]?.jsonArray?.mapNotNull { element ->
                    val item = element.jsonObject
                    val encoded = item["b64_json"]?.jsonPrimitive?.content
                        ?: return@mapNotNull null
                    val bytes = runCatching { Base64.getDecoder().decode(encoded) }.getOrNull()
                        ?: return@mapNotNull null
                    GeneratedImage(
                        bytes = bytes,
                        mimeType = item["media_type"]?.jsonPrimitive?.content ?: "image/png",
                    )
                }.orEmpty()
                if (images.isEmpty()) {
                    ProviderResult.Failure(ProviderFailure.Unknown("No image returned"))
                } else {
                    val cost = root["usage"]
                        ?.jsonObject
                        ?.get("cost")
                        ?.jsonPrimitive
                        ?.doubleOrNull
                    ProviderResult.Success(GeneratedImages(images, cost))
                }
            }
        } catch (error: IOException) {
            ProviderResult.Failure(ProviderErrorMapper.fromThrowable(error))
        }
    }

    private fun requestBuilder(vararg segments: String): Request.Builder {
        var url = baseUrl
        segments.forEach { segment ->
            url = url.newBuilder().addPathSegment(segment).build()
        }
        return Request.Builder()
            .url(url)
            .header("X-Title", appTitle)
    }

    private fun apiKey(credentials: ProviderCredentials?): String? =
        (credentials as? ProviderCredentials.ApiKey)?.key
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

    private fun chatMessages(messages: List<ChatMessage>): List<ChatMessageBody> = buildList {
        messages.forEach { message ->
            val text = message.parts
                .filterIsInstance<ContentPart.Text>()
                .joinToString("\n") { it.text }
            val images = if (message.role == DomainChatRole.USER) {
                message.parts.filterIsInstance<ContentPart.Image>()
            } else {
                emptyList()
            }
            val toolCalls = message.parts.filterIsInstance<ContentPart.ToolCall>()
            val toolResults = message.parts.filterIsInstance<ContentPart.ToolResult>()
            when {
                toolResults.isNotEmpty() -> toolResults.forEach { result ->
                    add(
                        ChatMessageBody(
                            role = "tool",
                            content = JsonPrimitive(result.content),
                            toolCallId = result.callId,
                        ),
                    )
                }
                message.role == DomainChatRole.ASSISTANT && toolCalls.isNotEmpty() -> {
                    add(
                        ChatMessageBody(
                            role = "assistant",
                            content = text.takeIf { it.isNotBlank() }?.let(::JsonPrimitive),
                            toolCalls = toolCalls.map { call ->
                                OpenRouterToolCall(
                                    id = call.id,
                                    type = "function",
                                    function = OpenRouterFunctionCall(
                                        name = call.name,
                                        arguments = call.arguments,
                                    ),
                                )
                            },
                        ),
                    )
                }
                text.isNotBlank() || images.isNotEmpty() -> {
                    add(
                        ChatMessageBody(
                            role = message.role.name.lowercase(),
                            content = contentFor(text, images),
                        ),
                    )
                }
            }
        }
    }

    private fun contentFor(
        text: String,
        images: List<ContentPart.Image>,
    ): JsonElement {
        if (images.isEmpty()) return JsonPrimitive(text)
        return buildJsonArray {
            if (text.isNotBlank()) {
                add(
                    buildJsonObject {
                        put("type", "text")
                        put("text", text)
                    },
                )
            }
            images.forEach { image ->
                add(
                    buildJsonObject {
                        put("type", "image_url")
                        put(
                            "image_url",
                            buildJsonObject {
                                put(
                                    "url",
                                    "data:${image.mimeType};base64," +
                                        Base64.getEncoder().encodeToString(image.bytes),
                                )
                            },
                        )
                    },
                )
            }
        }
    }

    private fun errorFor(response: Response, modelId: String? = null): ProviderFailure {
        val retryAfter = response.header("Retry-After")?.toLongOrNull()
        val message = runCatching {
            json.decodeFromString<ErrorEnvelope>(response.body.string()).error?.message
        }.getOrNull()
        return mapHttpError(response.code, message, retryAfter, modelId)
    }

    private fun apiError(error: ErrorData, modelId: String?): ProviderFailure {
        val message = error.message
        return if (error.code != null) {
            mapHttpError(error.code, message, null, modelId)
        } else {
            ProviderFailure.Unknown(ProviderErrorMapper.sanitize(message))
        }
    }

    private fun mapHttpError(
        code: Int,
        message: String?,
        retryAfterSeconds: Long?,
        modelId: String?,
    ): ProviderFailure {
        val lower = message?.lowercase().orEmpty()
        return when {
            code == 401 -> if ("expire" in lower) {
                ProviderFailure.AuthExpired
            } else {
                ProviderFailure.AuthInvalid
            }
            code == 402 -> ProviderFailure.QuotaExceeded
            code == 403 && listOf("limit", "budget", "credit", "spend").any(lower::contains) ->
                ProviderFailure.QuotaExceeded
            code == 403 && "region" in lower ->
                ProviderFailure.ModelUnavailable(modelId.orEmpty())
            code == 403 -> ProviderFailure.AuthInvalid
            code == 404 -> ProviderFailure.ModelUnavailable(modelId.orEmpty())
            code == 408 -> ProviderFailure.Timeout
            code == 429 -> ProviderFailure.RateLimited(retryAfterSeconds)
            code == 400 && listOf(
                "context",
                "too long",
                "maximum context",
                "token limit",
            ).any(lower::contains) -> ProviderFailure.ContextTooLarge
            code == 400 && "model" in lower && ("not found" in lower || "unavailable" in lower) ->
                ProviderFailure.ModelUnavailable(modelId.orEmpty())
            code in 400..499 -> ProviderFailure.InvalidRequest(
                ProviderErrorMapper.sanitize(message),
            )
            code in 500..599 -> ProviderFailure.ServerError(code)
            else -> ProviderFailure.Unknown(ProviderErrorMapper.sanitize(message))
        }
    }

    private fun OpenRouterModel.toModelInfo(): ModelInfo? {
        val inputModalities = architecture?.inputModalities
            .orEmpty()
            .mapNotNull { modality -> parseModality(modality) }
            .toSet()
            .ifEmpty { setOf(ContentModality.TEXT) }
        val outputModalities = architecture?.outputModalities
            .orEmpty()
            .mapNotNull { modality -> parseModality(modality) }
            .toSet()
            .ifEmpty { setOf(ContentModality.TEXT) }
        if (ContentModality.TEXT !in outputModalities) return null

        val parameters = supportedParameters.orEmpty().map { it.lowercase() }
        val reasoningObject = reasoning
        val reasoningSupported = reasoningObject != null ||
            parameters.any { it == "reasoning" || it == "reasoning_effort" || it == "include_reasoning" }
        val rawEfforts = reasoningObject?.supportedEfforts?.mapNotNull { it?.lowercase() }
        val effortValues = rawEfforts?.let { values ->
            buildMap {
                values.firstOrNull { it == "minimal" }?.let { put(EffortLevel.MINIMAL, it) }
                values.firstOrNull { it == "low" }?.let { put(EffortLevel.LOW, it) }
                values.firstOrNull { it == "medium" }?.let { put(EffortLevel.MEDIUM, it) }
                values.firstOrNull { it == "high" }?.let { put(EffortLevel.HIGH, it) }
                (values.firstOrNull { it == "max" }
                    ?: values.firstOrNull { it == "xhigh" })
                    ?.let { put(EffortLevel.MAX, it) }
            }
        }

        val reasoningCapability = when {
            !reasoningSupported -> Support.UNSUPPORTED
            effortValues != null && effortValues.isEmpty() -> Support.UNSUPPORTED
            else -> Support.SUPPORTED
        }
        val visionSupported = ContentModality.IMAGE in inputModalities
        val filesSupported = ContentModality.FILE in inputModalities

        return ModelInfo(
            providerId = PROVIDER_ID,
            modelId = id,
            displayName = name?.takeIf { it.isNotBlank() } ?: id,
            description = description,
            contextWindow = contextLength,
            maxOutputTokens = topProvider?.maxCompletionTokens,
            inputModalities = inputModalities,
            outputModalities = outputModalities,
            capabilities = mapOf(
                Capability.STREAMING to Support.SUPPORTED,
                Capability.VISION to if (visionSupported) Support.SUPPORTED else Support.UNSUPPORTED,
                Capability.FILES to if (filesSupported) Support.SUPPORTED else Support.UNSUPPORTED,
                Capability.PDF to if (filesSupported) Support.UNKNOWN else Support.UNSUPPORTED,
                Capability.REASONING to reasoningCapability,
                Capability.TOOLS to if ("tools" in parameters) {
                    Support.SUPPORTED
                } else {
                    Support.UNSUPPORTED
                },
                Capability.WEB_SEARCH to if ("tools" in parameters) {
                    Support.SUPPORTED
                } else {
                    Support.UNSUPPORTED
                },
            ),
            effortValues = effortValues,
            defaultEffort = parseEffort(reasoningObject?.defaultEffort),
        )
    }

    private fun OpenRouterImageModel.toImageModelInfo(): ImageModelInfo? {
        val params = supportedParameters.orEmpty()
        val inputs = architecture?.inputModalities
            .orEmpty()
            .mapNotNull(::parseModality)
            .toSet()
        val referenceRange = params["input_references"]
        val maxReferences = referenceRange?.max ?: 0
        val supportsReferences = maxReferences > 0 &&
            ContentModality.IMAGE in inputs
        return ImageModelInfo(
            providerId = PROVIDER_ID,
            modelId = id,
            displayName = imageDisplayName(name, id),
            description = description?.let(::shortenImageDescription),
            supportsReferenceImages = supportsReferences,
            minReferenceImages = if (supportsReferences) referenceRange?.min ?: 0 else 0,
            aspectRatios = params["aspect_ratio"]?.values.orEmpty().distinct(),
            resolutions = params["resolution"]?.values.orEmpty().distinct(),
            qualities = params["quality"]?.values.orEmpty().distinct(),
            maxImages = (params["n"]?.max ?: 1).coerceAtLeast(1),
        )
    }

    private fun imageDisplayName(name: String?, id: String): String {
        val trimmed = name?.trim().orEmpty()
        if (trimmed.isEmpty()) return id.substringAfter('/')
        return if (": " in trimmed) trimmed.substringAfter(": ") else trimmed
    }

    private fun shortenImageDescription(value: String): String {
        val normalized = value.replace(Regex("\\s+"), " ").trim()
        return if (normalized.length <= 220) normalized else normalized.take(219).trimEnd() + "…"
    }

    private fun parseModality(value: String?): ContentModality? = when (value?.lowercase()) {
        "text" -> ContentModality.TEXT
        "image" -> ContentModality.IMAGE
        "file" -> ContentModality.FILE
        else -> null
    }

    private fun parseEffort(value: String?): EffortLevel? = when (value?.lowercase()) {
        "minimal", "low" -> EffortLevel.LOW
        "medium" -> EffortLevel.MEDIUM
        "high", "xhigh", "max" -> EffortLevel.HIGH
        else -> null
    }

    companion object {
        const val PROVIDER_ID = "openrouter"
        private val OPENROUTER_IMAGE_MODELS = listOf(
            ImageModelInfo(
                providerId = PROVIDER_ID,
                modelId = "openai/gpt-image-2.5-sunburst",
                displayName = "GPT Image 2.5 Sunburst",
                description = "OpenAI image generation and edits via OpenRouter.",
                supportsReferenceImages = true,
                aspectRatios = listOf("1:1", "3:2", "2:3", "16:9", "9:16"),
                resolutions = listOf("1K", "2K", "4K"),
                qualities = listOf("low", "medium", "high"),
                maxImages = 4,
                costs = mapOf("low" to 0.0132, "medium" to 0.0435, "high" to 0.0527),
                sizeMultipliers = mapOf("2K" to 2.0, "4K" to 4.0),
            ),
            ImageModelInfo(
                providerId = PROVIDER_ID,
                modelId = "google/gemini-nano-banana-2.1",
                displayName = "Nano Banana 2.1",
                description = "Gemini image generation with edits.",
                supportsReferenceImages = true,
                aspectRatios = listOf(
                    "1:1", "1:4", "1:8", "2:3", "3:2", "3:4", "4:1",
                    "4:3", "4:5", "5:4", "8:1", "9:16", "16:9", "21:9",
                ),
                resolutions = listOf("1K", "2K", "4K"),
                costs = mapOf("1K" to 0.0336, "2K" to 0.0504, "4K" to 0.113),
            ),
            ImageModelInfo(
                providerId = PROVIDER_ID,
                modelId = "google/gemini-3.1-flash-image",
                displayName = "Nano Banana 2",
                description = "Higher-quality Gemini image generation.",
                supportsReferenceImages = true,
                aspectRatios = listOf(
                    "1:1", "1:4", "1:8", "2:3", "3:2", "3:4", "4:1",
                    "4:3", "4:5", "5:4", "8:1", "9:16", "16:9", "21:9",
                ),
                resolutions = listOf("1K", "2K", "4K"),
                costs = mapOf("1K" to 0.067, "2K" to 0.101, "4K" to 0.151),
            ),
            ImageModelInfo(
                providerId = PROVIDER_ID,
                modelId = "black-forest-labs/flux.2-pro",
                displayName = "FLUX.2 Pro",
                description = "Detailed open image generation via OpenRouter.",
                supportsReferenceImages = true,
                aspectRatios = listOf("1:1", "16:9", "9:16", "4:3", "3:4"),
                resolutions = listOf("1K", "2K"),
                costs = mapOf("1K" to 0.03, "2K" to 0.06),
            ),
        )
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
