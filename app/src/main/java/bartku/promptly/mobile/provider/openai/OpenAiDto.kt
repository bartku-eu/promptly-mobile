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
    val tools: List<JsonElement>? = null,
)

@Serializable
internal data class OpenAiMessage(
    val role: String,
    val content: JsonElement? = null,
    @SerialName("tool_calls") val toolCalls: List<OpenAiToolCall>? = null,
    @SerialName("tool_call_id") val toolCallId: String? = null,
)

@Serializable
internal data class OpenAiToolCall(
    val id: String? = null,
    val type: String = "function",
    val function: OpenAiFunctionCall? = null,
    val index: Int? = null,
)

@Serializable
internal data class OpenAiFunctionCall(
    val name: String? = null,
    val arguments: String? = null,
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
    @SerialName("tool_calls") val toolCalls: List<OpenAiToolCall>? = null,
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

@Serializable
internal data class OpenAiResponsesRequest(
    val model: String,
    val input: List<JsonElement>,
    val instructions: String? = null,
    val stream: Boolean = true,
    val reasoning: OpenAiResponsesReasoning? = null,
    val tools: List<JsonElement>? = null,
    @SerialName("max_output_tokens") val maxOutputTokens: Long? = null,
    val store: Boolean? = false,
)

@Serializable
internal data class OpenAiResponsesReasoning(
    val effort: String? = null,
)

@Serializable
internal data class OpenAiResponseStreamEvent(
    val type: String? = null,
    val delta: String? = null,
    val annotation: OpenAiResponseAnnotation? = null,
    val response: OpenAiResponseEnvelope? = null,
    val error: OpenAiError? = null,
    val message: String? = null,
)

@Serializable
internal data class OpenAiResponseEnvelope(
    val usage: OpenAiResponsesUsage? = null,
    val output: List<OpenAiResponseOutput>? = null,
    val error: OpenAiError? = null,
)

@Serializable
internal data class OpenAiResponsesUsage(
    @SerialName("input_tokens") val inputTokens: Int? = null,
    @SerialName("output_tokens") val outputTokens: Int? = null,
)

@Serializable
internal data class OpenAiResponseOutput(
    val type: String? = null,
    val content: List<OpenAiResponseContent>? = null,
    val id: String? = null,
    @SerialName("call_id") val callId: String? = null,
    val name: String? = null,
    val arguments: String? = null,
)

@Serializable
internal data class OpenAiResponseContent(
    val type: String? = null,
    val text: String? = null,
    val annotations: List<OpenAiResponseAnnotation>? = null,
)

@Serializable
internal data class OpenAiResponseAnnotation(
    val type: String? = null,
    val url: String? = null,
    val title: String? = null,
)
