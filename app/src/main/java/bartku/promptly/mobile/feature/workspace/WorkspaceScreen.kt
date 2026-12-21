package bartku.promptly.mobile.feature.workspace

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import bartku.promptly.mobile.R
import bartku.promptly.mobile.data.workspace.WorkspaceDocument
import bartku.promptly.mobile.feature.chat.MarkdownEditorFabOverlay
import bartku.promptly.mobile.feature.chat.MarkdownEditorMenuAction
import bartku.promptly.mobile.feature.chat.MarkdownEditorPane
import bartku.promptly.mobile.feature.chat.MarkdownEditorSearchRow
import bartku.promptly.mobile.feature.chat.UnsavedChangesDialog
import bartku.promptly.mobile.feature.chat.shouldOpenMarkdownInPreview
import bartku.promptly.mobile.feature.chat.MarkdownEditorState
import bartku.promptly.mobile.feature.chat.MarkdownExportSheet
import bartku.promptly.mobile.feature.chat.ShareUtils
import bartku.promptly.mobile.feature.chat.pdf.PdfDocumentRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WorkspaceRoute(
    onBack: () -> Unit,
    viewModel: WorkspaceViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    WorkspaceScreen(
        state = state,
        onBack = onBack,
        onQueryChange = viewModel::onQueryChange,
        onNewDocument = viewModel::onNewDocument,
        onOpenDocument = viewModel::openDocument,
        onEditorContentChange = viewModel::onEditorContentChange,
        onCloseEditor = viewModel::closeEditor,
        onSaveAndCloseEditor = viewModel::saveAndCloseEditor,
        onSave = viewModel::saveDocument,
        onEditorFontSizeChange = viewModel::onEditorFontSizeChange,
        onEditorToolbarLayoutChange = viewModel::onEditorToolbarLayoutChange,
        onToggleFavorite = viewModel::toggleFavorite,
        onToggleFavoritesOnly = viewModel::toggleFavoritesOnly,
        onRename = viewModel::renameDocument,
        onDelete = viewModel::deleteDocument,
        onShare = { name ->
            val file = viewModel.fileFor(name)
            if (file == null || !ShareUtils.shareFile(context = context, file = file)) {
                viewModel.onShareFailed()
            }
        },
        onShareFailed = viewModel::onShareFailed,
        onNoticeConsumed = viewModel::consumeNotice,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceScreen(
    state: WorkspaceUiState,
    onBack: () -> Unit = {},
    onQueryChange: (String) -> Unit = {},
    onNewDocument: () -> Unit = {},
    onOpenDocument: (String) -> Unit = {},
    onEditorContentChange: (String) -> Unit = {},
    onCloseEditor: () -> Unit = {},
    onSaveAndCloseEditor: () -> Unit = {},
    onSave: () -> Unit = {},
    onEditorFontSizeChange: (Float) -> Unit = {},
    onEditorToolbarLayoutChange: (bartku.promptly.mobile.data.settings.EditorToolbarLayout) -> Unit = {},
    onToggleFavorite: (String) -> Unit = {},
    onToggleFavoritesOnly: () -> Unit = {},
    onRename: (String, String) -> Unit = { _, _ -> },
    onDelete: (String) -> Unit = {},
    onShare: (String) -> Unit = {},
    onNoticeConsumed: () -> Unit = {},
    onShareFailed: () -> Unit = {},
    initialPreviewOverride: Boolean? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<String?>(null) }
    var menuForName by remember { mutableStateOf<String?>(null) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var pendingSaveAsContent by remember { mutableStateOf<String?>(null) }
    var pendingPdfBytes by remember { mutableStateOf<ByteArray?>(null) }
    val saveAsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown"),
    ) { uri ->
        val pending = pendingSaveAsContent
        pendingSaveAsContent = null
        if (uri != null && pending != null) {
            scope.launch {
                val saved = ShareUtils.writeBytesToUri(
                    context = context,
                    uri = uri,
                    bytes = pending.toByteArray(Charsets.UTF_8),
                )
                snackbarHostState.showSnackbar(
                    context.getString(
                        if (saved) R.string.editor_saved else R.string.editor_save_failed,
                    ),
                )
            }
        }
    }
    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri ->
        val bytes = pendingPdfBytes
        pendingPdfBytes = null
        if (uri != null && bytes != null) {
            scope.launch {
                val saved = ShareUtils.writeBytesToUri(context, uri, bytes)
                snackbarHostState.showSnackbar(
                    context.getString(
                        if (saved) R.string.editor_export_done else R.string.editor_export_failed,
                    ),
                )
            }
        }
    }

    LaunchedEffect(state.notice) {
        val notice = state.notice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(notice)
        onNoticeConsumed()
    }

    val requestCloseEditor: () -> Unit = {
        if (state.isDirty) showUnsavedDialog = true else onCloseEditor()
    }
    BackHandler(enabled = state.editingName != null) { requestCloseEditor() }

    if (state.editingName != null) {
        val editingName = state.editingName!!
        val isFavorite = editingName in state.favorites
        val editorState = remember(editingName) {
            MarkdownEditorState(
                state.editingContent,
                initialPreview = initialPreviewOverride
                    ?: shouldOpenMarkdownInPreview(editingName, state.editingContent),
            )
        }
        val actionsAfterSearch = listOf(
            MarkdownEditorMenuAction(
                label = stringResource(R.string.workspace_save),
                icon = Icons.Outlined.Save,
                onClick = onSave,
                testTag = "editor_action_save",
            ),
            MarkdownEditorMenuAction(
                label = stringResource(R.string.editor_save_as),
                icon = Icons.Outlined.Description,
                onClick = {
                    val targetName = if (editingName.contains('.')) {
                        editingName
                    } else {
                        "$editingName.md"
                    }
                    pendingSaveAsContent = state.editingContent
                    saveAsLauncher.launch(targetName)
                },
                testTag = "editor_action_save_as",
            ),
            MarkdownEditorMenuAction(
                label = stringResource(R.string.editor_export),
                icon = Icons.Outlined.FileDownload,
                onClick = { showExportSheet = true },
                testTag = "editor_action_export",
            ),
        )
        val actionsAfterAppearance = listOf(
            MarkdownEditorMenuAction(
                label = stringResource(
                    if (isFavorite) {
                        R.string.editor_favorite_remove
                    } else {
                        R.string.editor_favorite_add
                    },
                ),
                icon = Icons.Outlined.Star,
                onClick = { onToggleFavorite(editingName) },
                testTag = "editor_action_favorite",
            ),
            MarkdownEditorMenuAction(
                label = stringResource(R.string.editor_rename),
                icon = Icons.Outlined.Edit,
                onClick = { renameTarget = editingName },
                testTag = "editor_action_rename",
            ),
            MarkdownEditorMenuAction(
                label = stringResource(R.string.editor_delete),
                icon = Icons.Outlined.Delete,
                onClick = { deleteTarget = editingName },
                testTag = "editor_action_delete",
                destructive = true,
            ),
        )
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (editorState.menuExpanded) {
                            Modifier.blur(8.dp)
                        } else {
                            Modifier
                        },
                    ),
            ) {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.surface,
                        ) {
                            Column {
                                TopAppBar(
                                    title = {
                                        Column {
                                            Text(
                                                text = editingName,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (state.isDirty) {
                                                Text(
                                                    text = stringResource(R.string.editor_unsaved),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        }
                                    },
                                    navigationIcon = {
                                        IconButton(
                                            onClick = requestCloseEditor,
                                            modifier = Modifier.testTag("workspace_editor_back"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                                contentDescription = stringResource(R.string.back),
                                            )
                                        }
                                    },
                                    colors = TopAppBarDefaults.topAppBarColors(
                                        containerColor = Color.Transparent,
                                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                                        navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                                    ),
                                )
                                AnimatedVisibility(
                                    visible = editorState.searchOpen,
                                ) {
                                    MarkdownEditorSearchRow(state = editorState)
                                }
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant
                                        .copy(alpha = 0.45f),
                                )
                            }
                        }
                    },
                ) { innerPadding ->
                    MarkdownEditorPane(
                        content = state.editingContent,
                        onContentChange = onEditorContentChange,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        state = editorState,
                        fontSizeSp = state.editorFontSize,
                        onFontSizeChange = onEditorFontSizeChange,
                        toolbarLayout = state.editorToolbarLayout,
                        onToolbarLayoutChange = onEditorToolbarLayoutChange,
                    )
                }
            }
            MarkdownEditorFabOverlay(
                state = editorState,
                fontSizeSp = state.editorFontSize,
                onFontSizeChange = onEditorFontSizeChange,
                actionsAfterSearch = actionsAfterSearch,
                actionsAfterAppearance = actionsAfterAppearance,
            )
        }
        if (showExportSheet) {
            MarkdownExportSheet(
                onDismiss = { showExportSheet = false },
                onExportPdf = {
                    scope.launch {
                        val bytes = withContext(Dispatchers.IO) {
                            runCatching {
                                PdfDocumentRenderer.render(
                                    context = context,
                                    markdown = state.editingContent,
                                    images = emptyMap(),
                                )
                            }.getOrNull()
                        }
                        if (bytes == null) {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.editor_export_failed),
                            )
                        } else {
                            pendingPdfBytes = bytes
                            val base = editingName.substringBeforeLast('.', editingName)
                            pdfLauncher.launch("$base.pdf")
                        }
                    }
                },
                onShareMarkdown = {
                    val shared = ShareUtils.shareBytes(
                        context = context,
                        fileName = editingName,
                        mimeType = ShareUtils.mimeTypeFor(editingName),
                        bytes = state.editingContent.toByteArray(Charsets.UTF_8),
                    )
                    if (!shared) onShareFailed()
                },
            )
        }
        renameTarget?.let { targetName ->
            RenameWorkspaceDialog(
                name = targetName,
                onDismiss = { renameTarget = null },
                onRename = { newName ->
                    onRename(targetName, newName)
                    renameTarget = null
                },
            )
        }
        deleteTarget?.let { targetName ->
            DeleteWorkspaceDialog(
                name = targetName,
                onDismiss = { deleteTarget = null },
                onConfirm = {
                    onDelete(targetName)
                    deleteTarget = null
                },
            )
        }
        if (showUnsavedDialog) {
            UnsavedChangesDialog(
                fileName = editingName,
                onSave = {
                    showUnsavedDialog = false
                    onSaveAndCloseEditor()
                },
                onDiscard = {
                    showUnsavedDialog = false
                    onCloseEditor()
                },
                onCancel = { showUnsavedDialog = false },
            )
        }
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.workspace_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("workspace_back"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onToggleFavoritesOnly,
                        modifier = Modifier.testTag("workspace_favorites_filter"),
                    ) {
                        Icon(
                            imageVector = if (state.favoritesOnly) {
                                Icons.Filled.Star
                            } else {
                                Icons.Outlined.Star
                            },
                            contentDescription = stringResource(
                                if (state.favoritesOnly) {
                                    R.string.workspace_show_all
                                } else {
                                    R.string.workspace_show_favorites
                                },
                            ),
                            tint = if (state.favoritesOnly) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onBackground
                            },
                        )
                    }
                    IconButton(
                        onClick = { searchExpanded = !searchExpanded },
                        modifier = Modifier.testTag("workspace_search_toggle"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = stringResource(R.string.workspace_search),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewDocument,
                modifier = Modifier.testTag("workspace_new"),
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.workspace_new)) },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (searchExpanded || state.query.isNotBlank()) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("workspace_search_field"),
                    placeholder = { Text(stringResource(R.string.workspace_search)) },
                    leadingIcon = {
                        Icon(Icons.Outlined.Search, contentDescription = null)
                    },
                    trailingIcon = if (state.query.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = { onQueryChange("") },
                                modifier = Modifier.testTag("workspace_search_clear"),
                            ) {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.clear_search),
                                )
                            }
                        }
                    } else {
                        null
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
            }
            if (state.documents.isEmpty() && !state.isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(
                            when {
                                state.query.isNotBlank() -> R.string.workspace_no_results
                                state.favoritesOnly -> R.string.workspace_no_favorites
                                else -> R.string.workspace_empty
                            },
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("workspace_list"),
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = 6.dp,
                        bottom = 96.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(state.documents, key = { it.name }) { document ->
                        WorkspaceRow(
                            document = document,
                            isFavorite = document.name in state.favorites,
                            onClick = { onOpenDocument(document.name) },
                            menuExpanded = menuForName == document.name,
                            onMenu = { menuForName = document.name },
                            onDismissMenu = { menuForName = null },
                            onOpen = {
                                menuForName = null
                                onOpenDocument(document.name)
                            },
                            onToggleFavorite = {
                                menuForName = null
                                onToggleFavorite(document.name)
                            },
                            onRename = {
                                menuForName = null
                                renameTarget = document.name
                            },
                            onShare = {
                                menuForName = null
                                onShare(document.name)
                            },
                            onDelete = {
                                menuForName = null
                                deleteTarget = document.name
                            },
                        )
                    }
                }
            }
        }
    }

    renameTarget?.let { targetName ->
        RenameWorkspaceDialog(
            name = targetName,
            onDismiss = { renameTarget = null },
            onRename = { newName ->
                onRename(targetName, newName)
                renameTarget = null
            },
        )
    }

    deleteTarget?.let { targetName ->
        DeleteWorkspaceDialog(
            name = targetName,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                onDelete(targetName)
                deleteTarget = null
            },
        )
    }
}

