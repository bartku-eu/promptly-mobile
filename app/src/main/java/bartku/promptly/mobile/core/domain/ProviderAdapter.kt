package bartku.promptly.mobile.core.domain

import kotlinx.coroutines.flow.Flow

enum class DomainChatRole {
    USER,
    ASSISTANT,
    SYSTEM,
}

sealed interface ContentPart {
    data class Text(val text: String) : ContentPart
    data class Image(
        val bytes: ByteArray,
        val mimeType: String,
        val displayName: String? = null,
    ) : ContentPart
    data class File(
        val localUri: String,
        val mimeType: String,
        val displayName: String,
    ) : ContentPart
    data class ToolCall(
        val id: String,
        val name: String,
        val arguments: String,
        val thoughtSignature: String? = null,
    ) : ContentPart
    data class ToolResult(
        val callId: String,
        val name: String,
        val content: String,
        val isError: Boolean = false,
    ) : ContentPart
}

data class ToolParameter(
    val name: String,
    val description: String,
    val required: Boolean = false,
    val enumValues: List<String> = emptyList(),
)

data class ToolDefinition(
    val name: String,
    val description: String,
    val parameters: List<ToolParameter> = emptyList(),
)

data class ChatMessage(
    val role: DomainChatRole,
    val parts: List<ContentPart>,
) {
    companion object {
        fun text(role: DomainChatRole, text: String): ChatMessage =
            ChatMessage(role, listOf(ContentPart.Text(text)))
    }
}

data class ChatRequest(
    val requestId: String,
    val modelId: String,
    val messages: List<ChatMessage>,
    val effort: EffortLevel? = null,
    val providerEffort: String? = null,
    val maxOutputTokens: Long? = null,
    val webSearch: Boolean = false,
    val tools: List<ToolDefinition> = emptyList(),
)

data class WebSource(
    val title: String?,
    val url: String,
)

sealed interface ChatStreamEvent {
    data object Started : ChatStreamEvent
    data class TextDelta(val text: String) : ChatStreamEvent
    data class ReasoningDelta(val text: String) : ChatStreamEvent
    data class Usage(
        val inputTokens: Int?,
        val outputTokens: Int?,
        val costUsd: Double? = null,
    ) : ChatStreamEvent
    data class Sources(val sources: List<WebSource>) : ChatStreamEvent
    data class ToolCall(
        val id: String,
        val name: String,
        val arguments: String,
        val thoughtSignature: String? = null,
    ) : ChatStreamEvent
    data object Completed : ChatStreamEvent
    data class Failed(val failure: ProviderFailure) : ChatStreamEvent
}

interface ProviderAdapter {
    val descriptor: ProviderDescriptor

    suspend fun validate(credentials: ProviderCredentials?): ProviderResult<AccountIdentity>

    suspend fun listModels(credentials: ProviderCredentials?): ProviderResult<List<ModelInfo>>

    fun supportsWebSearch(model: ModelInfo): Boolean =
        model.support(Capability.WEB_SEARCH) == Support.SUPPORTED

    fun stream(
        request: ChatRequest,
        credentials: ProviderCredentials?,
    ): Flow<ChatStreamEvent>
}

class ProviderRegistry(adapters: List<ProviderAdapter>) {
    private val byId = adapters.associateBy { it.descriptor.id }

    fun all(): List<ProviderAdapter> = byId.values.toList()

    fun find(providerId: String): ProviderAdapter? = byId[providerId]

    fun descriptor(providerId: String): ProviderDescriptor? = byId[providerId]?.descriptor
}
