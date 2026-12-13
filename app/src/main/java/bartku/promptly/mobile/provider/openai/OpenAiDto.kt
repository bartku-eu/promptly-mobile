package bartku.promptly.mobile.provider.openai

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
internal data class OpenAiModelsEnvelope(
    val data: List<OpenAiModel> = emptyList(),
)

@Serializable
internal data class OpenAiModel(
    val id: String,
    @SerialName("owned_by") val ownedBy: String? = null,
    @SerialName("shutdown_date") val shutdownDate: String? = null,
)

@Serializable
internal data class OpenAiErrorEnvelope(
    val error: OpenAiError? = null,
)

@Serializable
internal data class OpenAiError(
    val message: String? = null,
    val type: String? = null,
    val code: JsonElement? = null,
)

@Serializable
internal data class OpenAiChatRequest(
    val model: String,
    val messages: List<OpenAiMessage>,
    val stream: Boolean = true,
    @SerialName("reasoning_effort") val reasoningEffort: String? = null,
    @SerialName("web_search_options") val webSearchOptions: JsonElement? = null,
)

@Serializable
internal data class OpenAiMessage(
    val role: String,
    val content: kotlinx.serialization.json.JsonElement,
)

@Serializable
internal data class OpenAiStreamChunk(
    val choices: List<OpenAiStreamChoice>? = null,
    val usage: OpenAiUsage? = null,
    val error: OpenAiError? = null,
)

@Serializable
internal data class OpenAiStreamChoice(
    val delta: OpenAiDelta? = null,
    @SerialName("finish_reason") val finishReason: String? = null,
)

@Serializable
internal data class OpenAiDelta(
    val content: String? = null,
    @SerialName("reasoning_content") val reasoningContent: String? = null,
)

@Serializable
internal data class OpenAiUsage(
    @SerialName("prompt_tokens") val promptTokens: Int? = null,
    @SerialName("completion_tokens") val completionTokens: Int? = null,
)

@Serializable
internal data class OpenAiImagesResponse(
    val data: List<OpenAiImageData> = emptyList(),
)

@Serializable
internal data class OpenAiImageData(
    @SerialName("b64_json") val b64Json: String? = null,
    val url: String? = null,
    @SerialName("media_type") val mediaType: String? = null,
)
