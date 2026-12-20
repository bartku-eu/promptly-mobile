package bartku.promptly.mobile.feature.chat

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import bartku.promptly.mobile.R
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Shares cached copies of generated files through the Android share sheet.
 * Only files inside the app's cache/files directories are exposed through the
 * non-exported [FileProvider].
 */
object ShareUtils {
    private const val SHARED_DIR = "shared"
    private const val MAX_CACHE_AGE_MS = 24L * 60L * 60L * 1000L

    fun shareBytes(
        context: Context,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
    ): Boolean {
        val directory = File(context.cacheDir, SHARED_DIR)
        if (!directory.exists()) directory.mkdirs()
        val staleBefore = System.currentTimeMillis() - MAX_CACHE_AGE_MS
        directory.listFiles()?.forEach { file ->
            if (file.lastModified() < staleBefore) runCatching { file.delete() }
        }
        val safeName = sanitizeName(fileName)
        val file = File(directory, "${System.currentTimeMillis()}_$safeName")
        return runCatching {
            file.writeBytes(bytes)
            shareFile(context, file, mimeType)
        }.getOrDefault(false)
    }

    fun shareFile(
        context: Context,
        file: File,
        mimeType: String = mimeTypeFor(file.name),
    ): Boolean {
        if (!file.isFile) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val send = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newUri(context.contentResolver, file.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(
                send,
                context.getString(R.string.share_sheet_title),
            )
            if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    suspend fun writeBytesToUri(context: Context, uri: Uri, bytes: ByteArray): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val stream = context.contentResolver.openOutputStream(uri)
                    ?: return@runCatching false
                stream.use { it.write(bytes) }
                true
            }.getOrDefault(false)
        }

    fun sanitizeName(raw: String): String {
        val cleaned = raw
            .trim()
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[\\u0000-\\u001F:*?\"<>|]"), "_")
            .trim()
            .trim('.')
            .take(120)
        return cleaned.ifBlank { "promptly-file.txt" }
    }

    fun mimeTypeFor(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase()) {
        "md", "markdown" -> "text/markdown"
        "txt", "log", "kt", "kts", "java", "py", "sh", "sql", "csv", "xml", "yaml", "yml" ->
            "text/plain"
        "json" -> "application/json"
        "html", "htm" -> "text/html"
        "css" -> "text/css"
        "js" -> "text/javascript"
        "ts" -> "text/typescript"
        "pdf" -> "application/pdf"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        else -> "application/octet-stream"
    }
}
