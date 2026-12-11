package bartku.promptly.mobile.data.conversation

import bartku.promptly.mobile.application.attachment.AttachmentKind
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AttachmentStore(
    private val root: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun saveImage(
        conversationId: String,
        messageId: String,
        attachmentId: String,
        bytes: ByteArray,
    ): String = withContext(ioDispatcher) {
        val directory = File(File(root, conversationId), messageId)
        directory.mkdirs()
        val file = File(directory, "$attachmentId.bin")
        file.writeBytes(bytes)
        file.relativeTo(root).invariantSeparatorsPath
    }

    suspend fun readImage(relativePath: String): ByteArray? = withContext(ioDispatcher) {
        runCatching {
            val file = File(root, relativePath)
            if (!file.canonicalPath.startsWith(root.canonicalPath)) return@runCatching null
            if (file.exists()) file.readBytes() else null
        }.getOrNull()
    }

    suspend fun deleteConversation(conversationId: String) {
        withContext(ioDispatcher) {
            File(root, conversationId).deleteRecursively()
        }
    }

    suspend fun clear() {
        withContext(ioDispatcher) {
            root.deleteRecursively()
        }
    }
}
