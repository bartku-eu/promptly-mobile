package bartku.promptly.mobile.feature.chat

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import bartku.promptly.mobile.PromptlyApplication
import bartku.promptly.mobile.R
import bartku.promptly.mobile.application.ChatService
import bartku.promptly.mobile.application.attachment.AttachmentFailure
import bartku.promptly.mobile.application.generation.GenerationService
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
import bartku.promptly.mobile.core.domain.GeneratedImage
import bartku.promptly.mobile.core.domain.ImageGenerationAdapter
import bartku.promptly.mobile.core.domain.ImageGenerationRequest
import bartku.promptly.mobile.core.domain.ModelInfo
import bartku.promptly.mobile.core.domain.ProviderErrorMapper
import bartku.promptly.mobile.core.domain.ProviderFailure
import bartku.promptly.mobile.core.domain.ProviderRegistry
import bartku.promptly.mobile.core.domain.ProviderResult
import bartku.promptly.mobile.core.domain.Support
import bartku.promptly.mobile.data.account.AccountRepository
import bartku.promptly.mobile.data.conversation.ConversationRepository
import bartku.promptly.mobile.data.conversation.StoredAttachmentInput
import bartku.promptly.mobile.data.conversation.StoredMessage
import bartku.promptly.mobile.data.conversation.StoredMessageRole
import bartku.promptly.mobile.data.conversation.StoredMessageStatus
import bartku.promptly.mobile.data.model.ModelCatalogueRepository
import bartku.promptly.mobile.data.settings.AppSettings
import bartku.promptly.mobile.data.settings.ComposerMode
import bartku.promptly.mobile.data.settings.FavoriteModels
import bartku.promptly.mobile.data.settings.ModelSelection
import bartku.promptly.mobile.data.settings.SettingsRepository
import bartku.promptly.mobile.ui.common.ProviderFailureFormatter
import bartku.promptly.mobile.ui.common.labelRes
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val MAX_IMAGE_REFERENCES = 4

