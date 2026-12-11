package bartku.promptly.mobile.data.security

import java.io.File
import javax.crypto.KeyGenerator
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileSecretStoreTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun newCipher(): AesGcmCipher {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        return AesGcmCipher(key)
    }

    @Test
    fun roundTripWritesOnlyEncryptedPayload() = runTest {
        val directory = temporaryFolder.newFolder("secrets")
        val store = FileSecretStore(directory, newCipher())

        store.put("account:1", "super-secret-value")
        assertEquals("super-secret-value", store.get("account:1"))

        val files = directory.listFiles().orEmpty().filter { it.extension == "secret" }
        assertEquals(1, files.size)
        assertFalse(files.first().name.contains("account"))
        val raw = files.first().readBytes().toString(Charsets.UTF_8)
        assertFalse(raw.contains("super-secret-value"))

        store.delete("account:1")
        assertNull(store.get("account:1"))
    }

    @Test
    fun tamperedPayloadIsRejected() = runTest {
        val directory = temporaryFolder.newFolder("tampered")
        val store = FileSecretStore(directory, newCipher())
        store.put("account:2", "another-secret")

        val file = directory.listFiles().orEmpty().first { it.extension == "secret" }
        val bytes = file.readBytes()
        bytes[bytes.lastIndex] = (bytes[bytes.lastIndex].toInt() xor 1).toByte()
        file.writeBytes(bytes)

        assertNull(store.get("account:2"))
    }

    @Test
    fun wrongKeyCannotDecrypt() = runTest {
        val directory = temporaryFolder.newFolder("wrong-key")
        val first = FileSecretStore(directory, newCipher())
        first.put("account:3", "secret-value")

        val second = FileSecretStore(directory, newCipher())
        assertNull(second.get("account:3"))
    }

    @Test
    fun clearAllRemovesStoredSecrets() = runTest {
        val directory = temporaryFolder.newFolder("clear")
        val store = FileSecretStore(directory, newCipher())
        store.put("a", "1")
        store.put("b", "2")
        assertEquals(2, directory.listFiles().orEmpty().count { it.extension == "secret" })

        store.clearAll()
        assertTrue(directory.listFiles().orEmpty().none { it.extension == "secret" })
        assertNull(store.get("a"))
        assertNull(store.get("b"))
    }

    @Test
    fun aliasIsNotUsedAsFileName() = runTest {
        val directory = temporaryFolder.newFolder("aliases")
        val store = FileSecretStore(directory, newCipher())
        store.put("..\\..\\escape", "value")
        assertNull(store.get("other"))
        assertEquals("value", store.get("..\\..\\escape"))
        assertTrue(File(directory, "escape").let { !it.exists() })
    }
}
