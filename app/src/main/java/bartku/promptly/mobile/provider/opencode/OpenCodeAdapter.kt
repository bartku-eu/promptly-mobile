package bartku.promptly.mobile.provider.opencode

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
import bartku.promptly.mobile.core.domain.isToolsReasoningConflictError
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

class OpenCodeAdapter(
    private val client: OkHttpClient,
    private val inferenceBaseUrl: HttpUrl,
    private val consoleBaseUrl: HttpUrl,
) : ProviderAdapter, ImageGenerationAdapter {
    override val providerId: String = PROVIDER_ID

    override val descriptor = ProviderDescriptor(
        id = PROVIDER_ID,
        displayName = "OpenCode",
        description = "Use an OpenCode Console API key. Go subscriptions are not used from this client.",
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
            try {
                client.newCall(
                    consoleRequest("api", "v1", "models")
                        .header("Authorization", "Bearer $key")
                        .get()
                        .build(),
                ).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext ProviderResult.Failure(errorFor(response))
                    }
                    ProviderResult.Success(
                        AccountIdentity(
                            providerAccountId = null,
                            displayName = "OpenCode",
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
                ?: return@withContext ProviderResult.Failure(ProviderFailure.AuthInvalid)
            try {
                client.newCall(
                    inferenceRequest("v1", "models")
                        .header("Authorization", "Bearer $key")
                        .get()
                        .build(),
                ).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext ProviderResult.Failure(errorFor(response))
                    }
                    val parsed = runCatching {
                        json.decodeFromString<OpenCodeModelsEnvelope>(response.body.string())
                    }.getOrNull()
                        ?: return@withContext ProviderResult.Failure(
                            ProviderFailure.Unknown("Invalid model catalogue response"),
                        )
                    ProviderResult.Success(
                        parsed.data
                            .asSequence()
                            .filter(::isUsableChatModel)
                            .map(::modelInfo)
                            .toList(),
                    )
                }
            } catch (error: IOException) {
                ProviderResult.Failure(ProviderErrorMapper.fromThrowable(error))
            }
        }

    override suspend fun listImageModels(
        credentials: ProviderCredentials?,
    ): ProviderResult<List<ImageModelInfo>> = withContext(Dispatchers.IO) {
        val key = apiKey(credentials)
            ?: return@withContext ProviderResult.Failure(ProviderFailure.AuthInvalid)
        try {
            client.newCall(
                inferenceRequest("v1", "models")
                    .header("Authorization", "Bearer $key")
                    .get()
                    .build(),
            ).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext ProviderResult.Failure(errorFor(response))
                }
                val parsed = runCatching {
                    json.decodeFromString<OpenCodeModelsEnvelope>(response.body.string())
                }.getOrNull()
                    ?: return@withContext ProviderResult.Failure(
                        ProviderFailure.Unknown("Invalid image model catalogue response"),
                    )
                ProviderResult.Success(
                    parsed.data
                        .asSequence()
                        .filter(::isImageModel)
                        .map(::imageModelInfo)
                        .toList(),
                )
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

            val tools = if (request.tools.isNotEmpty()) {
                request.tools.map { tool ->
                    buildJsonObject {
                        put("type", "function")
                        putJsonObject("function") {
                            put("name", tool.name)
                            put("description", tool.description)
                            put("parameters", tool.toJsonSchema())
                        }
                    }
                }
            } else {
                null
            }
            var reasoningEffort = request.effort?.let { effort ->
                request.providerEffort ?: effort.name.lowercase()
            }
            var canRetryWithoutReasoning = tools != null && reasoningEffort != null
            var failed = false
            var sawDone = false
            var sawFinish = false
            val pendingToolCalls = linkedMapOf<Int, ToolCallAccumulator>()

            try {
                var finished = false
                while (!finished) {
                    pendingToolCalls.clear()
                    val body = OpenCodeChatRequest(
                        model = request.modelId,
                        messages = messages,
                        stream = true,
                        reasoningEffort = reasoningEffort,
                        tools = tools,
                    )
                    val httpRequest = inferenceRequest("openai", "v1", "chat", "completions")
                        .header("Authorization", "Bearer $key")
                        .header("Accept", "text/event-stream")
                        .post(
                            json.encodeToString(body).toRequestBody(JSON_MEDIA_TYPE),
                        )
                        .build()
                    val call = client.newCall(httpRequest)
                    currentCoroutineContext().job.invokeOnCompletion { call.cancel() }
                    var retry = false
                    call.execute().use { response ->
                        if (!response.isSuccessful) {
                            val message = readErrorMessage(response)
                            if (
                                canRetryWithoutReasoning &&
                                isToolsReasoningConflictError(message)
                            ) {
                                retry = true
                                canRetryWithoutReasoning = false
                                reasoningEffort = "none"
                            } else {
                                failed = true
                                emit(
                                    ChatStreamEvent.Failed(
                                        mapHttpError(
                                            response.code,
                                            message,
                                            response.header("Retry-After")?.toLongOrNull(),
                                            request.modelId,
                                        ),
                                    ),
                                )
                            }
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
                                json.decodeFromString<OpenCodeStreamChunk>(payload)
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
                            }
                        }
                    }
                    if (!retry) finished = true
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

    override fun imageModels(): List<ImageModelInfo> = OPENCODE_IMAGE_MODELS

    override suspend fun generateImage(
        request: ImageGenerationRequest,
        credentials: ProviderCredentials?,
    ): ProviderResult<GeneratedImages> = withContext(Dispatchers.IO) {
        val key = apiKey(credentials)
            ?: return@withContext ProviderResult.Failure(ProviderFailure.AuthInvalid)
        val isGemini = request.modelId.startsWith("gemini-")
        val isGrok = request.modelId.startsWith("grok-")
        val isGrokEdit = isGrok && request.referenceImages.isNotEmpty()
        val body = if (isGemini) {
            buildJsonObject {
                putJsonArray("contents") {
                    add(
                        buildJsonObject {
                            put("role", "user")
                            putJsonArray("parts") {
                                add(buildJsonObject { put("text", request.prompt) })
                                request.referenceImages.forEach { image ->
                                    add(
                                        buildJsonObject {
                                            putJsonObject("inlineData") {
                                                put("mimeType", image.mimeType)
                                                put(
                                                    "data",
                                                    Base64.getEncoder().encodeToString(image.bytes),
                                                )
                                            }
                                        },
                                    )
                                }
                            }
                        },
                    )
                }
                putJsonObject("generationConfig") {
                    putJsonArray("responseModalities") {
                        add(JsonPrimitive("IMAGE"))
                    }
                    if (request.aspectRatio != null || request.resolution != null) {
                        putJsonObject("imageConfig") {
                            request.aspectRatio?.let { put("aspectRatio", it) }
                            request.resolution?.let { put("imageSize", it) }
                        }
                    }
                }
            }
        } else if (isGrokEdit) {
            buildJsonObject {
                put("model", request.modelId)
                put("prompt", request.prompt)
                put("n", request.count.coerceIn(1, 4))
                put("response_format", "b64_json")
                request.aspectRatio?.let { put("aspect_ratio", it) }
                request.resolution?.let { put("resolution", it.lowercase()) }
                request.quality?.let { put("quality", it) }
                val images = request.referenceImages.map { image ->
                    "data:${image.mimeType};base64," +
                        Base64.getEncoder().encodeToString(image.bytes)
                }
                if (images.size == 1) {
                    putJsonObject("image") { put("url", images.single()) }
                } else {
                    putJsonArray("images") {
                        images.forEach { url -> add(buildJsonObject { put("url", url) }) }
                    }
                }
            }
        } else {
            buildJsonObject {
                put("model", request.modelId)
                put("prompt", request.prompt)
                put("n", request.count.coerceIn(1, 4))
                request.size?.let { put("size", it) }
                request.quality?.let { put("quality", it) }
                if (isGrok) {
                    put("response_format", "b64_json")
                    request.aspectRatio?.let { put("aspect_ratio", it) }
                    request.resolution?.let { put("resolution", it.lowercase()) }
                }
                if (request.referenceImages.isNotEmpty() && !isGrok) {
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
        }
        val url = when {
            isGemini -> inferenceBaseUrl.resolve(
                "google/v1beta/models/${request.modelId}:generateContent",
            )
            isGrokEdit -> inferenceBaseUrl.resolve("xai/v1/images/edits")
            isGrok -> inferenceBaseUrl.resolve("xai/v1/images/generations")
            else -> inferenceBaseUrl.resolve("openai/v1/images/generations")
        } ?: return@withContext ProviderResult.Failure(
            ProviderFailure.ModelUnavailable(request.modelId),
        )

        try {
            client.newCall(
                Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $key")
                    .header("Content-Type", "application/json")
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
                val images = if (isGemini) {
                    root["candidates"]
                        ?.jsonArray
                        ?.firstOrNull()
                        ?.jsonObject
                        ?.get("content")
                        ?.jsonObject
                        ?.get("parts")
                        ?.jsonArray
                        ?.mapNotNull { part ->
                            val inline = part.jsonObject["inlineData"]?.jsonObject
                                ?: part.jsonObject["inline_data"]?.jsonObject
                                ?: return@mapNotNull null
                            val encoded = inline["data"]?.jsonPrimitive?.content
                                ?: return@mapNotNull null
                            GeneratedImage(
                                bytes = Base64.getDecoder().decode(encoded),
                                mimeType = inline["mimeType"]?.jsonPrimitive?.content
                                    ?: "image/png",
                            )
                        }
                        .orEmpty()
                } else {
                    root["data"]?.jsonArray?.mapNotNull { element ->
                        val encoded = element.jsonObject["b64_json"]
                            ?.jsonPrimitive?.content
                            ?: return@mapNotNull null
                        GeneratedImage(
                            bytes = Base64.getDecoder().decode(encoded),
                            mimeType = element.jsonObject["media_type"]
                                ?.jsonPrimitive?.content
                                ?: "image/png",
                        )
                    }.orEmpty()
                }
                if (images.isEmpty()) {
                    ProviderResult.Failure(ProviderFailure.Unknown("No image returned"))
                } else {
                    ProviderResult.Success(GeneratedImages(images))
                }
            }
        } catch (error: IOException) {
            ProviderResult.Failure(ProviderErrorMapper.fromThrowable(error))
        }
    }

    private fun inferenceRequest(vararg segments: String): Request.Builder {
        var url = inferenceBaseUrl
        segments.forEach { segment ->
            url = url.newBuilder().addPathSegment(segment).build()
        }
        return Request.Builder().url(url)
    }

    private fun consoleRequest(vararg segments: String): Request.Builder {
        var url = consoleBaseUrl
        segments.forEach { segment ->
            url = url.newBuilder().addPathSegment(segment).build()
        }
        return Request.Builder().url(url)
    }

    private fun apiKey(credentials: ProviderCredentials?): String? =
        (credentials as? ProviderCredentials.ApiKey)?.key
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

    private fun chatMessages(messages: List<ChatMessage>): List<OpenCodeMessage> = buildList {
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
                        OpenCodeMessage(
                            role = "tool",
                            content = JsonPrimitive(result.content),
                            toolCallId = result.callId,
                        ),
                    )
                }
                message.role == DomainChatRole.ASSISTANT && toolCalls.isNotEmpty() -> {
                    add(
                        OpenCodeMessage(
                            role = "assistant",
                            content = text.takeIf { it.isNotBlank() }?.let(::JsonPrimitive),
                            toolCalls = toolCalls.map { call ->
                                OpenCodeToolCall(
                                    id = call.id,
                                    type = "function",
                                    function = OpenCodeFunctionCall(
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
                        OpenCodeMessage(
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

    private fun readErrorMessage(response: okhttp3.Response): String? = runCatching {
        json.decodeFromString<OpenCodeErrorEnvelope>(response.body.string())
            .error?.message
    }.getOrNull()

    private fun errorFor(
        response: okhttp3.Response,
        modelId: String? = null,
    ): ProviderFailure {
        val retryAfter = response.header("Retry-After")?.toLongOrNull()
        val message = readErrorMessage(response)
        return mapHttpError(response.code, message, retryAfter, modelId)
    }

    private fun apiError(error: OpenCodeError, modelId: String?): ProviderFailure {
        val message = error.message
        return if (message != null) {
            mapHttpError(400, message, null, modelId)
        } else {
            ProviderFailure.Unknown(null)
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
            code == 403 && listOf("quota", "billing", "credit", "limit", "free").any(lower::contains) ->
                ProviderFailure.QuotaExceeded
            code == 403 -> ProviderFailure.AuthInvalid
            code == 404 -> ProviderFailure.ModelUnavailable(modelId.orEmpty())
            code == 408 -> ProviderFailure.Timeout
            code == 413 -> ProviderFailure.ContextTooLarge
            code == 429 -> ProviderFailure.RateLimited(retryAfterSeconds)
            code == 400 && listOf(
                "context",
                "too long",
                "maximum context",
                "token limit",
            ).any(lower::contains) -> ProviderFailure.ContextTooLarge
            code in 400..499 -> ProviderFailure.InvalidRequest(
                ProviderErrorMapper.sanitize(message),
            )
            code in 500..599 -> ProviderFailure.ServerError(code)
            else -> ProviderFailure.Unknown(ProviderErrorMapper.sanitize(message))
        }
    }

    private fun isUsableChatModel(model: OpenCodeModel): Boolean {
        if (model.type?.lowercase() != "chat") return false
        val outputs = model.modalities?.output.orEmpty()
        if (outputs.any(::isImageModality)) return false
        if (outputs.none { it == "text" }) return false
        return isPaidModel(model)
    }

    private fun isImageModel(model: OpenCodeModel): Boolean =
        model.modalities?.output.orEmpty().any(::isImageModality)

    private fun isImageModality(value: String): Boolean {
        val normalized = value.lowercase()
        return normalized == "image" || normalized.startsWith("image/")
    }

    private fun imageModelInfo(model: OpenCodeModel): ImageModelInfo {
        val normalized = model.id.lowercase()
        val inputs = model.modalities?.input.orEmpty()
        val supportsReferences = inputs.any(::isImageModality)
        val aspects: List<String>
        val resolutions: List<String>
        val qualities: List<String>
        val maxImages: Int
        val costs: Map<String, Double>
        when {
            "gpt-image" in normalized -> {
                aspects = listOf("1:1", "3:2", "2:3")
                resolutions = listOf("1024x1024", "1536x1024", "1024x1536")
                qualities = listOf("low", "medium", "high")
                maxImages = 1
                costs = mapOf("low" to 1.0, "medium" to 1.0, "high" to 1.0)
            }
            normalized.startsWith("gemini-") || "nano-banana" in normalized -> {
                aspects = OPENCODE_GEMINI_ASPECTS
                resolutions = listOf("1K", "2K", "4K")
                qualities = emptyList()
                maxImages = 1
                costs = mapOf("1K" to 0.0336, "2K" to 0.0504, "4K" to 0.113)
            }
            normalized.startsWith("grok-") -> {
                aspects = listOf("1:1", "16:9", "9:16")
                resolutions = listOf("1K")
                qualities = emptyList()
                maxImages = 1
                costs = mapOf("1K" to 0.04)
            }
            else -> {
                aspects = listOf("1:1")
                resolutions = listOf("1K")
                qualities = emptyList()
                maxImages = 1
                costs = mapOf("default" to 0.05)
            }
        }
        return ImageModelInfo(
            providerId = PROVIDER_ID,
            modelId = model.id,
            displayName = model.name?.takeIf { it.isNotBlank() } ?: model.id,
            description = model.description?.let(::shortenImageDescription),
            supportsReferenceImages = supportsReferences,
            aspectRatios = aspects,
            resolutions = resolutions,
            qualities = qualities,
            maxImages = maxImages,
            costs = costs,
        )
    }

    private fun shortenImageDescription(value: String): String {
        val normalized = value.replace(Regex("\\s+"), " ").trim()
        return if (normalized.length <= 220) normalized else normalized.take(219).trimEnd() + "…"
    }

    private fun isPaidModel(model: OpenCodeModel): Boolean {
        val textCost = model.cost?.text ?: return true
        val input = textCost.input?.price ?: 0.0
        val output = textCost.output?.price ?: 0.0
        return input > 0.0 || output > 0.0
    }

    private fun modelInfo(model: OpenCodeModel): ModelInfo {
        val inputs = model.modalities?.input.orEmpty()
        val vision = inputs.any { it == "image" || it.startsWith("image/") }
        val pdf = inputs.any { it == "application/pdf" || it == "file" }
        val reasoning = model.capabilities?.reasoning
        val effortValues = if (reasoning?.supported == true) {
            val raw = reasoning.effort.orEmpty().map { it.lowercase() }.toSet()
            buildMap {
                if ("minimal" in raw) put(EffortLevel.MINIMAL, "minimal")
                if ("low" in raw) put(EffortLevel.LOW, "low")
                if ("medium" in raw) put(EffortLevel.MEDIUM, "medium")
                if ("high" in raw) put(EffortLevel.HIGH, "high")
                if ("max" in raw) {
                    put(EffortLevel.MAX, "max")
                } else if ("xhigh" in raw) {
                    put(EffortLevel.MAX, "xhigh")
                }
            }
        } else {
            emptyMap()
        }

        return ModelInfo(
            providerId = PROVIDER_ID,
            modelId = model.id,
            displayName = model.name?.takeIf { it.isNotBlank() } ?: model.id,
            description = model.description,
            contextWindow = model.limit?.context ?: model.limit?.input,
            maxOutputTokens = model.limit?.output,
            inputModalities = buildSet {
                add(ContentModality.TEXT)
                if (vision) add(ContentModality.IMAGE)
                if (pdf) add(ContentModality.FILE)
            },
            outputModalities = setOf(ContentModality.TEXT),
            capabilities = mapOf(
                Capability.STREAMING to Support.SUPPORTED,
                Capability.VISION to if (vision) Support.SUPPORTED else Support.UNSUPPORTED,
                Capability.FILES to if (pdf) Support.SUPPORTED else Support.UNSUPPORTED,
                Capability.PDF to if (pdf) Support.SUPPORTED else Support.UNSUPPORTED,
                Capability.REASONING to if (effortValues.isNotEmpty()) {
                    Support.SUPPORTED
                } else {
                    Support.UNSUPPORTED
                },
                Capability.TOOLS to if (model.capabilities?.tools?.supported == true) {
                    Support.SUPPORTED
                } else {
                    Support.UNSUPPORTED
                },
            ),
            effortValues = if (effortValues.isEmpty()) null else effortValues,
            inputCostPerMillionUsd = model.cost?.text?.input?.price,
            outputCostPerMillionUsd = model.cost?.text?.output?.price,
        )
    }

    companion object {
        const val PROVIDER_ID = "opencode"
        private val OPENCODE_GEMINI_ASPECTS = listOf(
            "1:1", "1:4", "1:8", "2:3", "3:2", "3:4", "4:1",
            "4:3", "4:5", "5:4", "8:1", "9:16", "16:9", "21:9",
        )
        private val OPENCODE_IMAGE_MODELS = listOf(
            ImageModelInfo(
                providerId = PROVIDER_ID,
                modelId = "gpt-image-2.5-sunburst",
                displayName = "GPT Image 2.5 Sunburst",
                description = "OpenAI image generation via OpenCode Console. Billed at $1/image plus token usage.",
                supportsReferenceImages = true,
                aspectRatios = listOf("1:1", "3:2", "2:3"),
                resolutions = listOf("1024x1024", "1536x1024", "1024x1536"),
                qualities = listOf("low", "medium", "high"),
                maxImages = 1,
                costs = mapOf("low" to 1.0, "medium" to 1.0, "high" to 1.0),
            ),
            ImageModelInfo(
                providerId = PROVIDER_ID,
                modelId = "gemini-nano-banana-2.1",
                displayName = "Nano Banana 2.1",
                description = "Gemini image generation through OpenCode Console.",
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
                modelId = "grok-imagine-image-2.0",
                displayName = "Grok Imagine 2.0",
                description = "xAI image generation through OpenCode Console.",
                supportsReferenceImages = true,
                aspectRatios = listOf("1:1", "16:9", "9:16"),
                resolutions = listOf("1K"),
                costs = mapOf("1K" to 0.04),
            ),
        )
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
