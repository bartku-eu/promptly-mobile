package bartku.promptly.mobile.data.security

import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface SecretStore {
    suspend fun put(alias: String, secret: String)
    suspend fun get(alias: String): String?
    suspend fun delete(alias: String)
    suspend fun clearAll()
}

class FileSecretStore(
    private val directory: File,
    private val cipher: SecretCipher,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : SecretStore {
    override suspend fun put(alias: String, secret: String) {
        withContext(ioDispatcher) {
            directory.mkdirs()
            val payload = cipher.encrypt(secret.toByteArray(Charsets.UTF_8))
            val target = fileFor(alias)
            val temporary = File(directory, "${target.name}.tmp")
            FileOutputStream(temporary).use { output ->
                output.write(payload)
                output.fd.sync()
            }
            if (!temporary.renameTo(target)) {
                target.delete()
                if (!temporary.renameTo(target)) {
                    temporary.delete()
                    error("Unable to store secret atomically")
                }
            }
        }
    }

    override suspend fun get(alias: String): String? = withContext(ioDispatcher) {
        val file = fileFor(alias)
        if (!file.exists()) return@withContext null
        runCatching {
            cipher.decrypt(file.readBytes()).toString(Charsets.UTF_8)
        }.getOrNull()
    }

    override suspend fun delete(alias: String) {
        withContext(ioDispatcher) {
            fileFor(alias).delete()
        }
    }

    override suspend fun clearAll() {
        withContext(ioDispatcher) {
            directory.listFiles()?.forEach { file ->
                if (file.name.endsWith(".secret") || file.name.endsWith(".tmp")) {
                    file.delete()
                }
            }
        }
    }

    private fun fileFor(alias: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(alias.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
        return File(directory, "$digest.secret")
    }
}
