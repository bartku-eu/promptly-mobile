package bartku.promptly.mobile.provider.openai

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
import bartku.promptly.mobile.core.domain.WebSource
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
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class OpenAiAdapter(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl,
) : ProviderAdapter, ImageGenerationAdapter {
    override val providerId: String = PROVIDER_ID
    override val descriptor = ProviderDescriptor(
        id = PROVIDER_ID,
        displayName = "OpenAI",
        description = "Use an OpenAI API key with the Chat Completions API.",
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
                    requestBuilder("models")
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
                            displayName = "OpenAI",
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
                    requestBuilder("models")
                        .header("Authorization", "Bearer $key")
                        .get()
                        .build(),
                ).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext ProviderResult.Failure(errorFor(response))
                    }
                    val parsed = runCatching {
                        json.decodeFromString<OpenAiModelsEnvelope>(response.body.string())
                    }.getOrNull()
                        ?: return@withContext ProviderResult.Failure(
                            ProviderFailure.Unknown("Invalid model catalogue response"),
                        )
                    ProviderResult.Success(
                        parsed.data
                            .asSequence()
                            .map { it.id }
                            .filter(::isChatModel)
                            .sorted()
                            .map { id -> modelInfo(id) }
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
                requestBuilder("models")
                    .header("Authorization", "Bearer $key")
                    .get()
                    .build(),
            ).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext ProviderResult.Failure(errorFor(response))
                }
                val parsed = runCatching {
                    json.decodeFromString<OpenAiModelsEnvelope>(response.body.string())
                }.getOrNull()
                    ?: return@withContext ProviderResult.Failure(
                        ProviderFailure.Unknown("Invalid image model catalogue response"),
                    )
                ProviderResult.Success(
                    parsed.data
                        .asSequence()
                        .map { it.id }
                        .filter(::isImageModelId)
                        .sorted()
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

            if (shouldUseResponses(request)) {
                streamResponses(request, key).collect { emit(it) }
                return@flow
            }

            val messages = chatMessages(request.messages)
            if (messages.isEmpty()) {
                emit(ChatStreamEvent.Failed(ProviderFailure.InvalidRequest()))
                return@flow
            }

            val body = OpenAiChatRequest(
                model = request.modelId,
                messages = messages,
                stream = true,
                reasoningEffort = request.effort?.let { effort ->
                    request.providerEffort ?: effort.name.lowercase()
                },
                webSearchOptions = if (request.webSearch) {
                    kotlinx.serialization.json.buildJsonObject { }
                } else {
                    null
                },
                tools = if (request.tools.isNotEmpty()) {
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
                },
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
                            json.decodeFromString<OpenAiStreamChunk>(payload)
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
                        delta?.reasoningContent?.takeIf { it.isNotEmpty() }?.let {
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
            ("search" in model.modelId.lowercase() || supportsResponses(model.modelId))

    private fun shouldUseResponses(request: ChatRequest): Boolean =
        supportsResponses(request.modelId) &&
            (request.webSearch || request.tools.isNotEmpty())

    private fun supportsResponses(modelId: String): Boolean {
        val normalized = modelId.lowercase()
        if ("search" in normalized) return false
        return normalized.startsWith("gpt-5") ||
            normalized.startsWith("gpt-6") ||
            normalized.startsWith("o3") ||
            normalized.startsWith("o4")
    }

    private fun streamResponses(
        request: ChatRequest,
        key: String,
    ): Flow<ChatStreamEvent> = flow {
        val instructions = request.messages
            .filter { it.role == bartku.promptly.mobile.core.domain.DomainChatRole.SYSTEM }
            .flatMap { it.parts }
            .filterIsInstance<ContentPart.Text>()
            .joinToString("\n") { it.text }
            .takeIf { it.isNotBlank() }
        val input = responsesInput(request.messages)
        if (input.isEmpty()) {
            emit(ChatStreamEvent.Failed(ProviderFailure.InvalidRequest()))
            return@flow
        }

        val tools = buildList {
            if (request.webSearch) {
                add(
                    buildJsonObject {
                        put("type", "web_search")
                    },
                )
            }
            request.tools.forEach { tool ->
                add(
                    buildJsonObject {
                        put("type", "function")
                        put("name", tool.name)
                        put("description", tool.description)
                        put("parameters", tool.toJsonSchema())
                        put("strict", false)
                    },
                )
            }
        }
        val body = OpenAiResponsesRequest(
            model = request.modelId,
            input = input,
            instructions = instructions,
            stream = true,
            reasoning = request.effort?.let { effort ->
                OpenAiResponsesReasoning(
                    effort = request.providerEffort ?: effort.name.lowercase(),
                )
            },
            tools = tools.takeIf { it.isNotEmpty() },
            maxOutputTokens = request.maxOutputTokens,
            store = false,
        )
        val httpRequest = requestBuilder("responses")
            .header("Authorization", "Bearer $key")
            .header("Accept", "text/event-stream")
            .post(json.encodeToString(body).toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val call = client.newCall(httpRequest)
        currentCoroutineContext().job.invokeOnCompletion { call.cancel() }

        var failed = false
        var completed = false
        val sources = mutableListOf<WebSource>()

        fun addAnnotation(annotation: OpenAiResponseAnnotation?) {
            if (annotation?.type != "url_citation") return
            val uri = annotation.url ?: return
            if (!uri.startsWith("http://") && !uri.startsWith("https://")) return
            sources += WebSource(title = annotation.title, url = uri)
        }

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
                    val event = runCatching {
                        json.decodeFromString<OpenAiResponseStreamEvent>(payload)
                    }.getOrNull() ?: continue

                    event.error?.let { error ->
                        failed = true
                        emit(ChatStreamEvent.Failed(apiError(error, request.modelId)))
                        return@use
                    }
                    when (event.type) {
                        "response.output_text.delta" -> event.delta
                            ?.takeIf { it.isNotEmpty() }
                            ?.let { emit(ChatStreamEvent.TextDelta(it)) }
                        "response.reasoning_summary_text.delta",
                        "response.reasoning_text.delta",
                        -> event.delta
                            ?.takeIf { it.isNotEmpty() }
                            ?.let { emit(ChatStreamEvent.ReasoningDelta(it)) }
                        "response.output_text.annotation.added" -> addAnnotation(event.annotation)
                        "response.completed" -> {
                            completed = true
                            event.response?.usage?.let { usage ->
                                emit(
                                    ChatStreamEvent.Usage(
                                        inputTokens = usage.inputTokens,
                                        outputTokens = usage.outputTokens,
                                    ),
                                )
                            }
                            event.response?.output
                                ?.flatMap { it.content.orEmpty() }
                                ?.flatMap { it.annotations.orEmpty() }
                                ?.forEach(::addAnnotation)
                            event.response?.output?.forEachIndexed { index, item ->
                                if (item.type == "function_call" && !item.name.isNullOrBlank()) {
                                    emit(
                                        ChatStreamEvent.ToolCall(
                                            id = item.callId
                                                ?: item.id
                                                ?: "call_$index",
                                            name = item.name,
                                            arguments = item.arguments
                                                ?.takeIf { it.isNotBlank() }
                                                ?: "{}",
                                        ),
                                    )
                                }
                            }
                        }
                        "response.failed" -> {
                            failed = true
                            val detail = event.response?.error ?: event.error
                            if (detail != null) {
                                emit(ChatStreamEvent.Failed(apiError(detail, request.modelId)))
                            } else {
                                emit(ChatStreamEvent.Failed(ProviderFailure.InvalidRequest()))
                            }
                        }
                        "error" -> {
                            failed = true
                            val detail = event.error
                                ?: event.message?.let { message -> OpenAiError(message = message) }
                            detail?.let {
                                emit(ChatStreamEvent.Failed(apiError(it, request.modelId)))
                            } ?: emit(ChatStreamEvent.Failed(ProviderFailure.Unknown(null)))
                        }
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
                completed -> emit(ChatStreamEvent.Completed)
                else -> emit(ChatStreamEvent.Failed(ProviderFailure.StreamInterrupted))
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: IOException) {
            if (!failed) {
                if (completed) {
                    emit(ChatStreamEvent.Completed)
                } else {
                    emit(ChatStreamEvent.Failed(ProviderErrorMapper.fromThrowable(error)))
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun chatMessages(messages: List<ChatMessage>): List<OpenAiMessage> = buildList {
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
                        OpenAiMessage(
                            role = "tool",
                            content = JsonPrimitive(result.content),
                            toolCallId = result.callId,
                        ),
                    )
                }
                message.role == DomainChatRole.ASSISTANT && toolCalls.isNotEmpty() -> {
                    add(
                        OpenAiMessage(
                            role = "assistant",
                            content = text.takeIf { it.isNotBlank() }?.let(::JsonPrimitive),
                            toolCalls = toolCalls.map { call ->
                                OpenAiToolCall(
                                    id = call.id,
                                    type = "function",
                                    function = OpenAiFunctionCall(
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
                        OpenAiMessage(
                            role = message.role.name.lowercase(),
                            content = contentFor(text, images),
                        ),
                    )
                }
            }
        }
    }

    private fun responsesInput(messages: List<ChatMessage>): List<JsonElement> = buildList {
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
                toolResults.isNotEmpty() -> toolResults.forEach { result ->
                    add(
                        buildJsonObject {
                            put("type", "function_call_output")
                            put("call_id", result.callId)
                            put("output", result.content)
                        },
                    )
                }
                message.role == DomainChatRole.ASSISTANT && toolCalls.isNotEmpty() -> {
                    if (text.isNotBlank()) {
                        add(
                            buildJsonObject {
                                put("role", "assistant")
                                put(
                                    "content",
                                    responsesContent(text, emptyList(), assistant = true),
                                )
                            },
                        )
                    }
                    toolCalls.forEach { call ->
                        add(
                            buildJsonObject {
                                put("type", "function_call")
                                put("call_id", call.id)
                                put("name", call.name)
                                put("arguments", call.arguments)
                            },
                        )
                    }
                }
                text.isNotBlank() || images.isNotEmpty() -> {
                    add(
                        buildJsonObject {
                            put("role", message.role.name.lowercase())
                            put(
                                "content",
                                responsesContent(
                                    text,
                                    images,
                                    assistant = message.role == DomainChatRole.ASSISTANT,
                                ),
                            )
                        },
                    )
                }
            }
        }
    }

    private fun responsesContent(
        text: String,
        images: List<ContentPart.Image>,
        assistant: Boolean = false,
    ): JsonElement = buildJsonArray {
        if (text.isNotBlank()) {
            add(
                buildJsonObject {
                    put("type", if (assistant) "output_text" else "input_text")
                    put("text", text)
                },
            )
        }
        images.forEach { image ->
            add(
                buildJsonObject {
                    put("type", "input_image")
                    put(
                        "image_url",
                        "data:${image.mimeType};base64," +
                            Base64.getEncoder().encodeToString(image.bytes),
                    )
                },
            )
        }
    }

    override fun imageModels(): List<ImageModelInfo> = OPENAI_IMAGE_MODELS

    override suspend fun generateImage(
        request: ImageGenerationRequest,
        credentials: ProviderCredentials?,
    ): ProviderResult<GeneratedImages> = withContext(Dispatchers.IO) {
        val key = apiKey(credentials)
            ?: return@withContext ProviderResult.Failure(ProviderFailure.AuthInvalid)

        try {
            val first = executeImageRequest(
                httpRequest = buildImageRequest(request, key, minimal = false),
                modelId = request.modelId,
            )
            if (
                request.referenceImages.isNotEmpty() &&
                first is ProviderResult.Failure &&
                first.failure is ProviderFailure.InvalidRequest
            ) {
                executeImageRequest(
                    httpRequest = buildImageRequest(request, key, minimal = true),
                    modelId = request.modelId,
                )
            } else {
                first
            }
        } catch (error: IOException) {
            ProviderResult.Failure(ProviderErrorMapper.fromThrowable(error))
        }
    }

    private fun buildImageRequest(
        request: ImageGenerationRequest,
        key: String,
        minimal: Boolean,
    ): Request {
        val resolvedSize = request.size
            ?: request.resolution?.takeIf { 'x' in it.lowercase() }
        if (request.referenceImages.isEmpty()) {
            val body = buildJsonObject {
                put("model", request.modelId)
                put("prompt", request.prompt)
                put("n", request.count.coerceIn(1, 4))
                resolvedSize?.let { put("size", it) }
                request.quality?.let { put("quality", it) }
            }
            return requestBuilder("images", "generations")
                .header("Authorization", "Bearer $key")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
        }

        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("model", request.modelId)
            .addFormDataPart("prompt", request.prompt)
            .apply {
                if (!minimal) {
                    addFormDataPart("n", request.count.coerceIn(1, 4).toString())
                    resolvedSize?.let { addFormDataPart("size", it) }
                    request.quality?.let { addFormDataPart("quality", it) }
                }
                val singleImage = request.referenceImages.size == 1
                val fieldName = if (singleImage && !minimal) "image" else "image[]"
                request.referenceImages.forEachIndexed { index, image ->
                    addFormDataPart(
                        fieldName,
                        "reference-$index.${imageExtension(image.mimeType)}",
                        image.bytes.toRequestBody(image.mimeType.toMediaType()),
                    )
                }
            }
            .build()
        return requestBuilder("images", "edits")
            .header("Authorization", "Bearer $key")
            .post(body)
            .build()
    }

    private fun executeImageRequest(
        httpRequest: Request,
        modelId: String,
    ): ProviderResult<GeneratedImages> =
        client.newCall(httpRequest).execute().use { response ->
            if (!response.isSuccessful) {
                return@use ProviderResult.Failure(errorFor(response, modelId))
            }
            val parsed = runCatching {
                json.decodeFromString<OpenAiImagesResponse>(response.body.string())
            }.getOrNull()
                ?: return@use ProviderResult.Failure(
                    ProviderFailure.Unknown("Invalid image response"),
                )
            val images = parsed.data.mapNotNull { item ->
                val encoded = item.b64Json ?: return@mapNotNull null
                val bytes = runCatching { Base64.getDecoder().decode(encoded) }.getOrNull()
                    ?: return@mapNotNull null
                GeneratedImage(
                    bytes = bytes,
                    mimeType = item.mediaType ?: "image/png",
                )
            }
            if (images.isEmpty()) {
                ProviderResult.Failure(ProviderFailure.Unknown("No image returned"))
            } else {
                ProviderResult.Success(GeneratedImages(images))
            }
        }

    private fun imageExtension(mimeType: String): String = when {
        mimeType.contains("jpeg") -> "jpg"
        mimeType.contains("webp") -> "webp"
        else -> "png"
    }

    private fun requestBuilder(vararg segments: String): Request.Builder {
        var url = baseUrl
        segments.forEach { segment ->
            url = url.newBuilder().addPathSegment(segment).build()
        }
        return Request.Builder().url(url)
    }

    private fun apiKey(credentials: ProviderCredentials?): String? =
        (credentials as? ProviderCredentials.ApiKey)?.key
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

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

    private fun errorFor(
        response: okhttp3.Response,
        modelId: String? = null,
    ): ProviderFailure {
        val retryAfter = response.header("Retry-After")?.toLongOrNull()
        val message = runCatching {
            json.decodeFromString<OpenAiErrorEnvelope>(response.body.string())
                .error?.message
        }.getOrNull()
        return mapHttpError(response.code, message, retryAfter, modelId)
    }

    private fun apiError(error: OpenAiError, modelId: String?): ProviderFailure {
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
            code == 403 && listOf("quota", "billing", "limit", "credit").any(lower::contains) ->
                ProviderFailure.QuotaExceeded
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
            code in 400..499 -> ProviderFailure.InvalidRequest(
                ProviderErrorMapper.sanitize(message),
            )
            code in 500..599 -> ProviderFailure.ServerError(code)
            else -> ProviderFailure.Unknown(ProviderErrorMapper.sanitize(message))
        }
    }

    private fun modelInfo(id: String): ModelInfo {
        val normalized = id.lowercase()
        val reasoning = supportsReasoning(normalized)
        val vision = normalized.startsWith("gpt-4o") ||
            normalized.startsWith("gpt-4.1") ||
            normalized.startsWith("gpt-5") ||
            normalized.startsWith("gpt-6")
        val webSearch = "search" in normalized || supportsResponses(id)
        val effortValues = if (reasoning) {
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
            modelId = id,
            displayName = id,
            inputModalities = setOf(ContentModality.TEXT),
            outputModalities = setOf(ContentModality.TEXT),
            capabilities = mapOf(
                Capability.STREAMING to Support.SUPPORTED,
                Capability.VISION to if (vision) Support.SUPPORTED else Support.UNKNOWN,
                Capability.FILES to Support.UNSUPPORTED,
                Capability.PDF to Support.UNSUPPORTED,
                Capability.REASONING to if (reasoning) Support.SUPPORTED else Support.UNSUPPORTED,
                Capability.TOOLS to Support.SUPPORTED,
                Capability.WEB_SEARCH to if (webSearch) {
                    Support.SUPPORTED
                } else {
                    Support.UNSUPPORTED
                },
            ),
            effortValues = effortValues,
            defaultEffort = if (reasoning) EffortLevel.MEDIUM else null,
        )
    }

    private fun isChatModel(id: String): Boolean {
        val normalized = id.lowercase()
        val excluded = listOf(
            "audio",
            "realtime",
            "transcribe",
            "tts",
            "embedding",
            "image",
            "moderation",
            "search",
            "whisper",
            "dall-e",
        )
        if (excluded.any(normalized::contains)) return false
        return normalized.startsWith("gpt-") ||
            normalized.startsWith("ft:gpt-") ||
            normalized.startsWith("o1") ||
            normalized.startsWith("o3") ||
            normalized.startsWith("o4")
    }

    private fun isImageModelId(id: String): Boolean {
        val normalized = id.lowercase()
        return normalized.startsWith("dall-e-") ||
            normalized.startsWith("gpt-image-") ||
            normalized.startsWith("chatgpt-image") ||
            (normalized.startsWith("gpt-") && "image" in normalized)
    }

    private fun imageModelInfo(id: String): ImageModelInfo {
        val normalized = id.lowercase()
        return when {
            normalized.startsWith("dall-e-3") -> ImageModelInfo(
                providerId = PROVIDER_ID,
                modelId = id,
                displayName = "DALL-E 3",
                description = "Legacy OpenAI text-to-image model.",
                supportsReferenceImages = false,
                aspectRatios = DALL_E_3_ASPECTS,
                resolutions = DALL_E_3_RESOLUTIONS,
                qualities = DALL_E_3_QUALITIES,
                maxImages = 1,
                sizeMultipliers = DALL_E_3_SIZE_MULTIPLIERS,
                costs = mapOf("standard" to 0.04, "hd" to 0.08),
            )
            normalized.startsWith("dall-e-2") -> ImageModelInfo(
                providerId = PROVIDER_ID,
                modelId = id,
                displayName = "DALL-E 2",
                description = "Legacy OpenAI image generation and edits model.",
                supportsReferenceImages = true,
                aspectRatios = listOf("1:1"),
                resolutions = listOf("256x256", "512x512", "1024x1024"),
                qualities = emptyList(),
                maxImages = 1,
                costs = mapOf(
                    "256x256" to 0.016,
                    "512x512" to 0.018,
                    "1024x1024" to 0.02,
                ),
            )
            else -> {
                val latestQuality = "2.5" in normalized || "2.6" in normalized
                val arbitrarySizes = latestQuality || normalized.startsWith("gpt-image-2")
                ImageModelInfo(
                    providerId = PROVIDER_ID,
                    modelId = id,
                    displayName = id
                        .removePrefix("gpt-image-")
                        .removePrefix("chatgpt-image-")
                        .replace('-', ' ')
                        .replaceFirstChar { char -> char.uppercase() }
                        .ifBlank { id },
                    description = "OpenAI image generation and editing model.",
                    supportsReferenceImages = true,
                    aspectRatios = if (arbitrarySizes) {
                        OPENAI_IMAGE_ASPECTS
                    } else {
                        listOf("1:1", "3:2", "2:3")
                    },
                    resolutions = if (arbitrarySizes) {
                        OPENAI_IMAGE_RESOLUTIONS
                    } else {
                        listOf("1024x1024", "1536x1024", "1024x1536")
                    },
                    qualities = if (latestQuality) {
                        OPENAI_IMAGE_QUALITIES
                    } else {
                        listOf("low", "medium", "high")
                    },
                    maxImages = 4,
                    costs = when {
                        latestQuality -> OPENAI_GPT_IMAGE_26_COSTS
                        normalized.startsWith("gpt-image-2") -> OPENAI_GPT_IMAGE_25_COSTS
                        else -> OPENAI_GPT_IMAGE_BASIC_COSTS
                    },
                    sizeMultipliers = if (arbitrarySizes) OPENAI_SIZE_MULTIPLIERS else emptyMap(),
                )
            }
        }
    }

    private fun supportsReasoning(normalizedId: String): Boolean =
        normalizedId.startsWith("gpt-5") ||
            normalizedId.startsWith("gpt-6") ||
            normalizedId.startsWith("ft:gpt-5") ||
            normalizedId.startsWith("ft:gpt-6") ||
            normalizedId.startsWith("o1") ||
            normalizedId.startsWith("o3") ||
            normalizedId.startsWith("o4")

    companion object {
        const val PROVIDER_ID = "openai"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val OPENAI_IMAGE_ASPECTS = listOf(
            "1:1",
            "3:2",
            "2:3",
            "16:9",
            "9:16",
        )
        private val OPENAI_IMAGE_RESOLUTIONS = listOf(
            "1024x1024",
            "1536x1024",
            "1024x1536",
            "1536x864",
            "864x1536",
            "2048x2048",
            "2048x1152",
            "1152x2048",
            "3072x2048",
            "2048x3072",
            "3840x2160",
            "2160x3840",
        )
        private val OPENAI_IMAGE_QUALITIES = listOf(
            "low",
            "medium",
            "high",
            "xhigh",
            "max",
        )
        private val OPENAI_SIZE_MULTIPLIERS = mapOf(
            "1024x1024" to 1.0,
            "1536x1024" to 0.78,
            "1024x1536" to 0.78,
            "1536x864" to 0.60,
            "864x1536" to 0.60,
            "2048x2048" to 2.04,
            "2048x1152" to 1.22,
            "1152x2048" to 1.22,
            "3072x2048" to 4.7,
            "2048x3072" to 4.7,
            "3840x2160" to 2.0,
            "2160x3840" to 2.0,
        )
        private val DALL_E_3_ASPECTS = listOf("1:1", "16:9", "9:16")
        private val DALL_E_3_RESOLUTIONS = listOf(
            "1024x1024",
            "1792x1024",
            "1024x1792",
        )
        private val DALL_E_3_QUALITIES = listOf("standard", "hd")
        private val DALL_E_3_SIZE_MULTIPLIERS = mapOf(
            "1792x1024" to 2.0,
            "1024x1792" to 2.0,
        )
        private val OPENAI_GPT_IMAGE_26_COSTS = mapOf(
            "low" to 0.0247,
            "medium" to 0.0435,
            "high" to 0.0527,
            "xhigh" to 0.0937,
            "max" to 0.2107,
        )
        private val OPENAI_GPT_IMAGE_25_COSTS = mapOf(
            "low" to 0.0059,
            "medium" to 0.0132,
            "high" to 0.0527,
            "xhigh" to 0.0937,
            "max" to 0.2107,
        )
        private val OPENAI_GPT_IMAGE_BASIC_COSTS = mapOf(
            "low" to 0.0059,
            "medium" to 0.0132,
            "high" to 0.0527,
        )
        private val OPENAI_IMAGE_MODELS = listOf(
            ImageModelInfo(
                providerId = PROVIDER_ID,
                modelId = "gpt-image-2.6-flare",
                displayName = "GPT Image 2.6 Flare",
                description = "Fast image generation and editing.",
                supportsReferenceImages = true,
                aspectRatios = OPENAI_IMAGE_ASPECTS,
                resolutions = OPENAI_IMAGE_RESOLUTIONS,
                qualities = OPENAI_IMAGE_QUALITIES,
                maxImages = 4,
                sizeMultipliers = OPENAI_SIZE_MULTIPLIERS,
                costs = mapOf(
                    "low" to 0.0247,
                    "medium" to 0.0435,
                    "high" to 0.0527,
                    "xhigh" to 0.0937,
                    "max" to 0.2107,
                ),
            ),
            ImageModelInfo(
                providerId = PROVIDER_ID,
                modelId = "gpt-image-2.6-sunburst",
                displayName = "GPT Image 2.6 Sunburst",
                description = "Detailed images and precise edits.",
                supportsReferenceImages = true,
                aspectRatios = OPENAI_IMAGE_ASPECTS,
                resolutions = OPENAI_IMAGE_RESOLUTIONS,
                qualities = OPENAI_IMAGE_QUALITIES,
                maxImages = 4,
                sizeMultipliers = OPENAI_SIZE_MULTIPLIERS,
                costs = mapOf(
                    "low" to 0.0247,
                    "medium" to 0.0435,
                    "high" to 0.0527,
                    "xhigh" to 0.0937,
                    "max" to 0.2107,
                ),
            ),
            ImageModelInfo(
                providerId = PROVIDER_ID,
                modelId = "gpt-image-2.5-flare",
                displayName = "GPT Image 2.5 Flare",
                description = "Lower-cost drafts and everyday images.",
                supportsReferenceImages = true,
                aspectRatios = OPENAI_IMAGE_ASPECTS,
                resolutions = OPENAI_IMAGE_RESOLUTIONS,
                qualities = OPENAI_IMAGE_QUALITIES,
                maxImages = 4,
                sizeMultipliers = OPENAI_SIZE_MULTIPLIERS,
                costs = mapOf(
                    "low" to 0.0059,
                    "medium" to 0.0132,
                    "high" to 0.0527,
                    "xhigh" to 0.0937,
                    "max" to 0.2107,
                ),
            ),
            ImageModelInfo(
                providerId = PROVIDER_ID,
                modelId = "gpt-image-2.5-sunburst",
                displayName = "GPT Image 2.5 Sunburst",
                description = "Detailed images at the 2.5 rate.",
                supportsReferenceImages = true,
                aspectRatios = OPENAI_IMAGE_ASPECTS,
                resolutions = OPENAI_IMAGE_RESOLUTIONS,
                qualities = OPENAI_IMAGE_QUALITIES,
                maxImages = 4,
                sizeMultipliers = OPENAI_SIZE_MULTIPLIERS,
                costs = mapOf(
                    "low" to 0.0059,
                    "medium" to 0.0132,
                    "high" to 0.0527,
                    "xhigh" to 0.0937,
                    "max" to 0.2107,
                ),
            ),
        )
    }
}
