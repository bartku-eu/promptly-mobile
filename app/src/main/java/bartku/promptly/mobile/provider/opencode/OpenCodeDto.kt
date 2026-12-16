package bartku.promptly.mobile.provider.opencode

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
internal data class OpenCodeModelsEnvelope(
    val data: List<OpenCodeModel> = emptyList(),
)

@Serializable
internal data class OpenCodeModel(
    val id: String,
    val name: String? = null,
    val type: String? = null,
    val description: String? = null,
    val modalities: OpenCodeModalities? = null,
    val capabilities: OpenCodeCapabilities? = null,
    val limit: OpenCodeLimit? = null,
    val cost: OpenCodeCost? = null,
)

@Serializable
internal data class OpenCodeModalities(
    val input: List<String>? = null,
    val output: List<String>? = null,
)

@Serializable
internal data class OpenCodeCapabilities(
    val tools: OpenCodeSupport? = null,
    val reasoning: OpenCodeReasoning? = null,
)

@Serializable
internal data class OpenCodeSupport(
    val supported: Boolean? = null,
)

@Serializable
internal data class OpenCodeReasoning(
    val supported: Boolean? = null,
    val effort: List<String>? = null,
    val toggle: Boolean? = null,
)

@Serializable
internal data class OpenCodeLimit(
    val context: Long? = null,
    val input: Long? = null,
    val output: Long? = null,
)

@Serializable
internal data class OpenCodeCost(
    val text: OpenCodeTextCost? = null,
)

@Serializable
internal data class OpenCodeTextCost(
    val input: OpenCodePrice? = null,
    val output: OpenCodePrice? = null,
)

@Serializable
internal data class OpenCodePrice(
    val price: Double? = null,
)

@Serializable
internal data class OpenCodeErrorEnvelope(
    val error: OpenCodeError? = null,
)

@Serializable
internal data class OpenCodeError(
    val message: String? = null,
    val type: String? = null,
    val code: JsonElement? = null,
)

@Serializable
internal data class OpenCodeChatRequest(
    val model: String,
    val messages: List<OpenCodeMessage>,
    val stream: Boolean = true,
    @SerialName("reasoning_effort") val reasoningEffort: String? = null,
    val tools: List<JsonElement>? = null,
)

@Serializable
internal data class OpenCodeMessage(
    val role: String,
    val content: JsonElement? = null,
    @SerialName("tool_calls") val toolCalls: List<OpenCodeToolCall>? = null,
    @SerialName("tool_call_id") val toolCallId: String? = null,
)

@Serializable
internal data class OpenCodeToolCall(
    val id: String? = null,
    val type: String = "function",
    val function: OpenCodeFunctionCall? = null,
    val index: Int? = null,
)

@Serializable
internal data class OpenCodeFunctionCall(
    val name: String? = null,
    val arguments: String? = null,
)

@Serializable
internal data class OpenCodeStreamChunk(
    val choices: List<OpenCodeStreamChoice>? = null,
    val usage: OpenCodeUsage? = null,
    val error: OpenCodeError? = null,
)

@Serializable
internal data class OpenCodeStreamChoice(
    val delta: OpenCodeDelta? = null,
    @SerialName("finish_reason") val finishReason: String? = null,
)

@Serializable
internal data class OpenCodeDelta(
    val content: String? = null,
    @SerialName("tool_calls") val toolCalls: List<OpenCodeToolCall>? = null,
)

@Serializable
internal data class OpenCodeUsage(
    @SerialName("prompt_tokens") val promptTokens: Int? = null,
    @SerialName("completion_tokens") val completionTokens: Int? = null,
)
