package bartku.promptly.mobile

import android.app.Activity
import android.app.Application
import android.os.Bundle
import bartku.promptly.mobile.application.AppVisibility
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class PromptlyApplication : Application() {
    val appVisibility = AppVisibility()

    val container: AppContainer by lazy {
        AppContainer(this)
    }

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) = appVisibility.onActivityStarted()
            override fun onActivityStopped(activity: Activity) = appVisibility.onActivityStopped()

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
        PDFBoxResourceLoader.init(this)
    }
}
