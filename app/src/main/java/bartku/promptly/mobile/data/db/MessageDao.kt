package bartku.promptly.mobile.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class MessageTextRow(
    val conversationId: String,
    val text: String,
)

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY sequence")
    fun observeForConversation(conversationId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY sequence")
    suspend fun forConversation(conversationId: String): List<MessageEntity>

    @Query("SELECT conversationId, text FROM messages")
    suspend fun allMessageTexts(): List<MessageTextRow>

    @Query("SELECT COALESCE(MAX(sequence), 0) FROM messages WHERE conversationId = :conversationId")
    suspend fun maxSequence(conversationId: String): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: MessageEntity)

    @Query(
        "UPDATE messages SET text = :text, status = :status, errorText = :errorText " +
            "WHERE id = :id",
    )
    suspend fun update(id: String, text: String, status: String, errorText: String?)

    @Query("UPDATE messages SET text = :text WHERE id = :id")
    suspend fun updateText(id: String, text: String)

    @Query(
        "UPDATE messages SET inputTokens = :inputTokens, outputTokens = :outputTokens, " +
            "elapsedMs = :elapsedMs, costUsd = :costUsd WHERE id = :id",
    )
    suspend fun updateUsage(
        id: String,
        inputTokens: Int?,
        outputTokens: Int?,
        elapsedMs: Long?,
        costUsd: Double?,
    )

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun delete(id: String)

    @Query("UPDATE messages SET status = 'STOPPED' WHERE status = 'STREAMING'")
    suspend fun markStreamingAsStopped()

    @Query("DELETE FROM messages WHERE conversationId = :conversationId")
    suspend fun deleteForConversation(conversationId: String)

    @Query("DELETE FROM messages")
    suspend fun clear()
}
