package bartku.promptly.mobile.feature.settings

import bartku.promptly.mobile.data.settings.EffortLevel
import bartku.promptly.mobile.data.settings.ThemeMode

data class SettingsUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val defaultEffort: EffortLevel = EffortLevel.MEDIUM,
    val languageTag: String = "",
    val phase: String = "Pre-Alpha",
    val buildId: String = "000000000",
    val versionName: String = "Pre-Alpha-000000000",
)
