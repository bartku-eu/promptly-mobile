package bartku.promptly.mobile.feature.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import bartku.promptly.mobile.PromptlyApplication
import bartku.promptly.mobile.R
import bartku.promptly.mobile.core.domain.Account
import bartku.promptly.mobile.core.domain.AccountStatus
import bartku.promptly.mobile.core.domain.AuthMethod
import bartku.promptly.mobile.core.domain.ImageGenerationAdapter
import bartku.promptly.mobile.core.domain.ImageModelInfo
import bartku.promptly.mobile.core.domain.ModelInfo
import bartku.promptly.mobile.core.domain.mergeImageModels
import bartku.promptly.mobile.core.domain.ProviderCredentials
import bartku.promptly.mobile.core.domain.ProviderFailure
import bartku.promptly.mobile.core.domain.ProviderRegistry
import bartku.promptly.mobile.core.domain.ProviderResult
import bartku.promptly.mobile.data.account.AccountRepository
import bartku.promptly.mobile.data.model.ModelCatalogueRepository
import bartku.promptly.mobile.application.notification.ResponseNotifier
import bartku.promptly.mobile.data.settings.AppSettings
import bartku.promptly.mobile.data.settings.AiResponseStyle
import bartku.promptly.mobile.data.settings.EditorToolbarLayout
import bartku.promptly.mobile.data.settings.ModelSelection
import bartku.promptly.mobile.data.settings.NotificationContentMode
import bartku.promptly.mobile.data.settings.SettingsRepository
import bartku.promptly.mobile.ui.common.ProviderFailureFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProviderSettingsState(
    val accounts: List<AccountUi> = emptyList(),
    val providers: List<ProviderChoiceUi> = emptyList(),
    val models: List<ModelSummaryUi> = emptyList(),
    val activeModelLabel: String = "Demo model",
    val busy: Boolean = false,
    val feedback: String? = null,
    val feedbackIsError: Boolean = false,
    val modelRefreshNotice: String? = null,
    val modelRefreshNoticeIsError: Boolean = false,
    val modelsStale: Boolean = false,
    val defaultChatModelEnabled: Boolean = false,
    val defaultChatModel: ModelSelection = ModelSelection(),
    val defaultChatModelOptions: List<DefaultModelOptionUi> = emptyList(),
    val defaultImageModelEnabled: Boolean = false,
    val defaultImageModel: ModelSelection = ModelSelection(),
    val defaultImageModelOptions: List<DefaultModelOptionUi> = emptyList(),
    val chatImageModelEnabled: Boolean = false,
    val chatImageModel: ModelSelection = ModelSelection(),
    val chatImageModelOptions: List<DefaultModelOptionUi> = emptyList(),
    val chatImageToolsEnabled: Boolean = true,
    val showReasoning: Boolean = false,
    val editorToolbarLayout: EditorToolbarLayout = EditorToolbarLayout.SCROLL,
    val responseStyle: AiResponseStyle = AiResponseStyle.CLASSIC,
    val imageIntentLlmRouterEnabled: Boolean = false,
    val imageRouterModelEnabled: Boolean = false,
    val imageRouterModel: ModelSelection = ModelSelection(),
    val imageRouterModelOptions: List<DefaultModelOptionUi> = emptyList(),
    val notificationsEnabled: Boolean = false,
    val notificationContentMode: NotificationContentMode = NotificationContentMode.GENERIC,
    val notificationPermissionGranted: Boolean = true,
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application
    private val container = (application as PromptlyApplication).container
    private val accountRepository: AccountRepository = container.accountRepository
    private val modelCatalogue: ModelCatalogueRepository = container.modelCatalogueRepository
    private val settingsRepository: SettingsRepository = container.settingsRepository
    private val conversationRepository = container.conversationRepository
    private val registry: ProviderRegistry = container.providerRegistry
    private val failureFormatter = ProviderFailureFormatter(application)

    private val _state = MutableStateFlow(
        ProviderSettingsState(
            providers = buildProviders(),
            activeModelLabel = app.getString(R.string.no_model_selected),
            notificationPermissionGranted = ResponseNotifier.canPostNotifications(app),
        ),
    )
    val state: StateFlow<ProviderSettingsState> = _state.asStateFlow()

    private var accounts: List<Account> = emptyList()
    private var models: List<ModelInfo> = emptyList()
    private var discoveredImageModels: Map<String, List<ImageModelInfo>> = emptyMap()
    private var settings = AppSettings()

    init {
        viewModelScope.launch {
            accountRepository.observeAccounts().collect { observed ->
                accounts = observed
                publish()
            }
        }
        viewModelScope.launch {
            modelCatalogue.observeModels().collect { observed ->
                models = observed
                publish()
            }
        }
        viewModelScope.launch {
            modelCatalogue.observeImageModels().collect { observed ->
                discoveredImageModels = observed
                publish()
            }
        }
        viewModelScope.launch {
            settingsRepository.settings.collect { observed ->
                settings = observed
                publish()
            }
        }
    }

    fun addAccount(
        providerId: String,
        label: String,
        apiKey: String,
        onResult: (Boolean) -> Unit,
    ) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, feedback = null) }
        viewModelScope.launch {
            try {
                when (
                    val result = accountRepository.addAccount(
                        providerId = providerId,
                        label = label,
                        authMethod = AuthMethod.API_KEY,
                        credentials = ProviderCredentials.ApiKey(apiKey),
                    )
                ) {
                    is ProviderResult.Success -> {
                        modelCatalogue.refresh(result.value.providerId, result.value.id)
                        _state.update {
                            it.copy(
                                busy = false,
                                feedback = app.getString(R.string.account_connected),
                                feedbackIsError = false,
                            )
                        }
                        onResult(true)
                    }
                    is ProviderResult.Failure -> {
                        _state.update {
                            it.copy(
                                busy = false,
                                feedback = app.getString(
                                    R.string.account_connect_failed,
                                    failureFormatter.text(result.failure),
                                ),
                                feedbackIsError = true,
                            )
                        }
                        onResult(false)
                    }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        busy = false,
                        feedback = app.getString(
                            R.string.account_connect_failed,
                            app.getString(R.string.error_unknown),
                        ),
                        feedbackIsError = true,
                    )
                }
                onResult(false)
            }
        }
    }

    fun validateAccount(accountId: String) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, feedback = null) }
        viewModelScope.launch {
            try {
                when (val result = accountRepository.validateAccount(accountId)) {
                    is ProviderResult.Success -> {
                        _state.update {
                            it.copy(
                                busy = false,
                                feedback = app.getString(R.string.account_validated),
                                feedbackIsError = false,
                            )
                        }
                    }
                    is ProviderResult.Failure -> {
                        _state.update {
                            it.copy(
                                busy = false,
                                feedback = app.getString(
                                    R.string.account_validation_failed,
                                    failureFormatter.text(result.failure),
                                ),
                                feedbackIsError = true,
                            )
                        }
                    }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        busy = false,
                        feedback = app.getString(
                            R.string.account_validation_failed,
                            app.getString(R.string.error_unknown),
                        ),
                        feedbackIsError = true,
                    )
                }
            }
        }
    }

    fun disconnectAccount(accountId: String) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, feedback = null) }
        viewModelScope.launch {
            try {
                accountRepository.disconnect(accountId)
                _state.update {
                    it.copy(
                        busy = false,
                        feedback = app.getString(R.string.account_disconnected),
                        feedbackIsError = false,
                    )
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        busy = false,
                        feedback = app.getString(R.string.error_unknown),
                        feedbackIsError = true,
                    )
                }
            }
        }
    }

    fun refreshModels() {
        if (_state.value.busy) return
        val connected = accounts
            .filter { it.status == AccountStatus.CONNECTED }
            .distinctBy { it.providerId }
        if (connected.isEmpty()) {
            _state.update {
                it.copy(
                    modelRefreshNotice = app.getString(R.string.models_empty_body),
                    modelRefreshNoticeIsError = true,
                )
            }
            return
        }
        _state.update {
            it.copy(
                busy = true,
                feedback = null,
                modelRefreshNotice = null,
            )
        }
        viewModelScope.launch {
            try {
                var failure: ProviderFailure? = null
                var refreshedCount = 0
                connected.forEach { account ->
                    when (
                        val result = modelCatalogue.refresh(account.providerId, account.id)
                    ) {
                        is ProviderResult.Failure -> failure = result.failure
                        is ProviderResult.Success -> refreshedCount += result.value.size
                    }
                }
                _state.update {
                    it.copy(
                        busy = false,
                        feedback = null,
                        modelRefreshNotice = if (failure == null) {
                            app.getString(R.string.models_refreshed_count, refreshedCount)
                        } else {
                            app.getString(
                                R.string.models_refresh_failed,
                                failureFormatter.text(failure!!),
                            )
                        },
                        modelRefreshNoticeIsError = failure != null,
                    )
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        busy = false,
                        modelRefreshNotice = app.getString(
                            R.string.models_refresh_failed,
                            app.getString(R.string.error_unknown),
                        ),
                        modelRefreshNoticeIsError = true,
                    )
                }
            }
        }
    }

    fun clearFeedback() {
        _state.update { it.copy(feedback = null) }
    }

    fun clearModelRefreshNotice() {
        _state.update { it.copy(modelRefreshNotice = null) }
    }

    fun clearLocalData() {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, feedback = null) }
        viewModelScope.launch {
            try {
                conversationRepository.clearAll()
                container.draftRepository.clearAll()
                container.workspaceRepository.clear()
                settingsRepository.clearWorkspaceFavorites()
                _state.update {
                    it.copy(
                        busy = false,
                        feedback = app.getString(R.string.local_data_cleared),
                        feedbackIsError = false,
                    )
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        busy = false,
                        feedback = app.getString(R.string.error_unknown),
                        feedbackIsError = true,
                    )
                }
            }
        }
    }

    private fun publish() {
        val connectedProviders = accounts
            .filter { it.status == AccountStatus.CONNECTED }
            .map { it.providerId }
            .distinct()
        val activeModelLabel = resolveActiveModelLabel()
        val imageAdapters = registry.all().filterIsInstance<ImageGenerationAdapter>()
        val imageModelKeys = imageAdapters
            .flatMap { adapter ->
                imageModelsFor(adapter).map { adapter.providerId to it.modelId }
            }
            .toSet()
        val connectedAccounts = accounts.filter { it.status == AccountStatus.CONNECTED }
        val chatOptions = connectedAccounts.flatMap { account ->
            models
                .filter { it.providerId == account.providerId }
                .filter { (it.providerId to it.modelId) !in imageModelKeys }
                .map { model ->
                    DefaultModelOptionUi(
                        selection = ModelSelection(
                            providerId = model.providerId,
                            modelId = model.modelId,
                            accountId = account.id,
                        ),
                        label = model.displayName.ifBlank { model.modelId },
                        subtitle = "${account.providerName} · ${account.label}",
                    )
                }
        }
        val imageOptions = imageAdapters.flatMap { adapter ->
            connectedAccounts
                .filter { it.providerId == adapter.providerId }
                .flatMap { account ->
                    imageModelsFor(adapter).map { imageModel ->
                        DefaultModelOptionUi(
                            selection = ModelSelection(
                                providerId = adapter.providerId,
                                modelId = imageModel.modelId,
                                accountId = account.id,
                            ),
                            label = imageModel.displayName,
                            subtitle = "${account.providerName} · ${account.label}",
                        )
                    }
                }
        }
        _state.update {
            it.copy(
                defaultChatModelEnabled = settings.defaultChatModelEnabled,
                defaultChatModel = settings.defaultChatModel,
                defaultChatModelOptions = chatOptions,
                defaultImageModelEnabled = settings.defaultImageModelEnabled,
                defaultImageModel = settings.defaultImageModel,
                defaultImageModelOptions = imageOptions,
                chatImageModelEnabled = settings.chatImageModelEnabled,
                chatImageModel = settings.chatImageModel,
                chatImageModelOptions = imageOptions,
                chatImageToolsEnabled = settings.chatImageToolsEnabled,
                showReasoning = settings.showReasoning,
                editorToolbarLayout = settings.editorToolbarLayout,
                responseStyle = settings.responseStyle,
                imageIntentLlmRouterEnabled = settings.imageIntentLlmRouterEnabled,
                imageRouterModelEnabled = settings.imageRouterModelEnabled,
                imageRouterModel = settings.imageRouterModel,
                imageRouterModelOptions = chatOptions,
                accounts = accounts.map { account ->
                    AccountUi(
                        id = account.id,
                        label = account.label,
                        providerName = account.providerName,
                        status = account.status,
                        authMethod = account.authMethod,
                    )
                },
                models = models.map { model ->
                    ModelSummaryUi(
                        providerName = registry.descriptor(model.providerId)?.displayName
                            ?: model.providerId,
                        displayName = model.displayName,
                        modelId = model.modelId,
                    )
                },
                activeModelLabel = activeModelLabel,
                notificationsEnabled = settings.responseNotificationsEnabled,
                notificationContentMode = settings.notificationContentMode,
                notificationPermissionGranted = ResponseNotifier.canPostNotifications(app),
            )
        }
        viewModelScope.launch {
            val stale = connectedProviders.any { providerId ->
                modelCatalogue.isStale(providerId)
            }
            _state.update { it.copy(modelsStale = stale) }
        }
    }

    fun setDefaultChatModelEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDefaultChatModelEnabled(enabled) }
    }

    fun setDefaultChatModel(selection: ModelSelection) {
        viewModelScope.launch { settingsRepository.setDefaultChatModel(selection) }
    }

    fun setDefaultImageModelEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDefaultImageModelEnabled(enabled) }
    }

    fun setDefaultImageModel(selection: ModelSelection) {
        viewModelScope.launch { settingsRepository.setDefaultImageModel(selection) }
    }

    fun setChatImageModelEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setChatImageModelEnabled(enabled) }
    }

    fun setChatImageModel(selection: ModelSelection) {
        viewModelScope.launch { settingsRepository.setChatImageModel(selection) }
    }

    fun setChatImageToolsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setChatImageToolsEnabled(enabled) }
    }

    fun setShowReasoning(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setShowReasoning(enabled) }
    }

    fun setEditorToolbarLayout(layout: EditorToolbarLayout) {
        viewModelScope.launch { settingsRepository.setEditorToolbarLayout(layout) }
    }

    fun setResponseStyle(style: AiResponseStyle) {
        viewModelScope.launch { settingsRepository.setResponseStyle(style) }
    }

    fun setImageIntentLlmRouterEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setImageIntentLlmRouterEnabled(enabled) }
    }

    fun setImageRouterModelEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setImageRouterModelEnabled(enabled) }
    }

    fun setImageRouterModel(selection: ModelSelection) {
        viewModelScope.launch { settingsRepository.setImageRouterModel(selection) }
    }

    fun setResponseNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setResponseNotificationsEnabled(enabled)
        }
    }

    fun setNotificationContentMode(mode: NotificationContentMode) {
        viewModelScope.launch {
            settingsRepository.setNotificationContentMode(mode)
        }
    }

    fun onNotificationPermissionResult(granted: Boolean) {
        _state.update {
            it.copy(
                notificationPermissionGranted = granted,
                notificationsEnabled = if (granted) true else false,
            )
        }
        viewModelScope.launch {
            settingsRepository.setResponseNotificationsEnabled(granted)
        }
    }

    fun refreshNotificationPermission() {
        _state.update {
            it.copy(notificationPermissionGranted = ResponseNotifier.canPostNotifications(app))
        }
    }

    private fun resolveActiveModelLabel(): String {
        val selection = settings.activeModel
        if (
            !selection.isSet ||
            selection.providerId == ModelSelection.LEGACY_DEMO_PROVIDER_ID ||
            isImageModel(selection.providerId, selection.modelId)
        ) {
            return app.getString(R.string.no_model_selected)
        }
        return models.firstOrNull {
            it.providerId == selection.providerId && it.modelId == selection.modelId
        }?.displayName ?: selection.modelId ?: app.getString(R.string.no_model_selected)
    }

    private fun imageModelsFor(adapter: ImageGenerationAdapter): List<ImageModelInfo> =
        mergeImageModels(
            curated = adapter.imageModels(),
            discovered = discoveredImageModels[adapter.providerId].orEmpty(),
        )

    private fun isImageModel(providerId: String?, modelId: String?): Boolean {
        if (providerId == null || modelId == null) return false
        return registry.all()
            .filterIsInstance<ImageGenerationAdapter>()
            .any { adapter ->
                adapter.providerId == providerId &&
                    imageModelsFor(adapter).any { it.modelId == modelId }
            }
    }

    private fun buildProviders(): List<ProviderChoiceUi> = registry.all()
        .filter { AuthMethod.API_KEY in it.descriptor.authMethods }
        .map { adapter ->
            ProviderChoiceUi(
                id = adapter.descriptor.id,
                displayName = adapter.descriptor.displayName,
                description = adapter.descriptor.description,
                isDevelopmentOnly = adapter.descriptor.isDevelopmentOnly,
            )
        }
}
