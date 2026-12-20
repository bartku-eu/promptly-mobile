package bartku.promptly.mobile.data.conversation

import androidx.room.withTransaction
import bartku.promptly.mobile.application.attachment.AttachmentKind
import bartku.promptly.mobile.data.db.AttachmentEntity
import bartku.promptly.mobile.data.db.ConversationEntity
import bartku.promptly.mobile.data.db.MessageEntity
import bartku.promptly.mobile.data.db.PromptlyDatabase
import java.text.Normalizer
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map

enum class ConversationKind {
    CHAT,
    IMAGE,
    MIXED,
}

data class ConversationSummary(
    val id: String,
    val title: String,
    val updatedAt: Long,
    val providerId: String? = null,
    val accountId: String? = null,
    val modelId: String? = null,
    val hasChatTurns: Boolean = false,
    val hasImageTurns: Boolean = false,
    val kind: ConversationKind = ConversationKind.CHAT,
    val webSearchEnabled: Boolean? = null,
    val imageAspect: String? = null,
    val imageResolution: String? = null,
    val imageQuality: String? = null,
    val pinned: Boolean = false,
)

enum class StoredMessageRole {
    USER,
    ASSISTANT,
}

enum class StoredMessageStatus {
    COMPLETE,
    STOPPED,
    ERROR,
    STREAMING,
}

data class StoredAttachment(
    val id: String,
    val kind: AttachmentKind,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val imageBytes: ByteArray? = null,
    val text: String? = null,
    val sourceLabel: String? = null,
)

data class StoredAttachmentInput(
    val id: String,
    val kind: AttachmentKind,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val imageBytes: ByteArray? = null,
    val text: String? = null,
    val sourceLabel: String? = null,
)

data class StoredMessageUsage(
    val inputTokens: Int? = null,
    val outputTokens: Int? = null,
    val elapsedMs: Long? = null,
    val costUsd: Double? = null,
) {
    val hasAnyData: Boolean
        get() = inputTokens != null || outputTokens != null || elapsedMs != null || costUsd != null
}

data class StoredMessage(
    val id: String,
    val role: StoredMessageRole,
    val text: String,
    val status: StoredMessageStatus,
    val errorText: String?,
    val attachments: List<StoredAttachment>,
    val usage: StoredMessageUsage = StoredMessageUsage(),
)

