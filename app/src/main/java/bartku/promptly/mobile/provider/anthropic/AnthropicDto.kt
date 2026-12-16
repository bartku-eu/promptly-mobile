package bartku.promptly.mobile.provider.anthropic

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class AnthropicModelsEnvelope(
    val data: List<AnthropicModel> = emptyList(),
    @SerialName("has_more") val hasMore: Boolean = false,
    @SerialName("last_id") val lastId: String? = null,
)

@Serializable
internal data class AnthropicModel(
    val id: String,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("max_input_tokens") val maxInputTokens: Long? = null,
    @SerialName("max_tokens") val maxTokens: Long? = null,
    val capabilities: AnthropicCapabilities? = null,
)

@Serializable
internal data class AnthropicCapabilities(
    val effort: AnthropicEffort? = null,
    @SerialName("image_input") val imageInput: CapabilitySupport? = null,
    @SerialName("pdf_input") val pdfInput: CapabilitySupport? = null,
)

@Serializable
internal data class AnthropicEffort(
    val supported: Boolean = false,
    val low: CapabilitySupport? = null,
    val medium: CapabilitySupport? = null,
    val high: CapabilitySupport? = null,
    val xhigh: CapabilitySupport? = null,
    val max: CapabilitySupport? = null,
)

@Serializable
internal data class CapabilitySupport(
    val supported: Boolean = false,
)

@Serializable
internal data class AnthropicRequest(
    val model: String,
    @SerialName("max_tokens") val maxTokens: Int = 8192,
    val messages: List<AnthropicMessage>,
    val stream: Boolean = true,
    val system: String? = null,
    @SerialName("output_config") val outputConfig: AnthropicOutputConfig? = null,
    val tools: List<kotlinx.serialization.json.JsonElement>? = null,
)

@Serializable
internal data class AnthropicMessage(
    val role: String,
    val content: kotlinx.serialization.json.JsonElement,
)

@Serializable
internal data class AnthropicOutputConfig(
    val effort: String? = null,
)

@Serializable
internal data class AnthropicErrorEnvelope(
    val type: String? = null,
    val error: AnthropicError? = null,
)

@Serializable
internal data class AnthropicError(
    val type: String? = null,
    val message: String? = null,
)

@Serializable
internal data class AnthropicStreamEvent(
    val type: String? = null,
    val index: Int? = null,
    val message: AnthropicMessageStart? = null,
    @SerialName("content_block") val contentBlock: AnthropicContentBlock? = null,
    val delta: AnthropicDelta? = null,
    val usage: AnthropicUsage? = null,
    val error: AnthropicError? = null,
)

@Serializable
internal data class AnthropicContentBlock(
    val type: String? = null,
    val id: String? = null,
    val name: String? = null,
    val input: kotlinx.serialization.json.JsonElement? = null,
)

@Serializable
internal data class AnthropicMessageStart(
    val usage: AnthropicUsage? = null,
)

@Serializable
internal data class AnthropicDelta(
    val type: String? = null,
    val text: String? = null,
    val thinking: String? = null,
    @SerialName("partial_json") val partialJson: String? = null,
    @SerialName("stop_reason") val stopReason: String? = null,
)

@Serializable
internal data class AnthropicUsage(
    @SerialName("input_tokens") val inputTokens: Int? = null,
    @SerialName("output_tokens") val outputTokens: Int? = null,
)
