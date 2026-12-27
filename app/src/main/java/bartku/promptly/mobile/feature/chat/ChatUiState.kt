package bartku.promptly.mobile.feature.chat

import bartku.promptly.mobile.application.attachment.AttachmentKind
import bartku.promptly.mobile.core.domain.EffortLevel
import bartku.promptly.mobile.core.domain.ImageModelInfo
import bartku.promptly.mobile.data.conversation.ConversationExport
import bartku.promptly.mobile.data.conversation.ConversationSummary
import bartku.promptly.mobile.data.settings.ComposerMode
import bartku.promptly.mobile.data.settings.AiResponseStyle
import bartku.promptly.mobile.data.settings.DraftRecord
import bartku.promptly.mobile.data.settings.EditorToolbarLayout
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
    val sourceLabel: String? = null,
)

data class ModelChoice(
    val providerId: String,
    val modelId: String,
    val accountId: String?,
    val displayName: String,
    val providerName: String,
    val accountLabel: String?,
    val imageModel: ImageModelInfo? = null,
) {
    val favoriteKey: String
        get() = FavoriteModels.key(providerId, modelId, accountId, isImage = imageModel != null)
}

data class ImageToolConfirmation(
    val prompt: String,
    val modelLabel: String,
    val estimatedCostUsd: Double,
    val aspectRatio: String?,
    val resolution: String?,
)

data class MessageUsage(
    val inputTokens: Int? = null,
    val outputTokens: Int? = null,
    val elapsedMs: Long? = null,
    val costUsd: Double? = null,
)

data class UiMessage(
    val id: String,
    val role: ChatRole,
    val text: String = "",
    val attachments: List<UiAttachment> = emptyList(),
    val isStreaming: Boolean = false,
    val isStopped: Boolean = false,
    val errorText: String? = null,
    val canRetry: Boolean = false,
    val reasoning: String = "",
    val usage: MessageUsage? = null,
)

data class ChatUiState(
    val history: List<ConversationSummary> = emptyList(),
    val historySearchQuery: String = "",
    val historySearchResults: List<ConversationSummary> = emptyList(),
    val drafts: List<DraftRecord> = emptyList(),
    val conversationDraftIds: Set<String> = emptySet(),
    val generatingConversationIds: Set<String> = emptySet(),
    val selectedConversationId: String? = null,
    val activeDraftId: String? = null,
    val messages: List<UiMessage> = emptyList(),
    val draft: String = "",
    val isGenerating: Boolean = false,
    val effort: EffortLevel = EffortLevel.MEDIUM,
    val effortSupported: Boolean = true,
    val supportedEfforts: Set<EffortLevel>? = null,
    val webSearchEnabled: Boolean = false,
    val webSearchSupported: Boolean = false,
    val showReasoning: Boolean = false,
    val visionUnsupported: Boolean = false,
    val hasDefaultChatModel: Boolean = false,
    val hasDefaultImageModel: Boolean = false,
    val isReady: Boolean = false,
    val effortNotice: String? = null,
    val modelNotice: String? = null,
    val mode: ComposerMode = ComposerMode.CHAT,
    val modelLabel: String = "",
    val modelProviderLabel: String? = null,
    val activeSelection: ModelSelection = ModelSelection(),
    val activeImageSelection: ModelSelection = ModelSelection(),
    val imageLabel: String = "",
    val modelChoices: List<ModelChoice> = emptyList(),
    val favoriteModelKeys: Set<String> = emptySet(),
    val imageDraft: String = "",
    val imageAspect: String = "1:1",
    val imageResolution: String = "1K",
    val imageQuality: String = "medium",
    val imageReferences: List<UiAttachment> = emptyList(),
    val isGeneratingImage: Boolean = false,
    val imageError: String? = null,
    val imageIntentPreview: ImagePromptIntent = ImagePromptIntent.NEW,
    val imageIntentOverride: ImageIntentOverride? = null,
    val imageIntentLlmEnabled: Boolean = false,
    val imageIntentNeedsChoice: Boolean = false,
    val isAnalyzingImageIntent: Boolean = false,
    val imageCostUsd: Double? = null,
    val pendingAttachments: List<UiAttachment> = emptyList(),
    val isPreparingAttachments: Boolean = false,
    val attachmentError: String? = null,
    val toolStatus: String? = null,
    val pendingImageToolConfirmation: ImageToolConfirmation? = null,
    val pendingExport: ConversationExport? = null,
    val workspaceNotice: String? = null,
    val workspaceFavoriteNames: Set<String> = emptySet(),
    val editorFontSize: Float = 14f,
    val editorToolbarLayout: EditorToolbarLayout = EditorToolbarLayout.SCROLL,
    val responseStyle: AiResponseStyle = AiResponseStyle.CLASSIC,
) {
    val hasConversationImages: Boolean
        get() = messages.any { message ->
            message.attachments.any { it.kind == AttachmentKind.IMAGE }
        }
}
