package bartku.promptly.mobile.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val providerId: String?,
    val accountId: String?,
    val modelId: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val hasChatTurns: Boolean = false,
    val hasImageTurns: Boolean = false,
    val webSearchEnabled: Boolean? = null,
    val imageAspect: String? = null,
    val imageResolution: String? = null,
    val imageQuality: String? = null,
    val pinned: Boolean = false,
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("conversationId")],
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val role: String,
    val text: String,
    val status: String,
    val errorText: String?,
    val createdAt: Long,
    val sequence: Long,
    val inputTokens: Int? = null,
    val outputTokens: Int? = null,
    val elapsedMs: Long? = null,
    val costUsd: Double? = null,
)

@Entity(
    tableName = "attachments",
    foreignKeys = [
        ForeignKey(
            entity = MessageEntity::class,
            parentColumns = ["id"],
            childColumns = ["messageId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("messageId")],
)
data class AttachmentEntity(
    @PrimaryKey val id: String,
    val messageId: String,
    val kind: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val localPath: String?,
    val textContent: String?,
    val sourceLabel: String? = null,
)
