package bartku.promptly.mobile.ui.common

import androidx.annotation.StringRes
import bartku.promptly.mobile.R
import bartku.promptly.mobile.core.domain.EffortLevel
import bartku.promptly.mobile.data.settings.ThemeMode

@StringRes
fun EffortLevel.labelRes(): Int = when (this) {
    EffortLevel.MINIMAL -> R.string.effort_minimal
    EffortLevel.LOW -> R.string.effort_low
    EffortLevel.MEDIUM -> R.string.effort_medium
    EffortLevel.HIGH -> R.string.effort_high
    EffortLevel.MAX -> R.string.effort_max
}

@StringRes
fun EffortLevel.descriptionRes(): Int = when (this) {
    EffortLevel.MINIMAL -> R.string.effort_minimal_desc
    EffortLevel.LOW -> R.string.effort_low_desc
    EffortLevel.MEDIUM -> R.string.effort_medium_desc
    EffortLevel.HIGH -> R.string.effort_high_desc
    EffortLevel.MAX -> R.string.effort_max_desc
}

@StringRes
fun ThemeMode.labelRes(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}
