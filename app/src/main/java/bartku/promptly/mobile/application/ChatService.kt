package bartku.promptly.mobile.application

import bartku.promptly.mobile.core.domain.Capability
import bartku.promptly.mobile.core.domain.ChatMessage
import bartku.promptly.mobile.core.domain.ChatRequest
import bartku.promptly.mobile.core.domain.ChatStreamEvent
import bartku.promptly.mobile.core.domain.ContentPart
import bartku.promptly.mobile.core.domain.DomainChatRole
import bartku.promptly.mobile.core.domain.EffortLevel
import bartku.promptly.mobile.core.domain.ModelInfo
import bartku.promptly.mobile.core.domain.ProviderCredentials
import bartku.promptly.mobile.core.domain.ProviderFailure
import bartku.promptly.mobile.core.domain.ProviderRegistry
import bartku.promptly.mobile.core.domain.Support
import bartku.promptly.mobile.core.domain.ToolDefinition
import bartku.promptly.mobile.data.settings.ModelSelection
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

open class ChatService(
    private val registry: ProviderRegistry,
    private val credentialsProvider: suspend (accountId: String) -> ProviderCredentials?,
) {
    open fun stream(
        selection: ModelSelection,
        model: ModelInfo,
        messages: List<ChatMessage>,
        effort: EffortLevel,
        webSearch: Boolean = false,
        tools: List<ToolDefinition> = emptyList(),
    ): Flow<ChatStreamEvent> = flow {
        val providerId = selection.providerId
        if (providerId == null) {
            emit(ChatStreamEvent.Failed(ProviderFailure.ModelUnavailable(model.modelId)))
            return@flow
        }
        val adapter = registry.find(providerId)
        if (adapter == null) {
            emit(ChatStreamEvent.Failed(ProviderFailure.ModelUnavailable(model.modelId)))
            return@flow
        }

        val credentials = if (adapter.descriptor.authMethods.isEmpty()) {
            null
        } else {
            selection.accountId?.let { credentialsProvider(it) }
        }
        if (adapter.descriptor.authMethods.isNotEmpty() && credentials == null) {
            emit(ChatStreamEvent.Failed(ProviderFailure.AuthInvalid))
            return@flow
        }

        val sanitizedMessages = messages.mapNotNull { message ->
            if (message.role == DomainChatRole.ASSISTANT) {
                val parts = message.parts.filterNot { it is ContentPart.Image }
                if (parts.isEmpty()) null else message.copy(parts = parts)
            } else {
                message
            }
        }
        if (sanitizedMessages.isEmpty()) {
            emit(ChatStreamEvent.Failed(ProviderFailure.InvalidRequest()))
            return@flow
        }
        val hasImages = sanitizedMessages.any { message ->
            message.role == DomainChatRole.USER &&
                message.parts.any { it is ContentPart.Image }
        }
        if (hasImages && model.support(Capability.VISION) != Support.SUPPORTED) {
            emit(
                ChatStreamEvent.Failed(
                    ProviderFailure.UnsupportedCapability(Capability.VISION),
                ),
            )
            return@flow
        }

        val effectiveEffort = if (model.support(Capability.REASONING) == Support.UNSUPPORTED) {
            null
        } else {
            effort
        }
        if (effectiveEffort != null && !model.supportsEffort(effectiveEffort)) {
            emit(ChatStreamEvent.Failed(ProviderFailure.UnsupportedEffort(effectiveEffort)))
            return@flow
        }

        val effectiveWebSearch = webSearch && adapter.supportsWebSearch(model)
        val effectiveTools = if (model.support(Capability.TOOLS) == Support.UNSUPPORTED) {
            emptyList()
        } else {
            tools
        }
        emitAll(
            adapter.stream(
                request = ChatRequest(
                    requestId = UUID.randomUUID().toString(),
                    modelId = model.modelId,
                    messages = sanitizedMessages,
                    effort = effectiveEffort,
                    providerEffort = effectiveEffort?.let { model.effortValues?.get(it) },
                    maxOutputTokens = model.maxOutputTokens,
                    webSearch = effectiveWebSearch,
                    tools = effectiveTools,
                ),
                credentials = credentials,
            ),
        )
    }
}
