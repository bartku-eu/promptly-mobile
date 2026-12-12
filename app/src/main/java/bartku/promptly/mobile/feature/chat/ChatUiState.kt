package bartku.promptly.mobile.feature.chat

import bartku.promptly.mobile.application.attachment.AttachmentKind
import bartku.promptly.mobile.core.domain.EffortLevel
import bartku.promptly.mobile.data.conversation.ConversationSummary
import bartku.promptly.mobile.data.settings.FavoriteModels
import bartku.promptly.mobile.data.settings.ModelSelection

enum class ChatRole {
    USER,
    ASSISTANT,
}

data class UiAttachment(
    val id: String,
    val kind: AttachmentKind,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val imageBytes: ByteArray? = null,
    val text: String? = null,
)

data class ModelChoice(
    val providerId: String,
    val modelId: String,
    val accountId: String?,
    val displayName: String,
    val providerName: String,
    val accountLabel: String?,
) {
    val favoriteKey: String
        get() = FavoriteModels.key(providerId, modelId, accountId)
}

data class UiMessage(
    val id: String,
    val role: ChatRole,
    val text: String = "",
    val attachments: List<UiAttachment> = emptyList(),
    val isStreaming: Boolean = false,
    val isStopped: Boolean = false,
    val errorText: String? = null,
    val canRetry: Boolean = false,
)

data class ChatUiState(
    val history: List<ConversationSummary> = emptyList(),
    val selectedConversationId: String? = null,
    val messages: List<UiMessage> = emptyList(),
    val draft: String = "",
    val isGenerating: Boolean = false,
    val effort: EffortLevel = EffortLevel.MEDIUM,
    val effortSupported: Boolean = true,
    val supportedEfforts: Set<EffortLevel>? = null,
    val effortNotice: String? = null,
    val modelNotice: String? = null,
    val modelLabel: String = "",
    val modelProviderLabel: String? = null,
    val activeSelection: ModelSelection = ModelSelection(),
    val modelChoices: List<ModelChoice> = emptyList(),
    val favoriteModelKeys: Set<String> = emptySet(),
    val pendingAttachments: List<UiAttachment> = emptyList(),
    val isPreparingAttachments: Boolean = false,
    val attachmentError: String? = null,
)
