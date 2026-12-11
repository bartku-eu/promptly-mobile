package bartku.promptly.mobile.feature.chat

import bartku.promptly.mobile.data.settings.EffortLevel

enum class ChatRole {
    USER,
    ASSISTANT,
}

data class UiMessage(
    val id: Long,
    val role: ChatRole,
    val text: String = "",
    val isStreaming: Boolean = false,
    val isStopped: Boolean = false,
)

data class ChatUiState(
    val history: List<String> = emptyList(),
    val selectedHistoryIndex: Int? = null,
    val messages: List<UiMessage> = emptyList(),
    val draft: String = "",
    val isGenerating: Boolean = false,
    val effort: EffortLevel = EffortLevel.MEDIUM,
)
