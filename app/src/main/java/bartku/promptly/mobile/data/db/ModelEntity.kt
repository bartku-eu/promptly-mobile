package bartku.promptly.mobile.data.db

import androidx.room.Entity

@Entity(tableName = "models", primaryKeys = ["providerId", "modelId"])
data class ModelEntity(
    val providerId: String,
    val modelId: String,
    val displayName: String,
    val description: String?,
    val contextWindow: Long?,
    val maxOutputTokens: Long?,
    val inputModalities: String,
    val capabilities: String,
    val effortValues: String? = null,
    val defaultEffort: String? = null,
    val inputCostPerMillionUsd: Double? = null,
    val outputCostPerMillionUsd: Double? = null,
    val fetchedAt: Long,
)
