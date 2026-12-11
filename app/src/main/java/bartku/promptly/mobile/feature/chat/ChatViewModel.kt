package bartku.promptly.mobile.feature.chat

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import bartku.promptly.mobile.R
import bartku.promptly.mobile.data.settings.EffortLevel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ChatViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application
    private val historyTitles = listOf(
        R.string.history_1,
        R.string.history_2,
        R.string.history_3,
        R.string.history_4,
        R.string.history_5,
    ).map(app::getString)

    private val _state = MutableStateFlow(ChatUiState(history = historyTitles))
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    private var generationJob: Job? = null
    private var nextMessageId = 1L
    private var defaultEffort = EffortLevel.MEDIUM

    fun setDefaultEffort(level: EffortLevel) {
        defaultEffort = level
        _state.update { current ->
            if (current.messages.isEmpty()) current.copy(effort = level) else current
        }
    }

    fun onDraftChange(value: String) {
        _state.update { it.copy(draft = value) }
    }

    fun onSuggestionSelected(text: String) {
        _state.update { it.copy(draft = text) }
    }

    fun onSend() {
        val current = _state.value
        val text = current.draft.trim()
        if (text.isEmpty() || current.isGenerating) return

        generationJob?.cancel()
        val assistantId = nextMessageId + 1
        _state.update {
            it.copy(
                messages = it.messages + UiMessage(
                    id = nextMessageId,
                    role = ChatRole.USER,
                    text = text,
                ) + UiMessage(
                    id = assistantId,
                    role = ChatRole.ASSISTANT,
                    isStreaming = true,
                ),
                draft = "",
                isGenerating = true,
                selectedHistoryIndex = null,
            )
        }
        nextMessageId += 2

        val reply = app.getString(R.string.mock_reply)
        generationJob = viewModelScope.launch {
            reply.chunked(4).forEach { chunk ->
                delay(16)
                _state.update { state ->
                    state.copy(
                        messages = state.messages.map { message ->
                            if (message.id == assistantId) {
                                message.copy(text = message.text + chunk)
                            } else {
                                message
                            }
                        },
                    )
                }
            }
            _state.update { state ->
                state.copy(
                    messages = state.messages.map { message ->
                        if (message.id == assistantId) message.copy(isStreaming = false) else message
                    },
                    isGenerating = false,
                )
            }
        }
    }

    fun onStop() {
        if (!_state.value.isGenerating) return
        generationJob?.cancel()
        generationJob = null
        _state.update { state ->
            state.copy(
                isGenerating = false,
                messages = state.messages.map { message ->
                    if (message.isStreaming) {
                        message.copy(isStreaming = false, isStopped = true)
                    } else {
                        message
                    }
                },
            )
        }
    }

    fun onNewChat() {
        generationJob?.cancel()
        generationJob = null
        _state.update {
            it.copy(
                messages = emptyList(),
                draft = "",
                isGenerating = false,
                selectedHistoryIndex = null,
                effort = defaultEffort,
            )
        }
    }

    fun onSelectConversation(index: Int) {
        generationJob?.cancel()
        generationJob = null
        _state.update { state ->
            state.copy(
                selectedHistoryIndex = index,
                messages = listOf(
                    UiMessage(
                        id = nextMessageId++,
                        role = ChatRole.USER,
                        text = app.getString(R.string.sample_user_1),
                    ),
                    UiMessage(
                        id = nextMessageId++,
                        role = ChatRole.ASSISTANT,
                        text = app.getString(R.string.sample_assistant_1),
                    ),
                    UiMessage(
                        id = nextMessageId++,
                        role = ChatRole.USER,
                        text = app.getString(R.string.sample_user_2),
                    ),
                    UiMessage(
                        id = nextMessageId++,
                        role = ChatRole.ASSISTANT,
                        text = app.getString(R.string.sample_assistant_2),
                    ),
                ),
                draft = "",
                isGenerating = false,
            )
        }
    }

    fun onEffortChange(level: EffortLevel) {
        _state.update { it.copy(effort = level) }
    }
}
