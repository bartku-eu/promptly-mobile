package bartku.promptly.mobile.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [AccountEntity::class, ModelEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class PromptlyDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun modelDao(): ModelDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE models ADD COLUMN effortValues TEXT")
                database.execSQL("ALTER TABLE models ADD COLUMN defaultEffort TEXT")
            }
        }
    }
}
