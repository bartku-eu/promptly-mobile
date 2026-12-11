package bartku.promptly.mobile.feature.chat

import bartku.promptly.mobile.core.domain.EffortLevel
import bartku.promptly.mobile.data.settings.ModelSelection

enum class ChatRole {
    USER,
    ASSISTANT,
}

data class ModelChoice(
    val providerId: String,
    val modelId: String,
    val accountId: String?,
    val displayName: String,
    val providerName: String,
    val accountLabel: String?,
)

data class UiMessage(
    val id: Long,
    val role: ChatRole,
    val text: String = "",
    val isStreaming: Boolean = false,
    val isStopped: Boolean = false,
    val errorText: String? = null,
)

data class ChatUiState(
    val history: List<String> = emptyList(),
    val selectedHistoryIndex: Int? = null,
    val messages: List<UiMessage> = emptyList(),
    val draft: String = "",
    val isGenerating: Boolean = false,
    val effort: EffortLevel = EffortLevel.MEDIUM,
    val effortSupported: Boolean = true,
    val supportedEfforts: Set<EffortLevel>? = null,
    val effortNotice: String? = null,
    val modelLabel: String = "Demo model",
    val modelProviderLabel: String? = "Promptly Demo",
    val activeSelection: ModelSelection = ModelSelection(),
    val modelChoices: List<ModelChoice> = emptyList(),
)
