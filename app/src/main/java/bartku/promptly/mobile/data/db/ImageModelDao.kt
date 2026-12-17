package bartku.promptly.mobile.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ImageModelDao {
    @Query("SELECT * FROM image_models ORDER BY providerId, displayName")
    fun observeAll(): Flow<List<ImageModelEntity>>

    @Query("SELECT * FROM image_models WHERE providerId = :providerId ORDER BY displayName")
    suspend fun forProvider(providerId: String): List<ImageModelEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(models: List<ImageModelEntity>)

    @Query("DELETE FROM image_models WHERE providerId = :providerId")
    suspend fun deleteForProvider(providerId: String)
}
