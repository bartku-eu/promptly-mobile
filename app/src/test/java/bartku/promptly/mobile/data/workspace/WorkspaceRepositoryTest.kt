package bartku.promptly.mobile.data.workspace

import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkspaceRepositoryTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun savesListsSearchesRenamesAndDeletesDocuments() = runBlocking {
        val root = temporaryFolder.newFolder("workspace")
        val repository = WorkspaceRepository(root)

        assertEquals("Nowy dokument.md", repository.suggestedName())
        repository.save("Nowy dokument.md", "# Notatka")
        assertEquals("Nowy dokument_2.md", repository.suggestedName())

        assertEquals("przepis.md", repository.save("przepis", "# Żurek\n\nPrzepis"))
        assertEquals("przepis.md", repository.save("przepis", "# Żurek\n\nNowy przepis"))
        assertEquals("# Żurek\n\nNowy przepis", repository.read("przepis.md"))

        val docs = repository.listDocuments()
        assertEquals(setOf("Nowy dokument.md", "przepis.md"), docs.map { it.name }.toSet())
        assertEquals(listOf("przepis.md"), repository.search("zurek").map { it.name })
        assertEquals(listOf("Nowy dokument.md"), repository.search("notatka").map { it.name })

        assertEquals("kuchnia.md", repository.rename("przepis.md", "kuchnia.md"))
        assertNull(repository.read("przepis.md"))
        assertTrue(repository.read("kuchnia.md")!!.contains("Nowy przepis"))
        assertNull(repository.rename("kuchnia.md", "Nowy dokument.md"))

        assertTrue(repository.delete("kuchnia.md"))
        assertFalse(File(root, "kuchnia.md").exists())

        repository.clear()
        assertTrue(repository.listDocuments().isEmpty())
    }

    @Test
    fun sanitizesUnsafeFileNames() = runBlocking {
        val repository = WorkspaceRepository(temporaryFolder.newFolder("safe"))
        assertEquals("notes.md", repository.sanitizeFileName("../notes.md"))
        assertEquals("a_b.md", repository.sanitizeFileName("a:b"))
        assertEquals("dokument.md", repository.sanitizeFileName("   "))
    }
}
