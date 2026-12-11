package bartku.promptly.mobile.application.attachment

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.Charset
import kotlin.math.max
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class AttachmentKind {
    IMAGE,
    DOCUMENT,
}

sealed interface PreparedAttachment {
    val displayName: String
    val mimeType: String
    val sizeBytes: Long

    data class Image(
        val bytes: ByteArray,
        override val mimeType: String,
        override val displayName: String,
        override val sizeBytes: Long,
    ) : PreparedAttachment

    data class Document(
        val text: String,
        override val mimeType: String,
        override val displayName: String,
        override val sizeBytes: Long,
    ) : PreparedAttachment
}

sealed interface AttachmentFailure {
    data object UnsupportedType : AttachmentFailure
    data object TooLarge : AttachmentFailure
    data object Unreadable : AttachmentFailure
    data object PdfEncrypted : AttachmentFailure
    data object PdfNoText : AttachmentFailure
    data class PdfTooManyPages(val maxPages: Int) : AttachmentFailure
    data object TextTooLong : AttachmentFailure
}

sealed interface AttachmentPreparation {
    data class Success(val attachment: PreparedAttachment) : AttachmentPreparation
    data class Failure(val reason: AttachmentFailure) : AttachmentPreparation
}

object AttachmentLimits {
    const val MAX_IMAGE_BYTES: Long = 10L * 1024L * 1024L
    const val MAX_DOCUMENT_BYTES: Long = 10L * 1024L * 1024L
    const val MAX_TEXT_BYTES: Long = 1L * 1024L * 1024L
    const val MAX_TEXT_CHARS = 200_000
    const val MAX_IMAGE_DIMENSION = 2048
    const val MAX_PDF_PAGES = 50
    const val MAX_IMAGES_PER_MESSAGE = 4
    const val MAX_DOCUMENTS_PER_MESSAGE = 4
    const val MAX_ATTACHMENTS = 6
}

class AttachmentProcessor(private val context: Context) {
    private val resolver = context.contentResolver

