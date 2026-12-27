package bartku.promptly.mobile.data.settings

import bartku.promptly.mobile.core.domain.EffortLevel
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsMappingTest {
    @Test
    fun unknownThemeFallsBackToSystem() {
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStorage(null))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStorage("unknown"))
        assertEquals(ThemeMode.DARK, ThemeMode.fromStorage("dark"))
    }

    @Test
    fun unknownEffortFallsBackToMedium() {
        assertEquals(EffortLevel.MEDIUM, EffortLevel.fromStorage(null))
        assertEquals(EffortLevel.MEDIUM, EffortLevel.fromStorage("unknown"))
        assertEquals(EffortLevel.HIGH, EffortLevel.fromStorage("high"))
    }

    @Test
    fun defaultsAreSystemAndMedium() {
        val settings = AppSettings()
        assertEquals(ThemeMode.SYSTEM, settings.themeMode)
        assertEquals(EffortLevel.MEDIUM, settings.defaultEffort)
        assertEquals(true, settings.chatImageToolsEnabled)
        assertEquals(false, settings.imageIntentLlmRouterEnabled)
        assertEquals(false, settings.chatImageModelEnabled)
        assertEquals(false, settings.imageRouterModelEnabled)
        assertEquals(false, settings.showReasoning)
        assertEquals(emptySet<String>(), settings.workspaceFavorites)
        assertEquals(14f, settings.editorFontSize)
        assertEquals(EditorToolbarLayout.SCROLL, settings.editorToolbarLayout)
        assertEquals(AiResponseStyle.CLASSIC, settings.responseStyle)
    }
}
