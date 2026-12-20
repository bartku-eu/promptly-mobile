package bartku.promptly.mobile.provider.openrouter

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class KeyEnvelope(
    val data: KeyData? = null,
)

@Serializable
internal data class KeyData(
    val label: String? = null,
)

@Serializable
internal data class ModelsEnvelope(
    val data: List<OpenRouterModel> = emptyList(),
)

@Serializable
internal data class ImageModelsEnvelope(
    val data: List<OpenRouterImageModel> = emptyList(),
)

@Serializable
internal data class OpenRouterImageModel(
    val id: String,
    val name: String? = null,
    val description: String? = null,
    val architecture: Architecture? = null,
    @SerialName("supported_parameters") val supportedParameters: Map<String, ImageParameterDescriptor>? = null,
)

@Serializable
internal data class ImageParameterDescriptor(
    val type: String? = null,
    val values: List<String>? = null,
    val min: Int? = null,
    val max: Int? = null,
)

@Serializable
internal data class ImageEndpointsEnvelope(
    val id: String? = null,
    val endpoints: List<OpenRouterImageEndpoint> = emptyList(),
)

@Serializable
internal data class OpenRouterImageEndpoint(
    val pricing: List<OpenRouterImagePrice> = emptyList(),
)

@Serializable
internal data class OpenRouterImagePrice(
    val billable: String? = null,
    val unit: String? = null,
    @SerialName("cost_usd") val costUsd: Double? = null,
    val variant: String? = null,
)

@Serializable
internal data class OpenRouterModel(
    val id: String,
    val name: String? = null,
    val description: String? = null,
    @SerialName("context_length") val contextLength: Long? = null,
    val architecture: Architecture? = null,
    @SerialName("top_provider") val topProvider: TopProvider? = null,
    @SerialName("supported_parameters") val supportedParameters: List<String>? = null,
    val reasoning: ReasoningSupport? = null,
    val pricing: OpenRouterPricing? = null,
)

@Serializable
internal data class OpenRouterPricing(
    val prompt: String? = null,
    val completion: String? = null,
)

@Serializable
internal data class Architecture(
    @SerialName("input_modalities") val inputModalities: List<String>? = null,
    @SerialName("output_modalities") val outputModalities: List<String>? = null,
)

@Serializable
internal data class TopProvider(
    @SerialName("max_completion_tokens") val maxCompletionTokens: Long? = null,
)

@Serializable
internal data class ReasoningSupport(
    @SerialName("supported_efforts") val supportedEfforts: List<String?>? = null,
    @SerialName("default_effort") val defaultEffort: String? = null,
    val mandatory: Boolean? = null,
)

@Serializable
internal data class ErrorEnvelope(
    val error: ErrorData? = null,
)

@Serializable
internal data class ErrorData(
    val code: Int? = null,
    val message: String? = null,
)

@Serializable
internal data class ChatRequestBody(
    val model: String,
    val messages: List<ChatMessageBody>,
    val stream: Boolean = true,
    val reasoning: ReasoningBody? = null,
    val tools: List<kotlinx.serialization.json.JsonElement>? = null,
)

@Serializable
internal data class ChatMessageBody(
    val role: String,
    val content: kotlinx.serialization.json.JsonElement? = null,
    @SerialName("tool_calls") val toolCalls: List<OpenRouterToolCall>? = null,
    @SerialName("tool_call_id") val toolCallId: String? = null,
)

@Serializable
internal data class OpenRouterToolCall(
    val id: String? = null,
    val type: String = "function",
    val function: OpenRouterFunctionCall? = null,
    val index: Int? = null,
)

@Serializable
internal data class OpenRouterFunctionCall(
    val name: String? = null,
    val arguments: String? = null,
)

@Serializable
internal data class ReasoningBody(
    val effort: String,
    val exclude: Boolean = true,
)

@Serializable
internal data class StreamChunk(
    val id: String? = null,
    val choices: List<StreamChoice>? = null,
    val usage: StreamUsage? = null,
    val error: ErrorData? = null,
)

@Serializable
internal data class StreamChoice(
    val delta: StreamDelta? = null,
    @SerialName("finish_reason") val finishReason: String? = null,
)

@Serializable
internal data class StreamDelta(
    val content: String? = null,
    val reasoning: String? = null,
    @SerialName("reasoning_content") val reasoningContent: String? = null,
    @SerialName("tool_calls") val toolCalls: List<OpenRouterToolCall>? = null,
)

@Serializable
internal data class StreamUsage(
    @SerialName("prompt_tokens") val promptTokens: Int? = null,
    @SerialName("completion_tokens") val completionTokens: Int? = null,
    val cost: Double? = null,
)