// @JvmOverloads keeps the public (Application) constructor that
// AndroidViewModelFactory resolves at runtime.
class ChatViewModel @JvmOverloads constructor(
    application: Application,
    chatServiceOverride: ChatService? = null,
) : AndroidViewModel(application) {
    private val app = application
    private val container = (application as PromptlyApplication).container
    private val appVisibility = (application as PromptlyApplication).appVisibility
    private val settingsRepository: SettingsRepository = container.settingsRepository
    private val accountRepository: AccountRepository = container.accountRepository
    private val modelCatalogue: ModelCatalogueRepository = container.modelCatalogueRepository
    private val chatService: ChatService = chatServiceOverride ?: container.chatService
    private val conversationRepository: ConversationRepository = container.conversationRepository
    private val attachmentProcessor = container.attachmentProcessor
    private val registry: ProviderRegistry = container.providerRegistry
    private val imageAdapters: List<ImageGenerationAdapter> =
        registry.all().filterIsInstance<ImageGenerationAdapter>()
    private val failureFormatter = ProviderFailureFormatter(application)

    private val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    private var settingsValue = AppSettings()
    private var cachedModels: List<ModelInfo> = emptyList()
    private var accounts: List<Account> = emptyList()
    private var generationJob: Job? = null
    private var imageGenerationJob: Job? = null
    private var fileEditJob: Job? = null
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
        if (model == null) {
            _state.update { it.copy(modelNotice = app.getString(R.string.model_required)) }
            return
        }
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
        val providerId = selection.providerId ?: return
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

        GenerationService.start(app)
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

            streamResponse(
                conversationId = conversationId,
                assistantId = assistantId,
                selection = selection,
                model = model,
                messages = priorMessages + ChatMessage(
                    role = DomainChatRole.USER,
                    parts = partsFor(text, pending),
                ),
                effort = current.effort,
            )
        }
    }

    private suspend fun streamResponse(
        conversationId: String,
        assistantId: String,
        selection: ModelSelection,
        model: ModelInfo,
        messages: List<ChatMessage>,
        effort: EffortLevel,
    ) {
        var accumulated = ""
        var attempt = 0

        while (true) {
            var failure: ProviderFailure? = null
            var completed = false

            chatService.stream(
                selection = selection,
                model = model,
                messages = messages,
                effort = effort,
            ).catch { error ->
                if (error is CancellationException) throw error
                failure = ProviderErrorMapper.fromThrowable(error)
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
                    ChatStreamEvent.Completed -> completed = true
                    is ChatStreamEvent.Failed -> failure = event.failure
                }
            }

            if (!_state.value.isGenerating) return

            if (completed) {
                finishStreaming(
                    conversationId = conversationId,
                    assistantId = assistantId,
                    text = accumulated,
                )
                return
            }

            val providerFailure = failure ?: ProviderFailure.Unknown(null)
            if (attempt == 0 && accumulated.isEmpty() && providerFailure.isTransient()) {
                attempt++
                delay(1_200)
                continue
            }

            finishWithFailure(
                conversationId = conversationId,
                assistantId = assistantId,
                text = accumulated,
                failureText = failureFormatter.text(providerFailure),
                retryable = providerFailure.isTransient(),
            )
            return
        }
    }

    private fun ProviderFailure.isTransient(): Boolean = when (this) {
        ProviderFailure.NoNetwork,
        ProviderFailure.Timeout,
        ProviderFailure.StreamInterrupted,
        -> true

        else -> false
    }

    fun onRetryMessage(messageId: String) {
        val current = _state.value
        if (current.isGenerating) return
        val index = current.messages.indexOfLast { it.id == messageId }
        if (index < 0 || index != current.messages.lastIndex) return
        val failedMessage = current.messages[index]
        if (
            failedMessage.role != ChatRole.ASSISTANT ||
            failedMessage.errorText == null ||
            !failedMessage.canRetry
        ) {
            return
        }

        val model = activeModel() ?: return
        val selection = normalizedSelection()
        val conversationId = activeConversationId ?: current.selectedConversationId ?: return
        val priorMessages = current.messages
            .take(index)
            .filter {
                it.errorText == null &&
                    (it.text.isNotBlank() || it.attachments.isNotEmpty())
            }
            .map { it.toDomainMessage() }

        activeAssistantId = messageId
        _state.update { state ->
            state.copy(
                messages = state.messages.map { message ->
                    if (message.id == messageId) {
                        message.copy(
                            text = "",
                            isStreaming = true,
                            isStopped = false,
                            errorText = null,
                            canRetry = false,
                        )
                    } else {
                        message
                    }
                },
                isGenerating = true,
                attachmentError = null,
            )
        }

        GenerationService.start(app)
        generationJob = viewModelScope.launch {
            runCatching {
                conversationRepository.updateMessage(
                    conversationId = conversationId,
                    messageId = messageId,
                    text = "",
                    status = StoredMessageStatus.STREAMING,
                    errorText = null,
                )
            }
            streamResponse(
                conversationId = conversationId,
                assistantId = messageId,
                selection = selection,
                model = model,
                messages = priorMessages,
                effort = current.effort,
            )
        }
    }

    fun onStop() {
        if (_state.value.isGeneratingImage) {
            onStopImage()
            return
        }
        val current = _state.value
        if (!current.isGenerating) return
        val streaming = current.messages.lastOrNull { it.isStreaming } ?: return
        val conversationId = activeConversationId
        generationJob?.cancel()
        generationJob = null
        activeAssistantId = null
        GenerationService.stop(app)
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
        imageGenerationJob?.cancel()
        imageGenerationJob = null
        fileEditJob?.cancel()
        fileEditJob = null
        GenerationService.stop(app)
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
                fileEdit = null,
            )
        }
        deriveModelState()
    }

    fun onSelectConversation(conversationId: String) {
        if (_state.value.isGenerating) onStop()
        generationJob?.cancel()
        generationJob = null
        imageGenerationJob?.cancel()
        imageGenerationJob = null
        GenerationService.stop(app)
        loadJob?.cancel()
        container.responseNotifier.cancel(conversationId)
        activeConversationId = conversationId
        activeAssistantId = null
        val summary = _state.value.history.firstOrNull { it.id == conversationId }
        if (summary?.providerId != null && summary.modelId != null) {
            val selection = if (
                summary.providerId == ModelSelection.LEGACY_DEMO_PROVIDER_ID ||
                isImageModel(summary.providerId, summary.modelId)
            ) {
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
            imageGenerationJob?.cancel()
            imageGenerationJob = null
            fileEditJob?.cancel()
            fileEditJob = null
            GenerationService.stop(app)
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
        _state.update { it.copy(attachmentError = null, modelNotice = null) }
        val selection = ModelSelection(
            providerId = choice.providerId,
            modelId = choice.modelId,
            accountId = choice.accountId,
        )
        _state.update {
            it.copy(mode = if (choice.imageModel != null) ComposerMode.IMAGE else ComposerMode.CHAT)
        }
        viewModelScope.launch {
            if (choice.imageModel != null) {
                settingsRepository.setActiveImageModel(selection)
            } else {
                settingsRepository.setActiveModel(selection)
            }
        }
    }

    fun onImageDraftChange(value: String) {
        _state.update { it.copy(imageDraft = value, imageError = null) }
    }

    fun onImageAspectChange(value: String) {
        _state.update { state ->
            val model = state.imageChoice()?.imageModel
            val resolution = if (model?.qualities?.isNotEmpty() == true) {
                if (model.aspectForSize(state.imageResolution) == value) {
                    state.imageResolution
                } else {
                    model.sizeForAspect(value) ?: state.imageResolution
                }
            } else {
                state.imageResolution
            }
            state.copy(imageAspect = value, imageResolution = resolution).withImageCost()
        }
    }

    fun onImageResolutionChange(value: String) {
        _state.update { state ->
            val model = state.imageChoice()?.imageModel
            val aspect = if (model?.qualities?.isNotEmpty() == true) {
                model.aspectForSize(value) ?: state.imageAspect
            } else {
                state.imageAspect
            }
            state.copy(imageResolution = value, imageAspect = aspect).withImageCost()
        }
    }

    fun onImageQualityChange(value: String) {
        _state.update { it.copy(imageQuality = value).withImageCost() }
    }

    fun onImageReferencesPicked(uris: List<Uri>) {
        if (uris.isEmpty() || _state.value.isGeneratingImage) return
        viewModelScope.launch {
            _state.update { it.copy(isPreparingAttachments = true, imageError = null) }
            var references = _state.value.imageReferences
            var error: String? = null
            for (uri in uris) {
                if (references.size >= MAX_IMAGE_REFERENCES) {
                    error = app.getString(R.string.attachment_error_too_many_images)
                    break
                }
                when (val result = attachmentProcessor.prepare(uri)) {
                    is AttachmentPreparation.Success -> {
                        when (val prepared = result.attachment) {
                            is PreparedAttachment.Image -> {
                                references = references + UiAttachment(
                                    id = UUID.randomUUID().toString(),
                                    kind = AttachmentKind.IMAGE,
                                    displayName = prepared.displayName,
                                    mimeType = prepared.mimeType,
                                    sizeBytes = prepared.sizeBytes,
                                    imageBytes = prepared.bytes,
                                )
                            }
                            is PreparedAttachment.Document -> {
                                error = app.getString(R.string.image_reference_only)
                            }
                        }
                    }
                    is AttachmentPreparation.Failure -> {
                        error = attachmentErrorText(result.reason)
                    }
                }
            }
            _state.update {
                it.copy(
                    imageReferences = references,
                    isPreparingAttachments = false,
                    imageError = error ?: it.imageError,
                )
            }
        }
    }

    fun onRemoveImageReference(id: String) {
        _state.update {
            it.copy(imageReferences = it.imageReferences.filterNot { attachment -> attachment.id == id })
        }
    }

    fun onUseImageAsReference(attachment: UiAttachment) {
        if (attachment.kind != AttachmentKind.IMAGE || attachment.imageBytes == null) return
        _state.update {
            it.copy(
                mode = ComposerMode.IMAGE,
                imageReferences = listOf(attachment),
                imageError = null,
            )
        }
    }

    fun onGenerateImage() {
        val current = _state.value
        if (current.isGeneratingImage || current.isGenerating) return
        val prompt = current.imageDraft.trim()
        if (prompt.isEmpty()) {
            _state.update { it.copy(imageError = app.getString(R.string.image_prompt_required)) }
            return
        }
        val choice = current.imageChoice() ?: run {
            _state.update { it.copy(imageError = app.getString(R.string.image_model_required)) }
            return
        }
        val imageModel = choice.imageModel ?: return
        val adapter = registry.find(choice.providerId) as? ImageGenerationAdapter ?: run {
            _state.update { it.copy(imageError = app.getString(R.string.image_model_required)) }
            return
        }
        val conversationId = activeConversationId ?: UUID.randomUUID().toString()
        val userMessageId = UUID.randomUUID().toString()
        val assistantId = UUID.randomUUID().toString()
        val title = prompt.take(60).trim().ifBlank { app.getString(R.string.new_chat) }
        val references = current.imageReferences
        val request = ImageGenerationRequest(
            requestId = UUID.randomUUID().toString(),
            modelId = imageModel.modelId,
            prompt = prompt,
            count = 1,
            aspectRatio = current.imageAspect.takeIf { it in imageModel.aspectRatios },
            resolution = current.imageResolution.takeIf { it in imageModel.resolutions },
            size = current.imageResolution.takeIf {
                it in imageModel.resolutions && imageModel.qualities.isNotEmpty()
            },
            quality = current.imageQuality.takeIf { it in imageModel.qualities },
            referenceImages = references.mapNotNull { attachment ->
                attachment.imageBytes?.let { bytes ->
                    ContentPart.Image(
                        bytes = bytes,
                        mimeType = attachment.mimeType,
                        displayName = attachment.displayName,
                    )
                }
            },
        )

        activeConversationId = conversationId
        _state.update {
            it.copy(
                messages = it.messages + UiMessage(
                    id = userMessageId,
                    role = ChatRole.USER,
                    text = prompt,
                    attachments = references,
                ) + UiMessage(
                    id = assistantId,
                    role = ChatRole.ASSISTANT,
                    isStreaming = true,
                ),
                selectedConversationId = conversationId,
                imageDraft = "",
                imageReferences = emptyList(),
                imageError = null,
                isGeneratingImage = true,
                attachmentError = null,
            )
        }

        GenerationService.startImage(app)
        imageGenerationJob = viewModelScope.launch {
            try {
                conversationRepository.ensureConversation(
                    id = conversationId,
                    title = title,
                    providerId = choice.providerId,
                    accountId = choice.accountId,
                    modelId = imageModel.modelId,
                )
                conversationRepository.updateConversationModel(
                    conversationId = conversationId,
                    providerId = choice.providerId,
                    accountId = choice.accountId,
                    modelId = imageModel.modelId,
                )
                conversationRepository.appendMessage(
                    conversationId = conversationId,
                    messageId = userMessageId,
                    role = StoredMessageRole.USER,
                    text = prompt,
                    status = StoredMessageStatus.COMPLETE,
                    attachments = references.map { it.toStoredInput() },
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                finishImageFailure(
                    conversationId = conversationId,
                    assistantId = assistantId,
                    failureText = app.getString(R.string.error_unknown),
                )
                return@launch
            }

            val result = adapter.generateImage(
                request = request,
                credentials = choice.accountId?.let { accountRepository.credentialsFor(it) },
            )
            when (result) {
                is ProviderResult.Success -> {
                    val generated = result.value.images
                    val attachments = generated.mapIndexed { index, image ->
                        image.toUiAttachment(index)
                    }
                    _state.update { state ->
                        state.copy(
                            messages = state.messages.map { message ->
                                if (message.id == assistantId) {
                                    message.copy(
                                        attachments = attachments,
                                        isStreaming = false,
                                    )
                                } else {
                                    message
                                }
                            },
                            isGeneratingImage = false,
                        )
                    }
                    runCatching {
                        conversationRepository.appendMessage(
                            conversationId = conversationId,
                            messageId = assistantId,
                            role = StoredMessageRole.ASSISTANT,
                            text = "",
                            status = StoredMessageStatus.COMPLETE,
                            attachments = attachments.map { it.toStoredInput() },
                        )
                    }
                    GenerationService.stop(app)
                    notifyImageReady(conversationId, title)
                }

                is ProviderResult.Failure -> {
                    finishImageFailure(
                        conversationId = conversationId,
                        assistantId = assistantId,
                        failureText = failureFormatter.text(result.failure),
                    )
                }
            }
        }
    }

    fun onEditFile(attachment: UiAttachment) {
        if (attachment.kind != AttachmentKind.DOCUMENT || attachment.text.isNullOrBlank()) {
            _state.update { it.copy(modelNotice = app.getString(R.string.file_edit_no_text)) }
            return
        }
        _state.update {
            it.copy(
                fileEdit = FileEditState(
                    fileName = attachment.displayName,
                    originalText = attachment.text,
                ),
            )
        }
    }

    fun onCreateFile() {
        _state.update {
            it.copy(
                fileEdit = FileEditState(
                    fileName = "promptly-file.md",
                    originalText = "",
                    isCreating = true,
                ),
            )
        }
    }

    fun onFileEditNameChange(value: String) {
        _state.update { state ->
            state.fileEdit?.let { edit ->
                state.copy(fileEdit = edit.copy(fileName = value))
            } ?: state
        }
    }

    fun onFileEditInstructionChange(value: String) {
        _state.update { state ->
            state.fileEdit?.let { edit ->
                state.copy(fileEdit = edit.copy(instruction = value, error = null))
            } ?: state
        }
    }

    fun onCancelFileEdit() {
        fileEditJob?.cancel()
        fileEditJob = null
        GenerationService.stop(app)
        _state.update { it.copy(fileEdit = null) }
    }

    fun onStartFileEdit() {
        val current = _state.value
        val edit = current.fileEdit ?: return
        if (edit.isGenerating) return
        if (edit.instruction.isBlank()) {
            _state.update {
                it.copy(fileEdit = edit.copy(error = app.getString(R.string.file_edit_instruction_required)))
            }
            return
        }
        val model = activeModel() ?: run {
            _state.update {
                it.copy(fileEdit = edit.copy(error = app.getString(R.string.model_required)))
            }
            return
        }
        val selection = settingsValue.activeModel
        if (!selection.isSet) {
            _state.update {
                it.copy(fileEdit = edit.copy(error = app.getString(R.string.model_required)))
            }
            return
        }

        val prompt = buildFileEditPrompt(edit)
        _state.update {
            it.copy(
                fileEdit = edit.copy(
                    isGenerating = true,
                    resultText = null,
                    error = null,
                ),
            )
        }
        GenerationService.start(app)
        fileEditJob = viewModelScope.launch {
            var accumulated = ""
            var failure: ProviderFailure? = null
            var completed = false
            chatService.stream(
                selection = selection,
                model = model,
                messages = listOf(
                    ChatMessage(
                        role = DomainChatRole.USER,
                        parts = listOf(ContentPart.Text(prompt)),
                    ),
                ),
                effort = EffortLevel.MEDIUM,
            ).catch { error ->
                if (error is CancellationException) throw error
                failure = ProviderErrorMapper.fromThrowable(error)
            }.collect { event ->
                when (event) {
                    ChatStreamEvent.Started -> Unit
                    is ChatStreamEvent.TextDelta -> accumulated += event.text
                    is ChatStreamEvent.ReasoningDelta,
                    is ChatStreamEvent.Usage,
                    -> Unit

                    ChatStreamEvent.Completed -> completed = true
                    is ChatStreamEvent.Failed -> failure = event.failure
                }
            }

            GenerationService.stop(app)
            val result = if (completed) FileEditParser.extract(accumulated) else null
            _state.update { state ->
                val latest = state.fileEdit ?: return@update state
                state.copy(
                    fileEdit = latest.copy(
                        isGenerating = false,
                        resultText = result,
                        error = when {
                            !completed -> failureFormatter.text(
                                failure ?: ProviderFailure.Unknown(null),
                            )
                            result == null -> app.getString(R.string.file_edit_invalid_response)
                            else -> null
                        },
                    ),
                )
            }
        }
    }

    private fun buildFileEditPrompt(edit: FileEditState): String = buildString {
        appendLine("You are editing a file. Follow the instruction and return the complete final file.")
        appendLine("Respond with exactly one block and no commentary:")
        appendLine("<<<PROMPTLY_FILE name=\"${edit.fileName}\">>>")
        appendLine("<complete file content>")
        appendLine("<<<END_PROMPTLY_FILE>>>")
        appendLine()
        appendLine("File name: ${edit.fileName}")
        appendLine("Instruction: ${edit.instruction}")
        if (!edit.isCreating) {
            appendLine("Current file content:")
            appendLine(edit.originalText)
        }
    }

    fun onStopImage() {
        if (!_state.value.isGeneratingImage) return
        imageGenerationJob?.cancel()
        imageGenerationJob = null
        GenerationService.stop(app)
        _state.update { state ->
            state.copy(
                isGeneratingImage = false,
                messages = state.messages.map { message ->
                    if (message.isStreaming) message.copy(isStreaming = false, isStopped = true)
                    else message
                },
            )
        }
    }

    private suspend fun finishImageFailure(
        conversationId: String,
        assistantId: String,
        failureText: String,
    ) {
        GenerationService.stop(app)
        _state.update { state ->
            state.copy(
                isGeneratingImage = false,
                imageError = failureText,
                messages = state.messages.map { message ->
                    if (message.id == assistantId) {
                        message.copy(
                            isStreaming = false,
                            isStopped = false,
                            errorText = failureText,
                            canRetry = false,
                        )
                    } else {
                        message
                    }
                },
            )
        }
        runCatching {
            conversationRepository.appendMessage(
                conversationId = conversationId,
                messageId = assistantId,
                role = StoredMessageRole.ASSISTANT,
                text = "",
                status = StoredMessageStatus.ERROR,
                attachments = emptyList(),
            )
        }
    }

    private fun notifyImageReady(conversationId: String, title: String) {
        if (appVisibility.isInForeground) return
        container.responseNotifier.notifyReady(
            conversationId = conversationId,
            conversationTitle = title,
            responseText = app.getString(R.string.image_ready),
            enabled = settingsValue.responseNotificationsEnabled,
            mode = settingsValue.notificationContentMode,
        )
    }

    private fun ChatUiState.imageChoice(): ModelChoice? = modelChoices.firstOrNull { choice ->
        choice.imageModel != null &&
            choice.providerId == activeImageSelection.providerId &&
            choice.modelId == activeImageSelection.modelId &&
            choice.accountId == activeImageSelection.accountId
    }

    private fun ChatUiState.withImageCost(): ChatUiState {
        val model = imageChoice()?.imageModel
        val cost = model?.estimateCost(
            quality = imageQuality.takeIf { it in model.qualities },
            resolution = imageResolution.takeIf { it in model.resolutions },
            count = 1,
        )
        return copy(imageCostUsd = cost)
    }

    private fun GeneratedImage.toUiAttachment(index: Int): UiAttachment {
        val extension = when {
            mimeType.contains("jpeg") -> "jpg"
            mimeType.contains("webp") -> "webp"
            else -> "png"
        }
        return UiAttachment(
            id = UUID.randomUUID().toString(),
            kind = AttachmentKind.IMAGE,
            displayName = "generated-${index + 1}.$extension",
            mimeType = mimeType,
            sizeBytes = bytes.size.toLong(),
            imageBytes = bytes,
        )
    }

    fun onToggleFavoriteModel(choice: ModelChoice) {
        viewModelScope.launch {
            settingsRepository.toggleFavoriteModel(choice.favoriteKey)
        }
    }

    fun onModelNoticeConsumed() {
        _state.update { it.copy(modelNotice = null) }
    }

    private suspend fun finishStreaming(
        conversationId: String,
        assistantId: String,
        text: String,
    ) {
        GenerationService.stop(app)
        if (text.isNotBlank() && !appVisibility.isInForeground) {
            val title = _state.value.history
                .firstOrNull { it.id == conversationId }
                ?.title
                ?: app.getString(R.string.new_chat)
            container.responseNotifier.notifyReady(
                conversationId = conversationId,
                conversationTitle = title,
                responseText = text,
                enabled = settingsValue.responseNotificationsEnabled,
                mode = settingsValue.notificationContentMode,
            )
        }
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
        retryable: Boolean = false,
    ) {
        GenerationService.stop(app)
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
                            canRetry = retryable,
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
        return if (
            selection.isSet &&
            !isImageModel(selection.providerId, selection.modelId)
        ) {
            selection
        } else {
            ModelSelection()
        }
    }

    private fun isImageModel(providerId: String?, modelId: String?): Boolean {
        if (providerId == null || modelId == null) return false
        return imageAdapters.any { adapter ->
            adapter.providerId == providerId && adapter.imageModels().any { it.modelId == modelId }
        }
    }

    private fun activeModel(): ModelInfo? {
        val selection = settingsValue.activeModel
        if (!selection.isSet || selection.providerId == ModelSelection.LEGACY_DEMO_PROVIDER_ID) {
            return null
        }
        val providerId = selection.providerId ?: return null
        val modelId = selection.modelId ?: return null
        if (isImageModel(providerId, modelId)) return null
        return cachedModels.firstOrNull {
            it.providerId == providerId && it.modelId == modelId
        } ?: ModelInfo(
            providerId = providerId,
            modelId = modelId,
            displayName = modelId,
        )
    }

    private fun deriveModelState() {
        val selection = settingsValue.activeModel
            .takeUnless {
                it.providerId == ModelSelection.LEGACY_DEMO_PROVIDER_ID ||
                    isImageModel(it.providerId, it.modelId)
            }
            ?: ModelSelection()
        val model = activeModel()
        val effortSupported =
            model == null || model.support(Capability.REASONING) != Support.UNSUPPORTED

        val modelKey = model?.let {
            buildString {
                append(it.providerId)
                append('|')
                append(it.modelId)
                append('|')
                append(selection.accountId)
                append('|')
                append(it.support(Capability.REASONING))
                append('|')
                append(
                    it.supportedEfforts
                        ?.sortedBy { effort -> effort.name }
                        ?.joinToString(",")
                        ?: "all",
                )
            }
        } ?: "none"
        var adjustedEffort: EffortLevel? = null
        var notice: String? = null
        if (model != null && modelKey != lastActiveModelKey) {
            lastActiveModelKey = modelKey
            if (effortSupported && !model.supportsEffort(_state.value.effort)) {
                val replacement = model.defaultEffort?.takeIf { model.supportsEffort(it) }
                    ?: listOf(EffortLevel.MEDIUM, EffortLevel.LOW, EffortLevel.HIGH, EffortLevel.MINIMAL, EffortLevel.MAX)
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

        val imageSelection = settingsValue.activeImageModel
            .takeUnless { it.providerId == ModelSelection.LEGACY_DEMO_PROVIDER_ID }
            ?: ModelSelection()
        val choices = buildModelChoices()
        val imageChoice = choices.firstOrNull { choice ->
            choice.imageModel != null &&
                choice.providerId == imageSelection.providerId &&
                choice.modelId == imageSelection.modelId &&
                choice.accountId == imageSelection.accountId
        }
        val imageModel = imageChoice?.imageModel
        val current = _state.value
        val aspect = imageModel?.aspectRatios
            ?.let { values -> current.imageAspect.takeIf { it in values } ?: values.firstOrNull() }
            ?: current.imageAspect
        val resolution = imageModel?.resolutions
            ?.let { values -> current.imageResolution.takeIf { it in values } ?: values.firstOrNull() }
            ?: current.imageResolution
        val quality = imageModel?.qualities
            ?.let { values -> current.imageQuality.takeIf { it in values } ?: values.firstOrNull() }
            ?: current.imageQuality
        val normalizedAspect = if (imageModel?.qualities?.isNotEmpty() == true) {
            imageModel.aspectForSize(resolution) ?: aspect
        } else {
            aspect
        }
        val imageCost = imageModel?.estimateCost(
            quality = quality.takeIf { it in imageModel.qualities },
            resolution = resolution.takeIf { it in imageModel.resolutions },
            count = 1,
        )

        _state.update {
            it.copy(
                modelLabel = model?.let(::compactModelName)
                    ?: app.getString(R.string.no_model_selected),
                modelProviderLabel = model?.let { active -> providerNameFor(active.providerId) },
                modelChoices = choices,
                favoriteModelKeys = settingsValue.favoriteModelKeys,
                activeSelection = selection,
                activeImageSelection = imageSelection,
                imageLabel = imageChoice?.displayName
                    ?: app.getString(R.string.no_image_model),
                imageAspect = normalizedAspect,
                imageResolution = resolution,
                imageQuality = quality,
                imageCostUsd = imageCost,
                effortSupported = effortSupported,
                supportedEfforts = model?.supportedEfforts,
                effort = adjustedEffort ?: it.effort,
                effortNotice = notice ?: it.effortNotice,
            )
        }
    }

    private fun displayNameFor(model: ModelInfo): String =
        model.displayName.ifBlank { model.modelId }

    private fun compactModelName(model: ModelInfo): String {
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
        return registry.descriptor(providerId)?.displayName ?: providerId
    }

    private fun buildModelChoices(): List<ModelChoice> {
        val choices = mutableListOf<ModelChoice>()
        val imageModelKeys = imageAdapters
            .flatMap { adapter -> adapter.imageModels().map { adapter.providerId to it.modelId } }
            .toSet()
        accounts
            .filter { it.status == AccountStatus.CONNECTED }
            .forEach { account ->
                cachedModels
                    .filter { it.providerId == account.providerId }
                    .filter { (it.providerId to it.modelId) !in imageModelKeys }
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
        imageAdapters.forEach { adapter ->
                accounts
                    .filter { it.status == AccountStatus.CONNECTED }
                    .filter { it.providerId == adapter.providerId }
                    .forEach { account ->
                        adapter.imageModels().forEach { imageModel ->
                            choices += ModelChoice(
                                providerId = adapter.providerId,
                                modelId = imageModel.modelId,
                                accountId = account.id,
                                displayName = imageModel.displayName,
                                providerName = account.providerName,
                                accountLabel = account.label,
                                imageModel = imageModel,
                            )
                        }
                    }
            }
        return FavoriteModels.orderByFavorite(
            items = choices,
            favorites = settingsValue.favoriteModelKeys,
            key = { it.favoriteKey },
        )
    }

    override fun onCleared() {
        generationJob?.cancel()
        generationJob = null
        imageGenerationJob?.cancel()
        imageGenerationJob = null
        fileEditJob?.cancel()
        fileEditJob = null
        GenerationService.stop(app)
        super.onCleared()
    }
}