@Composable
private fun WorkspaceRow(
    document: WorkspaceDocument,
    isFavorite: Boolean,
    onClick: () -> Unit,
    menuExpanded: Boolean,
    onMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Description,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = document.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${formatSize(document.sizeBytes)} · ${
                        SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
                            .format(Date(document.updatedAt))
                    }",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            if (isFavorite) {
                Icon(
                    imageVector = Icons.Outlined.Star,
                    contentDescription = stringResource(R.string.editor_favorite_remove),
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .size(18.dp)
                        .testTag("workspace_favorite_${document.name}"),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(
                onClick = onMenu,
                modifier = Modifier.testTag("workspace_menu_${document.name}"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = stringResource(R.string.more_options),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = onDismissMenu,
            modifier = Modifier.width(220.dp),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.workspace_open)) },
                leadingIcon = { Icon(Icons.Outlined.Description, contentDescription = null) },
                onClick = onOpen,
            )
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(
                            if (isFavorite) {
                                R.string.editor_favorite_remove
                            } else {
                                R.string.editor_favorite_add
                            },
                        ),
                    )
                },
                leadingIcon = { Icon(Icons.Outlined.Star, contentDescription = null) },
                onClick = onToggleFavorite,
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.rename)) },
                leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                onClick = onRename,
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.workspace_share)) },
                leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                onClick = onShare,
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.delete)) },
                leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                onClick = onDelete,
            )
        }
    }
}

@Composable
private fun RenameWorkspaceDialog(
    name: String,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
) {
    var fieldName by rememberSaveable(name) { mutableStateOf(name) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 6.dp,
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = stringResource(R.string.workspace_rename),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = fieldName,
                        onValueChange = { fieldName = it },
                        label = { Text(stringResource(R.string.workspace_new_name)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("workspace_rename_field"),
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(R.string.cancel))
                        }
                        Spacer(Modifier.width(4.dp))
                        TextButton(
                            onClick = { onRename(fieldName) },
                            enabled = fieldName.isNotBlank(),
                        ) {
                            Text(stringResource(R.string.save))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeleteWorkspaceDialog(
    name: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.workspace_delete)) },
        text = { Text(stringResource(R.string.workspace_delete_body)) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
            ) {
                Text(stringResource(R.string.delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

private fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}
