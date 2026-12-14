package bartku.promptly.mobile

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppShortcutActionTest {
    @Test
    fun mapsStaticShortcutUris() {
        assertEquals(AppShortcutAction.NEW_CHAT, AppShortcutAction.fromUri(Uri.parse("promptly://new-chat")))
        assertEquals(
            AppShortcutAction.NEW_GRAPHICS,
            AppShortcutAction.fromUri(Uri.parse("promptly://new-graphics")),
        )
        assertEquals(
            AppShortcutAction.ATTACH_FILE,
            AppShortcutAction.fromUri(Uri.parse("promptly://attach-file")),
        )
        assertEquals(
            AppShortcutAction.EDIT_GRAPHICS,
            AppShortcutAction.fromUri(Uri.parse("promptly://edit-graphics")),
        )
    }

    @Test
    fun ignoresUnknownOrForeignUris() {
        assertNull(AppShortcutAction.fromUri(Uri.parse("https://example.com/new-chat")))
        assertNull(AppShortcutAction.fromUri(Uri.parse("promptly://unknown")))
        assertNull(AppShortcutAction.fromUri(null))
    }
}
