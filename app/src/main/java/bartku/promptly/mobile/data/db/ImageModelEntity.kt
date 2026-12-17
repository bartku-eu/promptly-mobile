package bartku.promptly.mobile.data.db

import androidx.room.Entity

@Entity(tableName = "image_models", primaryKeys = ["providerId", "modelId"])
data class ImageModelEntity(
    val providerId: String,
    val modelId: String,
    val displayName: String,
    val description: String?,
    val supportsReferenceImages: Boolean,
    val minReferenceImages: Int,
    val aspectRatios: String,
    val resolutions: String,
    val qualities: String,
    val maxImages: Int,
    val costs: String,
    val costMatrix: String,
    val sizeMultipliers: String,
    val fetchedAt: Long,
)
