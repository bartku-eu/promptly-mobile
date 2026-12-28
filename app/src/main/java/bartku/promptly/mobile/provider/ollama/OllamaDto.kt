package bartku.promptly.mobile.provider.ollama

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
internal data class OllamaTagsEnvelope(
    val models: List<OllamaTagModel> = emptyList(),
)

@Serializable
internal data class OllamaTagModel(
    val name: String? = null,
    val model: String? = null,
    @SerialName("modified_at") val modifiedAt: String? = null,
    val size: Long? = null,
    val digest: String? = null,
    val details: OllamaTagDetails? = null,
    val capabilities: List<String>? = null,
)

@Serializable
internal data class OllamaTagDetails(
    val format: String? = null,
    val family: String? = null,
    val families: List<String>? = null,
    @SerialName("parameter_size") val parameterSize: String? = null,
    @SerialName("quantization_level") val quantizationLevel: String? = null,
)

@Serializable
internal data class OllamaChatRequest(
    val model: String,
    val messages: List<OllamaMessage>,
    val stream: Boolean = true,
    @SerialName("reasoning_effort") val reasoningEffort: String? = null,
    val tools: List<JsonElement>? = null,
    @SerialName("stream_options") val streamOptions: OllamaStreamOptions? = null,
)

@Serializable
internal data class OllamaStreamOptions(
    @SerialName("include_usage") val includeUsage: Boolean = true,
)

@Serializable
internal data class OllamaMessage(
    val role: String,
    val content: JsonElement? = null,
    @SerialName("tool_calls") val toolCalls: List<OllamaToolCall>? = null,
    @SerialName("tool_call_id") val toolCallId: String? = null,
)

@Serializable
internal data class OllamaToolCall(
    val id: String? = null,
    val type: String = "function",
    val function: OllamaFunctionCall? = null,
    val index: Int? = null,
)

@Serializable
internal data class OllamaFunctionCall(
    val name: String? = null,
    val arguments: String? = null,
)

@Serializable
internal data class OllamaStreamChunk(
    val choices: List<OllamaStreamChoice>? = null,
    val usage: OllamaUsage? = null,
    val error: JsonElement? = null,
)

@Serializable
internal data class OllamaStreamChoice(
    val delta: OllamaDelta? = null,
    @SerialName("finish_reason") val finishReason: String? = null,
)

@Serializable
internal data class OllamaDelta(
    val content: String? = null,
    val reasoning: String? = null,
    @SerialName("reasoning_content") val reasoningContent: String? = null,
    @SerialName("tool_calls") val toolCalls: List<OllamaToolCall>? = null,
)

@Serializable
internal data class OllamaUsage(
    @SerialName("prompt_tokens") val promptTokens: Int? = null,
    @SerialName("completion_tokens") val completionTokens: Int? = null,
)
