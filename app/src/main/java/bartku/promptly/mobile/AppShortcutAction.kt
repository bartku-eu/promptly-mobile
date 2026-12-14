package bartku.promptly.mobile

import android.net.Uri

/**
 * One-shot actions launched from the Android app-icon shortcut menu or another
 * explicit intent. The action is consumed after the UI handles it.
 */
enum class AppShortcutAction(val host: String) {
    NEW_CHAT("new-chat"),
    NEW_GRAPHICS("new-graphics"),
    ATTACH_FILE("attach-file"),
    EDIT_GRAPHICS("edit-graphics");

    companion object {
        private const val SCHEME = "promptly"

        fun fromUri(uri: Uri?): AppShortcutAction? {
            if (uri?.scheme != SCHEME) return null
            return entries.firstOrNull { it.host == uri.host }
        }
    }
}
