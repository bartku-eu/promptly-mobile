package bartku.promptly.mobile.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [AccountEntity::class, ModelEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class PromptlyDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun modelDao(): ModelDao
}
