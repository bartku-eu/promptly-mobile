package bartku.promptly.mobile.provider.openai

import bartku.promptly.mobile.core.domain.AccountIdentity
import bartku.promptly.mobile.core.domain.AuthMethod
import bartku.promptly.mobile.core.domain.Capability
import bartku.promptly.mobile.core.domain.ChatRequest
import bartku.promptly.mobile.core.domain.ChatStreamEvent
import bartku.promptly.mobile.core.domain.ContentModality
import bartku.promptly.mobile.core.domain.ContentPart
import bartku.promptly.mobile.core.domain.EffortLevel
import bartku.promptly.mobile.core.domain.ModelInfo
import bartku.promptly.mobile.core.domain.ProviderAdapter
import bartku.promptly.mobile.core.domain.ProviderCredentials
import bartku.promptly.mobile.core.domain.ProviderDescriptor
import bartku.promptly.mobile.core.domain.ProviderErrorMapper
import bartku.promptly.mobile.core.domain.ProviderFailure
import bartku.promptly.mobile.core.domain.ProviderResult
import bartku.promptly.mobile.core.domain.Support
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

class OpenAiAdapter(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl,
) : ProviderAdapter {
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

            val messages = request.messages.mapNotNull { message ->
                val text = message.parts
                    .filterIsInstance<ContentPart.Text>()
                    .joinToString("\n") { it.text }
                val images = message.parts.filterIsInstance<ContentPart.Image>()
                if (text.isBlank() && images.isEmpty()) {
                    null
                } else {
                    OpenAiMessage(
                        role = message.role.name.lowercase(),
                        content = contentFor(text, images),
                    )
                }
            }
            if (messages.isEmpty()) {
                emit(ChatStreamEvent.Failed(ProviderFailure.InvalidRequest))
                return@flow
            }

            val body = OpenAiChatRequest(
                model = request.modelId,
                messages = messages,
                stream = true,
                reasoningEffort = request.effort?.let { effort ->
                    request.providerEffort ?: effort.name.lowercase()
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
            code in 400..499 -> ProviderFailure.InvalidRequest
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
                Capability.TOOLS to Support.UNKNOWN,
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
    }
}
