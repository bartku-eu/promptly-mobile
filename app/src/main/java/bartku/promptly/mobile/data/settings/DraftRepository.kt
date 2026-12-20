package bartku.promptly.mobile.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class DraftRecord(
    val id: String,
    val chatText: String = "",
    val imageText: String = "",
    val mode: String = ComposerMode.CHAT.storageKey,
    val updatedAt: Long = 0L,
) {
    val previewText: String
        get() = chatText.ifBlank { imageText }

    val title: String
        get() = previewText
            .lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotBlank() }
            ?.replace(Regex("\\s+"), " ")
            ?.take(60)
            ?: ""
}

private val Context.draftDataStore by preferencesDataStore(name = "promptly_drafts")

/**
 * Stores composer drafts per conversation, multiple standalone unsent draft
 * chats, and the last opened conversation/draft. Attachments are intentionally
 * not persisted here.
 */
class DraftRepository(
    context: Context,
    dataStoreOverride: DataStore<Preferences>? = null,
) {
    private val dataStore = dataStoreOverride ?: context.applicationContext.draftDataStore
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun observeDrafts(): Flow<List<DraftRecord>> = dataStore.data.map { preferences ->
        decodeDrafts(preferences[DRAFTS_KEY])
    }

    fun observeConversationDraftIds(): Flow<Set<String>> = dataStore.data.map { preferences ->
        preferences.asMap().entries.mapNotNull { (key, value) ->
            val name = key.name
            val text = value as? String
            when {
                text.isNullOrBlank() -> null
                name.startsWith(CHAT_DRAFT_PREFIX) -> name
                    .removePrefix(CHAT_DRAFT_PREFIX)
                    .takeIf { it.isNotBlank() && it != NEW_CHAT_KEY }
                name.startsWith(IMAGE_DRAFT_PREFIX) -> name
                    .removePrefix(IMAGE_DRAFT_PREFIX)
                    .takeIf { it.isNotBlank() && it != NEW_CHAT_KEY }
                else -> null
            }
        }.toSet()
    }

    suspend fun drafts(): List<DraftRecord> =
        decodeDrafts(dataStore.data.first()[DRAFTS_KEY])

    suspend fun getDraft(id: String): DraftRecord? =
        drafts().firstOrNull { it.id == id }

    suspend fun saveDraft(record: DraftRecord) {
        dataStore.edit { preferences ->
            val existing = decodeDrafts(preferences[DRAFTS_KEY]).toMutableList()
            existing.removeAll { it.id == record.id }
            if (record.chatText.isNotBlank() || record.imageText.isNotBlank()) {
                existing += record
            }
            preferences[DRAFTS_KEY] = encodeDrafts(
                existing.sortedByDescending { it.updatedAt },
            )
        }
    }

    suspend fun deleteDraft(id: String) {
        dataStore.edit { preferences ->
            val existing = decodeDrafts(preferences[DRAFTS_KEY])
                .filterNot { it.id == id }
            if (existing.isEmpty()) {
                preferences.remove(DRAFTS_KEY)
            } else {
                preferences[DRAFTS_KEY] = encodeDrafts(existing)
            }
        }
    }

    /**
     * Converts the single legacy `new` draft (from previous builds) into a
     * visible standalone draft so no unsent text is lost on upgrade.
     */
    suspend fun migrateLegacyNewDraft(now: Long = System.currentTimeMillis()): String? {
        var migratedId: String? = null
        dataStore.edit { preferences ->
            val legacyChat = preferences[chatKey(null)].orEmpty()
            val legacyImage = preferences[imageKey(null)].orEmpty()
            if (legacyChat.isNotBlank() || legacyImage.isNotBlank()) {
                val existing = decodeDrafts(preferences[DRAFTS_KEY]).toMutableList()
                val alreadyMigrated = existing.any {
                    it.chatText == legacyChat && it.imageText == legacyImage
                }
                if (!alreadyMigrated) {
                    val id = UUID.randomUUID().toString()
                    val mode = if (legacyChat.isBlank() && legacyImage.isNotBlank()) {
                        ComposerMode.IMAGE
                    } else {
                        ComposerMode.CHAT
                    }
                    existing += DraftRecord(
                        id = id,
                        chatText = legacyChat,
                        imageText = legacyImage,
                        mode = mode.storageKey,
                        updatedAt = now,
                    )
                    preferences[DRAFTS_KEY] = encodeDrafts(
                        existing.sortedByDescending { it.updatedAt },
                    )
                    migratedId = id
                }
            }
            preferences.remove(chatKey(null))
            preferences.remove(imageKey(null))
        }
        return migratedId
    }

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

    suspend fun lastDraftId(): String? =
        dataStore.data.first()[LAST_DRAFT_KEY]?.takeIf { it.isNotBlank() }

    suspend fun setLastDraftId(draftId: String?) {
        dataStore.edit { preferences ->
            if (draftId.isNullOrBlank()) {
                preferences.remove(LAST_DRAFT_KEY)
            } else {
                preferences[LAST_DRAFT_KEY] = draftId
            }
        }
    }

    suspend fun clearAll() {
        dataStore.edit { preferences ->
            preferences.asMap().keys
                .filter { key ->
                    key.name.startsWith(CHAT_DRAFT_PREFIX) ||
                        key.name.startsWith(IMAGE_DRAFT_PREFIX) ||
                        key.name == LAST_CONVERSATION_KEY.name ||
                        key.name == LAST_DRAFT_KEY.name ||
                        key.name == DRAFTS_KEY.name
                }
                .forEach { key ->
                    @Suppress("UNCHECKED_CAST")
                    preferences.remove(key as androidx.datastore.preferences.core.Preferences.Key<String>)
                }
        }
    }

    private fun decodeDrafts(value: String?): List<DraftRecord> {
        if (value.isNullOrBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<DraftRecord>>(value)
        }.getOrDefault(emptyList())
            .filter { it.chatText.isNotBlank() || it.imageText.isNotBlank() }
    }

    private fun encodeDrafts(drafts: List<DraftRecord>): String = json.encodeToString(drafts)

    private fun chatKey(conversationId: String?) =
        stringPreferencesKey(CHAT_DRAFT_PREFIX + (conversationId ?: NEW_CHAT_KEY))

    private fun imageKey(conversationId: String?) =
        stringPreferencesKey(IMAGE_DRAFT_PREFIX + (conversationId ?: NEW_CHAT_KEY))

    private companion object {
        const val CHAT_DRAFT_PREFIX = "chat_draft_"
        const val IMAGE_DRAFT_PREFIX = "image_draft_"
        const val NEW_CHAT_KEY = "new"
        val DRAFTS_KEY = stringPreferencesKey("drafts_json")
        val LAST_CONVERSATION_KEY = stringPreferencesKey("last_conversation_id")
        val LAST_DRAFT_KEY = stringPreferencesKey("last_draft_id")
    }
}
