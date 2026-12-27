package bartku.promptly.mobile.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import bartku.promptly.mobile.core.domain.EffortLevel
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

data class ModelSelection(
    val providerId: String? = null,
    val modelId: String? = null,
    val accountId: String? = null,
) {
    val isSet: Boolean
        get() = providerId != null && modelId != null

    companion object {
        /**
         * The removed Pre-Alpha placeholder provider. Persisted selections from
         * older builds are treated as "no model selected".
         */
        const val LEGACY_DEMO_PROVIDER_ID = "demo"
    }
}

enum class ComposerMode(val storageKey: String) {
    CHAT("chat"),
    IMAGE("image");

    companion object {
        fun fromStorage(value: String?): ComposerMode =
            entries.firstOrNull { it.storageKey == value } ?: CHAT
    }
}

enum class EditorToolbarLayout(val storageKey: String) {
    SCROLL("scroll"),
    TWO_ROWS("two_rows");

    companion object {
        fun fromStorage(value: String?): EditorToolbarLayout =
            entries.firstOrNull { it.storageKey == value } ?: SCROLL
    }
}

enum class AiResponseStyle(val storageKey: String) {
    CLASSIC("classic"),
    EXPANDED("expanded"),
    PLAIN("plain");

    companion object {
        fun fromStorage(value: String?): AiResponseStyle =
            entries.firstOrNull { it.storageKey == value } ?: CLASSIC
    }
}

enum class NotificationContentMode(val storageKey: String) {
    GENERIC("generic"),
    CONVERSATION("conversation"),
    PREVIEW("preview"),
    FULL("full");

