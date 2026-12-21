package bartku.promptly.mobile.feature.workspace

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import bartku.promptly.mobile.PromptlyApplication
import bartku.promptly.mobile.data.settings.EditorToolbarLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WorkspaceViewModelTest {
    private lateinit var application: Application
    private lateinit var container: bartku.promptly.mobile.AppContainer

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        application = ApplicationProvider.getApplicationContext()
        container = (application as PromptlyApplication).container
        runBlocking {
            container.workspaceRepository.clear()
            container.settingsRepository.clearWorkspaceFavorites()
            container.settingsRepository.setEditorFontSize(14f)
            container.settingsRepository.setEditorToolbarLayout(EditorToolbarLayout.SCROLL)
        }
    }

    @After
    fun tearDown() {
        runBlocking {
            container.workspaceRepository.clear()
            container.settingsRepository.clearWorkspaceFavorites()
            container.settingsRepository.setEditorFontSize(14f)
            container.settingsRepository.setEditorToolbarLayout(EditorToolbarLayout.SCROLL)
        }
        Dispatchers.resetMain()
    }

    private suspend fun awaitState(
        viewModel: WorkspaceViewModel,
        predicate: (WorkspaceUiState) -> Boolean,
    ) {
        withTimeout(10_000) {
            while (!predicate(viewModel.state.value)) {
                delay(10)
            }
        }
    }

    @Test
    fun sortsFavoritesPersistsFontSizeAndHandlesRenameDeleteAndSave() = runBlocking {
        container.workspaceRepository.save("a.md", "A")
        container.workspaceRepository.save("b.md", "B")
        container.workspaceRepository.save("c.md", "C")
        val viewModel = WorkspaceViewModel(application)
        awaitState(viewModel) { it.documents.size == 3 }

        viewModel.toggleFavorite("a.md")
        awaitState(viewModel) { "a.md" in it.favorites && it.documents.first().name == "a.md" }
        viewModel.toggleFavorite("b.md")
        awaitState(viewModel) { "b.md" in it.favorites }
        awaitState(viewModel) {
            it.documents.take(2).map { doc -> doc.name }.toSet() == setOf("a.md", "b.md")
        }

        viewModel.toggleFavoritesOnly()
        awaitState(viewModel) {
            it.favoritesOnly &&
                it.documents.map { doc -> doc.name }.toSet() == setOf("a.md", "b.md")
        }
        viewModel.onQueryChange("b.md")
        awaitState(viewModel) {
            it.documents.map { doc -> doc.name } == listOf("b.md")
        }
        viewModel.onQueryChange("")
        viewModel.toggleFavoritesOnly()
        awaitState(viewModel) {
            !it.favoritesOnly && it.documents.size == 3
        }

        viewModel.onEditorFontSizeChange(18f)
        awaitState(viewModel) { it.editorFontSize == 18f }
        withTimeout(10_000) {
            while (container.settingsRepository.settings.first().editorFontSize != 18f) {
                delay(10)
            }
        }

        viewModel.onEditorToolbarLayoutChange(EditorToolbarLayout.TWO_ROWS)
        awaitState(viewModel) { it.editorToolbarLayout == EditorToolbarLayout.TWO_ROWS }
        withTimeout(10_000) {
            while (
                container.settingsRepository.settings.first().editorToolbarLayout !=
                EditorToolbarLayout.TWO_ROWS
            ) {
                delay(10)
            }
        }

        viewModel.renameDocument("b.md", "beta.md")
        awaitState(viewModel) {
            "beta.md" in it.favorites &&
                "b.md" !in it.favorites &&
                it.documents.any { doc -> doc.name == "beta.md" }
        }
        assertEquals("B", container.workspaceRepository.read("beta.md"))

        viewModel.deleteDocument("beta.md")
        awaitState(viewModel) {
            "beta.md" !in it.favorites && it.documents.none { doc -> doc.name == "beta.md" }
        }
        assertEquals(null, container.workspaceRepository.read("beta.md"))

        viewModel.openDocument("a.md")
        awaitState(viewModel) { it.editingName == "a.md" && it.editingContent == "A" }
        viewModel.onEditorContentChange("Changed")
        viewModel.saveDocument()
        awaitState(viewModel) { !it.isDirty }
        assertEquals("Changed", container.workspaceRepository.read("a.md"))
        assertTrue(viewModel.state.value.notice != null)

        viewModel.closeEditor()
        awaitState(viewModel) { it.editingName == null }
        viewModel.openDocument("a.md")
        awaitState(viewModel) { it.editingName == "a.md" && it.editingContent == "Changed" }
        viewModel.onEditorContentChange("Discarded")
        viewModel.closeEditor()
        awaitState(viewModel) { it.editingName == null }
        assertEquals("Changed", container.workspaceRepository.read("a.md"))

        viewModel.openDocument("a.md")
        awaitState(viewModel) { it.editingName == "a.md" && it.editingContent == "Changed" }
        viewModel.onEditorContentChange("Saved on close")
        viewModel.saveAndCloseEditor()
        awaitState(viewModel) { it.editingName == null }
        assertEquals("Saved on close", container.workspaceRepository.read("a.md"))
    }
}