    suspend fun prepare(uri: Uri): AttachmentPreparation = withContext(Dispatchers.IO) {
        try {
            val metadata = metadata(uri)
            val declaredMime = resolver.getType(uri)?.lowercase()
            val mime = if (declaredMime == null || declaredMime == "application/octet-stream") {
                mimeFromName(metadata.name)
            } else {
                declaredMime
            }
            val extension = metadata.name.substringAfterLast('.', "").lowercase()

            when {
                isImage(mime, extension) -> prepareImage(uri, mime, metadata)
                isPdf(mime, extension) -> preparePdf(uri, metadata)
                isText(mime, extension) -> prepareText(uri, mime, metadata)
                else -> AttachmentPreparation.Failure(AttachmentFailure.UnsupportedType)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            AttachmentPreparation.Failure(AttachmentFailure.Unreadable)
        }
    }

    private fun prepareImage(
        uri: Uri,
        mime: String,
        metadata: AttachmentMetadata,
    ): AttachmentPreparation {
        if (metadata.size != null && metadata.size > AttachmentLimits.MAX_IMAGE_BYTES) {
            return AttachmentPreparation.Failure(AttachmentFailure.TooLarge)
        }
        val bytes = when (val read = readBytes(uri, AttachmentLimits.MAX_IMAGE_BYTES)) {
            is ReadResult.Ok -> read.bytes
            ReadResult.TooLarge -> return AttachmentPreparation.Failure(AttachmentFailure.TooLarge)
            ReadResult.Failed -> return AttachmentPreparation.Failure(AttachmentFailure.Unreadable)
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return AttachmentPreparation.Failure(AttachmentFailure.Unreadable)
        }

        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >=
            AttachmentLimits.MAX_IMAGE_DIMENSION
        ) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        var bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            ?: return AttachmentPreparation.Failure(AttachmentFailure.Unreadable)

        if (mime == "image/jpeg") {
            bitmap = applyOrientation(bitmap, exifOrientation(bytes))
        }
        val maxDimension = max(bitmap.width, bitmap.height)
        if (maxDimension > AttachmentLimits.MAX_IMAGE_DIMENSION) {
            val scale = AttachmentLimits.MAX_IMAGE_DIMENSION.toFloat() / maxDimension.toFloat()
            val scaled = Bitmap.createScaledBitmap(
                bitmap,
                max(1, (bitmap.width * scale).toInt()),
                max(1, (bitmap.height * scale).toInt()),
                true,
            )
            if (scaled !== bitmap) bitmap.recycle()
            bitmap = scaled
        }

        val format = when (mime) {
            "image/png" -> Bitmap.CompressFormat.PNG
            "image/webp" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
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
        if (!compressed) return AttachmentPreparation.Failure(AttachmentFailure.Unreadable)
        val outputBytes = output.toByteArray()
        if (outputBytes.isEmpty()) return AttachmentPreparation.Failure(AttachmentFailure.Unreadable)

        return AttachmentPreparation.Success(
            PreparedAttachment.Image(
                bytes = outputBytes,
                mimeType = outputMime,
                displayName = metadata.name,
                sizeBytes = outputBytes.size.toLong(),
            ),
        )
    }

    private fun prepareText(
        uri: Uri,
        mime: String,
        metadata: AttachmentMetadata,
    ): AttachmentPreparation {
        if (metadata.size != null && metadata.size > AttachmentLimits.MAX_TEXT_BYTES) {
            return AttachmentPreparation.Failure(AttachmentFailure.TooLarge)
        }
        val bytes = when (val read = readBytes(uri, AttachmentLimits.MAX_TEXT_BYTES)) {
            is ReadResult.Ok -> read.bytes
            ReadResult.TooLarge -> return AttachmentPreparation.Failure(AttachmentFailure.TooLarge)
            ReadResult.Failed -> return AttachmentPreparation.Failure(AttachmentFailure.Unreadable)
        }
        val text = runCatching { decodeText(bytes) }.getOrNull()
            ?: return AttachmentPreparation.Failure(AttachmentFailure.Unreadable)
        if (text.any { it == '\u0000' }) {
            return AttachmentPreparation.Failure(AttachmentFailure.Unreadable)
        }
        val trimmed = text.trim()
        if (trimmed.isBlank()) {
            return AttachmentPreparation.Failure(AttachmentFailure.Unreadable)
        }
        if (trimmed.length > AttachmentLimits.MAX_TEXT_CHARS) {
            return AttachmentPreparation.Failure(AttachmentFailure.TextTooLong)
        }
        return AttachmentPreparation.Success(
            PreparedAttachment.Document(
                text = trimmed,
                mimeType = mime.ifBlank { "text/plain" },
                displayName = metadata.name,
                sizeBytes = metadata.size ?: bytes.size.toLong(),
            ),
        )
    }

    private fun preparePdf(
        uri: Uri,
        metadata: AttachmentMetadata,
    ): AttachmentPreparation {
        if (metadata.size != null && metadata.size > AttachmentLimits.MAX_DOCUMENT_BYTES) {
            return AttachmentPreparation.Failure(AttachmentFailure.TooLarge)
        }
        val bytes = when (val read = readBytes(uri, AttachmentLimits.MAX_DOCUMENT_BYTES)) {
            is ReadResult.Ok -> read.bytes
            ReadResult.TooLarge -> return AttachmentPreparation.Failure(AttachmentFailure.TooLarge)
            ReadResult.Failed -> return AttachmentPreparation.Failure(AttachmentFailure.Unreadable)
        }

        val document = try {
            PDDocument.load(bytes)
        } catch (error: InvalidPasswordException) {
            return AttachmentPreparation.Failure(AttachmentFailure.PdfEncrypted)
        } catch (error: Exception) {
            return AttachmentPreparation.Failure(AttachmentFailure.Unreadable)
        }

        return document.use {
            if (it.isEncrypted) {
                return@use AttachmentPreparation.Failure(AttachmentFailure.PdfEncrypted)
            }
            if (it.numberOfPages > AttachmentLimits.MAX_PDF_PAGES) {
                return@use AttachmentPreparation.Failure(
                    AttachmentFailure.PdfTooManyPages(AttachmentLimits.MAX_PDF_PAGES),
                )
            }
            val text = runCatching {
                PDFTextStripper().getText(it)
            }.getOrNull().orEmpty()
            if (text.isBlank()) {
                return@use AttachmentPreparation.Failure(AttachmentFailure.PdfNoText)
            }
            val trimmed = text.trim()
            if (trimmed.length > AttachmentLimits.MAX_TEXT_CHARS) {
                return@use AttachmentPreparation.Failure(AttachmentFailure.TextTooLong)
            }
            AttachmentPreparation.Success(
                PreparedAttachment.Document(
                    text = trimmed,
                    mimeType = "application/pdf",
                    displayName = metadata.name,
                    sizeBytes = metadata.size ?: bytes.size.toLong(),
                ),
            )
        }
    }

    private fun metadata(uri: Uri): AttachmentMetadata {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "attachment"
        var size: Long? = null
        runCatching {
            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIndex >= 0) {
                        cursor.getString(nameIndex)?.takeIf { it.isNotBlank() }?.let { name = it }
                    }
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                        size = cursor.getLong(sizeIndex).takeIf { it >= 0 }
                    }
                }
            }
        }
        return AttachmentMetadata(name = name, size = size)
    }

    private fun readBytes(uri: Uri, limit: Long): ReadResult {
        val input: InputStream = resolver.openInputStream(uri)
            ?: return ReadResult.Failed
        return input.use {
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            var total = 0L
            while (true) {
                val read = it.read(buffer)
                if (read < 0) break
                total += read
                if (total > limit) return@use ReadResult.TooLarge
                output.write(buffer, 0, read)
            }
            ReadResult.Ok(output.toByteArray())
        }
    }

    private fun exifOrientation(bytes: ByteArray): Int = runCatching {
        ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
        )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    private fun applyOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.setRotate(180f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
            else -> return bitmap
        }
        val rotated = Bitmap.createBitmap(
            bitmap,
            0,
            0,
            bitmap.width,
            bitmap.height,
            matrix,
            true,
        )
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    private fun decodeText(bytes: ByteArray): String {
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        return String(bytes, Charsets.UTF_8)
    }

    private fun isImage(mime: String, extension: String): Boolean =
        mime == "image/jpeg" ||
            mime == "image/jpg" ||
            mime == "image/png" ||
            mime == "image/webp" ||
            extension in setOf("jpg", "jpeg", "png", "webp")

    private fun isPdf(mime: String, extension: String): Boolean =
        mime == "application/pdf" || extension == "pdf"

    private fun isText(mime: String, extension: String): Boolean =
        mime.startsWith("text/") ||
            mime in TEXT_MIME_TYPES ||
            extension in TEXT_EXTENSIONS

    private fun mimeFromName(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "pdf" -> "application/pdf"
        "json" -> "application/json"
        "xml" -> "application/xml"
        "yaml", "yml" -> "application/yaml"
        else -> ""
    }

    private data class AttachmentMetadata(
        val name: String,
        val size: Long?,
    )

    private sealed interface ReadResult {
        data class Ok(val bytes: ByteArray) : ReadResult
        data object TooLarge : ReadResult
        data object Failed : ReadResult
    }

    private companion object {
        val TEXT_MIME_TYPES = setOf(
            "application/json",
            "application/xml",
            "application/x-yaml",
            "application/yaml",
            "application/javascript",
            "application/x-javascript",
            "application/x-sh",
            "application/graphql",
            "application/sql",
        )
        val TEXT_EXTENSIONS = setOf(
            "txt", "text", "md", "markdown", "json", "yaml", "yml", "csv", "tsv",
            "xml", "html", "htm", "css", "scss", "js", "mjs", "ts", "jsx", "tsx",
            "kt", "kts", "java", "py", "rb", "go", "rs", "c", "h", "cpp", "hpp",
            "cs", "php", "sh", "bash", "zsh", "sql", "toml", "ini", "cfg", "conf",
            "properties", "gradle", "log", "tex", "r", "swift", "m", "mm", "pl",
            "lua", "dockerfile", "makefile", "gitignore",
        )
    }
}
