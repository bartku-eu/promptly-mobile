package bartku.promptly.mobile.data.workspace

import bartku.promptly.mobile.data.conversation.normalizeSearchText
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class WorkspaceDocument(
    val name: String,
    val sizeBytes: Long,
    val updatedAt: Long,
)

/**
 * Simple private on-device document workspace. Documents are stored as plain
 * files under `filesDir/workspace`; no network access is involved.
 */
class WorkspaceRepository(
    private val root: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun listDocuments(): List<WorkspaceDocument> = withContext(ioDispatcher) {
        ensureRoot()
        root.listFiles()
            .orEmpty()
            .filter { it.isFile }
            .map { file ->
                WorkspaceDocument(
                    name = file.name,
                    sizeBytes = file.length(),
                    updatedAt = file.lastModified(),
                )
            }
            .sortedWith(
                compareByDescending<WorkspaceDocument> { it.updatedAt }
                    .thenBy { it.name.lowercase() },
            )
    }

    suspend fun search(query: String): List<WorkspaceDocument> = withContext(ioDispatcher) {
        ensureRoot()
        val normalized = normalizeSearchText(query)
        if (normalized.isBlank()) {
            return@withContext listDocuments()
        }
        root.listFiles()
            .orEmpty()
            .filter { it.isFile }
            .filter { file ->
                normalizeSearchText(file.name).contains(normalized) ||
                    normalizeSearchText(runCatching { file.readText() }.getOrDefault(""))
                        .contains(normalized)
            }
            .map { file ->
                WorkspaceDocument(
                    name = file.name,
                    sizeBytes = file.length(),
                    updatedAt = file.lastModified(),
                )
            }
            .sortedWith(
                compareByDescending<WorkspaceDocument> { it.updatedAt }
                    .thenBy { it.name.lowercase() },
            )
    }

    suspend fun read(name: String): String? = withContext(ioDispatcher) {
        val file = resolve(name) ?: return@withContext null
        if (!file.isFile) return@withContext null
        runCatching { file.readText() }.getOrNull()
    }

    suspend fun readBytes(name: String): ByteArray? = withContext(ioDispatcher) {
        val file = resolve(name) ?: return@withContext null
        if (!file.isFile) return@withContext null
        runCatching { file.readBytes() }.getOrNull()
    }

    suspend fun save(name: String, content: String): String = withContext(ioDispatcher) {
        ensureRoot()
        val safeName = sanitizeFileName(name)
        val file = File(root, safeName)
        file.writeText(content)
        safeName
    }

    suspend fun rename(oldName: String, newName: String): String? = withContext(ioDispatcher) {
        val source = resolve(oldName) ?: return@withContext null
        if (!source.isFile) return@withContext null
        val safeNewName = sanitizeFileName(newName)
        val target = File(root, safeNewName)
        if (source.name == safeNewName) return@withContext safeNewName
        if (target.exists()) return@withContext null
        if (source.renameTo(target)) safeNewName else null
    }

    suspend fun delete(name: String): Boolean = withContext(ioDispatcher) {
        val file = resolve(name) ?: return@withContext false
        file.isFile && file.delete()
    }

    suspend fun clear() {
        withContext(ioDispatcher) {
            root.listFiles()?.forEach { it.deleteRecursively() }
        }
    }

    suspend fun suggestedName(base: String = "Nowy dokument"): String = withContext(ioDispatcher) {
        ensureRoot()
        val stem = sanitizeFileName("$base.md").removeSuffix(".md")
        var candidate = "$stem.md"
        var index = 2
        while (File(root, candidate).exists()) {
            candidate = "${stem}_$index.md"
            index++
        }
        candidate
    }

    fun fileFor(name: String): File? = resolve(name)

    fun sanitizeFileName(raw: String): String {
        val cleaned = raw
            .trim()
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[\\u0000-\\u001F]"), "")
            .replace(Regex("[:*?\"<>|]"), "_")
            .trim()
            .trim('.')
            .take(120)
            .trim()
        val safe = cleaned.takeIf { it.isNotBlank() && it != "." && it != ".." }
            ?: "dokument.md"
        return if ('.' in safe) safe else "$safe.md"
    }

    private fun ensureRoot() {
        if (!root.exists()) root.mkdirs()
    }

    private fun resolve(name: String): File? {
        ensureRoot()
        val safe = sanitizeFileName(name)
        val file = File(root, safe)
        return if (file.canonicalPath.startsWith(root.canonicalPath)) file else null
    }
}
