package bartku.promptly.mobile.feature.workspace

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import bartku.promptly.mobile.PromptlyApplication
import bartku.promptly.mobile.R
import bartku.promptly.mobile.data.workspace.WorkspaceDocument
import bartku.promptly.mobile.data.workspace.WorkspaceRepository
import java.io.File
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
)

class WorkspaceViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application
    private val repository: WorkspaceRepository =
        (application as PromptlyApplication).container.workspaceRepository

    private val _state = MutableStateFlow(WorkspaceUiState())
    val state: StateFlow<WorkspaceUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val query = _state.value.query
            val docs = runCatching {
                if (query.isBlank()) repository.listDocuments() else repository.search(query)
            }.getOrDefault(emptyList())
            _state.update { it.copy(documents = docs, isLoading = false) }
        }
    }

    fun onQueryChange(query: String) {
        _state.update { it.copy(query = query) }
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
        val current = _state.value
        if (current.isDirty && current.editingName != null) {
            viewModelScope.launch {
                runCatching { repository.save(current.editingName, current.editingContent) }
                refresh()
                _state.update {
                    it.copy(
                        editingName = null,
                        editingContent = "",
                        isDirty = false,
                    )
                }
            }
        } else {
            _state.update {
                it.copy(editingName = null, editingContent = "", isDirty = false)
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
            _state.update { state ->
                if (renamed != null) {
                    state.copy(
                        editingName = if (state.editingName == oldName) renamed else state.editingName,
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
            _state.update { state ->
                if (state.editingName == name) {
                    state.copy(editingName = null, editingContent = "", isDirty = false)
                } else {
                    state
                }
            }
            refresh()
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
