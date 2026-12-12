package bartku.promptly.mobile.application

/**
 * Tracks whether any activity is currently started. Used to suppress completion
 * notifications while the user is already looking at the app.
 */
class AppVisibility {
    private var startedActivities = 0

    val isInForeground: Boolean
        @Synchronized get() = startedActivities > 0

    @Synchronized
    fun onActivityStarted() {
        startedActivities++
    }

    @Synchronized
    fun onActivityStopped() {
        startedActivities = (startedActivities - 1).coerceAtLeast(0)
    }
}
