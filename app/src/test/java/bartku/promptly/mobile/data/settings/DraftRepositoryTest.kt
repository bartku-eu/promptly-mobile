package bartku.promptly.mobile.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DraftRepositoryTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun createRepository(): Pair<DraftRepository, Pair<CoroutineScope, File>> {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val file = temporaryFolder.newFile("drafts-${System.nanoTime()}.preferences_pb")
        file.delete()
        val dataStore = PreferenceDataStoreFactory.create(scope = scope) { file }
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        return DraftRepository(context, dataStore) to (scope to file)
    }

    @Test
    fun savesMultipleDraftsSortedByRecencyAndRemovesEmptyOnes() = runBlocking {
        val (repository, cleanup) = createRepository()
        try {
            repository.saveDraft(
                DraftRecord(
                    id = "draft-1",
                    chatText = "Pierwsza linia\nDruga linia",
                    updatedAt = 100L,
                ),
            )
            repository.saveDraft(
                DraftRecord(
                    id = "draft-2",
                    imageText = "Obraz z kota",
                    mode = ComposerMode.IMAGE.storageKey,
                    updatedAt = 200L,
                ),
            )
            val drafts = repository.observeDrafts().first()
            assertEquals(listOf("draft-2", "draft-1"), drafts.map { it.id })
            assertEquals("Obraz z kota", drafts[0].title)
            assertEquals("Pierwsza linia", drafts[1].title)

            repository.saveDraft(
                DraftRecord(
                    id = "draft-1",
                    chatText = "Zaktualizowana",
                    updatedAt = 300L,
                ),
            )
            assertEquals(
                listOf("draft-1", "draft-2"),
                repository.observeDrafts().first().map { it.id },
            )

            repository.saveDraft(DraftRecord(id = "draft-1", chatText = "  "))
            assertEquals(
                listOf("draft-2"),
                repository.observeDrafts().first().map { it.id },
            )
            repository.deleteDraft("draft-2")
            assertTrue(repository.observeDrafts().first().isEmpty())
        } finally {
            cleanup.first.cancel()
            cleanup.second.delete()
        }
    }

    @Test
    fun migratesLegacySingleNewDraftAndPersistsLastTargets() = runBlocking {
        val (repository, cleanup) = createRepository()
        try {
            repository.saveChatDraft(null, "Stary szkic")
            repository.saveImageDraft(null, "Stary opis obrazu")
            val migratedId = repository.migrateLegacyNewDraft(now = 500L)
            assertTrue(migratedId != null)
            val migrated = repository.getDraft(migratedId!!)!!
            assertEquals("Stary szkic", migrated.chatText)
            assertEquals("Stary opis obrazu", migrated.imageText)
            assertEquals(500L, migrated.updatedAt)
            assertEquals("", repository.chatDraft(null))
            assertEquals("", repository.imageDraft(null))
            assertNull(repository.migrateLegacyNewDraft(now = 600L))

            repository.setLastDraftId(migratedId)
            assertEquals(migratedId, repository.lastDraftId())
            repository.setLastConversationId("conversation-1")
            assertEquals("conversation-1", repository.lastConversationId())

            repository.saveChatDraft("conversation-1", "Szkic rozmowy")
            repository.saveImageDraft("conversation-2", "Szkic grafiki")
            assertEquals(
                setOf("conversation-1", "conversation-2"),
                repository.observeConversationDraftIds().first(),
            )

            repository.clearAll()
            assertTrue(repository.observeDrafts().first().isEmpty())
            assertNull(repository.lastConversationId())
            assertNull(repository.lastDraftId())
            assertTrue(repository.observeConversationDraftIds().first().isEmpty())
        } finally {
            cleanup.first.cancel()
            cleanup.second.delete()
        }
    }
}
