package bartku.promptly.mobile.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.draftDataStore by preferencesDataStore(name = "promptly_drafts")

/**
 * Stores composer drafts per conversation (and drafts for a not-yet-sent new
 * chat) plus the last opened conversation. Attachments are intentionally not
 * persisted here.
 */
class DraftRepository(
    context: Context,
    dataStoreOverride: DataStore<Preferences>? = null,
) {
    private val dataStore = dataStoreOverride ?: context.applicationContext.draftDataStore

    suspend fun chatDraft(conversationId: String?): String =
        dataStore.data.first()[chatKey(conversationId)] ?: ""

    suspend fun imageDraft(conversationId: String?): String =
        dataStore.data.first()[imageKey(conversationId)] ?: ""

    suspend fun saveChatDraft(conversationId: String?, value: String) {
        dataStore.edit { preferences ->
            val key = chatKey(conversationId)
            if (value.isEmpty()) preferences.remove(key) else preferences[key] = value
        }
    }

    suspend fun saveImageDraft(conversationId: String?, value: String) {
        dataStore.edit { preferences ->
            val key = imageKey(conversationId)
            if (value.isEmpty()) preferences.remove(key) else preferences[key] = value
        }
    }

    suspend fun lastConversationId(): String? =
        dataStore.data.first()[LAST_CONVERSATION_KEY]?.takeIf { it.isNotBlank() }

    suspend fun setLastConversationId(conversationId: String?) {
        dataStore.edit { preferences ->
            if (conversationId.isNullOrBlank()) {
                preferences.remove(LAST_CONVERSATION_KEY)
            } else {
                preferences[LAST_CONVERSATION_KEY] = conversationId
            }
        }
    }

    suspend fun clearAll() {
        dataStore.edit { preferences ->
            preferences.asMap().keys
                .filter { key ->
                    key.name.startsWith(CHAT_DRAFT_PREFIX) ||
                        key.name.startsWith(IMAGE_DRAFT_PREFIX) ||
                        key.name == LAST_CONVERSATION_KEY.name
                }
                .forEach { key ->
                    @Suppress("UNCHECKED_CAST")
                    preferences.remove(key as androidx.datastore.preferences.core.Preferences.Key<String>)
                }
        }
    }

    private fun chatKey(conversationId: String?) =
        stringPreferencesKey(CHAT_DRAFT_PREFIX + (conversationId ?: NEW_CHAT_KEY))

    private fun imageKey(conversationId: String?) =
        stringPreferencesKey(IMAGE_DRAFT_PREFIX + (conversationId ?: NEW_CHAT_KEY))

    private companion object {
        const val CHAT_DRAFT_PREFIX = "chat_draft_"
        const val IMAGE_DRAFT_PREFIX = "image_draft_"
        const val NEW_CHAT_KEY = "new"
        val LAST_CONVERSATION_KEY = stringPreferencesKey("last_conversation_id")
    }
}
