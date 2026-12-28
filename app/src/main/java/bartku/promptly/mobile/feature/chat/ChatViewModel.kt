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
import bartku.promptly.mobile.application.attachment.ImageInputNormalizer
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
import bartku.promptly.mobile.core.domain.ImageModelInfo
import bartku.promptly.mobile.core.domain.mergeImageModels
import bartku.promptly.mobile.core.domain.ModelInfo
import bartku.promptly.mobile.core.domain.ProviderErrorMapper
import bartku.promptly.mobile.core.domain.ProviderFailure
import bartku.promptly.mobile.core.domain.ProviderRegistry
import bartku.promptly.mobile.core.domain.ProviderResult
import bartku.promptly.mobile.core.domain.Support
import bartku.promptly.mobile.core.domain.ToolDefinition
import bartku.promptly.mobile.core.domain.WebSource
import bartku.promptly.mobile.data.account.AccountRepository
import bartku.promptly.mobile.data.conversation.ConversationExportFormat
import bartku.promptly.mobile.data.conversation.ConversationExporter
import bartku.promptly.mobile.data.conversation.ConversationKind
import bartku.promptly.mobile.data.conversation.ConversationRepository
import bartku.promptly.mobile.data.conversation.ConversationSummary
import bartku.promptly.mobile.data.conversation.StoredAttachmentInput
import bartku.promptly.mobile.data.conversation.StoredMessage
import bartku.promptly.mobile.data.conversation.StoredMessageRole
import bartku.promptly.mobile.data.conversation.StoredMessageStatus
import bartku.promptly.mobile.data.conversation.StoredMessageUsage
import bartku.promptly.mobile.data.model.ModelCatalogueRepository
import bartku.promptly.mobile.data.settings.AppSettings
import bartku.promptly.mobile.data.settings.ComposerMode
import bartku.promptly.mobile.data.settings.DraftRecord
import bartku.promptly.mobile.data.settings.DraftRepository
import bartku.promptly.mobile.data.settings.EditorToolbarLayout
import bartku.promptly.mobile.data.settings.FavoriteModels
import bartku.promptly.mobile.data.settings.ModelSelection
import bartku.promptly.mobile.data.settings.SettingsRepository
import bartku.promptly.mobile.ui.common.ProviderFailureFormatter
import bartku.promptly.mobile.ui.common.labelRes
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val MAX_IMAGE_REFERENCES = 4
private const val DEFAULT_IMAGE_ASPECT = "1:1"
private const val DEFAULT_IMAGE_RESOLUTION = "1K"
private const val DEFAULT_IMAGE_QUALITY = "medium"
private val REFERENCE_INDEX_REGEX = Regex(
    """^(?:image\s*:?\s*)?(\d+)$""",
    RegexOption.IGNORE_CASE,
)
private val LAST_IMAGE_REFERENCES = setOf(
    "ostatni",
    "ostatnie",
    "ostatniego",
    "last",
    "latest",
    "previous",
    "prev",
    "poprzedni",
    "poprzednie",
)
private val ORDINAL_IMAGE_REFERENCES = mapOf(
    "pierwszy" to 1,
    "pierwsze" to 1,
    "pierwszego" to 1,
    "first" to 1,
    "1st" to 1,
    "drugi" to 2,
    "drugie" to 2,
    "drugiego" to 2,
    "second" to 2,
    "2nd" to 2,
    "trzeci" to 3,
    "trzecie" to 3,
    "trzeciego" to 3,
    "third" to 3,
    "3rd" to 3,
    "czwarty" to 4,
    "czwarte" to 4,
    "fourth" to 4,
    "4th" to 4,
    "piaty" to 5,
    "piate" to 5,
    "fifth" to 5,
    "5th" to 5,
    "szosty" to 6,
    "sixth" to 6,
    "6th" to 6,
    "siodmy" to 7,
    "seventh" to 7,
    "7th" to 7,
    "osmy" to 8,
    "eighth" to 8,
    "8th" to 8,
    "dziewiaty" to 9,
    "ninth" to 9,
    "9th" to 9,
    "dziesiaty" to 10,
    "tenth" to 10,
    "10th" to 10,
)

private enum class RunningKind {
    CHAT,
    IMAGE,
}

private data class RunningGeneration(
    val kind: RunningKind,
    val job: Job,
)

private data class PendingImageConfirmation(
    val conversationId: String,
    val confirmation: ImageToolConfirmation,
    val deferred: CompletableDeferred<Boolean>,
)

private data class ResolvedImageTool(
    val selection: ModelSelection,
    val adapter: ImageGenerationAdapter,
    val model: ImageModelInfo,
    val key: String,
)

private data class ToolExecutionResult(
    val content: String,
    val isError: Boolean = false,
    val attachments: List<UiAttachment> = emptyList(),
    val context: String? = null,
)

