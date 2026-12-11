package bartku.promptly.mobile.feature.chat

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import bartku.promptly.mobile.PromptlyApplication
import bartku.promptly.mobile.R
import bartku.promptly.mobile.application.ChatService
import bartku.promptly.mobile.core.domain.Account
import bartku.promptly.mobile.core.domain.AccountStatus
import bartku.promptly.mobile.core.domain.Capability
import bartku.promptly.mobile.core.domain.ChatMessage
import bartku.promptly.mobile.core.domain.ChatStreamEvent
import bartku.promptly.mobile.core.domain.DomainChatRole
import bartku.promptly.mobile.core.domain.EffortLevel
import bartku.promptly.mobile.core.domain.ModelInfo
import bartku.promptly.mobile.core.domain.ProviderErrorMapper
import bartku.promptly.mobile.core.domain.ProviderRegistry
import bartku.promptly.mobile.core.domain.Support
import bartku.promptly.mobile.data.account.AccountRepository
import bartku.promptly.mobile.data.model.ModelCatalogueRepository
import bartku.promptly.mobile.data.settings.AppSettings
import bartku.promptly.mobile.data.settings.ModelSelection
import bartku.promptly.mobile.data.settings.SettingsRepository
import bartku.promptly.mobile.provider.demo.DemoProviderAdapter
import bartku.promptly.mobile.ui.common.ProviderFailureFormatter
import bartku.promptly.mobile.ui.common.labelRes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ChatViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application
    private val container = (application as PromptlyApplication).container
    private val settingsRepository: SettingsRepository = container.settingsRepository
    private val accountRepository: AccountRepository = container.accountRepository
    private val modelCatalogue: ModelCatalogueRepository = container.modelCatalogueRepository
    private val chatService: ChatService = container.chatService
    private val registry: ProviderRegistry = container.providerRegistry
    private val failureFormatter = ProviderFailureFormatter(application)

    private val historyTitles = listOf(
        R.string.history_1,
        R.string.history_2,
        R.string.history_3,
        R.string.history_4,
        R.string.history_5,
    ).map(app::getString)

    private val _state = MutableStateFlow(
        ChatUiState(
            history = historyTitles,
            modelLabel = app.getString(R.string.demo_model),
            modelChoices = listOf(demoChoice()),
        ),
    )
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    private var settingsValue = AppSettings()
    private var cachedModels: List<ModelInfo> = emptyList()
    private var accounts: List<Account> = emptyList()
    private var generationJob: Job? = null
    private var nextMessageId = 1L
    private var effortOverride: EffortLevel? = null
    private var lastActiveModelKey: String? = null

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                settingsValue = settings
                if (effortOverride == null) {
                    _state.update { it.copy(effort = settings.defaultEffort) }
                }
                deriveModelState()
            }
        }
        viewModelScope.launch {
            modelCatalogue.observeModels().collect { models ->
                cachedModels = models
                deriveModelState()
            }
        }
        viewModelScope.launch {
            accountRepository.observeAccounts().collect { observed ->
                accounts = observed
                deriveModelState()
            }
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

        val model = activeModel()
        val selection = normalizedSelection()
        val assistantId = nextMessageId + 1
        val priorMessages = current.messages
            .filter { it.errorText == null && it.text.isNotBlank() }
            .map { message ->
                ChatMessage.text(
                    role = if (message.role == ChatRole.USER) {
                        DomainChatRole.USER
                    } else {
                        DomainChatRole.ASSISTANT
                    },
                    text = message.text,
                )
            }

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

        generationJob = viewModelScope.launch {
            chatService.stream(
                selection = selection,
                model = model,
                messages = priorMessages + ChatMessage.text(DomainChatRole.USER, text),
                effort = current.effort,
            ).catch { error ->
                if (error is CancellationException) throw error
                finishWithFailure(
                    assistantId = assistantId,
                    failureText = failureFormatter.text(ProviderErrorMapper.fromThrowable(error)),
                )
            }.collect { event ->
                when (event) {
                    ChatStreamEvent.Started -> Unit
                    is ChatStreamEvent.TextDelta -> appendDelta(assistantId, event.text)
                    is ChatStreamEvent.ReasoningDelta -> Unit
                    is ChatStreamEvent.Usage -> Unit
                    ChatStreamEvent.Completed -> finishStreaming(assistantId)
                    is ChatStreamEvent.Failed -> finishWithFailure(
                        assistantId = assistantId,
                        failureText = failureFormatter.text(event.failure),
                    )
                }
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
        effortOverride = null
        lastActiveModelKey = null
        _state.update {
            it.copy(
                messages = emptyList(),
                draft = "",
                isGenerating = false,
                selectedHistoryIndex = null,
                effort = settingsValue.defaultEffort,
            )
        }
        deriveModelState()
    }

    fun onSelectConversation(index: Int) {
        generationJob?.cancel()
        generationJob = null
        effortOverride = null
        lastActiveModelKey = null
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
                effort = settingsValue.defaultEffort,
            )
        }
        deriveModelState()
    }

    fun onEffortChange(level: EffortLevel) {
        if (!_state.value.effortSupported) return
        effortOverride = level
        _state.update { it.copy(effort = level, effortNotice = null) }
    }

    fun onEffortNoticeConsumed() {
        _state.update { it.copy(effortNotice = null) }
    }

    fun onModelSelected(choice: ModelChoice) {
        val selection = if (choice.providerId == DemoProviderAdapter.PROVIDER_ID) {
            ModelSelection()
        } else {
            ModelSelection(
                providerId = choice.providerId,
                modelId = choice.modelId,
                accountId = choice.accountId,
            )
        }
        viewModelScope.launch {
            settingsRepository.setActiveModel(selection)
        }
    }

    private fun appendDelta(assistantId: Long, delta: String) {
        _state.update { state ->
            state.copy(
                messages = state.messages.map { message ->
                    if (message.id == assistantId) {
                        message.copy(text = message.text + delta, isStreaming = true)
                    } else {
                        message
                    }
                },
            )
        }
    }

    private fun finishStreaming(assistantId: Long) {
        _state.update { state ->
            state.copy(
                messages = state.messages.map { message ->
                    if (message.id == assistantId) message.copy(isStreaming = false) else message
                },
                isGenerating = false,
            )
        }
    }

    private fun finishWithFailure(assistantId: Long, failureText: String) {
        _state.update { state ->
            state.copy(
                messages = state.messages.map { message ->
                    if (message.id == assistantId) {
                        message.copy(
                            isStreaming = false,
                            isStopped = false,
                            errorText = failureText,
                        )
                    } else {
                        message
                    }
                },
                isGenerating = false,
            )
        }
    }

    private fun normalizedSelection(): ModelSelection {
        val selection = settingsValue.activeModel
        return if (selection.isSet) selection else ModelSelection()
    }

    private fun activeModel(): ModelInfo {
        val selection = settingsValue.activeModel
        if (!selection.isSet) return DemoProviderAdapter.MODEL
        if (selection.providerId == DemoProviderAdapter.PROVIDER_ID) {
            return DemoProviderAdapter.MODEL
        }
        return cachedModels.firstOrNull {
            it.providerId == selection.providerId && it.modelId == selection.modelId
        } ?: ModelInfo(
            providerId = selection.providerId ?: DemoProviderAdapter.PROVIDER_ID,
            modelId = selection.modelId ?: DemoProviderAdapter.MODEL_ID,
            displayName = selection.modelId ?: app.getString(R.string.demo_model),
        )
    }

    private fun deriveModelState() {
        val model = activeModel()
        val effortSupported = model.support(Capability.REASONING) != Support.UNSUPPORTED
        val selection = settingsValue.activeModel
        val uiSelection = if (!selection.isSet || selection.providerId == DemoProviderAdapter.PROVIDER_ID) {
            ModelSelection(
                providerId = DemoProviderAdapter.PROVIDER_ID,
                modelId = DemoProviderAdapter.MODEL_ID,
                accountId = null,
            )
        } else {
            selection
        }

        val modelKey = buildString {
            append(model.providerId)
            append('|')
            append(model.modelId)
            append('|')
            append(selection.accountId)
            append('|')
            append(model.support(Capability.REASONING))
            append('|')
            append(
                model.supportedEfforts
                    ?.sortedBy { it.name }
                    ?.joinToString(",")
                    ?: "all",
            )
        }
        var adjustedEffort: EffortLevel? = null
        var notice: String? = null
        if (modelKey != lastActiveModelKey) {
            lastActiveModelKey = modelKey
            if (effortSupported && !model.supportsEffort(_state.value.effort)) {
                val replacement = model.defaultEffort?.takeIf { model.supportsEffort(it) }
                    ?: listOf(EffortLevel.MEDIUM, EffortLevel.LOW, EffortLevel.HIGH)
                        .firstOrNull { model.supportsEffort(it) }
                if (replacement != null && replacement != _state.value.effort) {
                    adjustedEffort = replacement
                    effortOverride = replacement
                    notice = app.getString(
                        R.string.effort_adjusted,
                        app.getString(replacement.labelRes()),
                    )
                }
            }
        }

        _state.update {
            it.copy(
                modelLabel = compactModelName(model),
                modelProviderLabel = providerNameFor(model.providerId),
                modelChoices = buildModelChoices(),
                effortSupported = effortSupported,
                supportedEfforts = model.supportedEfforts,
                effort = adjustedEffort ?: it.effort,
                effortNotice = notice ?: it.effortNotice,
                activeSelection = uiSelection,
            )
        }
    }

    private fun displayNameFor(model: ModelInfo): String =
        if (model.providerId == DemoProviderAdapter.PROVIDER_ID) {
            app.getString(R.string.demo_model)
        } else {
            model.displayName
        }

    private fun compactModelName(model: ModelInfo): String {
        if (model.providerId == DemoProviderAdapter.PROVIDER_ID) {
            return app.getString(R.string.demo_model)
        }
        val fullName = model.displayName.ifBlank { model.modelId }
        val withoutProviderPrefix = if (": " in fullName) {
            fullName.substringAfter(": ")
        } else {
            fullName
        }
        return if (withoutProviderPrefix.length > 32) {
            withoutProviderPrefix.take(31).trimEnd() + "…"
        } else {
            withoutProviderPrefix
        }
    }

    private fun providerNameFor(providerId: String?): String? {
        if (providerId == null) return null
        if (providerId == DemoProviderAdapter.PROVIDER_ID) {
            return app.getString(R.string.demo_provider_name)
        }
        return registry.descriptor(providerId)?.displayName ?: providerId
    }

    private fun buildModelChoices(): List<ModelChoice> {
        val choices = mutableListOf(demoChoice())
        accounts
            .filter { it.status == AccountStatus.CONNECTED }
            .forEach { account ->
                cachedModels
                    .filter { it.providerId == account.providerId }
                    .forEach { model ->
                        choices += ModelChoice(
                            providerId = model.providerId,
                            modelId = model.modelId,
                            accountId = account.id,
                            displayName = displayNameFor(model),
                            providerName = account.providerName,
                            accountLabel = account.label,
                        )
                    }
            }
        return choices
    }

    private fun demoChoice(): ModelChoice = ModelChoice(
        providerId = DemoProviderAdapter.PROVIDER_ID,
        modelId = DemoProviderAdapter.MODEL_ID,
        accountId = null,
        displayName = app.getString(R.string.demo_model),
        providerName = app.getString(R.string.demo_provider_name),
        accountLabel = null,
    )
}
