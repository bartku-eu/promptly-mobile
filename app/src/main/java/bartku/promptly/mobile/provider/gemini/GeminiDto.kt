package bartku.promptly.mobile.provider.gemini

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
internal data class GeminiModelsEnvelope(
    val models: List<GeminiModel> = emptyList(),
    @SerialName("nextPageToken") val nextPageToken: String? = null,
)

@Serializable
internal data class GeminiModel(
    val name: String,
    @SerialName("baseModelId") val baseModelId: String? = null,
    @SerialName("displayName") val displayName: String? = null,
    val description: String? = null,
    @SerialName("inputTokenLimit") val inputTokenLimit: Long? = null,
    @SerialName("outputTokenLimit") val outputTokenLimit: Long? = null,
    @SerialName("supportedGenerationMethods") val supportedGenerationMethods: List<String>? = null,
    val thinking: Boolean? = null,
)

@Serializable
internal data class GeminiErrorEnvelope(
    val error: GeminiError? = null,
)

@Serializable
internal data class GeminiError(
    val code: Int? = null,
    val message: String? = null,
    val status: String? = null,
)

@Serializable
internal data class GeminiRequest(
    val contents: List<GeminiContent>,
    @SerialName("systemInstruction") val systemInstruction: GeminiContent? = null,
    @SerialName("generationConfig") val generationConfig: GeminiGenerationConfig? = null,
    val tools: List<GeminiTool>? = null,
)

@Serializable
internal data class GeminiTool(
    @SerialName("google_search") val googleSearch: GeminiGoogleSearch? = null,
    @SerialName("functionDeclarations") val functionDeclarations: List<JsonElement>? = null,
)

@Serializable
internal data class GeminiGoogleSearch(
    @SerialName("excludeDomains") val excludeDomains: List<String>? = null,
)

@Serializable
internal data class GeminiContent(
    val role: String? = null,
    val parts: List<GeminiPart>,
)

@Serializable
internal data class GeminiPart(
    val text: String? = null,
    val thought: Boolean? = null,
    @SerialName("thoughtSignature") val thoughtSignature: String? = null,
    @SerialName("inlineData") val inlineData: GeminiInlineData? = null,
    @SerialName("functionCall") val functionCall: GeminiFunctionCall? = null,
    @SerialName("functionResponse") val functionResponse: GeminiFunctionResponse? = null,
)

@Serializable
internal data class GeminiFunctionCall(
    val name: String,
    val args: JsonElement? = null,
)

@Serializable
internal data class GeminiFunctionResponse(
    val name: String,
    val response: JsonElement? = null,
)

@Serializable
internal data class GeminiInlineData(
    @SerialName("mimeType") val mimeType: String,
    val data: String,
)

@Serializable
internal data class GeminiGenerationConfig(
    @SerialName("thinkingConfig") val thinkingConfig: GeminiThinkingConfig? = null,
)

@Serializable
internal data class GeminiThinkingConfig(
    @SerialName("thinkingLevel") val thinkingLevel: String? = null,
    @SerialName("thinkingBudget") val thinkingBudget: Int? = null,
    @SerialName("includeThoughts") val includeThoughts: Boolean = false,
)

@Serializable
internal data class GeminiResponse(
    val candidates: List<GeminiCandidate>? = null,
    @SerialName("usageMetadata") val usageMetadata: GeminiUsage? = null,
    val error: GeminiError? = null,
)

@Serializable
internal data class GeminiCandidate(
    val content: GeminiContent? = null,
    @SerialName("finishReason") val finishReason: String? = null,
    @SerialName("groundingMetadata") val groundingMetadata: GeminiGroundingMetadata? = null,
)

@Serializable
internal data class GeminiGroundingMetadata(
    @SerialName("groundingChunks") val groundingChunks: List<GeminiGroundingChunk>? = null,
    @SerialName("webSearchQueries") val webSearchQueries: List<String>? = null,
)

@Serializable
internal data class GeminiGroundingChunk(
    val web: GeminiGroundingWeb? = null,
)

@Serializable
internal data class GeminiGroundingWeb(
    val uri: String? = null,
    val title: String? = null,
)

@Serializable
internal data class GeminiUsage(
    @SerialName("promptTokenCount") val promptTokenCount: Int? = null,
    @SerialName("candidatesTokenCount") val candidatesTokenCount: Int? = null,
)
