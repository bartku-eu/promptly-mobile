package bartku.promptly.mobile.provider.ollama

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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class OllamaAdapter(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl,
) : ProviderAdapter {
    val providerId: String = PROVIDER_ID

    override val descriptor = ProviderDescriptor(
        id = PROVIDER_ID,
        displayName = "Ollama Cloud",
        description = "Use an Ollama Cloud API key with the OpenAI-compatible cloud API.",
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
                    requestBuilder("v1", "models")
                        .header("Authorization", "Bearer $key")
                        .get()
                        .build(),
                ).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext ProviderResult.Failure(
                            errorFor(response, modelId = null),
                        )
                    }
                    ProviderResult.Success(
                        AccountIdentity(
                            providerAccountId = null,
                            displayName = "Ollama Cloud",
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
                    requestBuilder("api", "tags")
                        .header("Authorization", "Bearer $key")
                        .get()
                        .build(),
                ).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext ProviderResult.Failure(
                            errorFor(response, modelId = null),
                        )
                    }
                    val parsed = runCatching {
                        json.decodeFromString<OllamaTagsEnvelope>(response.body.string())
                    }.getOrNull()
                        ?: return@withContext ProviderResult.Failure(
                            ProviderFailure.Unknown("Invalid model catalogue response"),
                        )
                    ProviderResult.Success(
                        parsed.models
                            .mapNotNull { model -> model.toModelInfo() }
                            .sortedBy { it.displayName.lowercase() },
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
            val body = OllamaChatRequest(
                model = request.modelId,
                messages = messages,
                stream = true,
                reasoningEffort = request.effort?.let { effort ->
                    request.providerEffort ?: effort.name.lowercase()
                },
                tools = tools,
                streamOptions = OllamaStreamOptions(includeUsage = true),
            )
            val httpRequest = requestBuilder("v1", "chat", "completions")
                .header("Authorization", "Bearer $key")
                .header("Accept", "text/event-stream")
                .post(json.encodeToString(body).toRequestBody(JSON_MEDIA_TYPE))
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
                            json.decodeFromString<OllamaStreamChunk>(payload)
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
                        (delta?.reasoning ?: delta?.reasoningContent)
                            ?.takeIf { it.isNotEmpty() }
                            ?.let { emit(ChatStreamEvent.ReasoningDelta(it)) }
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
                        accumulator.toEvent("call_$index")?.let { emit(it) }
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

    private fun OllamaTagModel.toModelInfo(): ModelInfo? {
        val id = model?.takeIf { it.isNotBlank() }
            ?: name?.takeIf { it.isNotBlank() }
            ?: return null
        val caps = capabilities
            ?.map { it.lowercase() }
            ?.takeIf { it.isNotEmpty() }
        if (caps != null && "completion" !in caps) return null
        val vision = caps?.contains("vision") == true
        val toolsSupported = caps?.contains("tools") == true
        val thinking = caps?.contains("thinking") == true
        val effortValues = if (thinking) {
            mapOf(
                EffortLevel.MINIMAL to "minimal",
                EffortLevel.LOW to "low",
                EffortLevel.MEDIUM to "medium",
                EffortLevel.HIGH to "high",
                EffortLevel.MAX to "max",
            )
        } else {
            null
        }
        val description = buildList {
            add("Ollama Cloud")
            if (caps != null) {
                add(caps.joinToString(", "))
            }
        }.joinToString(" · ")
        return ModelInfo(
            providerId = PROVIDER_ID,
            modelId = id,
            displayName = name?.takeIf { it.isNotBlank() } ?: id,
            description = description,
            inputModalities = buildSet {
                add(ContentModality.TEXT)
                if (vision) add(ContentModality.IMAGE)
            },
            outputModalities = setOf(ContentModality.TEXT),
            capabilities = mapOf(
                Capability.STREAMING to Support.SUPPORTED,
                Capability.VISION to when {
                    caps == null -> Support.UNKNOWN
                    vision -> Support.SUPPORTED
                    else -> Support.UNSUPPORTED
                },
                Capability.FILES to Support.UNSUPPORTED,
                Capability.PDF to Support.UNSUPPORTED,
                Capability.REASONING to when {
                    caps == null -> Support.UNKNOWN
                    thinking -> Support.SUPPORTED
                    else -> Support.UNSUPPORTED
                },
                Capability.TOOLS to when {
                    caps == null -> Support.UNKNOWN
                    toolsSupported -> Support.SUPPORTED
                    else -> Support.UNSUPPORTED
                },
                Capability.WEB_SEARCH to Support.UNSUPPORTED,
            ),
            effortValues = effortValues,
            defaultEffort = if (thinking) EffortLevel.MEDIUM else null,
        )
    }

    private fun chatMessages(messages: List<ChatMessage>): List<OllamaMessage> = buildList {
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
                        OllamaMessage(
                            role = "tool",
                            content = JsonPrimitive(result.content),
                            toolCallId = result.callId,
                        ),
                    )
                }
                message.role == DomainChatRole.ASSISTANT && toolCalls.isNotEmpty() -> {
                    add(
                        OllamaMessage(
                            role = "assistant",
                            content = text.takeIf { it.isNotBlank() }?.let(::JsonPrimitive),
                            toolCalls = toolCalls.map { call ->
                                OllamaToolCall(
                                    id = call.id,
                                    type = "function",
                                    function = OllamaFunctionCall(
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
                        OllamaMessage(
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

    private fun requestBuilder(vararg segments: String): Request.Builder {
        val url = baseUrl.newBuilder().apply {
            segments.forEach { segment -> addPathSegment(segment) }
        }.build()
        return Request.Builder().url(url)
    }

    private fun apiKey(credentials: ProviderCredentials?): String? =
        (credentials as? ProviderCredentials.ApiKey)?.key?.trim()?.takeIf { it.isNotEmpty() }

    private fun errorFor(
        response: okhttp3.Response,
        modelId: String?,
    ): ProviderFailure {
        val retryAfter = response.header("Retry-After")?.toLongOrNull()
        val message = readErrorMessage(response)
        return mapHttpError(response.code, message, retryAfter, modelId)
    }

    private fun readErrorMessage(response: okhttp3.Response): String? = runCatching {
        val body = response.body.string()
        val root = json.parseToJsonElement(body).jsonObject
        val error = root["error"]
        when (error) {
            is JsonObject -> error["message"]?.jsonPrimitive?.contentOrNull
                ?: error.toString()
            is JsonPrimitive -> error.contentOrNull
            else -> root["message"]?.jsonPrimitive?.contentOrNull
        }
    }.getOrNull()

    private fun apiError(error: JsonElement, modelId: String?): ProviderFailure {
        val message = when (error) {
            is JsonObject -> error["message"]?.jsonPrimitive?.contentOrNull ?: error.toString()
            is JsonPrimitive -> error.contentOrNull
            else -> null
        }
        return mapHttpError(400, message, null, modelId)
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

    companion object {
        const val PROVIDER_ID = "ollama"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