    companion object {
        fun fromStorage(value: String?): NotificationContentMode =
            entries.firstOrNull { it.storageKey == value } ?: GENERIC
    }
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val defaultEffort: EffortLevel = EffortLevel.MEDIUM,
    val defaultWebSearchEnabled: Boolean = false,
    val defaultChatModelEnabled: Boolean = false,
    val defaultChatModel: ModelSelection = ModelSelection(),
    val defaultImageModelEnabled: Boolean = false,
    val defaultImageModel: ModelSelection = ModelSelection(),
    val chatImageModelEnabled: Boolean = false,
    val chatImageModel: ModelSelection = ModelSelection(),
    val chatImageToolsEnabled: Boolean = true,
    val showReasoning: Boolean = false,
    val imageIntentLlmRouterEnabled: Boolean = false,
    val imageRouterModelEnabled: Boolean = false,
    val imageRouterModel: ModelSelection = ModelSelection(),
    val activeModel: ModelSelection = ModelSelection(),
    val activeImageModel: ModelSelection = ModelSelection(),
    val favoriteModelKeys: Set<String> = emptySet(),
    val responseNotificationsEnabled: Boolean = false,
    val notificationContentMode: NotificationContentMode = NotificationContentMode.GENERIC,
    val workspaceFavorites: Set<String> = emptySet(),
    val editorFontSize: Float = 14f,
    val editorToolbarLayout: EditorToolbarLayout = EditorToolbarLayout.SCROLL,
    val responseStyle: AiResponseStyle = AiResponseStyle.CLASSIC,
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
                defaultWebSearchEnabled = preferences[WEB_SEARCH_KEY] ?: false,
                defaultChatModelEnabled = preferences[DEFAULT_CHAT_ENABLED_KEY] ?: false,
                defaultChatModel = ModelSelection(
                    providerId = preferences[DEFAULT_CHAT_PROVIDER_KEY],
                    modelId = preferences[DEFAULT_CHAT_MODEL_KEY],
                    accountId = preferences[DEFAULT_CHAT_ACCOUNT_KEY],
                ),
                defaultImageModelEnabled = preferences[DEFAULT_IMAGE_ENABLED_KEY] ?: false,
                defaultImageModel = ModelSelection(
                    providerId = preferences[DEFAULT_IMAGE_PROVIDER_KEY],
                    modelId = preferences[DEFAULT_IMAGE_MODEL_KEY],
                    accountId = preferences[DEFAULT_IMAGE_ACCOUNT_KEY],
                ),
                chatImageModelEnabled = preferences[CHAT_IMAGE_ENABLED_KEY] ?: false,
                chatImageModel = ModelSelection(
                    providerId = preferences[CHAT_IMAGE_PROVIDER_KEY],
                    modelId = preferences[CHAT_IMAGE_MODEL_KEY],
                    accountId = preferences[CHAT_IMAGE_ACCOUNT_KEY],
                ),
                chatImageToolsEnabled = preferences[CHAT_IMAGE_TOOLS_KEY] ?: true,
                showReasoning = preferences[SHOW_REASONING_KEY] ?: false,
                imageIntentLlmRouterEnabled = preferences[IMAGE_INTENT_LLM_KEY] ?: false,
                imageRouterModelEnabled = preferences[IMAGE_ROUTER_ENABLED_KEY] ?: false,
                imageRouterModel = ModelSelection(
                    providerId = preferences[IMAGE_ROUTER_PROVIDER_KEY],
                    modelId = preferences[IMAGE_ROUTER_MODEL_KEY],
                    accountId = preferences[IMAGE_ROUTER_ACCOUNT_KEY],
                ),
                activeModel = ModelSelection(
                    providerId = preferences[ACTIVE_PROVIDER_KEY],
                    modelId = preferences[ACTIVE_MODEL_KEY],
                    accountId = preferences[ACTIVE_ACCOUNT_KEY],
                ),
                activeImageModel = ModelSelection(
                    providerId = preferences[ACTIVE_IMAGE_PROVIDER_KEY],
                    modelId = preferences[ACTIVE_IMAGE_MODEL_KEY],
                    accountId = preferences[ACTIVE_IMAGE_ACCOUNT_KEY],
                ),
                favoriteModelKeys = preferences[FAVORITE_MODELS_KEY].orEmpty(),
                responseNotificationsEnabled = preferences[RESPONSE_NOTIFICATIONS_KEY] ?: false,
                notificationContentMode = NotificationContentMode.fromStorage(
                    preferences[NOTIFICATION_CONTENT_KEY],
                ),
                workspaceFavorites = preferences[WORKSPACE_FAVORITES_KEY].orEmpty(),
                editorFontSize = (preferences[EDITOR_FONT_SIZE_KEY] ?: 14f)
                    .coerceIn(12f, 24f),
                editorToolbarLayout = EditorToolbarLayout.fromStorage(
                    preferences[EDITOR_TOOLBAR_LAYOUT_KEY],
                ),
                responseStyle = AiResponseStyle.fromStorage(
                    preferences[RESPONSE_STYLE_KEY],
                ),
            )
        }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[THEME_KEY] = mode.storageKey }
    }

    suspend fun setDefaultEffort(level: EffortLevel) {
        dataStore.edit { it[EFFORT_KEY] = level.storageKey }
    }

    suspend fun setDefaultWebSearchEnabled(enabled: Boolean) {
        dataStore.edit { it[WEB_SEARCH_KEY] = enabled }
    }

    suspend fun setDefaultChatModelEnabled(enabled: Boolean) {
        dataStore.edit { it[DEFAULT_CHAT_ENABLED_KEY] = enabled }
    }

    suspend fun setDefaultChatModel(selection: ModelSelection) {
        dataStore.edit { preferences ->
            writeSelection(
                preferences = preferences,
                selection = selection,
                providerKey = DEFAULT_CHAT_PROVIDER_KEY,
                modelKey = DEFAULT_CHAT_MODEL_KEY,
                accountKey = DEFAULT_CHAT_ACCOUNT_KEY,
            )
        }
    }

    suspend fun setDefaultImageModelEnabled(enabled: Boolean) {
        dataStore.edit { it[DEFAULT_IMAGE_ENABLED_KEY] = enabled }
    }

    suspend fun setDefaultImageModel(selection: ModelSelection) {
        dataStore.edit { preferences ->
            writeSelection(
                preferences = preferences,
                selection = selection,
                providerKey = DEFAULT_IMAGE_PROVIDER_KEY,
                modelKey = DEFAULT_IMAGE_MODEL_KEY,
                accountKey = DEFAULT_IMAGE_ACCOUNT_KEY,
            )
        }
    }

    suspend fun setChatImageModelEnabled(enabled: Boolean) {
        dataStore.edit { it[CHAT_IMAGE_ENABLED_KEY] = enabled }
    }

    suspend fun setChatImageModel(selection: ModelSelection) {
        dataStore.edit { preferences ->
            writeSelection(
                preferences = preferences,
                selection = selection,
                providerKey = CHAT_IMAGE_PROVIDER_KEY,
                modelKey = CHAT_IMAGE_MODEL_KEY,
                accountKey = CHAT_IMAGE_ACCOUNT_KEY,
            )
        }
    }

    suspend fun setChatImageToolsEnabled(enabled: Boolean) {
        dataStore.edit { it[CHAT_IMAGE_TOOLS_KEY] = enabled }
    }

    suspend fun setShowReasoning(enabled: Boolean) {
        dataStore.edit { it[SHOW_REASONING_KEY] = enabled }
    }

    suspend fun setImageIntentLlmRouterEnabled(enabled: Boolean) {
        dataStore.edit { it[IMAGE_INTENT_LLM_KEY] = enabled }
    }

    suspend fun setImageRouterModelEnabled(enabled: Boolean) {
        dataStore.edit { it[IMAGE_ROUTER_ENABLED_KEY] = enabled }
    }

    suspend fun setImageRouterModel(selection: ModelSelection) {
        dataStore.edit { preferences ->
            writeSelection(
                preferences = preferences,
                selection = selection,
                providerKey = IMAGE_ROUTER_PROVIDER_KEY,
                modelKey = IMAGE_ROUTER_MODEL_KEY,
                accountKey = IMAGE_ROUTER_ACCOUNT_KEY,
            )
        }
    }

    suspend fun setResponseNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { it[RESPONSE_NOTIFICATIONS_KEY] = enabled }
    }

    suspend fun setNotificationContentMode(mode: NotificationContentMode) {
        dataStore.edit { it[NOTIFICATION_CONTENT_KEY] = mode.storageKey }
    }

    suspend fun setEditorFontSize(size: Float) {
        dataStore.edit { it[EDITOR_FONT_SIZE_KEY] = size.coerceIn(12f, 24f) }
    }

    suspend fun setEditorToolbarLayout(layout: EditorToolbarLayout) {
        dataStore.edit { it[EDITOR_TOOLBAR_LAYOUT_KEY] = layout.storageKey }
    }

    suspend fun setResponseStyle(style: AiResponseStyle) {
        dataStore.edit { it[RESPONSE_STYLE_KEY] = style.storageKey }
    }

    suspend fun toggleWorkspaceFavorite(name: String) {
        dataStore.edit { preferences ->
            val favorites = preferences[WORKSPACE_FAVORITES_KEY].orEmpty().toMutableSet()
            if (!favorites.add(name)) {
                favorites.remove(name)
            }
            if (favorites.isEmpty()) {
                preferences.remove(WORKSPACE_FAVORITES_KEY)
            } else {
                preferences[WORKSPACE_FAVORITES_KEY] = favorites
            }
        }
    }

    suspend fun renameWorkspaceFavorite(oldName: String, newName: String) {
        dataStore.edit { preferences ->
            val favorites = preferences[WORKSPACE_FAVORITES_KEY].orEmpty()
            if (oldName !in favorites) return@edit
            val next = favorites - oldName + newName
            preferences[WORKSPACE_FAVORITES_KEY] = next
        }
    }

    suspend fun removeWorkspaceFavorite(name: String) {
        dataStore.edit { preferences ->
            val favorites = preferences[WORKSPACE_FAVORITES_KEY].orEmpty()
            if (name !in favorites) return@edit
            val next = favorites - name
            if (next.isEmpty()) {
                preferences.remove(WORKSPACE_FAVORITES_KEY)
            } else {
                preferences[WORKSPACE_FAVORITES_KEY] = next
            }
        }
    }

    suspend fun clearWorkspaceFavorites() {
        dataStore.edit { it.remove(WORKSPACE_FAVORITES_KEY) }
    }

    suspend fun toggleFavoriteModel(key: String) {
        dataStore.edit { preferences ->
            val favorites = preferences[FAVORITE_MODELS_KEY].orEmpty().toMutableSet()
            if (!favorites.add(key)) {
                favorites.remove(key)
            }
            if (favorites.isEmpty()) {
                preferences.remove(FAVORITE_MODELS_KEY)
            } else {
                preferences[FAVORITE_MODELS_KEY] = favorites
            }
        }
    }

    suspend fun setActiveModel(selection: ModelSelection) {
        dataStore.edit { preferences ->
            writeSelection(
                preferences = preferences,
                selection = selection,
                providerKey = ACTIVE_PROVIDER_KEY,
                modelKey = ACTIVE_MODEL_KEY,
                accountKey = ACTIVE_ACCOUNT_KEY,
            )
        }
    }

    suspend fun setActiveImageModel(selection: ModelSelection) {
        dataStore.edit { preferences ->
            writeSelection(
                preferences = preferences,
                selection = selection,
                providerKey = ACTIVE_IMAGE_PROVIDER_KEY,
                modelKey = ACTIVE_IMAGE_MODEL_KEY,
                accountKey = ACTIVE_IMAGE_ACCOUNT_KEY,
            )
        }
    }

    private fun writeSelection(
        preferences: androidx.datastore.preferences.core.MutablePreferences,
        selection: ModelSelection,
        providerKey: androidx.datastore.preferences.core.Preferences.Key<String>,
        modelKey: androidx.datastore.preferences.core.Preferences.Key<String>,
        accountKey: androidx.datastore.preferences.core.Preferences.Key<String>,
    ) {
        if (selection.providerId == null) {
            preferences.remove(providerKey)
        } else {
            preferences[providerKey] = selection.providerId
        }
        if (selection.modelId == null) {
            preferences.remove(modelKey)
        } else {
            preferences[modelKey] = selection.modelId
        }
        if (selection.accountId == null) {
            preferences.remove(accountKey)
        } else {
            preferences[accountKey] = selection.accountId
        }
    }

    private companion object {
        val THEME_KEY = stringPreferencesKey("theme")
        val EFFORT_KEY = stringPreferencesKey("default_effort")
        val WEB_SEARCH_KEY = booleanPreferencesKey("default_web_search")
        val DEFAULT_CHAT_ENABLED_KEY = booleanPreferencesKey("default_chat_enabled")
        val DEFAULT_CHAT_PROVIDER_KEY = stringPreferencesKey("default_chat_provider")
        val DEFAULT_CHAT_MODEL_KEY = stringPreferencesKey("default_chat_model")
        val DEFAULT_CHAT_ACCOUNT_KEY = stringPreferencesKey("default_chat_account")
        val DEFAULT_IMAGE_ENABLED_KEY = booleanPreferencesKey("default_image_enabled")
        val DEFAULT_IMAGE_PROVIDER_KEY = stringPreferencesKey("default_image_provider")
        val DEFAULT_IMAGE_MODEL_KEY = stringPreferencesKey("default_image_model")
        val DEFAULT_IMAGE_ACCOUNT_KEY = stringPreferencesKey("default_image_account")
        val CHAT_IMAGE_ENABLED_KEY = booleanPreferencesKey("chat_image_model_enabled")
        val CHAT_IMAGE_PROVIDER_KEY = stringPreferencesKey("chat_image_provider")
        val CHAT_IMAGE_MODEL_KEY = stringPreferencesKey("chat_image_model")
        val CHAT_IMAGE_ACCOUNT_KEY = stringPreferencesKey("chat_image_account")
        val CHAT_IMAGE_TOOLS_KEY = booleanPreferencesKey("chat_image_tools_enabled")
        val SHOW_REASONING_KEY = booleanPreferencesKey("show_reasoning")
        val IMAGE_INTENT_LLM_KEY = booleanPreferencesKey("image_intent_llm_router_enabled")
        val IMAGE_ROUTER_ENABLED_KEY = booleanPreferencesKey("image_router_model_enabled")
        val IMAGE_ROUTER_PROVIDER_KEY = stringPreferencesKey("image_router_provider")
        val IMAGE_ROUTER_MODEL_KEY = stringPreferencesKey("image_router_model")
        val IMAGE_ROUTER_ACCOUNT_KEY = stringPreferencesKey("image_router_account")
        val ACTIVE_PROVIDER_KEY = stringPreferencesKey("active_provider")
        val ACTIVE_MODEL_KEY = stringPreferencesKey("active_model")
        val ACTIVE_ACCOUNT_KEY = stringPreferencesKey("active_account")
        val ACTIVE_IMAGE_PROVIDER_KEY = stringPreferencesKey("active_image_provider")
        val ACTIVE_IMAGE_MODEL_KEY = stringPreferencesKey("active_image_model")
        val ACTIVE_IMAGE_ACCOUNT_KEY = stringPreferencesKey("active_image_account")
        val FAVORITE_MODELS_KEY = stringSetPreferencesKey("favorite_models")
        val RESPONSE_NOTIFICATIONS_KEY = booleanPreferencesKey("response_notifications")
        val NOTIFICATION_CONTENT_KEY = stringPreferencesKey("notification_content")
        val WORKSPACE_FAVORITES_KEY = stringSetPreferencesKey("workspace_favorites")
        val EDITOR_FONT_SIZE_KEY = floatPreferencesKey("editor_font_size")
        val EDITOR_TOOLBAR_LAYOUT_KEY = stringPreferencesKey("editor_toolbar_layout")
        val RESPONSE_STYLE_KEY = stringPreferencesKey("response_style")
    }
}
