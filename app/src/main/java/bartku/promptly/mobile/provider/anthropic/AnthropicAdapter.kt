package bartku.promptly.mobile.provider.anthropic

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
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class AnthropicAdapter(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl,
    private val apiVersion: String = API_VERSION,
) : ProviderAdapter {
    override val descriptor = ProviderDescriptor(
        id = PROVIDER_ID,
        displayName = "Anthropic",
        description = "Use an Anthropic API key with the Messages API.",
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
                    requestBuilder("models", limit = 1)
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
                            displayName = "Anthropic",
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
                    requestBuilder("models", limit = 1000)
                        .header("Authorization", "Bearer $key")
                        .get()
                        .build(),
                ).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext ProviderResult.Failure(errorFor(response))
                    }
                    val parsed = runCatching {
                        json.decodeFromString<AnthropicModelsEnvelope>(response.body.string())
                    }.getOrNull()
                        ?: return@withContext ProviderResult.Failure(
                            ProviderFailure.Unknown("Invalid model catalogue response"),
                        )
                    ProviderResult.Success(parsed.data.map(::modelInfo))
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
            val messages = anthropicMessages(request.messages)
            if (messages.isEmpty()) {
                emit(ChatStreamEvent.Failed(ProviderFailure.InvalidRequest()))
                return@flow
            }

            val tools = buildList {
                if (request.webSearch) {
                    add(
                        buildJsonObject {
                            put("type", "web_search_20250305")
                            put("name", "web_search")
                            put("max_uses", 5)
                        },
                    )
                }
                request.tools.forEach { tool ->
                    add(
                        buildJsonObject {
                            put("name", tool.name)
                            put("description", tool.description)
                            put("input_schema", tool.toJsonSchema())
                        },
                    )
                }
            }
            val body = AnthropicRequest(
                model = request.modelId,
                maxTokens = requestedMaxTokens(request),
                messages = messages,
                stream = true,
                system = system,
                outputConfig = request.effort?.let { effort ->
                    AnthropicOutputConfig(
                        effort = request.providerEffort ?: effort.name.lowercase(),
                    )
                },
                tools = tools.takeIf { it.isNotEmpty() },
            )
            val httpRequest = requestBuilder("messages")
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
                        if (line.isBlank()) continue
                        if (!line.startsWith("data:")) continue
                        val payload = line.removePrefix("data:").trim()
                        val event = runCatching {
                            json.decodeFromString<AnthropicStreamEvent>(payload)
                        }.getOrNull() ?: continue

                        when (event.type) {
                            "message_start" -> {
                                event.message?.usage?.inputTokens?.let { input ->
                                    emit(
                                        ChatStreamEvent.Usage(
                                            inputTokens = input,
                                            outputTokens = null,
                                        ),
                                    )
                                }
                            }
                            "content_block_start" -> {
                                val block = event.contentBlock
                                if (block?.type == "tool_use") {
                                    val index = event.index ?: 0
                                    pendingToolCalls.getOrPut(index) { ToolCallAccumulator() }
                                        .update(
                                            id = block.id,
                                            name = block.name,
                                        )
                                }
                            }
                            "content_block_delta" -> {
                                when (event.delta?.type) {
                                    "text_delta" -> event.delta.text
                                        ?.takeIf { it.isNotEmpty() }
                                        ?.let { emit(ChatStreamEvent.TextDelta(it)) }
                                    "thinking_delta" -> event.delta.thinking
                                        ?.takeIf { it.isNotEmpty() }
                                        ?.let { emit(ChatStreamEvent.ReasoningDelta(it)) }
                                    "input_json_delta" -> {
                                        val index = event.index ?: 0
                                        pendingToolCalls.getOrPut(index) { ToolCallAccumulator() }
                                            .update(argumentsDelta = event.delta.partialJson)
                                    }
                                }
                            }
                            "content_block_stop" -> {
                                val index = event.index ?: 0
                                pendingToolCalls.remove(index)?.toEvent("tool_$index")?.let {
                                    emit(it)
                                }
                            }
                            "message_delta" -> {
                                if (event.delta?.stopReason != null) {
                                    sawFinish = true
                                }
                                event.usage?.outputTokens?.let { output ->
                                    emit(
                                        ChatStreamEvent.Usage(
                                            inputTokens = null,
                                            outputTokens = output,
                                        ),
                                    )
                                }
                            }
                            "message_stop" -> {
                                sawDone = true
                            }
                            "error" -> {
                                failed = true
                                emit(
                                    ChatStreamEvent.Failed(
                                        apiError(event.error, request.modelId),
                                    ),
                                )
                                return@use
                            }
                        }
                    }
                }

                if (!failed) {
                    pendingToolCalls.toSortedMap().forEach { (index, accumulator) ->
                        accumulator.toEvent("tool_$index")?.let {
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

    private fun requestBuilder(vararg segments: String, limit: Int? = null): Request.Builder {
        var url = baseUrl
        segments.forEach { segment ->
            url = url.newBuilder().addPathSegment(segment).build()
        }
        if (limit != null) {
            url = url.newBuilder().addQueryParameter("limit", limit.toString()).build()
        }
        return Request.Builder()
            .url(url)
            .header("anthropic-version", apiVersion)
    }

    private fun apiKey(credentials: ProviderCredentials?): String? =
        (credentials as? ProviderCredentials.ApiKey)?.key
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

    private fun anthropicMessages(messages: List<ChatMessage>): List<AnthropicMessage> {
        val result = mutableListOf<AnthropicMessage>()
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
                    result += AnthropicMessage(
                        role = "user",
                        content = buildJsonArray {
                            toolResults.forEach { toolResult ->
                                add(
                                    buildJsonObject {
                                        put("type", "tool_result")
                                        put("tool_use_id", toolResult.callId)
                                        if (toolResult.isError) put("is_error", true)
                                        put("content", toolResult.content)
                                    },
                                )
                            }
                        },
                    )
                }
                message.role == DomainChatRole.ASSISTANT && toolCalls.isNotEmpty() -> {
                    result += AnthropicMessage(
                        role = "assistant",
                        content = buildJsonArray {
                            if (text.isNotBlank()) {
                                add(
                                    buildJsonObject {
                                        put("type", "text")
                                        put("text", text)
                                    },
                                )
                            }
                            toolCalls.forEach { call ->
                                add(
                                    buildJsonObject {
                                        put("type", "tool_use")
                                        put("id", call.id)
                                        put("name", call.name)
                                        put("input", parseToolInput(call.arguments))
                                    },
                                )
                            }
                        },
                    )
                }
                text.isBlank() && images.isEmpty() -> Unit
                else -> {
                    result += AnthropicMessage(
                        role = if (message.role == DomainChatRole.ASSISTANT) {
                            "assistant"
                        } else {
                            "user"
                        },
                        content = contentFor(text, images),
                    )
                }
            }
        }
        return result
    }

    private fun parseToolInput(raw: String): JsonElement =
        runCatching { json.parseToJsonElement(raw) }
            .getOrNull()
            ?: buildJsonObject { }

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
                        put("type", "image")
                        put(
                            "source",
                            buildJsonObject {
                                put("type", "base64")
                                put("media_type", image.mimeType)
                                put(
                                    "data",
                                    Base64.getEncoder().encodeToString(image.bytes),
                                )
                            },
                        )
                    },
                )
            }
        }
    }

    private fun requestedMaxTokens(request: ChatRequest): Int {
        val modelLimit = request.maxOutputTokens?.coerceAtLeast(1024L)
        return modelLimit
            ?.coerceAtMost(MAX_OUTPUT_TOKENS.toLong())
            ?.toInt()
            ?: MAX_OUTPUT_TOKENS
    }

    override fun supportsWebSearch(model: ModelInfo): Boolean {
        if (model.providerId != PROVIDER_ID) return false
        return model.support(Capability.WEB_SEARCH) != Support.UNSUPPORTED
    }

    private fun errorFor(
        response: okhttp3.Response,
        modelId: String? = null,
    ): ProviderFailure {
        val retryAfter = response.header("Retry-After")?.toLongOrNull()
        val message = runCatching {
            json.decodeFromString<AnthropicErrorEnvelope>(response.body.string())
                .error?.message
        }.getOrNull()
        return mapHttpError(response.code, message, retryAfter, modelId)
    }

    private fun apiError(error: AnthropicError?, modelId: String?): ProviderFailure {
        val type = error?.type?.lowercase()
        return when (type) {
            "authentication_error", "permission_error" -> ProviderFailure.AuthInvalid
            "rate_limit_error" -> ProviderFailure.RateLimited(null)
            "overloaded_error" -> ProviderFailure.ServerError(529)
            "not_found_error" -> ProviderFailure.ModelUnavailable(modelId.orEmpty())
            "request_too_large" -> ProviderFailure.ContextTooLarge
            else -> error?.message?.let {
                mapHttpError(400, it, null, modelId)
            } ?: ProviderFailure.Unknown(null)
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
            code == 403 && listOf("quota", "billing", "credit", "limit").any(lower::contains) ->
                ProviderFailure.QuotaExceeded
            code == 403 -> ProviderFailure.AuthInvalid
            code == 404 -> ProviderFailure.ModelUnavailable(modelId.orEmpty())
            code == 408 -> ProviderFailure.Timeout
            code == 413 -> ProviderFailure.ContextTooLarge
            code == 429 -> ProviderFailure.RateLimited(retryAfterSeconds)
            code == 400 && listOf(
                "prompt is too long",
                "context window",
                "too many tokens",
                "input length",
                "maximum context",
            ).any(lower::contains) -> ProviderFailure.ContextTooLarge
            code in 400..499 -> ProviderFailure.InvalidRequest(
                ProviderErrorMapper.sanitize(message),
            )
            code == 529 -> ProviderFailure.ServerError(code)
            code in 500..599 -> ProviderFailure.ServerError(code)
            else -> ProviderFailure.Unknown(ProviderErrorMapper.sanitize(message))
        }
    }

    private fun modelInfo(model: AnthropicModel): ModelInfo {
        val capabilities = model.capabilities
        val effort = capabilities?.effort
        val effortValues = if (effort?.supported == true) {
            buildMap {
                if (effort.low?.supported == true) put(EffortLevel.LOW, "low")
                if (effort.medium?.supported == true) put(EffortLevel.MEDIUM, "medium")
                if (effort.high?.supported == true) put(EffortLevel.HIGH, "high")
            }
        } else {
            emptyMap()
        }
        val vision = capabilities?.imageInput?.supported == true
        val pdf = capabilities?.pdfInput?.supported == true

        return ModelInfo(
            providerId = PROVIDER_ID,
            modelId = model.id,
            displayName = model.displayName?.takeIf { it.isNotBlank() } ?: model.id,
            contextWindow = model.maxInputTokens,
            maxOutputTokens = model.maxTokens,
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
                Capability.TOOLS to Support.SUPPORTED,
                Capability.WEB_SEARCH to Support.SUPPORTED,
            ),
            effortValues = if (effortValues.isEmpty()) null else effortValues,
        )
    }

    companion object {
        const val PROVIDER_ID = "anthropic"
        const val API_VERSION = "2026-10-21"
        const val MAX_OUTPUT_TOKENS = 8192
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
