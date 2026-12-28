package bartku.promptly.mobile.provider.gemini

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
import bartku.promptly.mobile.core.domain.WebSource
import bartku.promptly.mobile.core.domain.toGeminiJsonSchema
import java.io.IOException
import java.util.Base64
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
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

class GeminiAdapter(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl,
) : ProviderAdapter, ImageGenerationAdapter {
    override val providerId: String = PROVIDER_ID
    override val descriptor = ProviderDescriptor(
        id = PROVIDER_ID,
        displayName = "Google Gemini",
        description = "Use a Gemini API key from Google AI Studio.",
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
                    requestBuilder("models", limitPageSize = 1)
                        .header("x-goog-api-key", key)
                        .get()
                        .build(),
                ).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext ProviderResult.Failure(errorFor(response))
                    }
                    ProviderResult.Success(
                        AccountIdentity(
                            providerAccountId = null,
                            displayName = "Google Gemini",
                        ),
                    )
                }
            } catch (error: IOException) {
                ProviderResult.Failure(ProviderErrorMapper.fromThrowable(error))
            }
        }

    override suspend fun listModels(credentials: ProviderCredentials?): ProviderResult<List<ModelInfo>> =
        withContext(Dispatchers.IO) {
            when (val fetched = fetchGeminiModels(credentials)) {
                is ProviderResult.Success -> ProviderResult.Success(
                    fetched.value.mapNotNull(::modelInfo),
                )
                is ProviderResult.Failure -> fetched
            }
        }

    override suspend fun listImageModels(
        credentials: ProviderCredentials?,
    ): ProviderResult<List<ImageModelInfo>> = withContext(Dispatchers.IO) {
        when (val fetched = fetchGeminiModels(credentials)) {
            is ProviderResult.Success -> ProviderResult.Success(
                fetched.value.mapNotNull(::imageModelInfo),
            )
            is ProviderResult.Failure -> fetched
        }
    }

    private suspend fun fetchGeminiModels(
        credentials: ProviderCredentials?,
    ): ProviderResult<List<GeminiModel>> = withContext(Dispatchers.IO) {
        val key = apiKey(credentials)
            ?: return@withContext ProviderResult.Failure(ProviderFailure.AuthInvalid)
        try {
            client.newCall(
                requestBuilder("models", limitPageSize = 1000)
                    .header("x-goog-api-key", key)
                    .get()
                    .build(),
            ).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext ProviderResult.Failure(errorFor(response))
                }
                val parsed = runCatching {
                    json.decodeFromString<GeminiModelsEnvelope>(response.body.string())
                }.getOrNull()
                    ?: return@withContext ProviderResult.Failure(
                        ProviderFailure.Unknown("Invalid model catalogue response"),
                    )
                ProviderResult.Success(parsed.models)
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

            val system = request.messages
                .filter { it.role == DomainChatRole.SYSTEM }
                .flatMap { it.parts }
                .filterIsInstance<ContentPart.Text>()
                .joinToString("\n") { it.text }
                .takeIf { it.isNotBlank() }
            val contents = geminiContents(request.messages)
            if (contents.isEmpty()) {
                emit(ChatStreamEvent.Failed(ProviderFailure.InvalidRequest()))
                return@flow
            }

            val tools = buildList {
                if (request.webSearch) {
                    add(GeminiTool(googleSearch = GeminiGoogleSearch()))
                }
                if (request.tools.isNotEmpty()) {
                    add(
                        GeminiTool(
                            functionDeclarations = request.tools.map { tool ->
                                buildJsonObject {
                                    put("name", tool.name)
                                    put("description", tool.description)
                                    put("parameters", tool.toGeminiJsonSchema())
                                }
                            },
                        ),
                    )
                }
            }
            val body = GeminiRequest(
                contents = contents,
                systemInstruction = system?.let {
                    GeminiContent(parts = listOf(GeminiPart(text = it)))
                },
                generationConfig = request.effort?.let { effort ->
                    GeminiGenerationConfig(
                        thinkingConfig = thinkingConfig(
                            modelId = request.modelId,
                            effort = effort,
                            providerEffort = request.providerEffort,
                        ),
                    )
                },
                tools = tools.takeIf { it.isNotEmpty() },
            )
            val url = baseUrl.newBuilder()
                .addPathSegment("models")
                .addPathSegment("${request.modelId}:streamGenerateContent")
                .addQueryParameter("alt", "sse")
                .build()
            val httpRequest = Request.Builder()
                .url(url)
                .header("x-goog-api-key", key)
                .header("Accept", "text/event-stream")
                .post(
                    json.encodeToString(body).toRequestBody(JSON_MEDIA_TYPE),
                )
                .build()

            val call = client.newCall(httpRequest)
            currentCoroutineContext().job.invokeOnCompletion { call.cancel() }

            var failed = false
            var sawFinish = false
            val sources = mutableListOf<WebSource>()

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
                        if (payload == "[DONE]") break
                        val chunk = runCatching {
                            json.decodeFromString<GeminiResponse>(payload)
                        }.getOrNull() ?: continue

                        chunk.error?.let { error ->
                            failed = true
                            emit(ChatStreamEvent.Failed(apiError(error, request.modelId)))
                            return@use
                        }

                        chunk.candidates?.forEach { candidate ->
                            candidate.content?.parts?.forEach { part ->
                                part.functionCall?.let { call ->
                                    emit(
                                        ChatStreamEvent.ToolCall(
                                            id = "gemini_${UUID.randomUUID()}",
                                            name = call.name,
                                            arguments = call.args
                                                ?.toString()
                                                ?.takeIf { it.isNotBlank() }
                                                ?: "{}",
                                            thoughtSignature = part.thoughtSignature,
                                        ),
                                    )
                                }
                                val text = part.text
                                if (!text.isNullOrEmpty()) {
                                    if (part.thought == true) {
                                        emit(ChatStreamEvent.ReasoningDelta(text))
                                    } else {
                                        emit(ChatStreamEvent.TextDelta(text))
                                    }
                                }
                            }
                            candidate.groundingMetadata?.groundingChunks?.forEach { chunk ->
                                val web = chunk.web ?: return@forEach
                                val uri = web.uri ?: return@forEach
                                if (uri.startsWith("http://") || uri.startsWith("https://")) {
                                    sources += WebSource(title = web.title, url = uri)
                                }
                            }
                            if (candidate.finishReason != null) {
                                sawFinish = true
                            }
                        }
                        chunk.usageMetadata?.let { usage ->
                            emit(
                                ChatStreamEvent.Usage(
                                    inputTokens = usage.promptTokenCount,
                                    outputTokens = usage.candidatesTokenCount,
                                ),
                            )
                        }
                    }
                }

                if (!failed) {
                    val uniqueSources = sources.distinctBy { it.url }
                    if (uniqueSources.isNotEmpty()) {
                        emit(ChatStreamEvent.Sources(uniqueSources))
                    }
                }

                when {
                    failed -> Unit
                    sawFinish -> emit(ChatStreamEvent.Completed)
                    else -> emit(ChatStreamEvent.Failed(ProviderFailure.StreamInterrupted))
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: IOException) {
                if (!failed) {
                    if (sawFinish) {
                        emit(ChatStreamEvent.Completed)
                    } else {
                        emit(ChatStreamEvent.Failed(ProviderErrorMapper.fromThrowable(error)))
                    }
                }
            }
        }.flowOn(Dispatchers.IO)
    }

    private fun thinkingConfig(
        modelId: String,
        effort: EffortLevel,
        providerEffort: String?,
    ): GeminiThinkingConfig {
        val raw = providerEffort ?: effort.name.lowercase()
        return if (supportsThinkingLevel(modelId)) {
            GeminiThinkingConfig(
                thinkingLevel = raw.uppercase(),
                includeThoughts = false,
            )
        } else {
            GeminiThinkingConfig(
                thinkingBudget = when (raw.lowercase()) {
                    "low" -> 1024
                    "high" -> 8192
                    else -> 4096
                },
                includeThoughts = false,
            )
        }
    }

    private fun supportsThinkingLevel(modelId: String): Boolean {
        val normalized = modelId.lowercase()
        return normalized.startsWith("gemini-3") || normalized.startsWith("gemini-4")
    }

    override fun supportsWebSearch(model: ModelInfo): Boolean =
        model.providerId == PROVIDER_ID && model.modelId.startsWith("gemini-")

    override fun imageModels(): List<ImageModelInfo> = GEMINI_IMAGE_MODELS

    override suspend fun generateImage(
        request: ImageGenerationRequest,
        credentials: ProviderCredentials?,
    ): ProviderResult<GeneratedImages> = withContext(Dispatchers.IO) {
        val key = apiKey(credentials)
            ?: return@withContext ProviderResult.Failure(ProviderFailure.AuthInvalid)
        if (request.modelId.startsWith("imagen-", ignoreCase = true)) {
            return@withContext generateImagenImage(request, key)
        }
        val url = baseUrl.resolve("models/${request.modelId}:generateContent")
            ?: return@withContext ProviderResult.Failure(
                ProviderFailure.ModelUnavailable(request.modelId),
            )

        val parts = buildJsonArray {
            add(buildJsonObject { put("text", request.prompt) })
            request.referenceImages.forEach { image ->
                add(
                    buildJsonObject {
                        putJsonObject("inlineData") {
                            put("mimeType", image.mimeType)
                            put("data", Base64.getEncoder().encodeToString(image.bytes))
                        }
                    },
                )
            }
        }
        val generationConfig = buildJsonObject {
            putJsonArray("responseModalities") {
                add(kotlinx.serialization.json.JsonPrimitive("IMAGE"))
            }
            if (request.aspectRatio != null || request.resolution != null) {
                putJsonObject("imageConfig") {
                    request.aspectRatio?.let { put("aspectRatio", it) }
                    request.resolution?.let { put("imageSize", it) }
                }
            }
        }
        val body = buildJsonObject {
            putJsonArray("contents") {
                add(
                    buildJsonObject {
                        put("role", "user")
                        put("parts", parts)
                    },
                )
            }
            put("generationConfig", generationConfig)
        }

        try {
            client.newCall(
                Request.Builder()
                    .url(url)
                    .header("x-goog-api-key", key)
                    .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build(),
            ).execute().use { response ->
                if (!response.isSuccessful) {
                    return@use ProviderResult.Failure(
                        errorFor(response, request.modelId),
                    )
                }
                val root = runCatching {
                    json.parseToJsonElement(response.body.string()).jsonObject
                }.getOrNull()
                    ?: return@use ProviderResult.Failure(
                        ProviderFailure.Unknown("Invalid image response"),
                    )
                val firstCandidate = root["candidates"]
                    ?.jsonArray
                    ?.firstOrNull()
                    ?.jsonObject
                val parts = firstCandidate
                    ?.get("content")
                    ?.jsonObject
                    ?.get("parts")
                    ?.jsonArray
                val images = parts.orEmpty().mapNotNull { part ->
                    val inline = part.jsonObject["inlineData"]?.jsonObject
                        ?: part.jsonObject["inline_data"]?.jsonObject
                        ?: return@mapNotNull null
                    val encoded = inline["data"]?.jsonPrimitive?.content
                        ?: return@mapNotNull null
                    val bytes = runCatching { Base64.getDecoder().decode(encoded) }.getOrNull()
                        ?: return@mapNotNull null
                    GeneratedImage(
                        bytes = bytes,
                        mimeType = inline["mimeType"]?.jsonPrimitive?.content
                            ?: inline["mime_type"]?.jsonPrimitive?.content
                            ?: "image/png",
                    )
                }
                if (images.isEmpty()) {
                    val finishReason = firstCandidate
                        ?.get("finishReason")
                        ?.jsonPrimitive
                        ?.contentOrNull
                    val blockReason = root["promptFeedback"]
                        ?.jsonObject
                        ?.get("blockReason")
                        ?.jsonPrimitive
                        ?.contentOrNull
                    val detail = buildList {
                        if (!finishReason.isNullOrBlank()) add("finishReason=$finishReason")
                        if (!blockReason.isNullOrBlank()) add("blockReason=$blockReason")
                    }.joinToString(", ")
                    ProviderResult.Failure(
                        ProviderFailure.InvalidRequest(
                            if (detail.isBlank()) {
                                "Gemini returned no image."
                            } else {
                                "Gemini returned no image ($detail)."
                            },
                        ),
                    )
                } else {
                    ProviderResult.Success(GeneratedImages(images))
                }
            }
        } catch (error: IOException) {
            ProviderResult.Failure(ProviderErrorMapper.fromThrowable(error))
        }
    }

    private fun generateImagenImage(
        request: ImageGenerationRequest,
        key: String,
    ): ProviderResult<GeneratedImages> {
        val url = baseUrl.resolve("models/${request.modelId}:predict")
            ?: return ProviderResult.Failure(ProviderFailure.ModelUnavailable(request.modelId))
        val body = buildJsonObject {
            putJsonArray("instances") {
                add(buildJsonObject { put("prompt", request.prompt) })
            }
            putJsonObject("parameters") {
                put("sampleCount", request.count.coerceIn(1, 4))
                request.aspectRatio?.let { put("aspectRatio", it) }
                request.resolution?.let { put("sampleImageSize", it.lowercase()) }
            }
        }
        return try {
            client.newCall(
                Request.Builder()
                    .url(url)
                    .header("x-goog-api-key", key)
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
                val predictions = root["predictions"]?.jsonArray.orEmpty()
                val images = predictions.mapNotNull { element ->
                    val prediction = element.jsonObject
                    val encoded = prediction["bytesBase64Encoded"]
                        ?.jsonPrimitive
                        ?.contentOrNull
                        ?: return@mapNotNull null
                    val bytes = runCatching { Base64.getDecoder().decode(encoded) }.getOrNull()
                        ?: return@mapNotNull null
                    GeneratedImage(
                        bytes = bytes,
                        mimeType = prediction["mimeType"]
                            ?.jsonPrimitive
                            ?.contentOrNull
                            ?: "image/png",
                    )
                }
                if (images.isEmpty()) {
                    val filtered = predictions.mapNotNull { element ->
                        element.jsonObject["raiFilteredReason"]
                            ?.jsonPrimitive
                            ?.contentOrNull
                            ?.takeIf { it.isNotBlank() }
                    }.distinct()
                    val detail = filtered.joinToString("; ")
                    ProviderResult.Failure(
                        ProviderFailure.InvalidRequest(
                            if (detail.isBlank()) {
                                "Imagen returned no image."
                            } else {
                                "Imagen returned no image (raiFilteredReason=$detail)."
                            },
                        ),
                    )
                } else {
                    ProviderResult.Success(GeneratedImages(images))
                }
            }
        } catch (error: IOException) {
            ProviderResult.Failure(ProviderErrorMapper.fromThrowable(error))
        }
    }

    private fun requestBuilder(vararg segments: String, limitPageSize: Int? = null): Request.Builder {
        var url = baseUrl
        segments.forEach { segment ->
            url = url.newBuilder().addPathSegment(segment).build()
        }
        if (limitPageSize != null) {
            url = url.newBuilder()
                .addQueryParameter("pageSize", limitPageSize.toString())
                .build()
        }
        return Request.Builder().url(url)
    }

    private fun apiKey(credentials: ProviderCredentials?): String? =
        (credentials as? ProviderCredentials.ApiKey)?.key
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

    private fun geminiContents(messages: List<ChatMessage>): List<GeminiContent> {
        val result = mutableListOf<GeminiContent>()
        messages.forEach { message ->
            if (message.role == DomainChatRole.SYSTEM) return@forEach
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
                toolResults.isNotEmpty() -> {
                    result += GeminiContent(
                        role = "user",
                        parts = toolResults.map { toolResult ->
                            GeminiPart(
                                functionResponse = GeminiFunctionResponse(
                                    name = toolResult.name,
                                    response = buildJsonObject {
                                        if (toolResult.isError) {
                                            put("error", toolResult.content)
                                        } else {
                                            put("result", toolResult.content)
                                        }
                                    },
                                ),
                            )
                        },
                    )
                }
                message.role == DomainChatRole.ASSISTANT && toolCalls.isNotEmpty() -> {
                    result += GeminiContent(
                        role = "model",
                        parts = buildList {
                            if (text.isNotBlank()) add(GeminiPart(text = text))
                            toolCalls.forEach { call ->
                                add(
                                    GeminiPart(
                                        functionCall = GeminiFunctionCall(
                                            name = call.name,
                                            args = parseToolArgs(call.arguments),
                                        ),
                                        thoughtSignature = call.thoughtSignature,
                                    ),
                                )
                            }
                        },
                    )
                }
                text.isBlank() && images.isEmpty() -> Unit
                else -> {
                    result += GeminiContent(
                        role = if (message.role == DomainChatRole.ASSISTANT) "model" else "user",
                        parts = partsFor(text, images),
                    )
                }
            }
        }
        return result
    }

    private fun parseToolArgs(raw: String) =
        runCatching { json.parseToJsonElement(raw) }.getOrNull()
            ?: buildJsonObject { }

    private fun partsFor(
        text: String,
        images: List<ContentPart.Image>,
    ): List<GeminiPart> = buildList {
        if (text.isNotBlank()) {
            add(GeminiPart(text = text))
        }
        images.forEach { image ->
            add(
                GeminiPart(
                    inlineData = GeminiInlineData(
                        mimeType = image.mimeType,
                        data = Base64.getEncoder().encodeToString(image.bytes),
                    ),
                ),
            )
        }
    }

    private fun errorFor(
        response: okhttp3.Response,
        modelId: String? = null,
    ): ProviderFailure {
        val retryAfter = response.header("Retry-After")?.toLongOrNull()
        val message = runCatching {
            json.decodeFromString<GeminiErrorEnvelope>(response.body.string())
                .error?.message
        }.getOrNull()
        return mapHttpError(response.code, message, retryAfter, modelId)
    }

    private fun apiError(error: GeminiError, modelId: String?): ProviderFailure {
        val message = error.message
        val status = error.status?.lowercase()
        return when {
            status == "unauthenticated" || status == "permission_denied" ->
                ProviderFailure.AuthInvalid
            status == "not_found" -> ProviderFailure.ModelUnavailable(modelId.orEmpty())
            status == "resource_exhausted" -> ProviderFailure.RateLimited(null)
            status == "invalid_argument" -> mapHttpError(400, message, null, modelId)
            else -> mapHttpError(500, message, null, modelId)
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
            code == 400 && ("api key not valid" in lower || "api_key_invalid" in lower) ->
                ProviderFailure.AuthInvalid
            code == 401 -> ProviderFailure.AuthInvalid
            code == 403 && listOf("quota", "billing", "credit").any(lower::contains) ->
                ProviderFailure.QuotaExceeded
            code == 403 -> ProviderFailure.AuthInvalid
            code == 404 -> ProviderFailure.ModelUnavailable(modelId.orEmpty())
            code == 408 -> ProviderFailure.Timeout
            code == 413 -> ProviderFailure.ContextTooLarge
            code == 429 -> ProviderFailure.RateLimited(retryAfterSeconds)
            code == 400 && listOf(
                "context",
                "too long",
                "token",
                "input size",
            ).any(lower::contains) -> ProviderFailure.ContextTooLarge
            code in 400..499 -> ProviderFailure.InvalidRequest(
                ProviderErrorMapper.sanitize(message),
            )
            code in 500..599 -> ProviderFailure.ServerError(code)
            else -> ProviderFailure.Unknown(ProviderErrorMapper.sanitize(message))
        }
    }

    private fun modelInfo(model: GeminiModel): ModelInfo? {
        if (model.supportedGenerationMethods?.contains("generateContent") != true) return null
        val modelId = model.baseModelId ?: model.name.removePrefix("models/")
        if (!modelId.startsWith("gemini-")) return null
        if (isGeminiImageModel(modelId)) return null
        val thinking = model.thinking == true &&
            (modelId.startsWith("gemini-2.5") ||
                modelId.startsWith("gemini-3") ||
                modelId.startsWith("gemini-4"))
        val effortValues = if (thinking) {
            mapOf(
                EffortLevel.LOW to "low",
                EffortLevel.MEDIUM to "medium",
                EffortLevel.HIGH to "high",
            )
        } else {
            null
        }
        return ModelInfo(
            providerId = PROVIDER_ID,
            modelId = modelId,
            displayName = model.displayName?.takeIf { it.isNotBlank() } ?: modelId,
            description = model.description,
            contextWindow = model.inputTokenLimit,
            maxOutputTokens = model.outputTokenLimit,
            inputModalities = setOf(
                ContentModality.TEXT,
                ContentModality.IMAGE,
                ContentModality.FILE,
            ),
            outputModalities = setOf(ContentModality.TEXT),
            capabilities = mapOf(
                Capability.STREAMING to Support.SUPPORTED,
                Capability.VISION to Support.SUPPORTED,
                Capability.FILES to Support.SUPPORTED,
                Capability.PDF to Support.SUPPORTED,
                Capability.REASONING to if (thinking) Support.SUPPORTED else Support.UNSUPPORTED,
                Capability.TOOLS to Support.SUPPORTED,
                Capability.WEB_SEARCH to Support.SUPPORTED,
            ),
            effortValues = effortValues,
        )
    }

    private fun imageModelInfo(model: GeminiModel): ImageModelInfo? {
        val methods = model.supportedGenerationMethods.orEmpty()
        val modelId = model.baseModelId ?: model.name.removePrefix("models/")
        return when {
            modelId.startsWith("imagen-") && "predict" in methods ->
                imagenModelInfo(modelId, model)
            modelId.startsWith("gemini-") &&
                "generateContent" in methods &&
                isGeminiImageModel(modelId) ->
                geminiImageModelInfo(modelId, model)
            else -> null
        }
    }

    private fun isGeminiImageModel(modelId: String): Boolean {
        val normalized = modelId.lowercase()
        return normalized.startsWith("gemini-") &&
            ("image" in normalized || "nano-banana" in normalized)
    }

    private fun geminiImageModelInfo(
        modelId: String,
        model: GeminiModel,
    ): ImageModelInfo {
        val normalized = modelId.lowercase()
        val (aspects, resolutions) = when {
            "nano-banana-3" in normalized -> GEMINI_IMAGE_ASPECTS to listOf("1K", "2K", "4K", "8K")
            "nano-banana-2.1" in normalized -> GEMINI_IMAGE_ASPECTS to listOf("1K", "2K", "4K")
            "lite-image" in normalized -> GEMINI_BASIC_ASPECTS to listOf("1K")
            "3.1-flash-image" in normalized ->
                GEMINI_IMAGE_ASPECTS to listOf("0.5K", "1K", "2K", "4K")
            "pro-image" in normalized -> GEMINI_BASIC_ASPECTS to listOf("1K", "2K", "4K")
            else -> GEMINI_IMAGE_ASPECTS to listOf("1K", "2K", "4K")
        }
        val costs = when {
            "nano-banana-3" in normalized -> mapOf(
                "1K" to 0.0336,
                "2K" to 0.0504,
                "4K" to 0.113,
                "8K" to 0.3402,
            )
            "nano-banana-2.1" in normalized -> mapOf(
                "1K" to 0.0336,
                "2K" to 0.0504,
                "4K" to 0.113,
            )
            "lite-image" in normalized -> mapOf("1K" to 0.0336)
            "3.1-flash-image" in normalized -> mapOf(
                "0.5K" to 0.045,
                "1K" to 0.067,
                "2K" to 0.101,
                "4K" to 0.151,
            )
            "pro-image" in normalized -> mapOf(
                "1K" to 0.134,
                "2K" to 0.134,
                "4K" to 0.24,
            )
            else -> mapOf("1K" to 0.04, "2K" to 0.06, "4K" to 0.12)
        }
        return ImageModelInfo(
            providerId = PROVIDER_ID,
            modelId = modelId,
            displayName = model.displayName?.takeIf { it.isNotBlank() } ?: modelId,
            description = model.description,
            supportsReferenceImages = true,
            aspectRatios = aspects,
            resolutions = resolutions,
            costs = costs,
        )
    }

    private fun imagenModelInfo(
        modelId: String,
        model: GeminiModel,
    ): ImageModelInfo {
        val normalized = modelId.lowercase()
        val supportsSize = "fast" !in normalized && "imagen-3" !in normalized
        val maxImages = if ("ultra" in normalized) 1 else 4
        val cost = when {
            "ultra" in normalized -> 0.06
            "fast" in normalized -> 0.02
            else -> 0.04
        }
        val resolutions = if (supportsSize) listOf("1K", "2K") else emptyList()
        val costs = if (supportsSize) {
            mapOf("1K" to cost, "2K" to cost)
        } else {
            mapOf("1K" to cost)
        }
        return ImageModelInfo(
            providerId = PROVIDER_ID,
            modelId = modelId,
            displayName = model.displayName?.takeIf { it.isNotBlank() } ?: modelId,
            description = model.description,
            supportsReferenceImages = false,
            aspectRatios = GEMINI_IMAGEN_ASPECTS,
            resolutions = resolutions,
            maxImages = maxImages,
            costs = costs,
        )
    }

    companion object {
        const val PROVIDER_ID = "gemini"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val GEMINI_IMAGEN_ASPECTS = listOf(
            "1:1",
            "3:4",
            "4:3",
            "9:16",
            "16:9",
        )
        private val GEMINI_IMAGE_ASPECTS = listOf(
            "1:1",
            "1:4",
            "1:8",
            "2:3",
            "3:2",
            "3:4",
            "4:1",
            "4:3",
            "4:5",
            "5:4",
            "8:1",
            "9:16",
            "16:9",
            "21:9",
        )
        private val GEMINI_BASIC_ASPECTS = listOf(
            "1:1",
            "2:3",
            "3:2",
            "3:4",
            "4:3",
            "4:5",
            "5:4",
            "9:16",
            "16:9",
            "21:9",
        )
        private val GEMINI_IMAGE_MODELS = listOf(
            ImageModelInfo(
                providerId = PROVIDER_ID,
                modelId = "gemini-nano-banana-2.1",
                displayName = "Nano Banana 2.1",
                description = "Fast image generation and conversational edits.",
                supportsReferenceImages = true,
                aspectRatios = GEMINI_IMAGE_ASPECTS,
                resolutions = listOf("1K", "2K", "4K"),
                costs = mapOf("1K" to 0.0336, "2K" to 0.0504, "4K" to 0.113),
            ),
            ImageModelInfo(
                providerId = PROVIDER_ID,
                modelId = "gemini-3.1-flash-image",
                displayName = "Nano Banana 2",
                description = "Higher-quality Gemini image generation.",
                supportsReferenceImages = true,
                aspectRatios = GEMINI_IMAGE_ASPECTS,
                resolutions = listOf("0.5K", "1K", "2K", "4K"),
                costs = mapOf(
                    "0.5K" to 0.045,
                    "1K" to 0.067,
                    "2K" to 0.101,
                    "4K" to 0.151,
                ),
            ),
            ImageModelInfo(
                providerId = PROVIDER_ID,
                modelId = "gemini-3-pro-image",
                displayName = "Nano Banana Pro",
                description = "Detailed images and strong text rendering.",
                supportsReferenceImages = true,
                aspectRatios = GEMINI_BASIC_ASPECTS,
                resolutions = listOf("1K", "2K", "4K"),
                costs = mapOf("1K" to 0.134, "2K" to 0.134, "4K" to 0.24),
            ),
            ImageModelInfo(
                providerId = PROVIDER_ID,
                modelId = "gemini-nano-banana-3",
                displayName = "Nano Banana 3",
                description = "Latest Gemini image model with 8K output.",
                supportsReferenceImages = true,
                aspectRatios = GEMINI_IMAGE_ASPECTS,
                resolutions = listOf("1K", "2K", "4K", "8K"),
                costs = mapOf(
                    "1K" to 0.0336,
                    "2K" to 0.0504,
                    "4K" to 0.113,
                    "8K" to 0.3402,
                ),
            ),
            ImageModelInfo(
                providerId = PROVIDER_ID,
                modelId = "gemini-3.1-flash-lite-image",
                displayName = "Nano Banana 2 Lite",
                description = "Fast, low-cost image generation at 1K.",
                supportsReferenceImages = true,
                aspectRatios = GEMINI_BASIC_ASPECTS,
                resolutions = listOf("1K"),
                costs = mapOf("1K" to 0.0336),
            ),
        )
    }
}