// @JvmOverloads keeps the public (Application) constructor that
// AndroidViewModelFactory resolves at runtime.
class ChatViewModel @JvmOverloads constructor(
    application: Application,
    chatServiceOverride: ChatService? = null,
    imageAdaptersOverride: List<ImageGenerationAdapter>? = null,
    accountsOverride: List<Account>? = null,
    discoveredImageModelsOverride: Map<String, List<ImageModelInfo>>? = null,
    draftRepositoryOverride: DraftRepository? = null,
) : AndroidViewModel(application) {
    private val app = application
    private val container = (application as PromptlyApplication).container
    private val appVisibility = (application as PromptlyApplication).appVisibility
    private val settingsRepository: SettingsRepository = container.settingsRepository
    private val accountRepository: AccountRepository = container.accountRepository
    private val modelCatalogue: ModelCatalogueRepository = container.modelCatalogueRepository
    private val chatService: ChatService = chatServiceOverride ?: container.chatService
    private val conversationRepository: ConversationRepository = container.conversationRepository
    private val draftRepository = draftRepositoryOverride ?: container.draftRepository
    private val workspaceRepository = container.workspaceRepository
    private val attachmentProcessor = container.attachmentProcessor
    private val registry: ProviderRegistry = container.providerRegistry
    private val imageAdapters: List<ImageGenerationAdapter> = imageAdaptersOverride
        ?: registry.all().filterIsInstance<ImageGenerationAdapter>()
    private val failureFormatter = ProviderFailureFormatter(application)

    private var historySearchJob: Job? = null
    private var historyLoaded = false
    private var lastTargetLoaded = false
    private var initialRestoreHandled = false
    private var pendingRestoreConversationId: String? = null
    private var pendingRestoreDraftId: String? = null
    private var lastRecordedTargetKey: String? = null
    private var activeDraftId: String? = UUID.randomUUID().toString()
    private val chatStartedAt = mutableMapOf<String, Long>()
    private val _state = MutableStateFlow(ChatUiState(activeDraftId = activeDraftId))
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    private var settingsValue = AppSettings()
    private var cachedModels: List<ModelInfo> = emptyList()
    private var discoveredImageModels: Map<String, List<ImageModelInfo>> =
        discoveredImageModelsOverride.orEmpty()
    private var accounts: List<Account> = accountsOverride.orEmpty()
    private val runningJobs = mutableMapOf<String, RunningGeneration>()
    private val toolStatusByConversation = mutableMapOf<String, String>()
    private val pendingImageConfirmations = ArrayDeque<PendingImageConfirmation>()
    private val historyImageCache = ConcurrentHashMap<String, ContentPart.Image>()
    private var imageIntentJob: Job? = null
    private var loadJob: Job? = null
    private var draftLoadJob: Job? = null
    private var effortOverride: EffortLevel? = null
    private var webSearchTouched = false
    private var defaultsInitialized = false
    private var settingsLoaded = false
    private var lastActiveModelKey: String? = null
    private var activeConversationId: String? = null
    private var activeAssistantId: String? = null

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                settingsValue = settings
                _state.update {
                    it.copy(
                        showReasoning = settings.showReasoning,
                        workspaceFavoriteNames = settings.workspaceFavorites,
                        editorFontSize = settings.editorFontSize,
                        editorToolbarLayout = settings.editorToolbarLayout,
                        responseStyle = settings.responseStyle,
                    )
                }
                if (effortOverride == null) {
                    _state.update { it.copy(effort = settings.defaultEffort) }
                }
                if (activeConversationId == null && !webSearchTouched) {
                    _state.update {
                        it.copy(webSearchEnabled = settings.defaultWebSearchEnabled)
                    }
                }
                if (!defaultsInitialized) {
                    defaultsInitialized = true
                    applyDefaultModelsForNewConversation(ComposerMode.CHAT, includeChat = true)
                }
                deriveModelState()
                refreshImageIntentPreview()
                if (!settingsLoaded) {
                    settingsLoaded = true
                    _state.update { it.copy(isReady = true) }
                }
            }
        }
        viewModelScope.launch {
            modelCatalogue.observeModels().collect { models ->
                cachedModels = models
                deriveModelState()
            }
        }
        if (discoveredImageModelsOverride == null) {
            viewModelScope.launch {
                modelCatalogue.observeImageModels().collect { models ->
                    discoveredImageModels = models
                    deriveModelState()
                }
            }
        }
        if (accountsOverride == null) {
            viewModelScope.launch {
                accountRepository.observeAccounts().collect { observed ->
                    accounts = observed
                    deriveModelState()
                }
            }
        }
        viewModelScope.launch {
            conversationRepository.observeConversations().collect { history ->
                _state.update { state ->
                    state.copy(history = history.map { it.withConversationKind() })
                }
                historyLoaded = true
                tryRestoreLastTarget()
                if (_state.value.historySearchQuery.isNotBlank()) {
                    scheduleHistorySearch(_state.value.historySearchQuery, immediate = true)
                }
            }
        }
        viewModelScope.launch {
            draftRepository.observeDrafts().collect { drafts ->
                _state.update { it.copy(drafts = drafts) }
            }
        }
        viewModelScope.launch {
            draftRepository.observeConversationDraftIds().collect { ids ->
                _state.update { it.copy(conversationDraftIds = ids) }
            }
        }
        viewModelScope.launch {
            val migratedDraftId = runCatching {
                draftRepository.migrateLegacyNewDraft()
            }.getOrNull()
            pendingRestoreConversationId = runCatching {
                draftRepository.lastConversationId()
            }.getOrNull()
            pendingRestoreDraftId = runCatching {
                draftRepository.lastDraftId()
            }.getOrNull()
            if (
                pendingRestoreConversationId == null &&
                pendingRestoreDraftId == null &&
                migratedDraftId != null
            ) {
                pendingRestoreDraftId = migratedDraftId
            }
            lastTargetLoaded = true
            tryRestoreLastTarget()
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
        draftLoadJob?.cancel()
        draftLoadJob = null
        _state.update { it.copy(draft = value) }
        val snapshot = _state.value
        val conversationId = activeConversationId
        val draftId = activeDraftId
        if (conversationId == null && draftId != null) {
            rememberDraftTarget(draftId)
        }
        viewModelScope.launch {
            runCatching {
                if (conversationId != null) {
                    draftRepository.saveChatDraft(conversationId, value)
                } else if (draftId != null) {
                    draftRepository.saveDraft(
                        DraftRecord(
                            id = draftId,
                            chatText = value,
                            imageText = snapshot.imageDraft,
                            mode = snapshot.mode.storageKey,
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                }
            }
        }
    }

    private fun rememberDraftTarget(draftId: String) {
        val key = "d:$draftId"
        if (lastRecordedTargetKey == key) return
        updateLastTarget(null, draftId)
    }

    private fun tryRestoreLastTarget() {
        if (!historyLoaded || !lastTargetLoaded || initialRestoreHandled) return
        initialRestoreHandled = true
        val restoreConversationId = pendingRestoreConversationId
        val restoreDraftId = pendingRestoreDraftId
        pendingRestoreConversationId = null
        pendingRestoreDraftId = null
        viewModelScope.launch {
            val restored = when {
                restoreConversationId != null &&
                    isInitialComposerUntouched() &&
                    _state.value.history.any { it.id == restoreConversationId } -> {
                    val chatDraft = runCatching {
                        draftRepository.chatDraft(restoreConversationId)
                    }.getOrDefault("")
                    val imageDraft = runCatching {
                        draftRepository.imageDraft(restoreConversationId)
                    }.getOrDefault("")
                    if (
                        (chatDraft.isNotBlank() || imageDraft.isNotBlank()) &&
                        isInitialComposerUntouched()
                    ) {
                        selectConversation(restoreConversationId, restoringOnLaunch = true)
                        true
                    } else {
                        false
                    }
                }

                restoreDraftId != null && isInitialComposerUntouched() -> {
                    val record = runCatching {
                        draftRepository.getDraft(restoreDraftId)
                    }.getOrNull()
                    if (
                        record != null &&
                        (record.chatText.isNotBlank() || record.imageText.isNotBlank()) &&
                        isInitialComposerUntouched()
                    ) {
                        selectDraftRecord(record, restoringOnLaunch = true)
                        true
                    } else {
                        false
                    }
                }

                else -> false
            }
            if (!restored && isInitialComposerUntouched() && activeDraftId == null) {
                startNewConversation(ComposerMode.CHAT, persistTarget = false)
            }
        }
    }

    private fun isInitialComposerUntouched(): Boolean {
        val state = _state.value
        return activeConversationId == null &&
            state.messages.isEmpty() &&
            state.draft.isBlank() &&
            state.imageDraft.isBlank() &&
            state.selectedConversationId == null
    }

    private fun loadConversationDrafts(conversationId: String) {
        draftLoadJob?.cancel()
        draftLoadJob = viewModelScope.launch {
            val chatDraft = runCatching { draftRepository.chatDraft(conversationId) }
                .getOrDefault("")
            val imageDraft = runCatching { draftRepository.imageDraft(conversationId) }
                .getOrDefault("")
            currentCoroutineContext().ensureActive()
            if (activeConversationId == conversationId && activeDraftId == null) {
                _state.update { state ->
                    state.copy(draft = chatDraft, imageDraft = imageDraft)
                }
                refreshImageIntentPreview()
            }
        }
    }

    private fun persistActiveDraftNow() {
        val state = _state.value
        val conversationId = activeConversationId
        val draftId = activeDraftId
        if (conversationId == null && draftId == null) return
        if (conversationId != null && draftLoadJob?.isActive == true) return
        viewModelScope.launch {
            runCatching {
                if (conversationId != null) {
                    draftRepository.saveChatDraft(conversationId, state.draft)
                    draftRepository.saveImageDraft(conversationId, state.imageDraft)
                } else if (draftId != null) {
                    draftRepository.saveDraft(
                        DraftRecord(
                            id = draftId,
                            chatText = state.draft,
                            imageText = state.imageDraft,
                            mode = state.mode.storageKey,
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                }
            }
        }
    }

    private fun updateLastTarget(conversationId: String?, draftId: String?) {
        lastRecordedTargetKey = when {
            conversationId != null -> "c:$conversationId"
            draftId != null -> "d:$draftId"
            else -> null
        }
        viewModelScope.launch {
            runCatching {
                draftRepository.setLastConversationId(conversationId)
                draftRepository.setLastDraftId(draftId)
            }
        }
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
        val conversationId = activeConversationId
            ?: activeDraftId
            ?: UUID.randomUUID().toString()
        val userMessageId = UUID.randomUUID().toString()
        val assistantId = UUID.randomUUID().toString()
        val title = conversationTitle(text, pending)
        val priorUiMessages = current.messages
            .filter {
                it.errorText == null &&
                    (it.text.isNotBlank() || it.attachments.isNotEmpty())
            }
        val previousConversationId = activeConversationId
        val previousDraftId = activeDraftId

        activeConversationId = conversationId
        activeDraftId = null
        activeAssistantId = assistantId
        updateLastTarget(conversationId, null)
        viewModelScope.launch {
            runCatching {
                if (previousConversationId != null) {
                    draftRepository.saveChatDraft(previousConversationId, "")
                }
                if (previousDraftId != null) {
                    draftRepository.deleteDraft(previousDraftId)
                }
                draftRepository.saveChatDraft(conversationId, "")
            }
        }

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
                activeDraftId = null,
                pendingAttachments = emptyList(),
                attachmentError = null,
                isPreparingAttachments = false,
            )
        }

        launchChatResponse(
            conversationId = conversationId,
            assistantId = assistantId,
            priorUiMessages = priorUiMessages,
            userText = text,
            userAttachments = pending,
            selection = selection,
            model = model,
            effort = current.effort,
            prepareDatabase = {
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
                conversationRepository.markChatTurn(conversationId)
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
            },
        )
    }

    private fun launchChatResponse(
        conversationId: String,
        assistantId: String,
        priorUiMessages: List<UiMessage>,
        userText: String,
        userAttachments: List<UiAttachment>,
        selection: ModelSelection,
        model: ModelInfo,
        effort: EffortLevel,
        prepareDatabase: suspend () -> Unit,
    ) {
        val userUi = UiMessage(
            id = "pending-user-${System.nanoTime()}",
            role = ChatRole.USER,
            text = userText,
            attachments = userAttachments,
        )
        val conversationImages = ConversationImageReferences.collect(
            priorUiMessages + userUi,
        )
        val fileInstruction = FileReturnInstruction.forRequest(
            text = userText,
            attachments = userAttachments,
            conversationImages = conversationImages,
        )
        val startedAt = System.currentTimeMillis()
        chatStartedAt[conversationId] = startedAt
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                try {
                    prepareDatabase()
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    finishWithFailure(
                        conversationId = conversationId,
                        assistantId = assistantId,
                        text = "",
                        failureText = app.getString(R.string.error_unknown),
                        usage = MessageUsage(elapsedMs = System.currentTimeMillis() - startedAt),
                    )
                    return@launch
                }

                val priorMessages = buildDomainMessages(priorUiMessages, model)
                streamResponse(
                    conversationId = conversationId,
                    assistantId = assistantId,
                    selection = selection,
                    model = model,
                    messages = listOfNotNull(
                        fileInstruction?.let {
                            ChatMessage(
                                role = DomainChatRole.SYSTEM,
                                parts = listOf(ContentPart.Text(it)),
                            )
                        },
                    ) + priorMessages + ChatMessage(
                        role = DomainChatRole.USER,
                        parts = partsFor(userText, userAttachments),
                    ),
                    effort = effort,
                    referenceImages = referenceImagesFrom(userAttachments),
                    initialConversationImages = conversationImages,
                )
            } finally {
                unregisterRunning(conversationId)
            }
        }
        registerRunning(conversationId, RunningKind.CHAT, job)
        job.start()
    }

    fun onRegenerateLastResponse() {
        val current = _state.value
        if (current.isGenerating || current.isGeneratingImage) return
        val messages = current.messages
        val last = messages.lastOrNull() ?: return
        if (last.role != ChatRole.ASSISTANT || last.isStreaming) return
        val userIndex = messages.indexOfLast { it.role == ChatRole.USER }
        if (userIndex < 0) return
        val userMessage = messages[userIndex]
        val conversationId = activeConversationId ?: current.selectedConversationId ?: return
        val model = activeModel() ?: return
        val selection = normalizedSelection()
        val providerId = selection.providerId ?: return
        val assistantId = UUID.randomUUID().toString()
        val priorUiMessages = messages.take(userIndex).filter {
            it.errorText == null && (it.text.isNotBlank() || it.attachments.isNotEmpty())
        }
        val oldAssistantId = last.id
        activeAssistantId = assistantId
        _state.update {
            it.copy(
                messages = messages.take(userIndex + 1) + UiMessage(
                    id = assistantId,
                    role = ChatRole.ASSISTANT,
                    isStreaming = true,
                ),
                isGenerating = true,
                attachmentError = null,
            )
        }
        launchChatResponse(
            conversationId = conversationId,
            assistantId = assistantId,
            priorUiMessages = priorUiMessages,
            userText = userMessage.text,
            userAttachments = userMessage.attachments,
            selection = selection,
            model = model,
            effort = current.effort,
            prepareDatabase = {
                conversationRepository.updateConversationModel(
                    conversationId = conversationId,
                    providerId = providerId,
                    accountId = selection.accountId,
                    modelId = model.modelId,
                )
                conversationRepository.markChatTurn(conversationId)
                conversationRepository.deleteMessage(conversationId, oldAssistantId)
                conversationRepository.appendMessage(
                    conversationId = conversationId,
                    messageId = assistantId,
                    role = StoredMessageRole.ASSISTANT,
                    text = "",
                    status = StoredMessageStatus.STREAMING,
                )
            },
        )
    }

    fun onEditLastUserMessage(messageId: String, newText: String) {
        val current = _state.value
        if (current.isGenerating || current.isGeneratingImage) return
        val messages = current.messages
        val userIndex = messages.indexOfLast { it.role == ChatRole.USER }
        if (userIndex < 0 || messages[userIndex].id != messageId) return
        val userMessage = messages[userIndex]
        val text = newText.trim()
        if (text.isEmpty() && userMessage.attachments.isEmpty()) return
        val conversationId = activeConversationId ?: current.selectedConversationId ?: return
        val model = activeModel() ?: return
        val selection = normalizedSelection()
        val providerId = selection.providerId ?: return
        val updatedUser = userMessage.copy(text = text)
        val oldAssistant = messages.drop(userIndex + 1).lastOrNull {
            it.role == ChatRole.ASSISTANT
        }
        val assistantId = UUID.randomUUID().toString()
        val priorUiMessages = messages.take(userIndex).filter {
            it.errorText == null && (it.text.isNotBlank() || it.attachments.isNotEmpty())
        }
        activeAssistantId = assistantId
        _state.update {
            it.copy(
                messages = messages.take(userIndex) + updatedUser + UiMessage(
                    id = assistantId,
                    role = ChatRole.ASSISTANT,
                    isStreaming = true,
                ),
                isGenerating = true,
                attachmentError = null,
            )
        }
        launchChatResponse(
            conversationId = conversationId,
            assistantId = assistantId,
            priorUiMessages = priorUiMessages,
            userText = text,
            userAttachments = userMessage.attachments,
            selection = selection,
            model = model,
            effort = current.effort,
            prepareDatabase = {
                conversationRepository.updateConversationModel(
                    conversationId = conversationId,
                    providerId = providerId,
                    accountId = selection.accountId,
                    modelId = model.modelId,
                )
                conversationRepository.markChatTurn(conversationId)
                conversationRepository.updateUserMessage(conversationId, messageId, text)
                oldAssistant?.let {
                    conversationRepository.deleteMessage(conversationId, it.id)
                }
                conversationRepository.appendMessage(
                    conversationId = conversationId,
                    messageId = assistantId,
                    role = StoredMessageRole.ASSISTANT,
                    text = "",
                    status = StoredMessageStatus.STREAMING,
                )
            },
        )
    }

    private suspend fun streamResponse(
        conversationId: String,
        assistantId: String,
        selection: ModelSelection,
        model: ModelInfo,
        messages: List<ChatMessage>,
        effort: EffortLevel,
        referenceImages: List<ContentPart.Image> = emptyList(),
        initialConversationImages: List<IndexedConversationImage> = emptyList(),
    ) {
        var accumulated = ""
        val attachments = mutableListOf<UiAttachment>()
        val conversation = messages.toMutableList()
        val conversationImages = initialConversationImages.toMutableList()
        val sources = mutableListOf<WebSource>()
        val startedAt = chatStartedAt[conversationId] ?: System.currentTimeMillis()
        var inputTokens: Int? = null
        var outputTokens: Int? = null
        var reportedCostUsd: Double? = null
        val reasoningBuilder = StringBuilder()
        try {
            while (true) {
                var roundText = ""
                val toolCalls = mutableListOf<ChatStreamEvent.ToolCall>()
                var completed = false
                var attempt = 0

                while (true) {
                    var failure: ProviderFailure? = null
                    completed = false
                    roundText = ""
                    toolCalls.clear()

                    chatService.stream(
                        selection = selection,
                        model = model,
                        messages = conversation,
                        effort = effort,
                        webSearch = _state.value.webSearchEnabled,
                        tools = imageToolDefinitions(conversationImages),
                    ).catch { error ->
                        if (error is CancellationException) throw error
                        failure = ProviderErrorMapper.fromThrowable(error)
                    }.collect { event ->
                        when (event) {
                            ChatStreamEvent.Started -> Unit
                            is ChatStreamEvent.TextDelta -> {
                                roundText += event.text
                                val combined = ChatHistoryMapper.sanitizeAssistantText(
                                    combineText(accumulated, roundText),
                                )
                                updateAssistantUi(
                                    conversationId,
                                    assistantId,
                                    combined,
                                    streaming = true,
                                )
                                runCatching {
                                    conversationRepository.updateMessage(
                                        conversationId = conversationId,
                                        messageId = assistantId,
                                        text = combined,
                                        status = StoredMessageStatus.STREAMING,
                                        errorText = null,
                                    )
                                }
                            }
                            is ChatStreamEvent.ReasoningDelta -> {
                                if (settingsValue.showReasoning && event.text.isNotEmpty()) {
                                    reasoningBuilder.append(event.text)
                                    val reasoningText = reasoningBuilder.toString()
                                    updateMessageUi(conversationId, assistantId) { message ->
                                        message.copy(reasoning = reasoningText)
                                    }
                                }
                            }
                            is ChatStreamEvent.Usage -> {
                                inputTokens = sumTokenCount(inputTokens, event.inputTokens)
                                outputTokens = sumTokenCount(outputTokens, event.outputTokens)
                                event.costUsd?.let { cost ->
                                    reportedCostUsd = (reportedCostUsd ?: 0.0) + cost
                                }
                                val elapsed = (System.currentTimeMillis() - startedAt)
                                    .coerceAtLeast(0)
                                val partialCost = reportedCostUsd
                                    ?: model.estimateCostUsd(inputTokens, outputTokens)
                                val usage = MessageUsage(
                                    inputTokens = inputTokens,
                                    outputTokens = outputTokens,
                                    elapsedMs = elapsed,
                                    costUsd = partialCost,
                                )
                                updateMessageUi(conversationId, assistantId) { message ->
                                    message.copy(usage = usage)
                                }
                            }
                            is ChatStreamEvent.Sources -> sources += event.sources
                            is ChatStreamEvent.ToolCall -> toolCalls += event
                            ChatStreamEvent.Completed -> completed = true
                            is ChatStreamEvent.Failed -> failure = event.failure
                        }
                    }

                    currentCoroutineContext().ensureActive()

                    if (completed) break

                    val providerFailure = failure ?: ProviderFailure.Unknown(null)
                    if (attempt == 0 && roundText.isEmpty() && providerFailure.isTransient()) {
                        attempt++
                        delay(1_200)
                        continue
                    }

                    finishWithFailure(
                        conversationId = conversationId,
                        assistantId = assistantId,
                        text = ChatHistoryMapper.sanitizeAssistantText(
                            combineText(accumulated, roundText),
                        ),
                        failureText = failureFormatter.text(providerFailure),
                        retryable = providerFailure.isTransient(),
                        attachments = attachments,
                        usage = buildMessageUsage(
                            model = model,
                            startedAt = startedAt,
                            inputTokens = inputTokens,
                            outputTokens = outputTokens,
                            reportedCostUsd = reportedCostUsd,
                        ),
                    )
                    return
                }

                accumulated = ChatHistoryMapper.sanitizeAssistantText(
                    combineText(accumulated, roundText),
                )
                if (toolCalls.isEmpty()) {
                    finishStreaming(
                        conversationId = conversationId,
                        assistantId = assistantId,
                        text = appendSources(accumulated, sources),
                        attachments = attachments,
                        usage = buildMessageUsage(
                            model = model,
                            startedAt = startedAt,
                            inputTokens = inputTokens,
                            outputTokens = outputTokens,
                            reportedCostUsd = reportedCostUsd,
                        ),
                    )
                    return
                }

                val assistantParts = buildList {
                    val cleanedRoundText = ChatHistoryMapper.sanitizeAssistantText(roundText)
                    if (cleanedRoundText.isNotBlank()) {
                        add(ContentPart.Text(cleanedRoundText))
                    }
                    toolCalls.forEach { call ->
                        add(
                            ContentPart.ToolCall(
                                id = call.id,
                                name = call.name,
                                arguments = call.arguments,
                                thoughtSignature = call.thoughtSignature,
                            ),
                        )
                    }
                }
                conversation += ChatMessage(DomainChatRole.ASSISTANT, assistantParts)

                val resultParts = mutableListOf<ContentPart>()
                toolCalls.forEach { call ->
                    val result = executeToolCall(
                        call = call,
                        conversationId = conversationId,
                        referenceImages = referenceImages,
                        conversationImages = conversationImages,
                        attachmentOffset = attachments.size,
                    )
                    resultParts += ContentPart.ToolResult(
                        callId = call.id,
                        name = call.name,
                        content = result.content,
                        isError = result.isError,
                    )
                    if (result.attachments.isNotEmpty()) {
                        attachments += result.attachments
                        result.attachments.forEach { attachment ->
                            conversationImages += IndexedConversationImage(
                                index = conversationImages.size + 1,
                                attachment = attachment,
                                context = result.context
                                    ?.replace(Regex("\\s+"), " ")
                                    ?.trim()
                                    ?.take(120)
                                    ?.takeIf { it.isNotBlank() },
                            )
                        }
                        updateMessageUi(conversationId, assistantId) { message ->
                            message.copy(attachments = message.attachments + result.attachments)
                        }
                    }
                }
                conversation += ChatMessage(DomainChatRole.USER, resultParts)
            }
        } finally {
            setToolStatus(conversationId, null)
        }
    }

    private fun combineText(base: String, addition: String): String = when {
        addition.isEmpty() -> base
        base.isEmpty() -> addition
        base.endsWith("\n") -> base + addition
        else -> "$base\n\n$addition"
    }

    private fun sumTokenCount(current: Int?, addition: Int?): Int? = when {
        addition == null -> current
        current == null -> addition
        else -> current + addition
    }

    private fun buildMessageUsage(
        model: ModelInfo,
        startedAt: Long,
        inputTokens: Int?,
        outputTokens: Int?,
        reportedCostUsd: Double?,
    ): MessageUsage = MessageUsage(
        inputTokens = inputTokens,
        outputTokens = outputTokens,
        elapsedMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0),
        costUsd = reportedCostUsd ?: model.estimateCostUsd(inputTokens, outputTokens),
    )

    private fun referenceImagesFrom(attachments: List<UiAttachment>): List<ContentPart.Image> =
        attachments.filter { it.kind == AttachmentKind.IMAGE }.mapNotNull { attachment ->
            attachment.imageBytes?.let { bytes ->
                ContentPart.Image(
                    bytes = bytes,
                    mimeType = attachment.mimeType,
                    displayName = attachment.displayName,
                )
            }
        }

    private fun imageToolDefinitions(
        conversationImages: List<IndexedConversationImage>,
    ): List<ToolDefinition> {
        if (!settingsValue.chatImageToolsEnabled) return emptyList()
        val available = (availableImageTools() + listOfNotNull(resolveImageTool()))
            .distinctBy { it.key }
        val configuredDefault = resolveImageTool()
        val schemaModel = configuredDefault ?: available.firstOrNull() ?: return emptyList()
        val options = available.map { tool ->
            ImageToolModelOption(
                key = tool.key,
                displayName = tool.model.displayName,
                providerName = providerDisplayName(tool.selection.providerId),
                model = tool.model,
            )
        }
        val referenceOptions = conversationImages.map { reference ->
            ImageToolReferenceOption(
                key = "image:${reference.index}",
                description = buildString {
                    append(reference.attachment.displayName)
                    reference.attachment.sourceLabel
                        ?.takeIf { it.isNotBlank() }
                        ?.let { append(" [$it]") }
                    reference.context
                        ?.takeIf { it.isNotBlank() }
                        ?.let { append(" (context: \"$it\")") }
                },
            )
        }
        return listOf(
            ImageGenerationTool.definition(
                model = schemaModel.model,
                availableModels = options,
                defaultModelKey = configuredDefault?.key?.takeIf { key ->
                    available.any { it.key == key }
                },
                availableReferences = referenceOptions,
            ),
        )
    }

    private fun resolveImageTool(): ResolvedImageTool? {
        val selection = chatImageSelection() ?: return null
        return resolveImageToolSelection(selection)
    }

    private fun chatImageSelection(): ModelSelection? {
        val chatSelection = settingsValue.chatImageModel
        if (
            settingsValue.chatImageModelEnabled &&
            chatSelection.isSet &&
            chatSelection.providerId != ModelSelection.LEGACY_DEMO_PROVIDER_ID &&
            isImageModel(chatSelection.providerId, chatSelection.modelId)
        ) {
            return chatSelection
        }
        val defaultSelection = settingsValue.defaultImageModel
        if (
            settingsValue.defaultImageModelEnabled &&
            defaultSelection.isSet &&
            defaultSelection.providerId != ModelSelection.LEGACY_DEMO_PROVIDER_ID &&
            isImageModel(defaultSelection.providerId, defaultSelection.modelId)
        ) {
            return defaultSelection
        }
        return settingsValue.activeImageModel.takeIf {
            it.isSet &&
                it.providerId != ModelSelection.LEGACY_DEMO_PROVIDER_ID &&
                isImageModel(it.providerId, it.modelId)
        }
    }

    private fun resolveImageToolSelection(selection: ModelSelection): ResolvedImageTool? {
        val providerId = selection.providerId ?: return null
        val modelId = selection.modelId ?: return null
        val adapter = imageAdapters.firstOrNull { it.providerId == providerId } ?: return null
        val model = imageModelsFor(adapter).firstOrNull { it.modelId == modelId } ?: return null
        return ResolvedImageTool(
            selection = selection,
            adapter = adapter,
            model = model,
            key = "$providerId::$modelId",
        )
    }

    private fun availableImageTools(): List<ResolvedImageTool> {
        val preferredSelections = listOfNotNull(
            settingsValue.chatImageModel.takeIf {
                settingsValue.chatImageModelEnabled && it.isSet
            },
            settingsValue.defaultImageModel.takeIf {
                settingsValue.defaultImageModelEnabled && it.isSet
            },
            settingsValue.activeImageModel.takeIf { it.isSet },
        )
        val result = mutableListOf<ResolvedImageTool>()
        imageAdapters.forEach { adapter ->
            val providerAccounts = accounts.filter {
                it.status == AccountStatus.CONNECTED && it.providerId == adapter.providerId
            }
            if (providerAccounts.isEmpty()) return@forEach
            imageModelsFor(adapter).forEach { model ->
                val preferredAccountId = preferredSelections.firstOrNull { selection ->
                    selection.providerId == adapter.providerId &&
                        selection.modelId == model.modelId &&
                        providerAccounts.any { it.id == selection.accountId }
                }?.accountId
                val account = preferredAccountId
                    ?.let { id -> providerAccounts.firstOrNull { it.id == id } }
                    ?: providerAccounts.first()
                result += ResolvedImageTool(
                    selection = ModelSelection(
                        providerId = adapter.providerId,
                        modelId = model.modelId,
                        accountId = account.id,
                    ),
                    adapter = adapter,
                    model = model,
                    key = "${adapter.providerId}::${model.modelId}",
                )
            }
        }
        return result
    }

    private suspend fun executeToolCall(
        call: ChatStreamEvent.ToolCall,
        conversationId: String,
        referenceImages: List<ContentPart.Image>,
        conversationImages: List<IndexedConversationImage>,
        attachmentOffset: Int,
    ): ToolExecutionResult {
        if (call.name != ImageGenerationTool.NAME) {
            return ToolExecutionResult("Unknown tool: ${call.name}", isError = true)
        }
        val defaultTool = resolveImageTool()
        val available = (availableImageTools() + listOfNotNull(defaultTool))
            .distinctBy { it.key }
        val requestedModel = ImageGenerationTool.requestedModel(call.arguments)
        val availableText = available.joinToString { tool ->
            "${tool.key} (${tool.model.displayName} — ${providerDisplayName(tool.selection.providerId)})"
        }
        val tool = if (requestedModel != null) {
            val exact = available.firstOrNull { candidate ->
                candidate.key.equals(requestedModel, ignoreCase = true)
            }
            if (exact != null) {
                exact
            } else {
                val modelIdMatches = available.filter { candidate ->
                    candidate.model.modelId.equals(requestedModel, ignoreCase = true)
                }
                val displayMatches = available.filter { candidate ->
                    candidate.model.displayName.equals(requestedModel, ignoreCase = true)
                }
                val matches = when {
                    modelIdMatches.isNotEmpty() -> modelIdMatches
                    displayMatches.isNotEmpty() -> displayMatches
                    else -> emptyList()
                }
                matches.minWithOrNull(
                    compareBy<ResolvedImageTool>(
                        { imageProviderPriority(it.selection.providerId) },
                        { it.key },
                    ),
                ) ?: return ToolExecutionResult(
                    "Error: Graphics model '$requestedModel' is not available. Available models: $availableText.",
                    isError = true,
                )
            }
        } else {
            defaultTool ?: return ToolExecutionResult(
                "No default graphics model is configured. Specify a model argument or select a default graphics model in Settings. " +
                    "Available models: $availableText.",
                isError = true,
            )
        }
        val resolved = ImageGenerationTool.resolve(tool.model, call.arguments)
        if (resolved is ImageToolResolution.Error) {
            return ToolExecutionResult("Error: ${resolved.message}", isError = true)
        }
        val request = (resolved as ImageToolResolution.Ready).request
        val referenceText = conversationImages.joinToString("; ") { reference ->
            buildString {
                append("image:${reference.index} = ${reference.attachment.displayName}")
                reference.attachment.sourceLabel
                    ?.takeIf { it.isNotBlank() }
                    ?.let { append(" [$it]") }
                reference.context
                    ?.takeIf { it.isNotBlank() }
                    ?.let { append(" (context: \"$it\")") }
            }
        }
        val requestedReferenceTokens = ImageGenerationTool.requestedReferences(call.arguments)
        val resolvedReferenceParts = mutableListOf<ContentPart.Image>()
        val usedReferenceLabels = mutableListOf<String>()
        if (requestedReferenceTokens.isNotEmpty()) {
            val missing = mutableListOf<String>()
            requestedReferenceTokens.forEach { token ->
                val found = resolveConversationReference(token, conversationImages)
                if (found == null) {
                    missing += token
                } else {
                    found.attachment.imageBytes?.let { bytes ->
                        resolvedReferenceParts += ContentPart.Image(
                            bytes = bytes,
                            mimeType = found.attachment.mimeType,
                            displayName = found.attachment.displayName,
                        )
                        usedReferenceLabels += "image:${found.index}"
                    } ?: run { missing += token }
                }
            }
            if (missing.isNotEmpty()) {
                val available = referenceText.ifBlank { "none" }
                return ToolExecutionResult(
                    "Error: Reference image(s) ${missing.joinToString()} were not found in this conversation. " +
                        "Available images: $available.",
                    isError = true,
                )
            }
        } else if (referenceImages.isNotEmpty()) {
            resolvedReferenceParts += referenceImages
        } else if (
            conversationImages.isNotEmpty() &&
            ImagePromptIntentClassifier.classify(request.prompt) == ImagePromptIntent.EDIT
        ) {
            val fallback = conversationImages.lastOrNull { it.attachment.sourceLabel != null }
                ?: conversationImages.lastOrNull()
            fallback?.attachment?.imageBytes?.let { bytes ->
                resolvedReferenceParts += ContentPart.Image(
                    bytes = bytes,
                    mimeType = fallback.attachment.mimeType,
                    displayName = fallback.attachment.displayName,
                )
                usedReferenceLabels += "image:${fallback.index}"
            }
        }
        val finalReferenceParts = resolvedReferenceParts.distinctBy { part ->
            "${part.mimeType}:${part.bytes.contentHashCode()}:${part.bytes.size}"
        }
        if (finalReferenceParts.isNotEmpty() && !tool.model.supportsReferenceImages) {
            return ToolExecutionResult(
                "Error: ${tool.model.displayName} does not support reference images.",
                isError = true,
            )
        }
        if (finalReferenceParts.size < tool.model.minReferenceImages) {
            return ToolExecutionResult(
                "Error: ${tool.model.displayName} requires at least " +
                    "${tool.model.minReferenceImages} reference image(s).",
                isError = true,
            )
        }
        if (!confirmImageToolIfNeeded(conversationId, request, tool.model)) {
            return ToolExecutionResult(
                "Image generation was cancelled by the user. Do not retry unless the user asks again.",
            )
        }
        val providerName = providerDisplayName(tool.selection.providerId)
        setToolStatus(
            conversationId,
            app.getString(
                R.string.tool_generating_image,
                tool.model.displayName,
                providerName,
            ),
        )
        return try {
            val result = tool.adapter.generateImage(
                request = ImageGenerationRequest(
                    requestId = UUID.randomUUID().toString(),
                    modelId = tool.model.modelId,
                    prompt = request.prompt,
                    count = 1,
                    aspectRatio = request.aspectRatio,
                    resolution = request.resolution,
                    size = request.size,
                    quality = request.quality,
                    referenceImages = finalReferenceParts,
                ),
                credentials = tool.selection.accountId?.let {
                    accountRepository.credentialsFor(it)
                },
            )
            currentCoroutineContext().ensureActive()
            when (result) {
                is ProviderResult.Success -> {
                    if (result.value.images.isNotEmpty()) {
                        runCatching { conversationRepository.markImageTurn(conversationId) }
                    }
                    val sourceLabel = "${tool.model.displayName} · $providerName"
                    val generatedAttachments = result.value.images.mapIndexed { index, image ->
                        image.toUiAttachment(attachmentOffset + index, sourceLabel)
                    }
                    ToolExecutionResult(
                        content = buildString {
                            append(
                                "Image generated successfully with ${tool.model.displayName} " +
                                    "and attached to the assistant message.",
                            )
                            request.aspectRatio?.let { append(" Aspect ratio: $it.") }
                            request.resolution?.let { append(" Resolution: $it.") }
                            if (usedReferenceLabels.isNotEmpty()) {
                                append(" Reference images used: ${usedReferenceLabels.distinct().joinToString()}.")
                            }
                        },
                        attachments = generatedAttachments,
                        context = request.prompt,
                    )
                }

                is ProviderResult.Failure -> ToolExecutionResult(
                    "Image generation failed: ${failureFormatter.text(result.failure)}",
                    isError = true,
                )
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            ToolExecutionResult(
                "Image generation failed: ${app.getString(R.string.error_unknown)}",
                isError = true,
            )
        } finally {
            setToolStatus(conversationId, null)
        }
    }

    private suspend fun confirmImageToolIfNeeded(
        conversationId: String,
        request: ImageToolRequest,
        model: ImageModelInfo,
    ): Boolean {
        val cost = request.estimatedCostUsd
        if (cost == null || cost < ImageGenerationTool.COST_CONFIRM_THRESHOLD_USD) {
            return true
        }
        val pending = PendingImageConfirmation(
            conversationId = conversationId,
            confirmation = ImageToolConfirmation(
                prompt = request.prompt,
                modelLabel = "${model.displayName} · ${providerDisplayName(model.providerId)}",
                estimatedCostUsd = cost,
                aspectRatio = request.aspectRatio,
                resolution = request.resolution,
            ),
            deferred = CompletableDeferred(),
        )
        pendingImageConfirmations.addLast(pending)
        publishPendingImageConfirmation()
        return try {
            pending.deferred.await()
        } finally {
            if (pendingImageConfirmations.remove(pending)) {
                publishPendingImageConfirmation()
            }
        }
    }

    fun onConfirmImageTool() {
        resolvePendingImageTool(approved = true)
    }

    fun onCancelImageTool() {
        resolvePendingImageTool(approved = false)
    }

    private fun resolvePendingImageTool(approved: Boolean) {
        val pending = pendingImageConfirmations.removeFirstOrNull() ?: return
        pending.deferred.complete(approved)
        publishPendingImageConfirmation()
    }

    private fun publishPendingImageConfirmation() {
        val front = pendingImageConfirmations.firstOrNull()?.confirmation
        _state.update { it.copy(pendingImageToolConfirmation = front) }
    }

    private fun setToolStatus(conversationId: String, status: String?) {
        if (status == null) {
            toolStatusByConversation.remove(conversationId)
        } else {
            toolStatusByConversation[conversationId] = status
        }
        if (activeConversationId == conversationId) {
            _state.update { it.copy(toolStatus = status) }
        }
    }

    private fun appendSources(text: String, sources: List<WebSource>): String {
        val unique = sources
            .filter { it.url.startsWith("http://") || it.url.startsWith("https://") }
            .distinctBy { it.url }
            .filterNot { text.contains(it.url) }
        if (unique.isEmpty()) return text
        val title = app.getString(R.string.sources_title)
        val links = unique.joinToString("\n") { source ->
            val label = source.title?.trim().takeUnless { it.isNullOrBlank() } ?: source.url
            "- [$label](${source.url})"
        }
        return text.trimEnd() + "\n\n**$title**\n$links"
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
        val priorUiMessages = current.messages
            .take(index)
            .filter {
                it.errorText == null &&
                    (it.text.isNotBlank() || it.attachments.isNotEmpty())
            }
        val retryUserMessage = current.messages
            .take(index)
            .lastOrNull { it.role == ChatRole.USER }
        val conversationImages = ConversationImageReferences.collect(
            current.messages.take(index),
        )
        val fileInstruction = retryUserMessage
            ?.let {
                FileReturnInstruction.forRequest(
                    text = it.text,
                    attachments = it.attachments,
                    conversationImages = conversationImages,
                )
            }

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
                            reasoning = "",
                            usage = null,
                        )
                    } else {
                        message
                    }
                },
                isGenerating = true,
                attachmentError = null,
            )
        }

        chatStartedAt[conversationId] = System.currentTimeMillis()
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                runCatching {
                    conversationRepository.updateMessage(
                        conversationId = conversationId,
                        messageId = messageId,
                        text = "",
                        status = StoredMessageStatus.STREAMING,
                        errorText = null,
                    )
                }
                val priorMessages = buildDomainMessages(priorUiMessages, model)
                streamResponse(
                    conversationId = conversationId,
                    assistantId = messageId,
                    selection = selection,
                    model = model,
                    messages = listOfNotNull(
                        fileInstruction?.let {
                            ChatMessage(
                                role = DomainChatRole.SYSTEM,
                                parts = listOf(ContentPart.Text(it)),
                            )
                        },
                    ) + priorMessages,
                    effort = current.effort,
                    referenceImages = referenceImagesFrom(retryUserMessage?.attachments.orEmpty()),
                    initialConversationImages = conversationImages,
                )
            } finally {
                unregisterRunning(conversationId)
            }
        }
        registerRunning(conversationId, RunningKind.CHAT, job)
        job.start()
    }

    fun onStop() {
        val conversationId = activeConversationId ?: return
        when (runningJobs[conversationId]?.kind) {
            RunningKind.IMAGE -> onStopImage()
            RunningKind.CHAT -> stopChat(conversationId)
            null -> Unit
        }
    }

    private fun stopChat(conversationId: String) {
        val streaming = _state.value.messages.lastOrNull { it.isStreaming } ?: return
        val removedConfirmations = pendingImageConfirmations.filter {
            it.conversationId == conversationId
        }
        pendingImageConfirmations.removeAll { it.conversationId == conversationId }
        removedConfirmations.forEach { it.deferred.complete(false) }
        publishPendingImageConfirmation()
        val elapsed = (System.currentTimeMillis() - (chatStartedAt[conversationId] ?: System.currentTimeMillis()))
            .coerceAtLeast(0)
        val stoppedUsage = (streaming.usage ?: MessageUsage()).copy(elapsedMs = elapsed)
        runningJobs[conversationId]?.job?.cancel()
        unregisterRunning(conversationId)
        activeAssistantId = null
        setToolStatus(conversationId, null)
        _state.update { state ->
            state.copy(
                messages = state.messages.map { message ->
                    if (message.isStreaming) {
                        message.copy(
                            isStreaming = false,
                            isStopped = true,
                            usage = stoppedUsage,
                        )
                    } else {
                        message
                    }
                },
            )
        }
        viewModelScope.launch {
            runCatching {
                conversationRepository.completeMessageWithAttachments(
                    conversationId = conversationId,
                    messageId = streaming.id,
                    attachments = streaming.attachments.map { it.toStoredInput() },
                    text = streaming.text,
                    status = StoredMessageStatus.STOPPED,
                    errorText = null,
                    usage = stoppedUsage.toStoredUsage(),
                )
            }
        }
    }

    fun onNewChat() {
        startNewConversation(ComposerMode.CHAT)
    }

    fun onNewGraphicsChat() {
        startNewConversation(ComposerMode.IMAGE)
    }

    private fun startNewConversation(
        mode: ComposerMode,
        persistTarget: Boolean = true,
    ) {
        persistActiveDraftNow()
        imageIntentJob?.cancel()
        imageIntentJob = null
        loadJob?.cancel()
        loadJob = null
        draftLoadJob?.cancel()
        draftLoadJob = null
        activeConversationId = null
        activeAssistantId = null
        val newDraftId = UUID.randomUUID().toString()
        activeDraftId = newDraftId
        initialRestoreHandled = true
        pendingRestoreConversationId = null
        pendingRestoreDraftId = null
        if (persistTarget) {
            updateLastTarget(null, newDraftId)
        }
        effortOverride = null
        lastActiveModelKey = null
        publishGenerationState()
        refreshGenerationService()
        _state.update {
            it.copy(
                messages = emptyList(),
                draft = "",
                selectedConversationId = null,
                activeDraftId = newDraftId,
                effort = settingsValue.defaultEffort,
                pendingAttachments = emptyList(),
                attachmentError = null,
                isPreparingAttachments = false,
                mode = mode,
                imageDraft = "",
                imageReferences = emptyList(),
                imageError = null,
                imageAspect = DEFAULT_IMAGE_ASPECT,
                imageResolution = DEFAULT_IMAGE_RESOLUTION,
                imageQuality = DEFAULT_IMAGE_QUALITY,
                imageIntentPreview = ImagePromptIntent.NEW,
                imageIntentOverride = null,
                imageIntentNeedsChoice = false,
                isAnalyzingImageIntent = false,
                modelNotice = null,
                effortNotice = null,
                toolStatus = null,
            )
        }
        webSearchTouched = false
        applyDefaultModelsForNewConversation(mode)
        deriveModelState()
        refreshImageIntentPreview()
    }

    private fun applyDefaultModelsForNewConversation(
        mode: ComposerMode,
        includeChat: Boolean = true,
    ) {
        if (includeChat && mode == ComposerMode.CHAT) {
            val selection = settingsValue.defaultChatModel
            if (
                settingsValue.defaultChatModelEnabled &&
                selection.isSet &&
                selection.providerId != ModelSelection.LEGACY_DEMO_PROVIDER_ID &&
                !isImageModel(selection.providerId, selection.modelId)
            ) {
                viewModelScope.launch { settingsRepository.setActiveModel(selection) }
            }
        }
        if (mode == ComposerMode.IMAGE) {
            val selection = settingsValue.defaultImageModel
            if (settingsValue.defaultImageModelEnabled && selection.isSet) {
                viewModelScope.launch { settingsRepository.setActiveImageModel(selection) }
            }
        }
    }

    fun onToggleWebSearch() {
        val current = _state.value
        if (!current.webSearchSupported) return
        val enabled = !current.webSearchEnabled
        webSearchTouched = true
        _state.update { it.copy(webSearchEnabled = enabled) }
        activeConversationId?.let { conversationId ->
            viewModelScope.launch {
                runCatching {
                    conversationRepository.updateConversationWebSearch(conversationId, enabled)
                }
            }
        }
    }

    fun onAppForeground() {
        activeConversationId?.let { container.responseNotifier.cancel(it) }
    }

    fun onSelectConversation(conversationId: String) {
        selectConversation(conversationId, restoringOnLaunch = false)
    }

    private fun selectConversation(conversationId: String, restoringOnLaunch: Boolean) {
        if (!restoringOnLaunch) {
            initialRestoreHandled = true
            pendingRestoreConversationId = null
            pendingRestoreDraftId = null
        }
        persistActiveDraftNow()
        imageIntentJob?.cancel()
        imageIntentJob = null
        loadJob?.cancel()
        container.responseNotifier.cancel(conversationId)
        activeConversationId = conversationId
        activeDraftId = null
        activeAssistantId = null
        if (!restoringOnLaunch) {
            updateLastTarget(conversationId, null)
        }
        val summary = _state.value.history.firstOrNull { it.id == conversationId }
        val selection = if (summary?.providerId != null && summary.modelId != null) {
            ModelSelection(
                providerId = summary.providerId,
                modelId = summary.modelId,
                accountId = summary.accountId,
            )
        } else {
            null
        }
        val imageConversation = isImageModel(selection?.providerId, selection?.modelId)
        if (selection != null && imageConversation) {
            viewModelScope.launch { settingsRepository.setActiveImageModel(selection) }
        } else if (
            selection != null &&
            selection.providerId != ModelSelection.LEGACY_DEMO_PROVIDER_ID
        ) {
            viewModelScope.launch { settingsRepository.setActiveModel(selection) }
        }
        val runningKind = runningJobs[conversationId]?.kind
        webSearchTouched = false
        val webSearchEnabled = summary?.webSearchEnabled
            ?: settingsValue.defaultWebSearchEnabled
        _state.update {
            it.copy(
                selectedConversationId = conversationId,
                activeDraftId = null,
                webSearchEnabled = webSearchEnabled,
                toolStatus = toolStatusByConversation[conversationId],
                messages = emptyList(),
                draft = "",
                isGenerating = runningKind == RunningKind.CHAT,
                isGeneratingImage = runningKind == RunningKind.IMAGE,
                mode = when {
                    imageConversation -> ComposerMode.IMAGE
                    selection != null -> ComposerMode.CHAT
                    else -> it.mode
                },
                pendingAttachments = emptyList(),
                attachmentError = null,
                isPreparingAttachments = false,
                imageDraft = "",
                imageReferences = emptyList(),
                imageError = null,
                imageAspect = summary?.imageAspect ?: DEFAULT_IMAGE_ASPECT,
                imageResolution = summary?.imageResolution ?: DEFAULT_IMAGE_RESOLUTION,
                imageQuality = summary?.imageQuality ?: DEFAULT_IMAGE_QUALITY,
                imageIntentPreview = ImagePromptIntent.NEW,
                imageIntentOverride = null,
                imageIntentNeedsChoice = false,
                isAnalyzingImageIntent = false,
                modelNotice = null,
            ).withImageCost()
        }
        loadConversationDrafts(conversationId)
        refreshImageIntentPreview()
        loadJob = viewModelScope.launch {
            val stored = runCatching {
                conversationRepository.messages(conversationId)
            }.getOrDefault(emptyList())
            if (stored.any { message ->
                    message.attachments.any { it.kind == AttachmentKind.IMAGE }
                }
            ) {
                val summaryHasImageTurns = _state.value.history
                    .firstOrNull { it.id == conversationId }
                    ?.hasImageTurns == true
                if (!summaryHasImageTurns) {
                    runCatching { conversationRepository.markImageTurn(conversationId) }
                }
            }
            _state.update { state ->
                if (state.selectedConversationId != conversationId) {
                    state
                } else {
                    state.copy(messages = stored.map { it.toUiMessage() })
                }
            }
            refreshImageIntentPreview()
        }
    }

    fun onSelectDraft(draftId: String) {
        selectDraft(draftId, restoringOnLaunch = false)
    }

    private fun selectDraft(draftId: String, restoringOnLaunch: Boolean) {
        if (!restoringOnLaunch) {
            initialRestoreHandled = true
            pendingRestoreConversationId = null
            pendingRestoreDraftId = null
        }
        persistActiveDraftNow()
        viewModelScope.launch {
            val record = runCatching { draftRepository.getDraft(draftId) }.getOrNull()
            if (record != null) {
                selectDraftRecord(record, restoringOnLaunch)
            }
        }
    }

    private fun selectDraftRecord(record: DraftRecord, restoringOnLaunch: Boolean) {
        imageIntentJob?.cancel()
        imageIntentJob = null
        loadJob?.cancel()
        loadJob = null
        draftLoadJob?.cancel()
        draftLoadJob = null
        activeConversationId = null
        activeDraftId = record.id
        activeAssistantId = null
        if (!restoringOnLaunch) {
            updateLastTarget(null, record.id)
        }
        val mode = ComposerMode.fromStorage(record.mode)
        webSearchTouched = false
        _state.update {
            it.copy(
                selectedConversationId = null,
                activeDraftId = record.id,
                messages = emptyList(),
                draft = record.chatText,
                webSearchEnabled = settingsValue.defaultWebSearchEnabled,
                toolStatus = null,
                isGenerating = false,
                isGeneratingImage = false,
                mode = mode,
                pendingAttachments = emptyList(),
                attachmentError = null,
                isPreparingAttachments = false,
                imageDraft = record.imageText,
                imageReferences = emptyList(),
                imageError = null,
                imageAspect = DEFAULT_IMAGE_ASPECT,
                imageResolution = DEFAULT_IMAGE_RESOLUTION,
                imageQuality = DEFAULT_IMAGE_QUALITY,
                imageIntentPreview = ImagePromptIntent.NEW,
                imageIntentOverride = null,
                imageIntentNeedsChoice = false,
                isAnalyzingImageIntent = false,
                modelNotice = null,
                effortNotice = null,
            ).withImageCost()
        }
        deriveModelState()
        refreshImageIntentPreview()
    }

    fun onDeleteDraft(draftId: String) {
        if (activeDraftId == draftId) {
            activeDraftId = null
            startNewConversation(_state.value.mode)
        }
        viewModelScope.launch {
            runCatching { draftRepository.deleteDraft(draftId) }
        }
    }

    fun onDeleteConversationDraft(conversationId: String) {
        draftLoadJob?.cancel()
        draftLoadJob = null
        viewModelScope.launch {
            runCatching {
                draftRepository.saveChatDraft(conversationId, "")
                draftRepository.saveImageDraft(conversationId, "")
            }
        }
        if (activeConversationId == conversationId) {
            _state.update { it.copy(draft = "", imageDraft = "") }
            refreshImageIntentPreview()
        }
    }

    fun onSetPinnedConversation(conversationId: String, pinned: Boolean) {
        viewModelScope.launch {
            runCatching { conversationRepository.setPinned(conversationId, pinned) }
        }
    }

    fun onHistorySearchQueryChange(query: String) {
        _state.update { it.copy(historySearchQuery = query) }
        if (query.isBlank()) {
            historySearchJob?.cancel()
            historySearchJob = null
            _state.update { it.copy(historySearchResults = emptyList()) }
        } else {
            scheduleHistorySearch(query, immediate = false)
        }
    }

    private fun scheduleHistorySearch(query: String, immediate: Boolean) {
        historySearchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        historySearchJob = viewModelScope.launch {
            if (!immediate) delay(140)
            val results = runCatching {
                conversationRepository.searchConversations(trimmed)
            }.getOrDefault(emptyList())
            if (_state.value.historySearchQuery == query) {
                _state.update { state ->
                    state.copy(
                        historySearchResults = results.map { it.withConversationKind() },
                    )
                }
            }
        }
    }

    fun onExportConversation(conversationId: String, format: ConversationExportFormat) {
        viewModelScope.launch {
            val summary = runCatching {
                conversationRepository.conversationSummary(conversationId)
            }.getOrNull() ?: return@launch
            val messages = runCatching {
                conversationRepository.messages(conversationId)
            }.getOrDefault(emptyList())
            val export = ConversationExporter.build(summary, messages, format)
            _state.update { it.copy(pendingExport = export) }
        }
    }

    fun onExportConsumed() {
        _state.update { it.copy(pendingExport = null) }
    }

    fun onSaveToWorkspace(name: String, content: String) {
        viewModelScope.launch {
            val saved = runCatching {
                workspaceRepository.save(name, content)
            }.getOrNull() != null
            _state.update {
                it.copy(
                    workspaceNotice = app.getString(
                        if (saved) R.string.file_card_saved_workspace else R.string.workspace_save_failed,
                    ),
                )
            }
        }
    }

    fun onWorkspaceNoticeConsumed() {
        _state.update { it.copy(workspaceNotice = null) }
    }

    fun isWorkspaceDocument(name: String): Boolean =
        workspaceRepository.fileFor(name)?.isFile == true

    fun onToggleWorkspaceFavorite(name: String) {
        val safeName = workspaceRepository.sanitizeFileName(name)
        viewModelScope.launch {
            runCatching { settingsRepository.toggleWorkspaceFavorite(safeName) }
        }
    }

    fun onEditorFontSizeChange(size: Float) {
        val clamped = size.coerceIn(12f, 24f)
        _state.update { it.copy(editorFontSize = clamped) }
        viewModelScope.launch {
            runCatching { settingsRepository.setEditorFontSize(clamped) }
        }
    }

    fun onEditorToolbarLayoutChange(layout: EditorToolbarLayout) {
        _state.update { it.copy(editorToolbarLayout = layout) }
        viewModelScope.launch {
            runCatching { settingsRepository.setEditorToolbarLayout(layout) }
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
        runningJobs[conversationId]?.job?.cancel()
        if (runningJobs.containsKey(conversationId)) {
            unregisterRunning(conversationId)
        }
        val removedConfirmations = pendingImageConfirmations.filter {
            it.conversationId == conversationId
        }
        pendingImageConfirmations.removeAll { it.conversationId == conversationId }
        removedConfirmations.forEach { it.deferred.complete(false) }
        publishPendingImageConfirmation()
        toolStatusByConversation.remove(conversationId)
        if (activeConversationId == conversationId) {
            val mode = _state.value.mode
            activeConversationId = null
            activeAssistantId = null
            activeDraftId = null
            startNewConversation(mode, persistTarget = true)
        }
        viewModelScope.launch {
            runCatching {
                conversationRepository.deleteConversation(conversationId)
                draftRepository.saveChatDraft(conversationId, "")
                draftRepository.saveImageDraft(conversationId, "")
            }
        }
    }

    fun onEffortChange(level: EffortLevel) {
        if (!_state.value.effortSupported) return
        effortOverride = level
        _state.update { it.copy(effort = level, effortNotice = null) }
    }

    private fun resetActiveChat() {
        imageIntentJob?.cancel()
        imageIntentJob = null
        runningJobs.values.forEach { it.job.cancel() }
        runningJobs.clear()
        toolStatusByConversation.clear()
        pendingImageConfirmations.clear()
        loadJob?.cancel()
        loadJob = null
        draftLoadJob?.cancel()
        draftLoadJob = null
        activeConversationId = null
        activeAssistantId = null
        val newDraftId = UUID.randomUUID().toString()
        activeDraftId = newDraftId
        initialRestoreHandled = true
        pendingRestoreConversationId = null
        pendingRestoreDraftId = null
        updateLastTarget(null, null)
        webSearchTouched = false
        publishGenerationState()
        refreshGenerationService()
        _state.update {
            it.copy(
                messages = emptyList(),
                webSearchEnabled = settingsValue.defaultWebSearchEnabled,
                selectedConversationId = null,
                activeDraftId = newDraftId,
                draft = "",
                pendingAttachments = emptyList(),
                attachmentError = null,
                isPreparingAttachments = false,
                imageDraft = "",
                imageReferences = emptyList(),
                imageError = null,
                imageAspect = DEFAULT_IMAGE_ASPECT,
                imageResolution = DEFAULT_IMAGE_RESOLUTION,
                imageQuality = DEFAULT_IMAGE_QUALITY,
                imageIntentPreview = ImagePromptIntent.NEW,
                imageIntentOverride = null,
                imageIntentNeedsChoice = false,
                isAnalyzingImageIntent = false,
                toolStatus = null,
                pendingImageToolConfirmation = null,
            ).withImageCost()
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
        if (activeDraftId != null) persistActiveDraftNow()
        viewModelScope.launch {
            if (choice.imageModel != null) {
                settingsRepository.setActiveImageModel(selection)
            } else {
                settingsRepository.setActiveModel(selection)
            }
        }
    }

    fun onImageDraftChange(value: String) {
        draftLoadJob?.cancel()
        draftLoadJob = null
        _state.update {
            it.copy(
                imageDraft = value,
                imageError = null,
                imageIntentNeedsChoice = false,
            )
        }
        val snapshot = _state.value
        val conversationId = activeConversationId
        val draftId = activeDraftId
        if (conversationId == null && draftId != null) {
            rememberDraftTarget(draftId)
        }
        viewModelScope.launch {
            runCatching {
                if (conversationId != null) {
                    draftRepository.saveImageDraft(conversationId, value)
                } else if (draftId != null) {
                    draftRepository.saveDraft(
                        DraftRecord(
                            id = draftId,
                            chatText = snapshot.draft,
                            imageText = value,
                            mode = snapshot.mode.storageKey,
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                }
            }
        }
        refreshImageIntentPreview()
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
        persistActiveConversationImageSettings()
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
        persistActiveConversationImageSettings()
    }

    fun onImageQualityChange(value: String) {
        _state.update { it.copy(imageQuality = value).withImageCost() }
        persistActiveConversationImageSettings()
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
            refreshImageIntentPreview()
        }
    }

    fun onRemoveImageReference(id: String) {
        _state.update {
            it.copy(
                imageReferences = it.imageReferences.filterNot { attachment ->
                    attachment.id == id
                },
                imageIntentNeedsChoice = false,
            )
        }
        refreshImageIntentPreview()
    }

    fun onUseImageAsReference(attachment: UiAttachment) {
        if (attachment.kind != AttachmentKind.IMAGE || attachment.imageBytes == null) return
        _state.update {
            it.copy(
                mode = ComposerMode.IMAGE,
                imageReferences = listOf(attachment),
                imageError = null,
                imageIntentOverride = null,
                imageIntentNeedsChoice = false,
                isAnalyzingImageIntent = false,
            ).withImageCost()
        }
        refreshImageIntentPreview()
    }

    fun onChooseEditImageIntent() {
        chooseImageIntent(ImageIntentOverride.EDIT_LAST)
    }

    fun onChooseNewImageIntent() {
        chooseImageIntent(ImageIntentOverride.NEW)
    }

    private fun chooseImageIntent(override: ImageIntentOverride) {
        val current = _state.value
        if (current.isGeneratingImage || current.isAnalyzingImageIntent) return
        if (current.imageDraft.isBlank()) return
        _state.update {
            it.copy(
                imageIntentOverride = override,
                imageIntentNeedsChoice = false,
                imageError = null,
                imageIntentPreview = if (override == ImageIntentOverride.EDIT_LAST) {
                    ImagePromptIntent.EDIT
                } else {
                    ImagePromptIntent.NEW
                },
            )
        }
    }

    fun onGenerateImage() {
        val current = _state.value
        if (current.isGeneratingImage || current.isGenerating || current.isAnalyzingImageIntent) return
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
        val adapter = imageAdapters.firstOrNull { it.providerId == choice.providerId } ?: run {
            _state.update { it.copy(imageError = app.getString(R.string.image_model_required)) }
            return
        }
        val explicitReferences = current.imageReferences
        if (explicitReferences.isNotEmpty()) {
            launchImageGeneration(prompt, explicitReferences, choice, imageModel, adapter)
            return
        }
        val lastImage = lastConversationImage(current.messages)
        if (lastImage == null) {
            launchImageGeneration(prompt, emptyList(), choice, imageModel, adapter)
            return
        }
        when (current.imageIntentOverride) {
            ImageIntentOverride.EDIT_LAST -> {
                launchImageGeneration(prompt, listOf(lastImage), choice, imageModel, adapter)
                return
            }

            ImageIntentOverride.NEW -> {
                launchImageGeneration(prompt, emptyList(), choice, imageModel, adapter)
                return
            }

            null -> Unit
        }
        if (settingsValue.imageIntentLlmRouterEnabled) {
            startLlmImageIntentRouting(prompt, choice, imageModel, adapter)
            return
        }
        when (ImagePromptIntentClassifier.classify(prompt)) {
            ImagePromptIntent.EDIT ->
                launchImageGeneration(prompt, listOf(lastImage), choice, imageModel, adapter)
            ImagePromptIntent.NEW ->
                launchImageGeneration(prompt, emptyList(), choice, imageModel, adapter)
            ImagePromptIntent.AMBIGUOUS -> requireImageIntentChoice()
        }
    }

    private fun requireImageIntentChoice() {
        _state.update {
            it.copy(
                imageIntentPreview = ImagePromptIntent.AMBIGUOUS,
                imageIntentNeedsChoice = true,
                imageError = app.getString(R.string.image_intent_choice_required),
                imageIntentOverride = null,
            )
        }
    }

    private fun startLlmImageIntentRouting(
        prompt: String,
        choice: ModelChoice,
        imageModel: ImageModelInfo,
        adapter: ImageGenerationAdapter,
    ) {
        val current = _state.value
        val images = ConversationImageReferences.collect(current.messages)
        val recentUserMessages = current.messages
            .filter { it.role == ChatRole.USER && it.text.isNotBlank() }
            .map { it.text.trim().take(160) }
            .takeLast(4)
        _state.update {
            it.copy(
                isAnalyzingImageIntent = true,
                imageIntentNeedsChoice = false,
                imageError = null,
            )
        }
        imageIntentJob?.cancel()
        imageIntentJob = viewModelScope.launch {
            var decision: ImageIntentRouter.Decision? = null
            try {
                decision = routeImageIntentWithLlm(prompt, images, recentUserMessages)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                decision = null
            }
            currentCoroutineContext().ensureActive()
            imageIntentJob = null
            val lastImage = lastConversationImage(_state.value.messages)
            if (decision != null) {
                if (decision.edit) {
                    val selected = decision.referenceIndex
                        ?.let { index -> images.firstOrNull { it.index == index }?.attachment }
                        ?: lastImage
                    if (selected != null) {
                        _state.update {
                            it.copy(
                                isAnalyzingImageIntent = false,
                                imageIntentOverride = null,
                                imageIntentNeedsChoice = false,
                                imageError = null,
                            )
                        }
                        launchImageGeneration(prompt, listOf(selected), choice, imageModel, adapter)
                        return@launch
                    }
                } else {
                    _state.update {
                        it.copy(
                            isAnalyzingImageIntent = false,
                            imageIntentOverride = null,
                            imageIntentNeedsChoice = false,
                            imageError = null,
                        )
                    }
                    launchImageGeneration(prompt, emptyList(), choice, imageModel, adapter)
                    return@launch
                }
            }
            _state.update { it.copy(isAnalyzingImageIntent = false) }
            if (lastImage == null) {
                launchImageGeneration(prompt, emptyList(), choice, imageModel, adapter)
                return@launch
            }
            when (ImagePromptIntentClassifier.classify(prompt)) {
                ImagePromptIntent.EDIT ->
                    launchImageGeneration(prompt, listOf(lastImage), choice, imageModel, adapter)
                ImagePromptIntent.NEW ->
                    launchImageGeneration(prompt, emptyList(), choice, imageModel, adapter)
                ImagePromptIntent.AMBIGUOUS -> requireImageIntentChoice()
            }
        }
    }

    private suspend fun routeImageIntentWithLlm(
        prompt: String,
        images: List<IndexedConversationImage>,
        recentUserMessages: List<String>,
    ): ImageIntentRouter.Decision? {
        if (!settingsValue.imageIntentLlmRouterEnabled) return null
        val router = resolveImageRouterModel() ?: return null
        val selection = router.first
        val model = router.second
        if (model.support(Capability.TOOLS) == Support.UNSUPPORTED) return null
        val preferredEffort = settingsValue.defaultEffort
        val effort = if (model.support(Capability.REASONING) == Support.UNSUPPORTED) {
            preferredEffort
        } else if (model.supportsEffort(preferredEffort)) {
            preferredEffort
        } else {
            model.supportedEfforts?.firstOrNull() ?: preferredEffort
        }
        var toolCall: ChatStreamEvent.ToolCall? = null
        var failed = false
        chatService.stream(
            selection = selection,
            model = model,
            messages = ImageIntentRouter.messages(prompt, images, recentUserMessages),
            effort = effort,
            webSearch = false,
            tools = listOf(ImageIntentRouter.tool),
        ).catch { error ->
            if (error is CancellationException) throw error
            failed = true
        }.collect { event ->
            when (event) {
                is ChatStreamEvent.ToolCall -> if (
                    toolCall == null &&
                    event.name == ImageIntentRouter.TOOL_NAME
                ) {
                    toolCall = event
                }

                is ChatStreamEvent.Failed -> failed = true
                else -> Unit
            }
        }
        if (failed) return null
        return toolCall?.let { ImageIntentRouter.parse(it.arguments) }
    }

    private fun resolveImageRouterModel(): Pair<ModelSelection, ModelInfo>? {
        val overrideSelection = settingsValue.imageRouterModel
        if (
            settingsValue.imageRouterModelEnabled &&
            overrideSelection.isSet &&
            overrideSelection.providerId != ModelSelection.LEGACY_DEMO_PROVIDER_ID &&
            !isImageModel(overrideSelection.providerId, overrideSelection.modelId)
        ) {
            val providerId = overrideSelection.providerId ?: return null
            val modelId = overrideSelection.modelId ?: return null
            val model = cachedModels.firstOrNull {
                it.providerId == providerId && it.modelId == modelId
            } ?: ModelInfo(
                providerId = providerId,
                modelId = modelId,
                displayName = modelId,
            )
            return overrideSelection to model
        }
        val selection = normalizedSelection()
        if (!selection.isSet) return null
        val model = activeModel() ?: return null
        return selection to model
    }

    private fun launchImageGeneration(
        prompt: String,
        references: List<UiAttachment>,
        choice: ModelChoice,
        imageModel: ImageModelInfo,
        adapter: ImageGenerationAdapter,
    ) {
        val current = _state.value
        if (current.isGeneratingImage || current.isGenerating) return
        if (references.isNotEmpty() && !imageModel.supportsReferenceImages) {
            _state.update {
                it.copy(
                    imageError = app.getString(R.string.image_reference_unsupported),
                    isAnalyzingImageIntent = false,
                    imageIntentOverride = null,
                    imageIntentNeedsChoice = false,
                )
            }
            return
        }
        if (references.size < imageModel.minReferenceImages) {
            _state.update {
                it.copy(
                    imageError = app.getString(
                        R.string.image_reference_required,
                        imageModel.minReferenceImages,
                    ),
                    isAnalyzingImageIntent = false,
                    imageIntentOverride = null,
                    imageIntentNeedsChoice = false,
                )
            }
            return
        }
        val conversationId = activeConversationId
            ?: activeDraftId
            ?: UUID.randomUUID().toString()
        val userMessageId = UUID.randomUUID().toString()
        val assistantId = UUID.randomUUID().toString()
        val title = prompt.take(60).trim().ifBlank { app.getString(R.string.new_chat) }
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

        val previousConversationId = activeConversationId
        val previousDraftId = activeDraftId
        activeConversationId = conversationId
        activeDraftId = null
        updateLastTarget(conversationId, null)
        viewModelScope.launch {
            runCatching {
                if (previousConversationId != null) {
                    draftRepository.saveImageDraft(previousConversationId, "")
                }
                if (previousDraftId != null) {
                    draftRepository.deleteDraft(previousDraftId)
                }
                draftRepository.saveImageDraft(conversationId, "")
            }
        }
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
                activeDraftId = null,
                imageDraft = "",
                imageReferences = emptyList(),
                imageError = null,
                isGeneratingImage = true,
                attachmentError = null,
                imageIntentPreview = ImagePromptIntent.NEW,
                imageIntentOverride = null,
                imageIntentNeedsChoice = false,
                isAnalyzingImageIntent = false,
            )
        }

        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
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
                    conversationRepository.updateConversationImageSettings(
                        conversationId = conversationId,
                        aspect = current.imageAspect,
                        resolution = current.imageResolution,
                        quality = current.imageQuality,
                    )
                    conversationRepository.markImageTurn(conversationId)
                    conversationRepository.appendMessage(
                        conversationId = conversationId,
                        messageId = userMessageId,
                        role = StoredMessageRole.USER,
                        text = prompt,
                        status = StoredMessageStatus.COMPLETE,
                        attachments = references.map { it.toStoredInput() },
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
                currentCoroutineContext().ensureActive()
                when (result) {
                    is ProviderResult.Success -> {
                        val generated = result.value.images
                        val sourceLabel = "${imageModel.displayName} · " +
                            providerDisplayName(choice.providerId)
                        val attachments = generated.mapIndexed { index, image ->
                            image.toUiAttachment(index, sourceLabel)
                        }
                        currentCoroutineContext().ensureActive()
                        updateMessageUi(conversationId, assistantId) { message ->
                            message.copy(
                                attachments = attachments,
                                isStreaming = false,
                            )
                        }
                        runCatching {
                            conversationRepository.completeMessageWithAttachments(
                                conversationId = conversationId,
                                messageId = assistantId,
                                attachments = attachments.map { it.toStoredInput() },
                            )
                        }
                        unregisterRunning(conversationId)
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
            } finally {
                unregisterRunning(conversationId)
            }
        }
        registerRunning(conversationId, RunningKind.IMAGE, job)
        job.start()
    }

    private fun lastConversationImage(messages: List<UiMessage>): UiAttachment? =
        ConversationImageReferences.collect(messages).lastOrNull()?.attachment

    private fun refreshImageIntentPreview() {
        val current = _state.value
        val hasImage = lastConversationImage(current.messages) != null
        val preview = when {
            current.isAnalyzingImageIntent -> current.imageIntentPreview
            current.imageReferences.isNotEmpty() -> ImagePromptIntent.EDIT
            !hasImage -> ImagePromptIntent.NEW
            current.imageIntentOverride == ImageIntentOverride.EDIT_LAST -> ImagePromptIntent.EDIT
            current.imageIntentOverride == ImageIntentOverride.NEW -> ImagePromptIntent.NEW
            else -> ImagePromptIntentClassifier.classify(current.imageDraft)
        }
        _state.update {
            it.copy(
                imageIntentPreview = preview,
                imageIntentLlmEnabled = settingsValue.imageIntentLlmRouterEnabled,
            )
        }
    }

    private fun persistActiveConversationImageSettings() {
        val conversationId = activeConversationId ?: return
        val state = _state.value
        viewModelScope.launch {
            runCatching {
                conversationRepository.updateConversationImageSettings(
                    conversationId = conversationId,
                    aspect = state.imageAspect,
                    resolution = state.imageResolution,
                    quality = state.imageQuality,
                )
            }
        }
    }

    fun onStopImage() {
        val current = _state.value
        if (current.isAnalyzingImageIntent) {
            imageIntentJob?.cancel()
            imageIntentJob = null
            _state.update {
                it.copy(
                    isAnalyzingImageIntent = false,
                    imageIntentNeedsChoice = false,
                )
            }
            return
        }
        val conversationId = activeConversationId ?: return
        if (runningJobs[conversationId]?.kind != RunningKind.IMAGE) return
        val streaming = _state.value.messages.lastOrNull { it.isStreaming }
        runningJobs[conversationId]?.job?.cancel()
        unregisterRunning(conversationId)
        _state.update { state ->
            state.copy(
                messages = state.messages.map { message ->
                    if (message.isStreaming) message.copy(isStreaming = false, isStopped = true)
                    else message
                },
            )
        }
        if (streaming != null) {
            viewModelScope.launch {
                runCatching {
                    conversationRepository.updateMessage(
                        conversationId = conversationId,
                        messageId = streaming.id,
                        text = "",
                        status = StoredMessageStatus.STOPPED,
                        errorText = null,
                    )
                }
            }
        }
    }

    private suspend fun finishImageFailure(
        conversationId: String,
        assistantId: String,
        failureText: String,
    ) {
        updateMessageUi(conversationId, assistantId) { message ->
            message.copy(
                isStreaming = false,
                isStopped = false,
                errorText = failureText,
                canRetry = false,
            )
        }
        runCatching {
            conversationRepository.updateMessage(
                conversationId = conversationId,
                messageId = assistantId,
                text = "",
                status = StoredMessageStatus.ERROR,
                errorText = failureText,
            )
        }
        unregisterRunning(conversationId)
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

    private fun GeneratedImage.toUiAttachment(
        index: Int,
        sourceLabel: String? = null,
    ): UiAttachment {
        val extension = when {
            mimeType.contains("jpeg") -> "jpg"
            mimeType.contains("webp") -> "webp"
            else -> "png"
        }
        val timestamp = SimpleDateFormat("ddMMyyHHmmssSSS", Locale.US)
            .format(Date(System.currentTimeMillis()))
        val suffix = if (index == 0) "" else "_${index + 1}"
        return UiAttachment(
            id = UUID.randomUUID().toString(),
            kind = AttachmentKind.IMAGE,
            displayName = "promptly_image_$timestamp$suffix.$extension",
            mimeType = mimeType,
            sizeBytes = bytes.size.toLong(),
            imageBytes = bytes,
            sourceLabel = sourceLabel,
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
        attachments: List<UiAttachment> = emptyList(),
        usage: MessageUsage = MessageUsage(),
    ) {
        val notificationText = text.ifBlank {
            if (attachments.isNotEmpty()) app.getString(R.string.image_ready) else ""
        }
        if (notificationText.isNotBlank() && !appVisibility.isInForeground) {
            val title = _state.value.history
                .firstOrNull { it.id == conversationId }
                ?.title
                ?: app.getString(R.string.new_chat)
            container.responseNotifier.notifyReady(
                conversationId = conversationId,
                conversationTitle = title,
                responseText = notificationText,
                enabled = settingsValue.responseNotificationsEnabled,
                mode = settingsValue.notificationContentMode,
            )
        }
        runCatching {
            conversationRepository.completeMessageWithAttachments(
                conversationId = conversationId,
                messageId = assistantId,
                attachments = attachments.map { it.toStoredInput() },
                text = text,
                status = StoredMessageStatus.COMPLETE,
                errorText = null,
                usage = usage.toStoredUsage(),
            )
        }
        if (activeConversationId == conversationId) {
            activeAssistantId = null
        }
        setToolStatus(conversationId, null)
        updateMessageUi(conversationId, assistantId) { message ->
            message.copy(
                text = text,
                attachments = if (attachments.isNotEmpty()) attachments else message.attachments,
                isStreaming = false,
                errorText = null,
                canRetry = false,
                usage = usage,
            )
        }
        unregisterRunning(conversationId)
    }

    private suspend fun finishWithFailure(
        conversationId: String,
        assistantId: String,
        text: String,
        failureText: String,
        retryable: Boolean = false,
        attachments: List<UiAttachment> = emptyList(),
        usage: MessageUsage = MessageUsage(),
    ) {
        runCatching {
            conversationRepository.completeMessageWithAttachments(
                conversationId = conversationId,
                messageId = assistantId,
                attachments = attachments.map { it.toStoredInput() },
                text = text,
                status = StoredMessageStatus.ERROR,
                errorText = failureText,
                usage = usage.toStoredUsage(),
            )
        }
        if (activeConversationId == conversationId) {
            activeAssistantId = null
        }
        setToolStatus(conversationId, null)
        updateMessageUi(conversationId, assistantId) { message ->
            message.copy(
                text = text,
                attachments = if (attachments.isNotEmpty()) attachments else message.attachments,
                isStreaming = false,
                isStopped = false,
                errorText = failureText,
                canRetry = retryable,
                usage = usage,
            )
        }
        unregisterRunning(conversationId)
    }

    private fun updateAssistantUi(
        conversationId: String,
        assistantId: String,
        text: String,
        streaming: Boolean,
    ) {
        updateMessageUi(conversationId, assistantId) { message ->
            message.copy(text = text, isStreaming = streaming)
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
        sourceLabel = sourceLabel,
    )

    private fun StoredMessage.toUiMessage(): UiMessage = UiMessage(
        id = id,
        role = if (role == StoredMessageRole.USER) ChatRole.USER else ChatRole.ASSISTANT,
        text = if (role == StoredMessageRole.ASSISTANT) {
            ChatHistoryMapper.sanitizeAssistantText(text)
        } else {
            text
        },
        attachments = attachments.map { attachment ->
            UiAttachment(
                id = attachment.id,
                kind = attachment.kind,
                displayName = attachment.displayName,
                mimeType = attachment.mimeType,
                sizeBytes = attachment.sizeBytes,
                imageBytes = attachment.imageBytes,
                text = attachment.text,
                sourceLabel = attachment.sourceLabel,
            )
        },
        isStreaming = status == StoredMessageStatus.STREAMING,
        isStopped = status == StoredMessageStatus.STOPPED,
        errorText = errorText,
        usage = if (usage.hasAnyData) {
            MessageUsage(
                inputTokens = usage.inputTokens,
                outputTokens = usage.outputTokens,
                elapsedMs = usage.elapsedMs,
                costUsd = usage.costUsd,
            )
        } else {
            null
        },
    )

    private fun MessageUsage.toStoredUsage(): StoredMessageUsage = StoredMessageUsage(
        inputTokens = inputTokens,
        outputTokens = outputTokens,
        elapsedMs = elapsedMs,
        costUsd = costUsd,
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

    private suspend fun buildDomainMessages(
        messages: List<UiMessage>,
        model: ModelInfo,
    ): List<ChatMessage> {
        val supportsVision = model.support(Capability.VISION) == Support.SUPPORTED
        return withContext(Dispatchers.Default) {
            ChatHistoryMapper.map(
                messages = messages,
                supportsVision = supportsVision,
                imagePart = ::historyImagePart,
            )
        }
    }

    private fun historyImagePart(
        attachment: UiAttachment,
        bytes: ByteArray,
    ): ContentPart.Image {
        val key = "${attachment.id}:${attachment.mimeType}:${bytes.size}"
        historyImageCache[key]?.let { return it }
        val normalized = ImageInputNormalizer.normalize(bytes, attachment.mimeType)
        val part = ContentPart.Image(
            bytes = normalized.bytes,
            mimeType = normalized.mimeType,
            displayName = attachment.displayName,
        )
        return historyImageCache.putIfAbsent(key, part) ?: part
    }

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

    private fun ConversationSummary.withConversationKind(): ConversationSummary {
        val kind = when {
            hasChatTurns && hasImageTurns -> ConversationKind.MIXED
            hasImageTurns -> ConversationKind.IMAGE
            hasChatTurns -> ConversationKind.CHAT
            isImageModel(providerId, modelId) -> ConversationKind.IMAGE
            else -> ConversationKind.CHAT
        }
        return copy(kind = kind)
    }

    private fun registerRunning(
        conversationId: String,
        kind: RunningKind,
        job: Job,
    ) {
        runningJobs[conversationId] = RunningGeneration(kind = kind, job = job)
        publishGenerationState()
        refreshGenerationService()
    }

    private fun unregisterRunning(conversationId: String) {
        runningJobs.remove(conversationId)
        chatStartedAt.remove(conversationId)
        publishGenerationState()
        refreshGenerationService()
    }

    private fun publishGenerationState() {
        val activeKind = activeConversationId?.let { runningJobs[it]?.kind }
        _state.update {
            it.copy(
                generatingConversationIds = runningJobs.keys.toSet(),
                isGenerating = activeKind == RunningKind.CHAT,
                isGeneratingImage = activeKind == RunningKind.IMAGE,
            )
        }
    }

    private fun refreshGenerationService() {
        val runningKinds = runningJobs.values.map { it.kind }
        when {
            runningKinds.isEmpty() -> GenerationService.stop(app)
            RunningKind.IMAGE in runningKinds -> GenerationService.startImage(app)
            else -> GenerationService.start(app)
        }
    }

    private fun updateMessageUi(
        conversationId: String,
        messageId: String,
        update: (UiMessage) -> UiMessage,
    ) {
        if (activeConversationId != conversationId) return
        _state.update { state ->
            state.copy(
                messages = state.messages.map { message ->
                    if (message.id == messageId) update(message) else message
                },
            )
        }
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

    private fun imageModelsFor(adapter: ImageGenerationAdapter): List<ImageModelInfo> =
        mergeImageModels(
            curated = adapter.imageModels(),
            discovered = discoveredImageModels[adapter.providerId].orEmpty(),
        )

    private fun isImageModel(providerId: String?, modelId: String?): Boolean {
        if (providerId == null || modelId == null) return false
        return imageAdapters.any { adapter ->
            adapter.providerId == providerId &&
                imageModelsFor(adapter).any { it.modelId == modelId }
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
        val defaultChatSelection = settingsValue.defaultChatModel
        val hasDefaultChatModel = settingsValue.defaultChatModelEnabled &&
            defaultChatSelection.isSet &&
            defaultChatSelection.providerId != ModelSelection.LEGACY_DEMO_PROVIDER_ID &&
            !isImageModel(defaultChatSelection.providerId, defaultChatSelection.modelId)
        val defaultImageSelection = settingsValue.defaultImageModel
        val hasDefaultImageModel = settingsValue.defaultImageModelEnabled &&
            defaultImageSelection.isSet &&
            isImageModel(defaultImageSelection.providerId, defaultImageSelection.modelId)
        val imageCost = imageModel?.estimateCost(
            quality = quality.takeIf { it in imageModel.qualities },
            resolution = resolution.takeIf { it in imageModel.resolutions },
            count = 1,
        )
        val imageSettingsChanged = normalizedAspect != current.imageAspect ||
            resolution != current.imageResolution ||
            quality != current.imageQuality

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
                visionUnsupported = model != null &&
                    model.support(Capability.VISION) != Support.SUPPORTED,
                webSearchSupported = model != null &&
                    registry.find(model.providerId)?.supportsWebSearch(model) == true,
                hasDefaultChatModel = hasDefaultChatModel,
                hasDefaultImageModel = hasDefaultImageModel,
                supportedEfforts = model?.supportedEfforts,
                effort = adjustedEffort ?: it.effort,
                effortNotice = notice ?: it.effortNotice,
            )
        }
        if (imageSettingsChanged) {
            persistActiveConversationImageSettings()
        }
    }

    private fun resolveConversationReference(
        token: String,
        references: List<IndexedConversationImage>,
    ): IndexedConversationImage? {
        val raw = token.trim()
        if (raw.isBlank() || references.isEmpty()) return null
        val normalized = normalizeReference(raw)
        ORDINAL_IMAGE_REFERENCES[normalized]?.let { ordinal ->
            return references.firstOrNull { it.index == ordinal }
        }
        if (normalized in LAST_IMAGE_REFERENCES) return references.lastOrNull()
        REFERENCE_INDEX_REGEX.matchEntire(raw)?.groupValues?.get(1)?.toIntOrNull()?.let { index ->
            references.firstOrNull { it.index == index }?.let { return it }
        }
        val exactName = references.filter {
            it.attachment.displayName.equals(raw, ignoreCase = true)
        }
        if (exactName.size == 1) return exactName.single()
        val exactSource = references.filter { reference ->
            reference.attachment.sourceLabel?.equals(raw, ignoreCase = true) == true ||
                reference.context?.equals(raw, ignoreCase = true) == true
        }
        if (exactSource.size == 1) return exactSource.single()
        val fuzzy = references.filter { reference ->
            val source = normalizeReference(reference.attachment.sourceLabel.orEmpty())
            val context = normalizeReference(reference.context.orEmpty())
            val name = normalizeReference(reference.attachment.displayName)
            source.contains(normalized) ||
                context.contains(normalized) ||
                name.contains(normalized)
        }
        return fuzzy.singleOrNull()
    }

    private fun normalizeReference(value: String): String {
        val lower = value.lowercase(Locale.ROOT).replace('ł', 'l')
        return Normalizer.normalize(lower, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .trim()
    }

    private fun providerDisplayName(providerId: String?): String {
        val id = providerId ?: return ""
        return registry.descriptor(id)?.displayName ?: id
    }

    private fun imageProviderPriority(providerId: String?): Int = when (providerId?.lowercase()) {
        "openai", "gemini" -> 0
        "openrouter" -> 1
        "opencode" -> 2
        else -> 3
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
            .flatMap { adapter -> imageModelsFor(adapter).map { adapter.providerId to it.modelId } }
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
                        imageModelsFor(adapter).forEach { imageModel ->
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
        runningJobs.values.forEach { it.job.cancel() }
        runningJobs.clear()
        GenerationService.stop(app)
        super.onCleared()
    }
}
