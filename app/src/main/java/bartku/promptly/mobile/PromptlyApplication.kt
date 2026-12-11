package bartku.promptly.mobile

import android.app.Application

class PromptlyApplication : Application() {
    val container: AppContainer by lazy {
        AppContainer(this)
    }
}
