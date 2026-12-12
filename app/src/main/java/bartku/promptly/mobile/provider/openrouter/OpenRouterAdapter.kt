package bartku.promptly.mobile.provider.openrouter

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
import okhttp3.Response

class OpenRouterAdapter(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl,
    private val appTitle: String = "Promptly Mobile",
) : ProviderAdapter {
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

            val messages = request.messages.mapNotNull { message ->
                val text = message.parts
                    .filterIsInstance<ContentPart.Text>()
                    .joinToString("\n") { it.text }
                val images = message.parts.filterIsInstance<ContentPart.Image>()
                if (text.isBlank() && images.isEmpty()) {
                    null
                } else {
                    ChatMessageBody(
                        role = message.role.name.lowercase(),
                        content = contentFor(text, images),
                    )
                }
            }
            if (messages.isEmpty()) {
                emit(ChatStreamEvent.Failed(ProviderFailure.InvalidRequest))
                return@flow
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
        return Request.Builder()
            .url(url)
            .header("X-Title", appTitle)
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
            code in 400..499 -> ProviderFailure.InvalidRequest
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
                values.firstOrNull { it == "low" }?.let { put(EffortLevel.LOW, it) }
                if (EffortLevel.LOW !in this) {
                    values.firstOrNull { it == "minimal" }?.let { put(EffortLevel.LOW, it) }
                }
                values.firstOrNull { it == "medium" }?.let { put(EffortLevel.MEDIUM, it) }
                values.firstOrNull { it == "high" }?.let { put(EffortLevel.HIGH, it) }
                if (EffortLevel.HIGH !in this) {
                    values.firstOrNull { it == "xhigh" }?.let { put(EffortLevel.HIGH, it) }
                }
                if (EffortLevel.HIGH !in this) {
                    values.firstOrNull { it == "max" }?.let { put(EffortLevel.HIGH, it) }
                }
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
            ),
            effortValues = effortValues,
            defaultEffort = parseEffort(reasoningObject?.defaultEffort),
        )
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
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
