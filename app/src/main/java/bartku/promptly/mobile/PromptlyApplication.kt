package bartku.promptly.mobile

import android.app.Application
import bartku.promptly.mobile.data.settings.SettingsRepository

class PromptlyApplication : Application() {
    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(this)
    }
}
