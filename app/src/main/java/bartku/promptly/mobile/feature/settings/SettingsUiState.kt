package bartku.promptly.mobile.feature.settings

import bartku.promptly.mobile.core.domain.AccountStatus
import bartku.promptly.mobile.core.domain.AuthMethod
import bartku.promptly.mobile.core.domain.EffortLevel
import bartku.promptly.mobile.data.settings.AiResponseStyle
import bartku.promptly.mobile.data.settings.ModelSelection
import bartku.promptly.mobile.data.settings.EditorToolbarLayout
import bartku.promptly.mobile.data.settings.NotificationContentMode
import bartku.promptly.mobile.data.settings.ThemeMode

data class AccountUi(
    val id: String,
    val label: String,
    val providerName: String,
    val status: AccountStatus,
    val authMethod: AuthMethod,
)

data class ProviderChoiceUi(
    val id: String,
    val displayName: String,
    val description: String,
    val isDevelopmentOnly: Boolean,
)

data class ModelSummaryUi(
    val providerName: String,
    val displayName: String,
    val modelId: String,
)

data class DefaultModelOptionUi(
    val selection: ModelSelection,
    val label: String,
    val subtitle: String,
)

data class SettingsUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val defaultEffort: EffortLevel = EffortLevel.MEDIUM,
    val defaultWebSearchEnabled: Boolean = false,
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
    val languageTag: String = "",
    val phase: String = "Pre-Alpha",
    val buildId: String = "000000000",
    val versionName: String = "Pre-Alpha-000000000",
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
    val notificationsEnabled: Boolean = false,
    val notificationContentMode: NotificationContentMode = NotificationContentMode.GENERIC,
    val notificationPermissionGranted: Boolean = true,
)
