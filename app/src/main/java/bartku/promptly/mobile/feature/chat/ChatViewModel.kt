package bartku.promptly.mobile.feature.chat

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import bartku.promptly.mobile.PromptlyApplication
import bartku.promptly.mobile.R
import bartku.promptly.mobile.application.ChatService
import bartku.promptly.mobile.application.attachment.AttachmentFailure
import bartku.promptly.mobile.application.attachment.AttachmentKind
import bartku.promptly.mobile.application.attachment.AttachmentLimits
import bartku.promptly.mobile.application.attachment.AttachmentPreparation
import bartku.promptly.mobile.application.attachment.PreparedAttachment
import bartku.promptly.mobile.core.domain.Account
import bartku.promptly.mobile.core.domain.AccountStatus
import bartku.promptly.mobile.core.domain.Capability
import bartku.promptly.mobile.core.domain.ChatMessage
import bartku.promptly.mobile.core.domain.ChatStreamEvent
import bartku.promptly.mobile.core.domain.ContentPart
import bartku.promptly.mobile.core.domain.DomainChatRole
import bartku.promptly.mobile.core.domain.EffortLevel
import bartku.promptly.mobile.core.domain.ModelInfo
import bartku.promptly.mobile.core.domain.ProviderErrorMapper
import bartku.promptly.mobile.core.domain.ProviderRegistry
import bartku.promptly.mobile.core.domain.Support
import bartku.promptly.mobile.data.account.AccountRepository
import bartku.promptly.mobile.data.conversation.ConversationRepository
import bartku.promptly.mobile.data.conversation.StoredAttachmentInput
import bartku.promptly.mobile.data.conversation.StoredMessage
import bartku.promptly.mobile.data.conversation.StoredMessageRole
import bartku.promptly.mobile.data.conversation.StoredMessageStatus
import bartku.promptly.mobile.data.model.ModelCatalogueRepository
import bartku.promptly.mobile.data.settings.AppSettings
import bartku.promptly.mobile.data.settings.ModelSelection
import bartku.promptly.mobile.data.settings.SettingsRepository
import bartku.promptly.mobile.provider.demo.DemoProviderAdapter
import bartku.promptly.mobile.ui.common.ProviderFailureFormatter
import bartku.promptly.mobile.ui.common.labelRes
import java.util.UUID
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
    private val conversationRepository: ConversationRepository = container.conversationRepository
    private val attachmentProcessor = container.attachmentProcessor
    private val registry: ProviderRegistry = container.providerRegistry
    private val failureFormatter = ProviderFailureFormatter(application)

    private val _state = MutableStateFlow(
        ChatUiState(
            modelLabel = app.getString(R.string.demo_model),
            modelChoices = listOf(demoChoice()),
        ),
    )
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    private var settingsValue = AppSettings()
    private var cachedModels: List<ModelInfo> = emptyList()
    private var accounts: List<Account> = emptyList()
    private var generationJob: Job? = null
    private var loadJob: Job? = null
    private var effortOverride: EffortLevel? = null
    private var lastActiveModelKey: String? = null
    private var activeConversationId: String? = null
    private var activeAssistantId: String? = null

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
        viewModelScope.launch {
            conversationRepository.observeConversations().collect { history ->
                _state.update { it.copy(history = history) }
            }
        }
        viewModelScope.launch {
            conversationRepository.clearEvents.collect {
                resetActiveChat()
            }
        }
        viewModelScope.launch {
            runCatching { conversationRepository.markStreamingMessagesAsStopped() }
        }
    }

    fun onDraftChange(value: String) {
        _state.update { it.copy(draft = value) }
    }

    fun onSuggestionSelected(text: String) {
        _state.update { it.copy(draft = text) }
    }

    fun onAttachmentsPicked(uris: List<Uri>) {
        if (uris.isEmpty() || _state.value.isPreparingAttachments) return
        viewModelScope.launch {
            _state.update { it.copy(isPreparingAttachments = true, attachmentError = null) }
            var pending = _state.value.pendingAttachments
            var error: String? = null
            for (uri in uris) {
                if (pending.size >= AttachmentLimits.MAX_ATTACHMENTS) {
                    error = app.getString(R.string.attachment_error_too_many)
                    break
                }
                when (val result = attachmentProcessor.prepare(uri)) {
                    is AttachmentPreparation.Success -> {
                        val prepared = result.attachment
                        val kind = when (prepared) {
                            is PreparedAttachment.Image -> AttachmentKind.IMAGE
                            is PreparedAttachment.Document -> AttachmentKind.DOCUMENT
                        }
                        val sameKind = pending.count { it.kind == kind }
                        when {
                            kind == AttachmentKind.IMAGE &&
                                sameKind >= AttachmentLimits.MAX_IMAGES_PER_MESSAGE -> {
                                error = app.getString(R.string.attachment_error_too_many_images)
                                continue
                            }
                            kind == AttachmentKind.DOCUMENT &&
                                sameKind >= AttachmentLimits.MAX_DOCUMENTS_PER_MESSAGE -> {
                                error = app.getString(R.string.attachment_error_too_many_documents)
                                continue
                            }
                        }
                        val attachment = when (prepared) {
                            is PreparedAttachment.Image -> UiAttachment(
                                id = UUID.randomUUID().toString(),
                                kind = kind,
                                displayName = prepared.displayName,
                                mimeType = prepared.mimeType,
                                sizeBytes = prepared.sizeBytes,
                                imageBytes = prepared.bytes,
                            )
                            is PreparedAttachment.Document -> UiAttachment(
                                id = UUID.randomUUID().toString(),
                                kind = kind,
                                displayName = prepared.displayName,
                                mimeType = prepared.mimeType,
                                sizeBytes = prepared.sizeBytes,
                                text = prepared.text,
                            )
                        }
                        pending = pending + attachment
                        _state.update { it.copy(pendingAttachments = pending) }
                    }
                    is AttachmentPreparation.Failure -> {
                        error = attachmentErrorText(result.reason)
                        _state.update { it.copy(attachmentError = error) }
                    }
                }
            }
            _state.update {
                it.copy(
                    isPreparingAttachments = false,
                    attachmentError = error ?: it.attachmentError,
                )
            }
        }
    }

    fun onRemoveAttachment(id: String) {
        _state.update {
            val remaining = it.pendingAttachments.filterNot { attachment ->
                attachment.id == id
            }
            it.copy(
                pendingAttachments = remaining,
                attachmentError = if (remaining.none { attachment ->
                        attachment.kind == AttachmentKind.IMAGE
                    }
                ) {
                    null
                } else {
                    it.attachmentError
                },
            )
        }
    }

    fun onSend() {
        val current = _state.value
        val text = current.draft.trim()
        val pending = current.pendingAttachments
        if ((text.isEmpty() && pending.isEmpty()) || current.isGenerating) return

        val model = activeModel()
        val images = pending.filter { it.kind == AttachmentKind.IMAGE }
        if (images.isNotEmpty() && model.support(Capability.VISION) != Support.SUPPORTED) {
            _state.update {
                it.copy(
                    attachmentError = app.getString(R.string.attachment_model_no_vision),
                )
            }
            return
        }

        val selection = normalizedSelection()
        val providerId = selection.providerId ?: DemoProviderAdapter.PROVIDER_ID
        val accountId = selection.accountId
        val conversationId = activeConversationId ?: UUID.randomUUID().toString()
        val userMessageId = UUID.randomUUID().toString()
        val assistantId = UUID.randomUUID().toString()
        val title = conversationTitle(text, pending)
        val priorMessages = current.messages
            .filter {
                it.errorText == null &&
                    (it.text.isNotBlank() || it.attachments.isNotEmpty())
            }
            .map { it.toDomainMessage() }

        activeConversationId = conversationId
        activeAssistantId = assistantId

        _state.update {
            it.copy(
                messages = it.messages + UiMessage(
                    id = userMessageId,
                    role = ChatRole.USER,
                    text = text,
                    attachments = pending,
                ) + UiMessage(
                    id = assistantId,
                    role = ChatRole.ASSISTANT,
                    isStreaming = true,
                ),
                draft = "",
                isGenerating = true,
                selectedConversationId = conversationId,
                pendingAttachments = emptyList(),
                attachmentError = null,
                isPreparingAttachments = false,
            )
        }

        generationJob = viewModelScope.launch {
            try {
                conversationRepository.ensureConversation(
                    id = conversationId,
                    title = title,
                    providerId = providerId,
                    accountId = accountId,
                    modelId = model.modelId,
                )
                conversationRepository.updateConversationModel(
                    conversationId = conversationId,
                    providerId = providerId,
                    accountId = accountId,
                    modelId = model.modelId,
                )
                conversationRepository.appendMessage(
                    conversationId = conversationId,
                    messageId = userMessageId,
                    role = StoredMessageRole.USER,
                    text = text,
                    status = StoredMessageStatus.COMPLETE,
                    attachments = pending.map { it.toStoredInput() },
                )
                conversationRepository.appendMessage(
                    conversationId = conversationId,
                    messageId = assistantId,
                    role = StoredMessageRole.ASSISTANT,
                    text = "",
                    status = StoredMessageStatus.STREAMING,
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                finishWithFailure(
                    conversationId = conversationId,
                    assistantId = assistantId,
                    text = "",
                    failureText = app.getString(R.string.error_unknown),
                )
                return@launch
            }

            var accumulated = ""
            chatService.stream(
                selection = selection,
                model = model,
                messages = priorMessages + ChatMessage(
                    role = DomainChatRole.USER,
                    parts = partsFor(text, pending),
                ),
                effort = current.effort,
            ).catch { error ->
                if (error is CancellationException) throw error
                finishWithFailure(
                    conversationId = conversationId,
                    assistantId = assistantId,
                    text = accumulated,
                    failureText = failureFormatter.text(ProviderErrorMapper.fromThrowable(error)),
                )
            }.collect { event ->
                when (event) {
                    ChatStreamEvent.Started -> Unit
                    is ChatStreamEvent.TextDelta -> {
                        accumulated += event.text
                        updateAssistantUi(assistantId, accumulated, streaming = true)
                        runCatching {
                            conversationRepository.updateMessage(
                                conversationId = conversationId,
                                messageId = assistantId,
                                text = accumulated,
                                status = StoredMessageStatus.STREAMING,
                                errorText = null,
                            )
                        }
                    }
                    is ChatStreamEvent.ReasoningDelta -> Unit
                    is ChatStreamEvent.Usage -> Unit
                    ChatStreamEvent.Completed -> finishStreaming(
                        conversationId = conversationId,
                        assistantId = assistantId,
                        text = accumulated,
                    )
                    is ChatStreamEvent.Failed -> finishWithFailure(
                        conversationId = conversationId,
                        assistantId = assistantId,
                        text = accumulated,
                        failureText = failureFormatter.text(event.failure),
                    )
                }
            }
        }
    }

    fun onStop() {
        val current = _state.value
        if (!current.isGenerating) return
        val streaming = current.messages.lastOrNull { it.isStreaming } ?: return
        val conversationId = activeConversationId
        generationJob?.cancel()
        generationJob = null
        activeAssistantId = null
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
        if (conversationId != null) {
            viewModelScope.launch {
                runCatching {
                    conversationRepository.updateMessage(
                        conversationId = conversationId,
                        messageId = streaming.id,
                        text = streaming.text,
                        status = StoredMessageStatus.STOPPED,
                        errorText = null,
                    )
                }
            }
        }
    }

    fun onNewChat() {
        if (_state.value.isGenerating) onStop()
        generationJob?.cancel()
        generationJob = null
        loadJob?.cancel()
        loadJob = null
        activeConversationId = null
        activeAssistantId = null
        effortOverride = null
        lastActiveModelKey = null
        _state.update {
            it.copy(
                messages = emptyList(),
                draft = "",
                isGenerating = false,
                selectedConversationId = null,
                effort = settingsValue.defaultEffort,
                pendingAttachments = emptyList(),
                attachmentError = null,
                isPreparingAttachments = false,
            )
        }
        deriveModelState()
    }

    fun onSelectConversation(conversationId: String) {
        if (_state.value.isGenerating) onStop()
        generationJob?.cancel()
        generationJob = null
        loadJob?.cancel()
        activeConversationId = conversationId
        activeAssistantId = null
        val summary = _state.value.history.firstOrNull { it.id == conversationId }
        if (summary?.providerId != null && summary.modelId != null) {
            val selection = if (summary.providerId == DemoProviderAdapter.PROVIDER_ID) {
                ModelSelection()
            } else {
                ModelSelection(
                    providerId = summary.providerId,
                    modelId = summary.modelId,
                    accountId = summary.accountId,
                )
            }
            viewModelScope.launch {
                settingsRepository.setActiveModel(selection)
            }
        }
        _state.update {
            it.copy(
                selectedConversationId = conversationId,
                messages = emptyList(),
                draft = "",
                isGenerating = false,
                pendingAttachments = emptyList(),
                attachmentError = null,
                isPreparingAttachments = false,
            )
        }
        loadJob = viewModelScope.launch {
            val stored = runCatching {
                conversationRepository.messages(conversationId)
            }.getOrDefault(emptyList())
            _state.update { state ->
                if (state.selectedConversationId != conversationId) {
                    state
                } else {
                    state.copy(messages = stored.map { it.toUiMessage() })
                }
            }
        }
    }

    fun onRenameConversation(conversationId: String, title: String) {
        val trimmed = title.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            runCatching { conversationRepository.renameConversation(conversationId, trimmed) }
        }
    }

    fun onDeleteConversation(conversationId: String) {
        if (activeConversationId == conversationId) {
            if (_state.value.isGenerating) onStop()
            generationJob?.cancel()
            generationJob = null
            loadJob?.cancel()
            loadJob = null
            activeConversationId = null
            activeAssistantId = null
            _state.update {
                it.copy(
                    messages = emptyList(),
                    selectedConversationId = null,
                    draft = "",
                    isGenerating = false,
                )
            }
        }
        viewModelScope.launch {
            runCatching { conversationRepository.deleteConversation(conversationId) }
        }
    }

    fun onEffortChange(level: EffortLevel) {
        if (!_state.value.effortSupported) return
        effortOverride = level
        _state.update { it.copy(effort = level, effortNotice = null) }
    }

    private fun resetActiveChat() {
        generationJob?.cancel()
        generationJob = null
        loadJob?.cancel()
        loadJob = null
        activeConversationId = null
        activeAssistantId = null
        _state.update {
            it.copy(
                messages = emptyList(),
                selectedConversationId = null,
                draft = "",
                isGenerating = false,
                pendingAttachments = emptyList(),
                attachmentError = null,
                isPreparingAttachments = false,
            )
        }
    }

    fun onEffortNoticeConsumed() {
        _state.update { it.copy(effortNotice = null) }
    }

    fun onModelSelected(choice: ModelChoice) {
        _state.update { it.copy(attachmentError = null) }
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

    private suspend fun finishStreaming(
        conversationId: String,
        assistantId: String,
        text: String,
    ) {
        runCatching {
            conversationRepository.updateMessage(
                conversationId = conversationId,
                messageId = assistantId,
                text = text,
                status = StoredMessageStatus.COMPLETE,
                errorText = null,
            )
        }
        if (activeConversationId == conversationId) {
            activeAssistantId = null
        }
        _state.update { state ->
            state.copy(
                messages = state.messages.map { message ->
                    if (message.id == assistantId) {
                        message.copy(isStreaming = false)
                    } else {
                        message
                    }
                },
                isGenerating = false,
            )
        }
    }

    private suspend fun finishWithFailure(
        conversationId: String,
        assistantId: String,
        text: String,
        failureText: String,
    ) {
        runCatching {
            conversationRepository.updateMessage(
                conversationId = conversationId,
                messageId = assistantId,
                text = text,
                status = StoredMessageStatus.ERROR,
                errorText = failureText,
            )
        }
        if (activeConversationId == conversationId) {
            activeAssistantId = null
        }
        _state.update { state ->
            state.copy(
                messages = state.messages.map { message ->
                    if (message.id == assistantId) {
                        message.copy(
                            text = text,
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

    private fun updateAssistantUi(
        assistantId: String,
        text: String,
        streaming: Boolean,
    ) {
        _state.update { state ->
            state.copy(
                messages = state.messages.map { message ->
                    if (message.id == assistantId) {
                        message.copy(text = text, isStreaming = streaming)
                    } else {
                        message
                    }
                },
            )
        }
    }

    private fun conversationTitle(text: String, attachments: List<UiAttachment>): String {
        val candidate = text
            .trim()
            .take(60)
            .ifBlank {
                attachments.firstOrNull()?.displayName
                    ?: app.getString(R.string.new_chat)
            }
        return candidate.trim().ifBlank { app.getString(R.string.new_chat) }
    }

    private fun UiAttachment.toStoredInput(): StoredAttachmentInput = StoredAttachmentInput(
        id = id,
        kind = kind,
        displayName = displayName,
        mimeType = mimeType,
        sizeBytes = sizeBytes,
        imageBytes = imageBytes,
        text = text,
    )

    private fun StoredMessage.toUiMessage(): UiMessage = UiMessage(
        id = id,
        role = if (role == StoredMessageRole.USER) ChatRole.USER else ChatRole.ASSISTANT,
        text = text,
        attachments = attachments.map { attachment ->
            UiAttachment(
                id = attachment.id,
                kind = attachment.kind,
                displayName = attachment.displayName,
                mimeType = attachment.mimeType,
                sizeBytes = attachment.sizeBytes,
                imageBytes = attachment.imageBytes,
                text = attachment.text,
            )
        },
        isStreaming = status == StoredMessageStatus.STREAMING,
        isStopped = status == StoredMessageStatus.STOPPED,
        errorText = errorText,
    )

    private fun partsFor(text: String, attachments: List<UiAttachment>): List<ContentPart> =
        buildList {
            if (text.isNotBlank()) add(ContentPart.Text(text))
            attachments.forEach { attachment ->
                when (attachment.kind) {
                    AttachmentKind.IMAGE -> attachment.imageBytes?.let { bytes ->
                        add(
                            ContentPart.Image(
                                bytes = bytes,
                                mimeType = attachment.mimeType,
                                displayName = attachment.displayName,
                            ),
                        )
                    }
                    AttachmentKind.DOCUMENT -> attachment.text?.let { extracted ->
                        add(
                            ContentPart.Text(
                                "[Document: ${attachment.displayName}]\n$extracted",
                            ),
                        )
                    }
                }
            }
        }

    private fun UiMessage.toDomainMessage(): ChatMessage = ChatMessage(
        role = if (role == ChatRole.USER) DomainChatRole.USER else DomainChatRole.ASSISTANT,
        parts = partsFor(text, attachments),
    )

    private fun attachmentErrorText(reason: AttachmentFailure): String = when (reason) {
        AttachmentFailure.UnsupportedType -> app.getString(R.string.attachment_error_unsupported)
        AttachmentFailure.TooLarge -> app.getString(R.string.attachment_error_too_large)
        AttachmentFailure.Unreadable -> app.getString(R.string.attachment_error_unreadable)
        AttachmentFailure.PdfEncrypted -> app.getString(R.string.attachment_error_pdf_encrypted)
        AttachmentFailure.PdfNoText -> app.getString(R.string.attachment_error_pdf_no_text)
        is AttachmentFailure.PdfTooManyPages -> app.getString(
            R.string.attachment_error_pdf_pages,
            reason.maxPages,
        )
        AttachmentFailure.TextTooLong -> app.getString(R.string.attachment_error_text_too_long)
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
