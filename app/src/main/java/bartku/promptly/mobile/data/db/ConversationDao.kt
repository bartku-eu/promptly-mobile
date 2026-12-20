package bartku.promptly.mobile.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversations ORDER BY pinned DESC, updatedAt DESC")
    fun observeAll(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations ORDER BY pinned DESC, updatedAt DESC")
    suspend fun all(): List<ConversationEntity>

    @Query("SELECT * FROM conversations WHERE id = :id")
    suspend fun find(id: String): ConversationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(conversation: ConversationEntity)

    @Query("UPDATE conversations SET title = :title, updatedAt = :updatedAt WHERE id = :id")
    suspend fun rename(id: String, title: String, updatedAt: Long)

    @Query("UPDATE conversations SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean)

    @Query(
        "UPDATE conversations SET providerId = :providerId, accountId = :accountId, " +
            "modelId = :modelId, updatedAt = :updatedAt WHERE id = :id",
    )
    suspend fun updateModel(
        id: String,
        providerId: String?,
        accountId: String?,
        modelId: String?,
        updatedAt: Long,
    )

    @Query("UPDATE conversations SET updatedAt = :updatedAt WHERE id = :id")
    suspend fun touch(id: String, updatedAt: Long)

    @Query("UPDATE conversations SET hasChatTurns = 1, updatedAt = :updatedAt WHERE id = :id")
    suspend fun markChatTurn(id: String, updatedAt: Long)

    @Query("UPDATE conversations SET hasImageTurns = 1, updatedAt = :updatedAt WHERE id = :id")
    suspend fun markImageTurn(id: String, updatedAt: Long)

    @Query("UPDATE conversations SET webSearchEnabled = :enabled, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateWebSearch(id: String, enabled: Boolean, updatedAt: Long)

    @Query(
        "UPDATE conversations SET imageAspect = :aspect, imageResolution = :resolution, " +
            "imageQuality = :quality WHERE id = :id",
    )
    suspend fun updateImageSettings(
        id: String,
        aspect: String?,
        resolution: String?,
        quality: String?,
    )

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM conversations")
    suspend fun clear()
}
