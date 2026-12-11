package bartku.promptly.mobile.data.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

enum class ThemeMode(val storageKey: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromStorage(value: String?): ThemeMode =
            entries.firstOrNull { it.storageKey == value } ?: SYSTEM
    }
}

enum class EffortLevel(val storageKey: String) {
    LOW("low"),
    MEDIUM("medium"),
    HIGH("high");

    companion object {
        fun fromStorage(value: String?): EffortLevel =
            entries.firstOrNull { it.storageKey == value } ?: MEDIUM
    }
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val defaultEffort: EffortLevel = EffortLevel.MEDIUM,
)

private val Context.settingsDataStore by preferencesDataStore(name = "promptly_settings")

class SettingsRepository(context: Context) {
    private val dataStore = context.applicationContext.settingsDataStore

    val settings: Flow<AppSettings> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            AppSettings(
                themeMode = ThemeMode.fromStorage(preferences[THEME_KEY]),
                defaultEffort = EffortLevel.fromStorage(preferences[EFFORT_KEY]),
            )
        }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[THEME_KEY] = mode.storageKey }
    }

    suspend fun setDefaultEffort(level: EffortLevel) {
        dataStore.edit { it[EFFORT_KEY] = level.storageKey }
    }

    private companion object {
        val THEME_KEY = stringPreferencesKey("theme")
        val EFFORT_KEY = stringPreferencesKey("default_effort")
    }
}
