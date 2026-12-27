package bartku.promptly.mobile.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import bartku.promptly.mobile.BuildConfig
import bartku.promptly.mobile.core.domain.EffortLevel
import bartku.promptly.mobile.data.settings.ThemeMode

@Composable
fun SettingsRoute(
    themeMode: ThemeMode,
    defaultEffort: EffortLevel,
    defaultWebSearch: Boolean,
    languageTag: String,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDefaultEffortChange: (EffortLevel) -> Unit,
    onDefaultWebSearchChange: (Boolean) -> Unit,
    onLanguageChange: (String) -> Unit,
    onBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel(),
) {
    val providerState by viewModel.state.collectAsStateWithLifecycle()

    SettingsScreen(
        state = SettingsUiState(
            themeMode = themeMode,
            defaultEffort = defaultEffort,
            defaultWebSearchEnabled = defaultWebSearch,
            defaultChatModelEnabled = providerState.defaultChatModelEnabled,
            defaultChatModel = providerState.defaultChatModel,
            defaultChatModelOptions = providerState.defaultChatModelOptions,
            defaultImageModelEnabled = providerState.defaultImageModelEnabled,
            defaultImageModel = providerState.defaultImageModel,
            defaultImageModelOptions = providerState.defaultImageModelOptions,
            chatImageModelEnabled = providerState.chatImageModelEnabled,
            chatImageModel = providerState.chatImageModel,
            chatImageModelOptions = providerState.chatImageModelOptions,
            chatImageToolsEnabled = providerState.chatImageToolsEnabled,
            showReasoning = providerState.showReasoning,
            editorToolbarLayout = providerState.editorToolbarLayout,
            responseStyle = providerState.responseStyle,
            imageIntentLlmRouterEnabled = providerState.imageIntentLlmRouterEnabled,
            imageRouterModelEnabled = providerState.imageRouterModelEnabled,
            imageRouterModel = providerState.imageRouterModel,
            imageRouterModelOptions = providerState.imageRouterModelOptions,
            languageTag = languageTag,
            phase = BuildConfig.PHASE,
            buildId = BuildConfig.BUILD_ID,
            versionName = BuildConfig.VERSION_NAME,
            accounts = providerState.accounts,
            providers = providerState.providers,
            models = providerState.models,
            activeModelLabel = providerState.activeModelLabel,
            busy = providerState.busy,
            feedback = providerState.feedback,
            feedbackIsError = providerState.feedbackIsError,
            modelRefreshNotice = providerState.modelRefreshNotice,
            modelRefreshNoticeIsError = providerState.modelRefreshNoticeIsError,
            modelsStale = providerState.modelsStale,
            notificationsEnabled = providerState.notificationsEnabled,
            notificationContentMode = providerState.notificationContentMode,
            notificationPermissionGranted = providerState.notificationPermissionGranted,
        ),
        onBack = onBack,
        onThemeModeChange = onThemeModeChange,
        onDefaultEffortChange = onDefaultEffortChange,
        onDefaultWebSearchChange = onDefaultWebSearchChange,
        onLanguageChange = onLanguageChange,
        onAddAccount = viewModel::addAccount,
        onValidateAccount = viewModel::validateAccount,
        onDisconnectAccount = viewModel::disconnectAccount,
        onRefreshModels = viewModel::refreshModels,
        onClearFeedback = viewModel::clearFeedback,
        onModelRefreshNoticeConsumed = viewModel::clearModelRefreshNotice,
        onClearLocalData = viewModel::clearLocalData,
        onResponseNotificationsChange = viewModel::setResponseNotificationsEnabled,
        onDefaultChatModelEnabledChange = viewModel::setDefaultChatModelEnabled,
        onDefaultChatModelChange = viewModel::setDefaultChatModel,
        onDefaultImageModelEnabledChange = viewModel::setDefaultImageModelEnabled,
        onDefaultImageModelChange = viewModel::setDefaultImageModel,
        onChatImageToolsEnabledChange = viewModel::setChatImageToolsEnabled,
        onShowReasoningChange = viewModel::setShowReasoning,
        onEditorToolbarLayoutChange = viewModel::setEditorToolbarLayout,
        onResponseStyleChange = viewModel::setResponseStyle,
        onImageIntentLlmRouterEnabledChange = viewModel::setImageIntentLlmRouterEnabled,
        onChatImageModelEnabledChange = viewModel::setChatImageModelEnabled,
        onChatImageModelChange = viewModel::setChatImageModel,
        onImageRouterModelEnabledChange = viewModel::setImageRouterModelEnabled,
        onImageRouterModelChange = viewModel::setImageRouterModel,
        onNotificationContentChange = viewModel::setNotificationContentMode,
        onNotificationPermissionResult = viewModel::onNotificationPermissionResult,
        onRefreshNotificationPermission = viewModel::refreshNotificationPermission,
    )
}