class ConversationRepository(
    private val database: PromptlyDatabase,
    private val attachmentStore: AttachmentStore,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val _clearEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val clearEvents: SharedFlow<Unit> = _clearEvents.asSharedFlow()

    fun observeConversations(): Flow<List<ConversationSummary>> =
        database.conversationDao().observeAll().map { conversations ->
            conversations.map { it.toSummary() }
        }

    suspend fun searchConversations(query: String): List<ConversationSummary> {
        val normalizedQuery = normalizeSearchText(query)
        if (normalizedQuery.isEmpty()) return emptyList()
        val conversations = database.conversationDao().all()
        val matchingMessageIds = if (normalizedQuery.isEmpty()) {
            emptySet()
        } else {
            database.messageDao().allMessageTexts()
                .asSequence()
                .filter { normalizeSearchText(it.text).contains(normalizedQuery) }
                .map { it.conversationId }
                .toSet()
        }
        return conversations
            .filter { conversation ->
                normalizeSearchText(conversation.title).contains(normalizedQuery) ||
                    conversation.id in matchingMessageIds
            }
            .sortedWith(
                compareByDescending<ConversationEntity> { it.pinned }
                    .thenByDescending { it.updatedAt },
            )
            .map { it.toSummary() }
    }

    private fun ConversationEntity.toSummary(): ConversationSummary = ConversationSummary(
        id = id,
        title = title,
        updatedAt = updatedAt,
        providerId = providerId,
        accountId = accountId,
        modelId = modelId,
        hasChatTurns = hasChatTurns,
        hasImageTurns = hasImageTurns,
        webSearchEnabled = webSearchEnabled,
        imageAspect = imageAspect,
        imageResolution = imageResolution,
        imageQuality = imageQuality,
        pinned = pinned,
    )

    suspend fun createConversation(
        id: String = UUID.randomUUID().toString(),
        title: String,
        providerId: String?,
        accountId: String?,
        modelId: String?,
    ): String {
        val now = clock()
        database.conversationDao().upsert(
            ConversationEntity(
                id = id,
                title = title,
                providerId = providerId,
                accountId = accountId,
                modelId = modelId,
                createdAt = now,
                updatedAt = now,
            ),
        )
        return id
    }

    suspend fun ensureConversation(
        id: String,
        title: String,
        providerId: String?,
        accountId: String?,
        modelId: String?,
    ) {
        if (database.conversationDao().find(id) != null) return
        val now = clock()
        database.conversationDao().upsert(
            ConversationEntity(
                id = id,
                title = title,
                providerId = providerId,
                accountId = accountId,
                modelId = modelId,
                createdAt = now,
                updatedAt = now,
            ),
        )
    }

    suspend fun updateConversationModel(
        conversationId: String,
        providerId: String?,
        accountId: String?,
        modelId: String?,
    ) {
        database.conversationDao().updateModel(
            id = conversationId,
            providerId = providerId,
            accountId = accountId,
            modelId = modelId,
            updatedAt = clock(),
        )
    }

    suspend fun updateConversationWebSearch(conversationId: String, enabled: Boolean) {
        database.conversationDao().updateWebSearch(conversationId, enabled, clock())
    }

    suspend fun updateConversationImageSettings(
        conversationId: String,
        aspect: String?,
        resolution: String?,
        quality: String?,
    ) {
        database.conversationDao().updateImageSettings(
            id = conversationId,
            aspect = aspect,
            resolution = resolution,
            quality = quality,
        )
    }

    suspend fun markChatTurn(conversationId: String) {
        database.conversationDao().markChatTurn(conversationId, clock())
    }

    suspend fun markImageTurn(conversationId: String) {
        database.conversationDao().markImageTurn(conversationId, clock())
    }

    suspend fun appendMessage(
        conversationId: String,
        messageId: String = UUID.randomUUID().toString(),
        role: StoredMessageRole,
        text: String,
        status: StoredMessageStatus,
        attachments: List<StoredAttachmentInput> = emptyList(),
    ): StoredMessage {
        val attachmentEntities = mutableListOf<AttachmentEntity>()
        val storedAttachments = mutableListOf<StoredAttachment>()

        attachments.forEach { input ->
            val attachmentId = input.id
            val localPath = if (input.kind == AttachmentKind.IMAGE && input.imageBytes != null) {
                attachmentStore.saveImage(
                    conversationId = conversationId,
                    messageId = messageId,
                    attachmentId = attachmentId,
                    bytes = input.imageBytes,
                )
            } else {
                null
            }
            attachmentEntities += AttachmentEntity(
                id = attachmentId,
                messageId = messageId,
                kind = input.kind.name,
                displayName = input.displayName,
                mimeType = input.mimeType,
                sizeBytes = input.sizeBytes,
                localPath = localPath,
                textContent = input.text,
                sourceLabel = input.sourceLabel,
            )
            storedAttachments += StoredAttachment(
                id = attachmentId,
                kind = input.kind,
                displayName = input.displayName,
                mimeType = input.mimeType,
                sizeBytes = input.sizeBytes,
                imageBytes = input.imageBytes,
                text = input.text,
                sourceLabel = input.sourceLabel,
            )
        }

        database.withTransaction {
            val sequence = database.messageDao().maxSequence(conversationId) + 1
            database.messageDao().insert(
                MessageEntity(
                    id = messageId,
                    conversationId = conversationId,
                    role = role.name,
                    text = text,
                    status = status.name,
                    errorText = null,
                    createdAt = clock(),
                    sequence = sequence,
                ),
            )
            if (attachmentEntities.isNotEmpty()) {
                database.attachmentDao().insertAll(attachmentEntities)
            }
            database.conversationDao().touch(conversationId, clock())
        }

        return StoredMessage(
            id = messageId,
            role = role,
            text = text,
            status = status,
            errorText = null,
            attachments = storedAttachments,
        )
    }

    suspend fun updateMessage(
        conversationId: String,
        messageId: String,
        text: String,
        status: StoredMessageStatus,
        errorText: String?,
    ) {
        database.withTransaction {
            database.messageDao().update(
                id = messageId,
                text = text,
                status = status.name,
                errorText = errorText,
            )
            database.conversationDao().touch(conversationId, clock())
        }
    }

    suspend fun completeMessageWithAttachments(
        conversationId: String,
        messageId: String,
        attachments: List<StoredAttachmentInput>,
        text: String = "",
        status: StoredMessageStatus = StoredMessageStatus.COMPLETE,
        errorText: String? = null,
        usage: StoredMessageUsage = StoredMessageUsage(),
    ) {
        val attachmentEntities = prepareAttachmentEntities(
            conversationId = conversationId,
            messageId = messageId,
            attachments = attachments,
        )
        database.withTransaction {
            database.messageDao().update(
                id = messageId,
                text = text,
                status = status.name,
                errorText = errorText,
            )
            database.messageDao().updateUsage(
                id = messageId,
                inputTokens = usage.inputTokens,
                outputTokens = usage.outputTokens,
                elapsedMs = usage.elapsedMs,
                costUsd = usage.costUsd,
            )
            database.attachmentDao().deleteForMessage(messageId)
            if (attachmentEntities.isNotEmpty()) {
                database.attachmentDao().insertAll(attachmentEntities)
            }
            database.conversationDao().touch(conversationId, clock())
        }
    }

    private suspend fun prepareAttachmentEntities(
        conversationId: String,
        messageId: String,
        attachments: List<StoredAttachmentInput>,
    ): List<AttachmentEntity> = attachments.map { input ->
        val attachmentId = input.id
        val localPath = if (input.kind == AttachmentKind.IMAGE && input.imageBytes != null) {
            attachmentStore.saveImage(
                conversationId = conversationId,
                messageId = messageId,
                attachmentId = attachmentId,
                bytes = input.imageBytes,
            )
        } else {
            null
        }
        AttachmentEntity(
            id = attachmentId,
            messageId = messageId,
            kind = input.kind.name,
            displayName = input.displayName,
            mimeType = input.mimeType,
            sizeBytes = input.sizeBytes,
            localPath = localPath,
            textContent = input.text,
            sourceLabel = input.sourceLabel,
        )
    }

    suspend fun messages(conversationId: String): List<StoredMessage> {
        val messages = database.messageDao().forConversation(conversationId)
        return messages.map { message ->
            val attachments = database.attachmentDao().forMessage(message.id).mapNotNull { entity ->
                val kind = runCatching { AttachmentKind.valueOf(entity.kind) }.getOrNull()
                    ?: return@mapNotNull null
                StoredAttachment(
                    id = entity.id,
                    kind = kind,
                    displayName = entity.displayName,
                    mimeType = entity.mimeType,
                    sizeBytes = entity.sizeBytes,
                    imageBytes = entity.localPath?.let { attachmentStore.readImage(it) },
                    text = entity.textContent,
                    sourceLabel = entity.sourceLabel,
                )
            }
            StoredMessage(
                id = message.id,
                role = runCatching { StoredMessageRole.valueOf(message.role) }
                    .getOrDefault(StoredMessageRole.ASSISTANT),
                text = message.text,
                status = runCatching { StoredMessageStatus.valueOf(message.status) }
                    .getOrDefault(StoredMessageStatus.COMPLETE),
                errorText = message.errorText,
                attachments = attachments,
                usage = StoredMessageUsage(
                    inputTokens = message.inputTokens,
                    outputTokens = message.outputTokens,
                    elapsedMs = message.elapsedMs,
                    costUsd = message.costUsd,
                ),
            )
        }
    }

    suspend fun conversationSummary(conversationId: String): ConversationSummary? =
        database.conversationDao().find(conversationId)?.toSummary()

    suspend fun updateUserMessage(conversationId: String, messageId: String, text: String) {
        database.withTransaction {
            database.messageDao().updateText(messageId, text)
            database.conversationDao().touch(conversationId, clock())
        }
    }

    suspend fun deleteMessage(conversationId: String, messageId: String) {
        database.withTransaction {
            database.messageDao().delete(messageId)
            database.conversationDao().touch(conversationId, clock())
        }
    }

    suspend fun renameConversation(conversationId: String, title: String) {
        database.conversationDao().rename(
            id = conversationId,
            title = title,
            updatedAt = clock(),
        )
    }

    suspend fun setPinned(conversationId: String, pinned: Boolean) {
        database.conversationDao().setPinned(conversationId, pinned)
    }

    suspend fun deleteConversation(conversationId: String) {
        database.conversationDao().delete(conversationId)
        attachmentStore.deleteConversation(conversationId)
    }

    suspend fun clearAll() {
        database.conversationDao().clear()
        attachmentStore.clear()
        _clearEvents.tryEmit(Unit)
    }

    suspend fun markStreamingMessagesAsStopped() {
        database.messageDao().markStreamingAsStopped()
    }
}

internal fun normalizeSearchText(value: String): String {
    val lower = value.lowercase(Locale.ROOT)
    val mapped = buildString(lower.length) {
        lower.forEach { char ->
            append(
                when (char) {
                    'ą' -> 'a'
                    'ć' -> 'c'
                    'ę' -> 'e'
                    'ł' -> 'l'
                    'ń' -> 'n'
                    'ó' -> 'o'
                    'ś' -> 's'
                    'ź' -> 'z'
                    'ż' -> 'z'
                    else -> char
                },
            )
        }
    }
    return Normalizer.normalize(mapped, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
}
