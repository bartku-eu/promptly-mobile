package bartku.promptly.mobile.feature.workspace

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import bartku.promptly.mobile.PromptlyApplication
import bartku.promptly.mobile.R
import bartku.promptly.mobile.data.settings.EditorToolbarLayout
import bartku.promptly.mobile.data.settings.SettingsRepository
import bartku.promptly.mobile.data.workspace.WorkspaceDocument
import bartku.promptly.mobile.data.workspace.WorkspaceRepository
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WorkspaceUiState(
    val documents: List<WorkspaceDocument> = emptyList(),
    val query: String = "",
    val isLoading: Boolean = true,
    val editingName: String? = null,
    val editingContent: String = "",
    val isDirty: Boolean = false,
    val notice: String? = null,
    val favorites: Set<String> = emptySet(),
    val favoritesOnly: Boolean = false,
    val editorFontSize: Float = 14f,
    val editorToolbarLayout: EditorToolbarLayout = EditorToolbarLayout.SCROLL,
)

class WorkspaceViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application
    private val container = (application as PromptlyApplication).container
    private val repository: WorkspaceRepository = container.workspaceRepository
    private val settingsRepository: SettingsRepository = container.settingsRepository

    private val _state = MutableStateFlow(WorkspaceUiState())
    val state: StateFlow<WorkspaceUiState> = _state.asStateFlow()
    private var favorites: Set<String> = emptySet()
    private var refreshJob: Job? = null

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                favorites = settings.workspaceFavorites
                _state.update { state ->
                    state.copy(
                        favorites = favorites,
                        editorFontSize = settings.editorFontSize,
                        editorToolbarLayout = settings.editorToolbarLayout,
                    )
                }
                refresh()
            }
        }
        refresh()
    }

    private fun sortDocuments(
        docs: List<WorkspaceDocument>,
        favorites: Set<String>,
    ): List<WorkspaceDocument> = docs.sortedWith(
        compareByDescending<WorkspaceDocument> { it.name in favorites }
            .thenByDescending { it.updatedAt }
            .thenBy { it.name.lowercase() },
    )

    fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            val current = _state.value
            val docs = try {
                if (current.query.isBlank()) {
                    repository.listDocuments()
                } else {
                    repository.search(current.query)
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                emptyList()
            }
            val visible = if (current.favoritesOnly) {
                docs.filter { it.name in favorites }
            } else {
                docs
            }
            _state.update {
                it.copy(
                    documents = sortDocuments(visible, favorites),
                    isLoading = false,
                )
            }
        }
    }

    fun onQueryChange(query: String) {
        _state.update { it.copy(query = query) }
        refresh()
    }

    fun toggleFavoritesOnly() {
        _state.update { it.copy(favoritesOnly = !it.favoritesOnly) }
        refresh()
    }

    fun onNewDocument() {
        viewModelScope.launch {
            val name = repository.suggestedName(app.getString(R.string.workspace_untitled).removeSuffix(".md"))
            runCatching { repository.save(name, "") }
            refresh()
            openDocument(name)
        }
    }

    fun openDocument(name: String) {
        viewModelScope.launch {
            val content = repository.read(name) ?: return@launch
            _state.update {
                it.copy(
                    editingName = name,
                    editingContent = content,
                    isDirty = false,
                )
            }
        }
    }

    fun onEditorContentChange(content: String) {
        _state.update { it.copy(editingContent = content, isDirty = true) }
    }

    fun closeEditor() {
        _state.update {
            it.copy(editingName = null, editingContent = "", isDirty = false)
        }
    }

    fun saveAndCloseEditor() {
        val current = _state.value
        val name = current.editingName ?: return
        viewModelScope.launch {
            val saved = runCatching { repository.save(name, current.editingContent) }.getOrNull()
            if (saved != null) {
                _state.update {
                    it.copy(
                        editingName = null,
                        editingContent = "",
                        isDirty = false,
                        notice = app.getString(R.string.workspace_saved),
                    )
                }
                refresh()
            } else {
                _state.update {
                    it.copy(notice = app.getString(R.string.workspace_save_failed))
                }
            }
        }
    }

    fun saveDocument() {
        val current = _state.value
        val name = current.editingName ?: return
        viewModelScope.launch {
            val saved = runCatching { repository.save(name, current.editingContent) }.getOrNull()
            _state.update {
                it.copy(
                    isDirty = false,
                    notice = app.getString(
                        if (saved != null) R.string.workspace_saved else R.string.workspace_save_failed,
                    ),
                )
            }
            refresh()
        }
    }

    fun renameDocument(oldName: String, newName: String) {
        viewModelScope.launch {
            val renamed = runCatching { repository.rename(oldName, newName) }.getOrNull()
            if (renamed != null && oldName in favorites) {
                runCatching { settingsRepository.renameWorkspaceFavorite(oldName, renamed) }
            }
            _state.update { state ->
                if (renamed != null) {
                    state.copy(
                        editingName = if (state.editingName == oldName) renamed else state.editingName,
                        favorites = if (oldName in state.favorites) {
                            state.favorites - oldName + renamed
                        } else {
                            state.favorites
                        },
                        notice = app.getString(R.string.workspace_saved),
                    )
                } else {
                    state.copy(notice = app.getString(R.string.workspace_save_failed))
                }
            }
            refresh()
        }
    }

    fun deleteDocument(name: String) {
        viewModelScope.launch {
            runCatching { repository.delete(name) }
            runCatching { settingsRepository.removeWorkspaceFavorite(name) }
            _state.update { state ->
                val updated = if (state.editingName == name) {
                    state.copy(
                        editingName = null,
                        editingContent = "",
                        isDirty = false,
                        favorites = state.favorites - name,
                    )
                } else {
                    state.copy(favorites = state.favorites - name)
                }
                updated
            }
            refresh()
        }
    }

    fun toggleFavorite(name: String) {
        viewModelScope.launch {
            runCatching { settingsRepository.toggleWorkspaceFavorite(name) }
        }
    }

    fun onEditorFontSizeChange(size: Float) {
        val clamped = size.coerceIn(12f, 24f)
        _state.update { it.copy(editorFontSize = clamped) }
        viewModelScope.launch {
            runCatching { settingsRepository.setEditorFontSize(clamped) }
        }
    }

    fun onEditorToolbarLayoutChange(layout: EditorToolbarLayout) {
        _state.update { it.copy(editorToolbarLayout = layout) }
        viewModelScope.launch {
            runCatching { settingsRepository.setEditorToolbarLayout(layout) }
        }
    }

    fun fileFor(name: String): File? = repository.fileFor(name)

    fun onShareFailed() {
        _state.update { it.copy(notice = app.getString(R.string.workspace_share_failed)) }
    }

    fun consumeNotice() {
        _state.update { it.copy(notice = null) }
    }
}
