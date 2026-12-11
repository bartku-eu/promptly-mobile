package bartku.promptly.mobile

import android.app.Application
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class PromptlyApplication : Application() {
    val container: AppContainer by lazy {
        AppContainer(this)
    }

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(this)
    }
}
