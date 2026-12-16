package bartku.promptly.mobile.application.attachment

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import java.io.ByteArrayOutputStream
import kotlin.math.max

data class NormalizedImage(
    val bytes: ByteArray,
    val mimeType: String,
)

/**
 * Downsizes generated images for vision model history so large outputs do not
 * bloat request bodies or exceed provider image limits. The stored original
 * used by the chat UI is left untouched.
 */
object ImageInputNormalizer {
    private const val MAX_PASSTHROUGH_BYTES = 2 * 1024 * 1024

    fun normalize(bytes: ByteArray, mimeType: String): NormalizedImage {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return NormalizedImage(bytes, mimeType)
        }
        val longestSide = max(bounds.outWidth, bounds.outHeight)
        if (
            longestSide <= AttachmentLimits.MAX_IMAGE_DIMENSION &&
            bytes.size <= MAX_PASSTHROUGH_BYTES
        ) {
            return NormalizedImage(bytes, mimeType)
        }

        var sample = 1
        while (
            longestSide / (sample * 2) >= AttachmentLimits.MAX_IMAGE_DIMENSION
        ) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        var bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            ?: return NormalizedImage(bytes, mimeType)
        val maxDimension = max(bitmap.width, bitmap.height)
        if (maxDimension > AttachmentLimits.MAX_IMAGE_DIMENSION) {
            val scale = AttachmentLimits.MAX_IMAGE_DIMENSION.toFloat() /
                maxDimension.toFloat()
            val scaled = Bitmap.createScaledBitmap(
                bitmap,
                max(1, (bitmap.width * scale).toInt()),
                max(1, (bitmap.height * scale).toInt()),
                true,
            )
            if (scaled !== bitmap) bitmap.recycle()
            bitmap = scaled
        }

        val format = when {
            mimeType.equals("image/png", ignoreCase = true) -> Bitmap.CompressFormat.PNG
            mimeType.equals("image/webp", ignoreCase = true) &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
                Bitmap.CompressFormat.WEBP_LOSSY

            mimeType.equals("image/webp", ignoreCase = true) -> {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            else -> Bitmap.CompressFormat.JPEG
        }
        val outputMime = when (format) {
            Bitmap.CompressFormat.PNG -> "image/png"
            Bitmap.CompressFormat.WEBP_LOSSY, Bitmap.CompressFormat.WEBP -> "image/webp"
            else -> "image/jpeg"
        }
        val output = ByteArrayOutputStream()
        val quality = if (format == Bitmap.CompressFormat.PNG) 100 else 85
        val compressed = bitmap.compress(format, quality, output)
        bitmap.recycle()
        val outputBytes = output.toByteArray()
        if (!compressed || outputBytes.isEmpty()) {
            return NormalizedImage(bytes, mimeType)
        }
        return NormalizedImage(outputBytes, outputMime)
    }
}
