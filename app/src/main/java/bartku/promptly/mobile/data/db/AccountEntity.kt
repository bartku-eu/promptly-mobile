package bartku.promptly.mobile.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: String,
    val providerId: String,
    val label: String,
    val authMethod: String,
    val status: String,
    val createdAt: Long,
    val lastValidatedAt: Long?,
)
