package bartku.promptly.mobile.feature.chat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import bartku.promptly.mobile.AppShortcutAction
import bartku.promptly.mobile.R
import bartku.promptly.mobile.application.attachment.AttachmentKind
import bartku.promptly.mobile.data.conversation.ConversationExport
import bartku.promptly.mobile.data.conversation.ConversationExportFormat
import bartku.promptly.mobile.data.conversation.ConversationKind
import bartku.promptly.mobile.data.conversation.ConversationSummary
import bartku.promptly.mobile.data.conversation.normalizeSearchText
import bartku.promptly.mobile.core.domain.EffortLevel
import bartku.promptly.mobile.core.domain.ImageModelInfo
import bartku.promptly.mobile.data.settings.AiResponseStyle
import bartku.promptly.mobile.data.settings.ComposerMode
import bartku.promptly.mobile.data.settings.DraftRecord
import bartku.promptly.mobile.data.settings.FavoriteModels
import bartku.promptly.mobile.data.settings.ModelSelection
import bartku.promptly.mobile.feature.chat.markdown.MarkdownMessage
import bartku.promptly.mobile.ui.common.descriptionRes
import bartku.promptly.mobile.ui.common.labelRes
import bartku.promptly.mobile.ui.components.BrandMark
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ChatRoute(
    onOpenSettings: () -> Unit,
    onOpenWorkspace: () -> Unit = {},
    openConversationId: String? = null,
    onOpenConversationConsumed: () -> Unit = {},
    shortcutAction: AppShortcutAction? = null,
    onShortcutConsumed: () -> Unit = {},
    viewModel: ChatViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onAppForeground()
    }

    LaunchedEffect(Unit) {
        viewModel.onAppForeground()
    }

    LaunchedEffect(openConversationId) {
        if (openConversationId != null) {
            viewModel.onSelectConversation(openConversationId)
            onOpenConversationConsumed()
        }
    }

    ChatScreen(
        state = state,
        onDraftChange = viewModel::onDraftChange,
        onSend = viewModel::onSend,
        onStop = viewModel::onStop,
        onNewChat = viewModel::onNewChat,
        onNewGraphicsChat = viewModel::onNewGraphicsChat,
        onSelectConversation = viewModel::onSelectConversation,
        onSelectDraft = viewModel::onSelectDraft,
        onDeleteDraft = viewModel::onDeleteDraft,
        onDeleteConversationDraft = viewModel::onDeleteConversationDraft,
        onRenameConversation = viewModel::onRenameConversation,
        onDeleteConversation = viewModel::onDeleteConversation,
        onSetPinnedConversation = viewModel::onSetPinnedConversation,
        onHistorySearchQueryChange = viewModel::onHistorySearchQueryChange,
        onRegenerateLastResponse = viewModel::onRegenerateLastResponse,
        onEditLastUserMessage = viewModel::onEditLastUserMessage,
        onExportConversation = viewModel::onExportConversation,
        onExportConsumed = viewModel::onExportConsumed,
        onSaveToWorkspace = viewModel::onSaveToWorkspace,
        onWorkspaceNoticeConsumed = viewModel::onWorkspaceNoticeConsumed,
        onOpenWorkspace = onOpenWorkspace,
        isWorkspaceDocument = viewModel::isWorkspaceDocument,
        onToggleWorkspaceFavorite = viewModel::onToggleWorkspaceFavorite,
        onEditorFontSizeChange = viewModel::onEditorFontSizeChange,
        onEditorToolbarLayoutChange = viewModel::onEditorToolbarLayoutChange,
        onEffortChange = viewModel::onEffortChange,
        onEffortNoticeConsumed = viewModel::onEffortNoticeConsumed,
        onWebSearchChange = viewModel::onToggleWebSearch,
        onModelSelected = viewModel::onModelSelected,
        onToggleFavoriteModel = viewModel::onToggleFavoriteModel,
        onModelNoticeConsumed = viewModel::onModelNoticeConsumed,
        onRetryMessage = viewModel::onRetryMessage,
        onImageDraftChange = viewModel::onImageDraftChange,
        onImageAspectChange = viewModel::onImageAspectChange,
        onImageResolutionChange = viewModel::onImageResolutionChange,
        onImageQualityChange = viewModel::onImageQualityChange,
        onImageReferencesPicked = viewModel::onImageReferencesPicked,
        onRemoveImageReference = viewModel::onRemoveImageReference,
        onUseImageAsReference = viewModel::onUseImageAsReference,
        onGenerateImage = viewModel::onGenerateImage,
        onStopImage = viewModel::onStopImage,
        onChooseEditImageIntent = viewModel::onChooseEditImageIntent,
        onChooseNewImageIntent = viewModel::onChooseNewImageIntent,
        onConfirmImageTool = viewModel::onConfirmImageTool,
        onCancelImageTool = viewModel::onCancelImageTool,
        onAttachmentsPicked = viewModel::onAttachmentsPicked,
        onRemoveAttachment = viewModel::onRemoveAttachment,
        onOpenSettings = onOpenSettings,
        shortcutAction = shortcutAction,
        onShortcutConsumed = onShortcutConsumed,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    state: ChatUiState,
    onDraftChange: (String) -> Unit = {},
    onSend: () -> Unit = {},
    onStop: () -> Unit = {},
    onNewChat: () -> Unit = {},
    onNewGraphicsChat: () -> Unit = {},
    onSelectConversation: (String) -> Unit = {},
    onSelectDraft: (String) -> Unit = {},
    onDeleteDraft: (String) -> Unit = {},
    onDeleteConversationDraft: (String) -> Unit = {},
    onRenameConversation: (String, String) -> Unit = { _, _ -> },
    onDeleteConversation: (String) -> Unit = {},
    onSetPinnedConversation: (String, Boolean) -> Unit = { _, _ -> },
    onHistorySearchQueryChange: (String) -> Unit = {},
    onRegenerateLastResponse: () -> Unit = {},
    onEditLastUserMessage: (String, String) -> Unit = { _, _ -> },
    onExportConversation: (String, ConversationExportFormat) -> Unit = { _, _ -> },
    onExportConsumed: () -> Unit = {},
    onSaveToWorkspace: (String, String) -> Unit = { _, _ -> },
    onWorkspaceNoticeConsumed: () -> Unit = {},
    onOpenWorkspace: () -> Unit = {},
    isWorkspaceDocument: (String) -> Boolean = { false },
    onToggleWorkspaceFavorite: (String) -> Unit = {},
    onEditorFontSizeChange: (Float) -> Unit = {},
    onEditorToolbarLayoutChange: (bartku.promptly.mobile.data.settings.EditorToolbarLayout) -> Unit = {},
    openMarkdownInPreview: Boolean = true,
    onEffortChange: (EffortLevel) -> Unit = {},
    onEffortNoticeConsumed: () -> Unit = {},
    onWebSearchChange: () -> Unit = {},
    onModelSelected: (ModelChoice) -> Unit = {},
    onToggleFavoriteModel: (ModelChoice) -> Unit = {},
    onModelNoticeConsumed: () -> Unit = {},
    onRetryMessage: (String) -> Unit = {},
    onImageDraftChange: (String) -> Unit = {},
    onImageAspectChange: (String) -> Unit = {},
    onImageResolutionChange: (String) -> Unit = {},
    onImageQualityChange: (String) -> Unit = {},
    onImageReferencesPicked: (List<Uri>) -> Unit = {},
    onRemoveImageReference: (String) -> Unit = {},
    onUseImageAsReference: (UiAttachment) -> Unit = {},
    onGenerateImage: () -> Unit = {},
    onStopImage: () -> Unit = {},
    onChooseEditImageIntent: () -> Unit = {},
    onChooseNewImageIntent: () -> Unit = {},
    onConfirmImageTool: () -> Unit = {},
    onCancelImageTool: () -> Unit = {},
    onAttachmentsPicked: (List<Uri>) -> Unit = {},
    onRemoveAttachment: (String) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    shortcutAction: AppShortcutAction? = null,
    onShortcutConsumed: () -> Unit = {},
    drawerInitiallyOpen: Boolean = false,
    initiallyExpandedComposer: Boolean = false,
    initiallyExpandedImageComposer: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val drawerState = rememberDrawerState(
        initialValue = if (drawerInitiallyOpen) DrawerValue.Open else DrawerValue.Closed,
    )
    val conversationImages = remember(state.messages) {
        ConversationImageReferences.imageMap(state.messages)
    }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    var showModelSheet by rememberSaveable { mutableStateOf(false) }
    var modelSheetTab by rememberSaveable { mutableStateOf(ComposerMode.CHAT) }
    var newChatSpeedDialExpanded by rememberSaveable { mutableStateOf(false) }
    var webNotice by remember { mutableStateOf<String?>(null) }
    var lastWebNotice by remember { mutableStateOf<String?>(null) }
    var composerAreaHeightPx by remember { mutableStateOf(0) }
    val webEnabledNotice = stringResource(R.string.web_search_enabled_notice)
    val webDisabledNotice = stringResource(R.string.web_search_disabled_notice)
    val webUnsupportedNotice = stringResource(R.string.web_search_unsupported_notice)
    LaunchedEffect(webNotice) {
        if (webNotice != null) {
            delay(3500)
            webNotice = null
        }
    }
    val toggleWebSearch = {
        if (!state.webSearchSupported) {
            webNotice = webUnsupportedNotice
        } else {
            val enabling = !state.webSearchEnabled
            onWebSearchChange()
            webNotice = if (enabling) webEnabledNotice else webDisabledNotice
        }
    }
    val attachmentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) onAttachmentsPicked(uris)
    }
    var openModelPickerAfterImagePick by remember { mutableStateOf(false) }
    val imageReferenceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            onImageReferencesPicked(uris)
            if (openModelPickerAfterImagePick && !state.hasImageChoice()) {
                modelSheetTab = ComposerMode.IMAGE
                showModelSheet = true
            }
        }
        openModelPickerAfterImagePick = false
    }
    var showImageCostDialog by remember { mutableStateOf(false) }
    var showImageSettingsSheet by remember { mutableStateOf(false) }
    var pendingImageSave by remember { mutableStateOf<UiAttachment?>(null) }
    var fullScreenImageId by rememberSaveable { mutableStateOf<String?>(null) }
    var editorTarget by remember { mutableStateOf<EditorTarget?>(null) }
    var editMessageTarget by remember { mutableStateOf<UiMessage?>(null) }
    var exportingConversation by remember { mutableStateOf<ConversationExport?>(null) }
    val exportMarkdownLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown"),
    ) { uri ->
        val export = exportingConversation
        exportingConversation = null
        if (uri != null && export != null) {
            scope.launch {
                val saved = writeBytesToUri(
                    context,
                    uri,
                    export.content.toByteArray(Charsets.UTF_8),
                )
                snackbarHostState.showSnackbar(
                    context.getString(
                        if (saved) R.string.export_done else R.string.export_failed,
                    ),
                )
            }
        }
        onExportConsumed()
    }
    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val export = exportingConversation
        exportingConversation = null
        if (uri != null && export != null) {
            scope.launch {
                val saved = writeBytesToUri(
                    context,
                    uri,
                    export.content.toByteArray(Charsets.UTF_8),
                )
                snackbarHostState.showSnackbar(
                    context.getString(
                        if (saved) R.string.export_done else R.string.export_failed,
                    ),
                )
            }
        }
        onExportConsumed()
    }
    val saveImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/*"),
    ) { uri ->
        val pending = pendingImageSave
        pendingImageSave = null
        if (uri != null && pending?.imageBytes != null) {
            scope.launch {
                val saved = writeBytesToUri(context, uri, pending.imageBytes)
                snackbarHostState.showSnackbar(
                    context.getString(
                        if (saved) R.string.image_saved else R.string.image_save_failed,
                    ),
                )
            }
        }
    }

    LaunchedEffect(shortcutAction, state.isReady) {
        if (shortcutAction == null || !state.isReady) return@LaunchedEffect
        when (shortcutAction) {
            AppShortcutAction.NEW_CHAT -> {
                onNewChat()
                if (!state.hasDefaultChatModel) {
                    modelSheetTab = ComposerMode.CHAT
                    showModelSheet = true
                }
            }
            AppShortcutAction.NEW_GRAPHICS -> {
                onNewGraphicsChat()
                if (!state.hasDefaultImageModel) {
                    modelSheetTab = ComposerMode.IMAGE
                    showModelSheet = true
                }
            }
            AppShortcutAction.ATTACH_FILE -> {
                onNewChat()
                focusManager.clearFocus()
                attachmentLauncher.launch(arrayOf("*/*"))
            }
            AppShortcutAction.EDIT_GRAPHICS -> {
                onNewGraphicsChat()
                openModelPickerAfterImagePick = !state.hasDefaultImageModel
                focusManager.clearFocus()
                imageReferenceLauncher.launch(arrayOf("image/*"))
            }
            null -> Unit
        }
        onShortcutConsumed()
    }

    BackHandler(enabled = drawerState.isOpen) {
        if (newChatSpeedDialExpanded) {
            newChatSpeedDialExpanded = false
        } else {
            scope.launch { drawerState.close() }
        }
    }

    LaunchedEffect(drawerState.isOpen) {
        if (!drawerState.isOpen) {
            newChatSpeedDialExpanded = false
        }
    }

    LaunchedEffect(state.effortNotice) {
        val notice = state.effortNotice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(notice)
        onEffortNoticeConsumed()
    }

    LaunchedEffect(state.modelNotice) {
        val notice = state.modelNotice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(notice)
        onModelNoticeConsumed()
    }

    LaunchedEffect(state.pendingExport) {
        val export = state.pendingExport ?: return@LaunchedEffect
        exportingConversation = export
        when (export.format) {
            ConversationExportFormat.MARKDOWN -> exportMarkdownLauncher.launch(export.fileName)
            ConversationExportFormat.JSON -> exportJsonLauncher.launch(export.fileName)
        }
    }

    LaunchedEffect(state.workspaceNotice) {
        val notice = state.workspaceNotice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(notice)
        onWorkspaceNoticeConsumed()
    }

    ModalNavigationDrawer(
        modifier = modifier,
        drawerState = drawerState,
        drawerContent = {
            DrawerContent(
                history = state.history,
                historySearchQuery = state.historySearchQuery,
                historySearchResults = state.historySearchResults,
                drafts = state.drafts,
                conversationDraftIds = state.conversationDraftIds,
                activeDraftId = state.activeDraftId,
                selectedId = state.selectedConversationId,
                generatingConversationIds = state.generatingConversationIds,
                onNewChat = {
                    newChatSpeedDialExpanded = false
                    onHistorySearchQueryChange("")
                    editorTarget = null
                    onNewChat()
                    scope.launch { drawerState.close() }
                },
                onNewGraphicsChat = {
                    newChatSpeedDialExpanded = false
                    onHistorySearchQueryChange("")
                    onNewGraphicsChat()
                    scope.launch { drawerState.close() }
                    if (!state.hasImageChoice()) {
                        modelSheetTab = ComposerMode.IMAGE
                        showModelSheet = true
                    }
                },
                speedDialExpanded = newChatSpeedDialExpanded,
                onSpeedDialExpandedChange = { newChatSpeedDialExpanded = it },
                onSelect = { id ->
                    onHistorySearchQueryChange("")
                    onSelectConversation(id)
                    scope.launch { drawerState.close() }
                },
                onSelectDraft = { id ->
                    onHistorySearchQueryChange("")
                    onSelectDraft(id)
                    scope.launch { drawerState.close() }
                },
                onDeleteDraft = onDeleteDraft,
                onDeleteConversationDraft = onDeleteConversationDraft,
                onRename = onRenameConversation,
                onDelete = onDeleteConversation,
                onSetPinned = onSetPinnedConversation,
                onHistorySearchQueryChange = onHistorySearchQueryChange,
                onExport = onExportConversation,
                onOpenWorkspace = {
                    scope.launch { drawerState.close() }
                    onOpenWorkspace()
                },
                onSettings = {
                    scope.launch { drawerState.close() }
                    onOpenSettings()
                },
                onClose = { scope.launch { drawerState.close() } },
            )
        },
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                ) {
                    ChatTopBar(
                    modelLabel = if (state.mode == ComposerMode.IMAGE) {
                        state.imageLabel.ifBlank { stringResource(R.string.no_image_model) }
                    } else {
                        state.modelLabel.ifBlank { stringResource(R.string.no_model_selected) }
                    },
                    isImageMode = state.mode == ComposerMode.IMAGE,
                    onMenuClick = {
                        focusManager.clearFocus()
                        webNotice = null
                        scope.launch { drawerState.open() }
                    },
                    onModelClick = {
                        focusManager.clearFocus()
                        webNotice = null
                        modelSheetTab = state.mode
                        showModelSheet = true
                    },
                    onNewConversation = {
                        focusManager.clearFocus()
                        webNotice = null
                        if (state.mode == ComposerMode.IMAGE) onNewGraphicsChat() else onNewChat()
                    },
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("chat_content")
                        .clearFocusOnTap(focusManager) { webNotice = null },
                ) {
                    if (state.messages.isEmpty()) {
                        WelcomeState()
                    } else {
                        CompositionLocalProvider(
                            LocalConversationImages provides conversationImages,
                        ) {
                            MessageList(
                                messages = state.messages,
                                isGenerating = state.isGenerating,
                                showReasoning = state.showReasoning,
                                responseStyle = state.responseStyle,
                                onRetry = onRetryMessage,
                                onCopyMessage = { text ->
                                    val clipboard = context.getSystemService(
                                        Context.CLIPBOARD_SERVICE,
                                    ) as? ClipboardManager
                                    clipboard?.setPrimaryClip(
                                        ClipData.newPlainText("Promptly", text),
                                    )
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            context.getString(R.string.message_copied),
                                        )
                                    }
                                },
                                onRegenerate = onRegenerateLastResponse,
                                onEditMessage = { message -> editMessageTarget = message },
                                onOpenEditor = { fileName, content ->
                                    editorTarget = EditorTarget(fileName, content)
                                },
                                onSaveImage = { attachment ->
                                    pendingImageSave = attachment
                                    saveImageLauncher.launch(attachment.displayName)
                                },
                                onShareImage = { attachment ->
                                    val bytes = attachment.imageBytes
                                    if (
                                        bytes == null ||
                                        !ShareUtils.shareBytes(
                                            context = context,
                                            fileName = attachment.displayName,
                                            mimeType = attachment.mimeType,
                                            bytes = bytes,
                                        )
                                    ) {
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                context.getString(R.string.file_card_share_failed),
                                            )
                                        }
                                    }
                                },
                                onEditImage = onUseImageAsReference,
                                onOpenImage = { image -> fullScreenImageId = image.id },
                                onScroll = { focusManager.clearFocus() },
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { composerAreaHeightPx = it.height },
                ) {
                if (state.mode == ComposerMode.IMAGE) {
                    val imageOptions = state.imageModelOptions()
                    val aspectOptions = imageOptions?.aspectRatios.orEmpty()
                    val resolutionOptions = imageOptions?.resolutions.orEmpty()
                    val qualityOptions = imageOptions?.qualities.orEmpty()
                    val settingsSummary = buildList {
                        if (state.imageAspect in aspectOptions) add(state.imageAspect)
                        if (state.imageResolution in resolutionOptions) {
                            add(state.imageResolution)
                        }
                        if (state.imageQuality in qualityOptions) add(state.imageQuality)
                    }.joinToString(" · ").ifBlank {
                        stringResource(R.string.image_settings_default)
                    }
                    val imageIntentStatus = when {
                        state.isAnalyzingImageIntent ->
                            stringResource(R.string.image_intent_analyzing)

                        state.imageReferences.isNotEmpty() ->
                            stringResource(R.string.image_intent_edit_selected)

                        state.imageIntentOverride == ImageIntentOverride.EDIT_LAST ->
                            stringResource(R.string.image_intent_edit_last)

                        state.imageIntentOverride == ImageIntentOverride.NEW ->
                            stringResource(R.string.image_intent_new)

                        state.imageIntentNeedsChoice ->
                            stringResource(R.string.image_intent_ambiguous)

                        !state.hasConversationImages -> if (state.imageDraft.isNotBlank()) {
                            stringResource(R.string.image_intent_new)
                        } else {
                            null
                        }

                        state.imageIntentLlmEnabled && state.imageDraft.isNotBlank() ->
                            stringResource(R.string.image_intent_llm_waiting)

                        state.imageDraft.isNotBlank() &&
                            state.imageIntentPreview == ImagePromptIntent.EDIT ->
                            stringResource(R.string.image_intent_edit_last)

                        state.imageDraft.isNotBlank() &&
                            state.imageIntentPreview == ImagePromptIntent.NEW ->
                            stringResource(R.string.image_intent_new)

                        state.imageDraft.isNotBlank() &&
                            state.imageIntentPreview == ImagePromptIntent.AMBIGUOUS ->
                            stringResource(R.string.image_intent_ambiguous)

                        else -> null
                    }
                    val showImageIntentChoice = state.hasConversationImages &&
                        state.imageReferences.isEmpty() &&
                        state.imageIntentOverride == null &&
                        !state.isAnalyzingImageIntent &&
                        state.imageDraft.isNotBlank() &&
                        (
                            state.imageIntentNeedsChoice ||
                                (!state.imageIntentLlmEnabled &&
                                    state.imageIntentPreview == ImagePromptIntent.AMBIGUOUS)
                            )
                    ImageComposer(
                        draft = state.imageDraft,
                        isGenerating = state.isGeneratingImage || state.isAnalyzingImageIntent,
                        settingsSummary = settingsSummary,
                        references = state.imageReferences,
                        isPreparing = state.isPreparingAttachments,
                        error = state.imageError,
                        intentStatusText = imageIntentStatus,
                        showIntentChoice = showImageIntentChoice,
                        onChooseEditIntent = {
                            onChooseEditImageIntent()
                            val cost = state.imageCostUsd
                            if (cost != null &&
                                cost >= ImageGenerationTool.COST_CONFIRM_THRESHOLD_USD
                            ) {
                                showImageCostDialog = true
                            } else {
                                onGenerateImage()
                            }
                        },
                        onChooseNewIntent = {
                            onChooseNewImageIntent()
                            val cost = state.imageCostUsd
                            if (cost != null &&
                                cost >= ImageGenerationTool.COST_CONFIRM_THRESHOLD_USD
                            ) {
                                showImageCostDialog = true
                            } else {
                                onGenerateImage()
                            }
                        },
                        forceExpanded = initiallyExpandedImageComposer,
                        onDraftChange = onImageDraftChange,
                        onOpenSettings = { showImageSettingsSheet = true },
                        onRemoveReference = onRemoveImageReference,
                        onOpenReference = { reference -> fullScreenImageId = reference.id },
                        onAddReference = {
                            imageReferenceLauncher.launch(arrayOf("image/*"))
                        },
                        onGenerate = {
                            val cost = state.imageCostUsd
                            if (cost != null &&
                                cost >= ImageGenerationTool.COST_CONFIRM_THRESHOLD_USD
                            ) {
                                showImageCostDialog = true
                            } else {
                                onGenerateImage()
                            }
                        },
                        onStop = onStopImage,
                    )
                } else {
                    Composer(
                        draft = state.draft,
                        isGenerating = state.isGenerating,
                        effort = state.effort,
                        effortSupported = state.effortSupported,
                        supportedEfforts = state.supportedEfforts,
                        webSearchEnabled = state.webSearchEnabled,
                        webSearchSupported = state.webSearchSupported,
                        toolStatus = state.toolStatus,
                        visionNotice = if (
                            state.visionUnsupported &&
                            state.hasConversationImages
                        ) {
                            stringResource(R.string.vision_model_notice)
                        } else {
                            null
                        },
                        onWebSearchToggle = toggleWebSearch,
                        onDismissWebNotice = { webNotice = null },
                        forceExpanded = initiallyExpandedComposer,
                        pendingAttachments = state.pendingAttachments,
                        isPreparingAttachments = state.isPreparingAttachments,
                        attachmentError = state.attachmentError,
                        onDraftChange = onDraftChange,
                        onSend = onSend,
                        onStop = onStop,
                        onEffortChange = onEffortChange,
                        onWebSearchChange = onWebSearchChange,
                        onRemoveAttachment = onRemoveAttachment,
                        onAttach = {
                            attachmentLauncher.launch(arrayOf("*/*"))
                        },
                    )
                }
                }
                }
                val showWebNotice = webNotice != null && state.mode == ComposerMode.CHAT
                val displayWebNotice = webNotice ?: lastWebNotice
                LaunchedEffect(webNotice) {
                    if (webNotice != null) {
                        lastWebNotice = webNotice
                    }
                }
                AnimatedVisibility(
                    visible = showWebNotice,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp)
                        .padding(
                            bottom = with(LocalDensity.current) {
                                composerAreaHeightPx.toDp()
                            } + 8.dp,
                        ),
                    enter = fadeIn(tween(durationMillis = 160)) +
                        slideInVertically(
                            animationSpec = tween(durationMillis = 180),
                            initialOffsetY = { it / 3 },
                        ) +
                        scaleIn(
                            animationSpec = tween(durationMillis = 180),
                            initialScale = 0.94f,
                        ),
                    exit = fadeOut(tween(durationMillis = 120)) +
                        slideOutVertically(
                            animationSpec = tween(durationMillis = 140),
                            targetOffsetY = { it / 4 },
                        ) +
                        scaleOut(
                            animationSpec = tween(durationMillis = 140),
                            targetScale = 0.96f,
                        ),
                ) {
                    displayWebNotice?.let { notice ->
                        Surface(
                            onClick = { webNotice = null },
                            modifier = Modifier
                                .widthIn(max = 320.dp)
                                .testTag("web_notice"),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                            ),
                            shadowElevation = 2.dp,
                        ) {
                            Text(
                                text = notice,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    state.pendingImageToolConfirmation?.let { confirmation ->
        AlertDialog(
            onDismissRequest = onCancelImageTool,
            title = { Text(stringResource(R.string.image_tool_cost_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.image_tool_cost_confirm_body,
                        confirmation.modelLabel,
                        confirmation.prompt,
                        String.format(Locale.US, "%.3f", confirmation.estimatedCostUsd),
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = onConfirmImageTool) {
                    Text(stringResource(R.string.image_generate))
                }
            },
            dismissButton = {
                TextButton(onClick = onCancelImageTool) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showImageCostDialog) {
        val cost = state.imageCostUsd ?: 0.0
        AlertDialog(
            onDismissRequest = { showImageCostDialog = false },
            title = { Text(stringResource(R.string.image_cost_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.image_cost_confirm_body,
                        String.format(Locale.US, "%.3f", cost),
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showImageCostDialog = false
                        onGenerateImage()
                    },
                ) {
                    Text(stringResource(R.string.image_generate))
                }
            },
            dismissButton = {
                TextButton(onClick = { showImageCostDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showImageSettingsSheet) {
        ImageSettingsSheet(
            modelLabel = state.imageLabel,
            aspect = state.imageAspect,
            resolution = state.imageResolution,
            quality = state.imageQuality,
            aspectOptions = state.imageModelOptions()?.aspectRatios
                ?: listOf(state.imageAspect),
            resolutionOptions = state.imageModelOptions()?.resolutions
                ?: listOf(state.imageResolution),
            qualityOptions = state.imageModelOptions()?.qualities
                ?: emptyList(),
            costUsd = state.imageCostUsd,
            onAspectChange = onImageAspectChange,
            onResolutionChange = onImageResolutionChange,
            onQualityChange = onImageQualityChange,
            onDismiss = { showImageSettingsSheet = false },
        )
    }

    val fullScreenImage = remember(state.messages, state.imageReferences, fullScreenImageId) {
        fullScreenImageId?.let { id ->
            state.messages.asSequence()
                .flatMap { it.attachments.asSequence() }
                .firstOrNull { it.id == id && it.kind == AttachmentKind.IMAGE }
                ?: state.imageReferences.firstOrNull { it.id == id }
        }
    }
    if (fullScreenImage != null) {
        val fromReference = state.imageReferences.any { it.id == fullScreenImage.id }
        FullScreenImageViewer(
            image = fullScreenImage,
            onClose = { fullScreenImageId = null },
            onShare = { image ->
                val bytes = image.imageBytes
                if (
                    bytes == null ||
                    !ShareUtils.shareBytes(
                        context = context,
                        fileName = image.displayName,
                        mimeType = image.mimeType,
                        bytes = bytes,
                    )
                ) {
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.file_card_share_failed),
                        )
                    }
                }
            },
            onSave = { image ->
                fullScreenImageId = null
                pendingImageSave = image
                saveImageLauncher.launch(image.displayName)
            },
            onEdit = if (fromReference) {
                null
            } else {
                { image ->
                    fullScreenImageId = null
                    onUseImageAsReference(image)
                }
            },
        )
    }

    if (showModelSheet) {
        ModelSheet(
            choices = state.modelChoices,
            selected = state.activeSelection,
            imageSelected = state.activeImageSelection,
            initialTab = modelSheetTab,
            favoriteModelKeys = state.favoriteModelKeys,
            onSelect = { choice ->
                onModelSelected(choice)
                showModelSheet = false
            },
            onToggleFavorite = onToggleFavoriteModel,
            onManageProviders = {
                showModelSheet = false
                onOpenSettings()
            },
            onDismiss = { showModelSheet = false },
        )
    }

    editorTarget?.let { target ->
        MarkdownEditorDialog(
            fileName = target.fileName,
            initialContent = target.content,
            onDismiss = { editorTarget = null },
            onSaveToWorkspace = { name, content ->
                onSaveToWorkspace(name, content)
                editorTarget = null
            },
            onShareFailed = {
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.file_card_share_failed),
                    )
                }
            },
            fontSizeSp = state.editorFontSize,
            onFontSizeChange = onEditorFontSizeChange,
            isWorkspaceDocument = isWorkspaceDocument,
            isFavorite = { name -> name in state.workspaceFavoriteNames },
            onToggleFavorite = onToggleWorkspaceFavorite,
            toolbarLayout = state.editorToolbarLayout,
            onToolbarLayoutChange = onEditorToolbarLayoutChange,
            conversationImages = conversationImages,
            openMarkdownInPreview = openMarkdownInPreview,
        )
    }

    editMessageTarget?.let { target ->
        EditLastMessageDialog(
            message = target,
            onDismiss = { editMessageTarget = null },
            onSave = { text ->
                onEditLastUserMessage(target.id, text)
                editMessageTarget = null
            },
        )
    }
}

private data class EditorTarget(
    val fileName: String,
    val content: String,
)

@Composable
private fun EditLastMessageDialog(
    message: UiMessage,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by rememberSaveable(message.id) { mutableStateOf(message.text) }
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
                        text = stringResource(R.string.edit_message_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text(stringResource(R.string.edit_message_hint)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_message_field"),
                        minLines = 2,
                        maxLines = 8,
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
                            onClick = { onSave(text) },
                            enabled = text.isNotBlank() || message.attachments.isNotEmpty(),
                            modifier = Modifier.testTag("edit_message_save"),
                        ) {
                            Text(stringResource(R.string.edit_message_save))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatTopBar(
    modelLabel: String,
    isImageMode: Boolean = false,
    onMenuClick: () -> Unit,
    onModelClick: () -> Unit,
    onNewConversation: () -> Unit = {},
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .padding(horizontal = 12.dp),
    ) {
        IconButton(
            onClick = onMenuClick,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(44.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Menu,
                contentDescription = stringResource(R.string.open_menu),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        ModelChip(
            label = modelLabel,
            isImageMode = isImageMode,
            onClick = onModelClick,
            modifier = Modifier.align(Alignment.Center),
        )
        IconButton(
            onClick = onNewConversation,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .size(44.dp)
                .testTag("top_bar_new_chat"),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_new_chat),
                contentDescription = stringResource(
                    if (isImageMode) R.string.new_graphics_chat else R.string.new_chat,
                ),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun ModelChip(
    label: String,
    isImageMode: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.widthIn(max = 200.dp),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isImageMode) {
                Icon(
                    imageVector = Icons.Outlined.Image,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Outlined.ExpandMore,
                contentDescription = stringResource(R.string.model),
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WelcomeState() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BrandMark(size = 64.dp, cornerRadius = 18.dp)
            Spacer(Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.welcome_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(9.dp))
            Text(
                text = stringResource(R.string.welcome_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun MessageList(
    messages: List<UiMessage>,
    isGenerating: Boolean = false,
    showReasoning: Boolean = false,
    responseStyle: AiResponseStyle = AiResponseStyle.CLASSIC,
    onRetry: (String) -> Unit = {},
    onCopyMessage: (String) -> Unit = {},
    onRegenerate: () -> Unit = {},
    onEditMessage: (UiMessage) -> Unit = {},
    onOpenEditor: (String, String) -> Unit = { _, _ -> },
    onSaveImage: (UiAttachment) -> Unit = {},
    onShareImage: (UiAttachment) -> Unit = {},
    onEditImage: (UiAttachment) -> Unit = {},
    onOpenImage: (UiAttachment) -> Unit = {},
    onScroll: () -> Unit = {},
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var autoFollow by remember { mutableStateOf(true) }
    var expandedMetricsId by rememberSaveable { mutableStateOf<String?>(null) }
    val density = LocalDensity.current
    val bottomThreshold = with(density) { 32.dp.toPx() }
    val isAtBottom by remember(listState, messages.lastOrNull()?.id, bottomThreshold) {
        derivedStateOf {
            if (messages.isEmpty() || !listState.canScrollForward) {
                true
            } else {
                val layout = listState.layoutInfo
                val lastItem = layout.visibleItemsInfo.lastOrNull {
                    it.index == messages.lastIndex
                }
                if (lastItem == null) {
                    false
                } else {
                    val viewportBottom = layout.viewportEndOffset - layout.afterContentPadding
                    abs(viewportBottom - (lastItem.offset + lastItem.size)) <= bottomThreshold
                }
            }
        }
    }
    val isDragged by listState.interactionSource.collectIsDraggedAsState()

    suspend fun scrollToLatest() {
        if (messages.isEmpty()) return
        val lastIndex = messages.lastIndex
        val before = listState.layoutInfo.visibleItemsInfo.any { it.index == lastIndex }
        if (!before) {
            listState.scrollToItem(lastIndex)
            withFrameNanos { }
        }
        val layout = listState.layoutInfo
        val lastItem = layout.visibleItemsInfo.firstOrNull { it.index == lastIndex } ?: return
        val viewportBottom = layout.viewportEndOffset - layout.afterContentPadding
        val overshoot = lastItem.offset + lastItem.size - viewportBottom
        if (overshoot > 0) {
            listState.scrollBy(overshoot.toFloat())
        }
    }

    LaunchedEffect(isDragged, isAtBottom) {
        if (isDragged && !isAtBottom) {
            autoFollow = false
        } else if (!isDragged && isAtBottom) {
            autoFollow = true
        }
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) onScroll()
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            autoFollow = true
            scrollToLatest()
        }
    }
    LaunchedEffect(messages.lastOrNull()?.text?.length) {
        if (messages.isNotEmpty() && autoFollow) {
            scrollToLatest()
        }
    }

    val listHorizontalPadding = 16.dp
    val messageSpacing = when (responseStyle) {
        AiResponseStyle.CLASSIC -> 15.dp
        AiResponseStyle.EXPANDED -> 10.dp
        AiResponseStyle.PLAIN -> 14.dp
    }
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("message_list"),
            contentPadding = PaddingValues(
                start = listHorizontalPadding,
                end = listHorizontalPadding,
                top = 16.dp,
                bottom = 18.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(messageSpacing),
        ) {
            val lastUserIndex = messages.indexOfLast { it.role == ChatRole.USER }
            itemsIndexed(messages, key = { _, message -> message.id }) { index, message ->
                val isLast = index == messages.lastIndex
                val canRegenerate = message.role == ChatRole.ASSISTANT &&
                    isLast &&
                    !message.isStreaming &&
                    message.errorText == null
                val canEdit = message.role == ChatRole.USER &&
                    index == lastUserIndex &&
                    !isGenerating &&
                    index >= messages.lastIndex - 1
                MessageBubble(
                    message = message,
                    responseStyle = responseStyle,
                    canRetry = message.canRetry && isLast,
                    onRetry = { onRetry(message.id) },
                    canRegenerate = canRegenerate,
                    onRegenerate = onRegenerate,
                    canEdit = canEdit,
                    onEdit = { onEditMessage(message) },
                    metricsExpanded = expandedMetricsId == message.id,
                    onToggleMetrics = {
                        expandedMetricsId = if (expandedMetricsId == message.id) {
                            null
                        } else {
                            message.id
                        }
                    },
                    onCopy = { onCopyMessage(message.text) },
                    showReasoning = showReasoning,
                    onOpenEditor = onOpenEditor,
                    onSaveImage = onSaveImage,
                    onShareImage = onShareImage,
                    onEditImage = onEditImage,
                    onOpenImage = onOpenImage,
                )
            }
        }

        AnimatedVisibility(
            visible = !autoFollow && !isAtBottom,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 12.dp),
        ) {
            SmallFloatingActionButton(
                onClick = {
                    autoFollow = true
                    scope.launch { scrollToLatest() }
                },
                modifier = Modifier.testTag("scroll_to_latest"),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.primary,
            ) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.scroll_to_latest),
                )
            }
        }
    }
}

@Composable
private fun MessageBubble(
    message: UiMessage,
    responseStyle: AiResponseStyle = AiResponseStyle.CLASSIC,
    canRetry: Boolean = false,
    onRetry: () -> Unit = {},
    canRegenerate: Boolean = false,
    onRegenerate: () -> Unit = {},
    canEdit: Boolean = false,
    onEdit: () -> Unit = {},
    metricsExpanded: Boolean = false,
    onToggleMetrics: () -> Unit = {},
    onCopy: () -> Unit = {},
    showReasoning: Boolean = false,
    onOpenEditor: (String, String) -> Unit = { _, _ -> },
    onSaveImage: (UiAttachment) -> Unit = {},
    onShareImage: (UiAttachment) -> Unit = {},
    onEditImage: (UiAttachment) -> Unit = {},
    onOpenImage: (UiAttachment) -> Unit = {},
) {
    val isUser = message.role == ChatRole.USER
    val isExpanded = responseStyle == AiResponseStyle.EXPANDED
    val isExpandedAssistant = !isUser && isExpanded
    val isPlainAssistant = responseStyle == AiResponseStyle.PLAIN && !isUser
    val bubbleColor = when {
        isPlainAssistant -> Color.Transparent
        isUser -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val textColor =
        if (isUser) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
    val shape = if (isPlainAssistant) {
        RoundedCornerShape(0.dp)
    } else if (isUser) {
        RoundedCornerShape(topStart = 19.dp, topEnd = 19.dp, bottomStart = 19.dp, bottomEnd = 6.dp)
    } else {
        RoundedCornerShape(topStart = 19.dp, topEnd = 19.dp, bottomStart = 6.dp, bottomEnd = 19.dp)
    }
    val contentPadding = when {
        isPlainAssistant -> PaddingValues(horizontal = 0.dp, vertical = 4.dp)
        isExpandedAssistant -> PaddingValues(horizontal = 13.dp, vertical = 10.dp)
        else -> PaddingValues(horizontal = 16.dp, vertical = 13.dp)
    }
    val imageAttachments = message.attachments.filter {
        it.kind == AttachmentKind.IMAGE && it.imageBytes != null
    }
    val imageSourceLabels = imageAttachments
        .mapNotNull { it.sourceLabel?.takeIf { label -> label.isNotBlank() } }
        .distinct()
    val imageIds = imageAttachments.mapTo(mutableSetOf()) { it.id }
    val documentAttachments = message.attachments.filter { it.id !in imageIds }
    val hasBody = documentAttachments.isNotEmpty() ||
        message.text.isNotEmpty() ||
        message.errorText != null ||
        message.isStreaming ||
        message.isStopped
    val canShowMetrics = !isUser && !message.isStreaming && message.errorText == null
    val hasMenuActions = message.text.isNotBlank() || canRegenerate || canEdit
    val longClickLabel = stringResource(R.string.more_options)
    var menuExpanded by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val bubbleMaxWidth = if (isExpandedAssistant) maxWidth else maxWidth * 0.88f
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
        ) {
            Box {
                Surface(
                    modifier = (if (isPlainAssistant) {
                        Modifier.fillMaxWidth()
                    } else {
                        Modifier.widthIn(max = bubbleMaxWidth)
                    })
                        .pointerInput(message.id, canShowMetrics, hasMenuActions, metricsExpanded) {
                            detectTapGestures(
                                onTap = {
                                    if (canShowMetrics) onToggleMetrics()
                                },
                                onLongPress = {
                                    if (hasMenuActions) menuExpanded = true
                                },
                            )
                        }
                        .semantics {
                            if (hasMenuActions) {
                                onLongClick(label = longClickLabel) {
                                    menuExpanded = true
                                    true
                                }
                            }
                        }
                        .testTag("message_bubble_${message.id}"),
                    shape = shape,
                    color = bubbleColor,
                    contentColor = textColor,
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                    border = if (isUser || isPlainAssistant) null else {
                        BorderStroke(
                            1.dp,
                            if (message.errorText != null) {
                                MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                        )
                    },
                ) {
                Column(
                    modifier = Modifier
                        .clip(shape)
                        .animateContentSize(tween(durationMillis = 180)),
                ) {
                    if (imageAttachments.isNotEmpty()) {
                        MessageImageGallery(
                            images = imageAttachments,
                            onSaveImage = onSaveImage,
                            onShareImage = onShareImage,
                            onEditImage = onEditImage,
                            onOpenImage = onOpenImage,
                        )
                        if (imageSourceLabels.isNotEmpty()) {
                            Text(
                                text = imageSourceLabels.joinToString(", "),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isUser) {
                                    MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier
                                    .padding(
                                        horizontal = if (isPlainAssistant) 0.dp else 12.dp,
                                        vertical = 6.dp,
                                    )
                                    .testTag("generated_image_source"),
                            )
                        }
                    }
                    if (hasBody) {
                        Column(modifier = Modifier.padding(contentPadding)) {
                            if (documentAttachments.isNotEmpty()) {
                                MessageDocumentRow(documentAttachments)
                                if (
                                    message.text.isNotEmpty() ||
                                    message.errorText != null ||
                                    message.isStopped
                                ) {
                                    Spacer(Modifier.height(8.dp))
                                }
                            }
                            if (message.text.isNotEmpty()) {
                                MarkdownMessage(
                                    text = message.text,
                                    color = textColor,
                                    isUser = isUser,
                                    isStreaming = message.isStreaming,
                                    compact = isExpandedAssistant,
                                    onEditFile = onOpenEditor,
                                )
                            } else if (message.isStreaming) {
                                TypingDots()
                            }
                            if (message.errorText != null) {
                                if (message.text.isNotEmpty()) {
                                    Spacer(Modifier.height(8.dp))
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.ErrorOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = message.errorText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                                if (canRetry) {
                                    Spacer(Modifier.height(4.dp))
                                    TextButton(onClick = onRetry) {
                                        Text(text = stringResource(R.string.retry))
                                    }
                                }
                            }
                            if (message.isStreaming && message.text.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.generating),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (message.isStopped) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.stopped),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (showReasoning && message.reasoning.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                ReasoningPreview(
                                    reasoning = message.reasoning,
                                    streaming = message.isStreaming,
                                )
                            }
                            if (canShowMetrics) {
                                AnimatedVisibility(
                                    visible = metricsExpanded,
                                    enter = expandVertically(
                                        animationSpec = tween(durationMillis = 180),
                                    ) + fadeIn(tween(durationMillis = 160)),
                                    exit = shrinkVertically(
                                        animationSpec = tween(durationMillis = 160),
                                    ) + fadeOut(tween(durationMillis = 120)),
                                ) {
                                    Column {
                                        Spacer(Modifier.height(8.dp))
                                        MessageMetrics(usage = message.usage)
                                    }
                                }
                            }
                        }
                    }
                }
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    modifier = Modifier.width(230.dp),
                    containerColor = MaterialTheme.colorScheme.surface,
                ) {
                    if (message.text.isNotBlank()) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.message_copy)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onCopy()
                            },
                            modifier = Modifier.testTag("message_menu_copy"),
                        )
                    }
                    if (canRegenerate) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.message_regenerate)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onRegenerate()
                            },
                            modifier = Modifier.testTag("message_menu_regenerate"),
                        )
                    }
                    if (canEdit) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.message_edit)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            },
                            modifier = Modifier.testTag("message_menu_edit"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReasoningPreview(
    reasoning: String,
    streaming: Boolean,
) {
    var expanded by remember { mutableStateOf(true) }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("message_reasoning"),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.message_reasoning),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (streaming) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.message_thinking),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier
                        .size(28.dp)
                        .testTag("message_reasoning_toggle"),
                ) {
                    Icon(
                        imageVector = if (expanded) {
                            Icons.Outlined.ExpandLess
                        } else {
                            Icons.Outlined.ExpandMore
                        },
                        contentDescription = stringResource(
                            if (expanded) {
                                R.string.message_reasoning_hide
                            } else {
                                R.string.message_reasoning_show
                            },
                        ),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (expanded) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = reasoning,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("message_reasoning_text"),
                )
            }
        }
    }
}

@Composable
private fun MessageMetrics(usage: MessageUsage?) {
    val unavailable = stringResource(R.string.message_metrics_unavailable)
    val tokensValue = if (usage?.inputTokens != null || usage?.outputTokens != null) {
        stringResource(
            R.string.message_metrics_tokens_value,
            usage?.inputTokens?.toString() ?: "–",
            usage?.outputTokens?.toString() ?: "–",
        )
    } else {
        unavailable
    }
    val timeValue = usage?.elapsedMs?.let { elapsed ->
        stringResource(
            R.string.message_metrics_seconds,
            String.format(Locale.US, "%.1f", elapsed / 1000.0),
        )
    } ?: unavailable
    val costValue = usage?.costUsd?.let { cost ->
        stringResource(
            R.string.message_metrics_cost_value,
            String.format(
                Locale.US,
                when {
                    cost >= 1.0 -> "%.2f"
                    cost >= 0.01 -> "%.4f"
                    else -> "%.6f"
                },
                cost,
            ),
        )
    } ?: unavailable
    Text(
        text = listOf(
            stringResource(R.string.message_metrics_tokens, tokensValue),
            stringResource(R.string.message_metrics_time, timeValue),
            stringResource(R.string.message_metrics_cost, costValue),
        ).joinToString(" · "),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag("message_metrics"),
    )
}

@Composable
private fun TypingDots() {
    val transition = rememberInfiniteTransition(label = "typing-dots")
    Row(verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { index ->
            val alpha by transition.animateFloat(
                initialValue = 0.35f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(
                        durationMillis = 420,
                        delayMillis = index * 140,
                    ),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "typing-dot-alpha-$index",
            )
            val lift by transition.animateFloat(
                initialValue = 0f,
                targetValue = -2f,
                animationSpec = infiniteRepeatable(
                    animation = tween(
                        durationMillis = 420,
                        delayMillis = index * 140,
                    ),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "typing-dot-lift-$index",
            )
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .graphicsLayer { translationY = lift.dp.toPx() }
                    .background(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = alpha),
                        shape = CircleShape,
                    ),
            )
            if (index < 2) {
                Spacer(Modifier.width(6.dp))
            }
        }
    }
}

@Composable
private fun ReferenceImageRow(
    references: List<UiAttachment>,
    onRemove: (String) -> Unit,
    onOpen: (UiAttachment) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        references.forEach { reference ->
            val bitmap = remember(reference.id) {
                decodeAttachmentBitmap(reference.imageBytes)
            }
            Box(modifier = Modifier.size(76.dp)) {
                Surface(
                    onClick = { onOpen(reference) },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("reference_image_${reference.id}"),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                    ),
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = reference.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = reference.displayName,
                                modifier = Modifier.size(22.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.56f))
                        .clickable { onRemove(reference.id) }
                        .testTag("reference_remove_${reference.id}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.attachment_remove),
                        modifier = Modifier.size(16.dp),
                        tint = Color.White,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PendingAttachmentRow(
    attachments: List<UiAttachment>,
    onRemove: (String) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        attachments.forEach { attachment ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 4.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AttachmentThumbnail(attachment, size = 40.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = attachment.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 130.dp),
                    )
                    IconButton(
                        onClick = { onRemove(attachment.id) },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.attachment_remove),
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageDocumentRow(attachments: List<UiAttachment>) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        attachments.forEach { attachment ->
            DocumentAttachmentChip(attachment.displayName)
        }
    }
}

@Composable
private fun MessageImageGallery(
    images: List<UiAttachment>,
    onSaveImage: (UiAttachment) -> Unit,
    onShareImage: (UiAttachment) -> Unit,
    onEditImage: (UiAttachment) -> Unit,
    onOpenImage: (UiAttachment) -> Unit,
) {
    when (images.size) {
        0 -> Unit
        1 -> {
            val attachment = images.single()
            val ratio = remember(attachment.id) { singleImageAspect(attachment) }
            GalleryImageCard(
                attachment = attachment,
                aspectRatio = ratio,
                onSaveImage = onSaveImage,
                onShareImage = onShareImage,
                onEditImage = onEditImage,
                onOpenImage = onOpenImage,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        2 -> Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            images.forEach { attachment ->
                GalleryImageCard(
                    attachment = attachment,
                    aspectRatio = 1f,
                    onSaveImage = onSaveImage,
                    onShareImage = onShareImage,
                    onEditImage = onEditImage,
                    onOpenImage = onOpenImage,
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(1f),
                )
            }
        }
        3 -> Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            GalleryImageCard(
                attachment = images.first(),
                aspectRatio = 1.6f,
                onSaveImage = onSaveImage,
                onShareImage = onShareImage,
                onEditImage = onEditImage,
                onOpenImage = onOpenImage,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.6f),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                images.drop(1).forEach { attachment ->
                    GalleryImageCard(
                        attachment = attachment,
                        aspectRatio = 1f,
                        onSaveImage = onSaveImage,
                        onShareImage = onShareImage,
                        onEditImage = onEditImage,
                        onOpenImage = onOpenImage,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f),
                    )
                }
            }
        }
        else -> Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            images.chunked(2).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    row.forEach { attachment ->
                        GalleryImageCard(
                            attachment = attachment,
                            aspectRatio = 1f,
                            onSaveImage = onSaveImage,
                            onShareImage = onShareImage,
                            onEditImage = onEditImage,
                            onOpenImage = onOpenImage,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f),
                        )
                    }
                    if (row.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryImageCard(
    attachment: UiAttachment,
    aspectRatio: Float,
    onSaveImage: (UiAttachment) -> Unit,
    onShareImage: (UiAttachment) -> Unit,
    onEditImage: (UiAttachment) -> Unit,
    onOpenImage: (UiAttachment) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bitmap = remember(attachment.id) {
        decodeAttachmentBitmap(attachment.imageBytes)
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(2.dp))
            .testTag("message_image_${attachment.id}"),
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = stringResource(R.string.attachment_image),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { onOpenImage(attachment) },
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Description,
                    contentDescription = stringResource(R.string.attachment_image),
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color.Black.copy(alpha = 0.52f)),
        ) {
            IconButton(
                onClick = { onSaveImage(attachment) },
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Save,
                    contentDescription = stringResource(R.string.image_save),
                    modifier = Modifier.size(20.dp),
                    tint = Color.White,
                )
            }
            IconButton(
                onClick = { onShareImage(attachment) },
                modifier = Modifier
                    .size(40.dp)
                    .testTag("share_image_${attachment.id}"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = stringResource(R.string.share),
                    modifier = Modifier.size(20.dp),
                    tint = Color.White,
                )
            }
            IconButton(
                onClick = { onEditImage(attachment) },
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = stringResource(R.string.image_edit),
                    modifier = Modifier.size(20.dp),
                    tint = Color.White,
                )
            }
        }
    }
}

private fun singleImageAspect(attachment: UiAttachment): Float {
    val bitmap = decodeAttachmentBitmap(attachment.imageBytes) ?: return 1f
    val ratio = bitmap.width.toFloat() / bitmap.height.toFloat()
    return ratio.coerceIn(0.75f, 1.9f)
}

@Composable
private fun DocumentAttachmentChip(displayName: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Description,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = displayName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 150.dp),
            )
        }
    }
}

@Composable
private fun AttachmentThumbnail(attachment: UiAttachment, size: Dp) {
    if (attachment.kind == AttachmentKind.IMAGE && attachment.imageBytes != null) {
        val bitmap = remember(attachment.id) {
            decodeAttachmentBitmap(attachment.imageBytes)
        }
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = stringResource(R.string.attachment_image),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(size)
                    .clip(RoundedCornerShape(7.dp)),
            )
            return
        }
    }
    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.Description,
            contentDescription = stringResource(R.string.attachment_document),
            modifier = Modifier.size(22.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun decodeAttachmentBitmap(bytes: ByteArray?): ImageBitmap? = runCatching {
    bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size).asImageBitmap() }
}.getOrNull()

private suspend fun writeBytesToUri(context: Context, uri: Uri, bytes: ByteArray): Boolean =
    withContext(Dispatchers.IO) {
        runCatching {
            val stream = context.contentResolver.openOutputStream(uri) ?: return@runCatching false
            stream.use { it.write(bytes) }
            true
        }.getOrDefault(false)
    }

@Composable
private fun AttachButton(
    onAttach: () -> Unit,
    buttonSize: Dp,
    iconSize: Dp,
) {
    IconButton(
        onClick = onAttach,
        modifier = Modifier.size(buttonSize),
    ) {
        Icon(
            imageVector = Icons.Outlined.Add,
            contentDescription = stringResource(R.string.add_attachment),
            modifier = Modifier.size(iconSize),
            tint = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ImageSettingsSheet(
    modelLabel: String,
    aspect: String,
    resolution: String,
    quality: String,
    aspectOptions: List<String>,
    resolutionOptions: List<String>,
    qualityOptions: List<String>,
    costUsd: Double?,
    onAspectChange: (String) -> Unit,
    onResolutionChange: (String) -> Unit,
    onQualityChange: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
        ) {
            Text(
                text = stringResource(R.string.image_settings_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = modelLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (aspectOptions.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.image_aspect),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    aspectOptions.forEach { option ->
                        FilterChip(
                            selected = aspect == option,
                            onClick = { onAspectChange(option) },
                            label = { Text(option) },
                        )
                    }
                }
            }
            if (resolutionOptions.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.image_resolution),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    resolutionOptions.forEach { option ->
                        FilterChip(
                            selected = resolution == option,
                            onClick = { onResolutionChange(option) },
                            label = { Text(option) },
                        )
                    }
                }
            }
            if (qualityOptions.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.image_quality),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    qualityOptions.forEach { option ->
                        FilterChip(
                            selected = quality == option,
                            onClick = { onQualityChange(option) },
                            label = { Text(option) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Text(
                    text = costUsd?.let {
                        stringResource(
                            R.string.image_estimated_cost,
                            String.format(Locale.US, "%.3f", it),
                        )
                    } ?: stringResource(R.string.image_cost_unknown),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.image_settings_done))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImageComposer(
    draft: String,
    isGenerating: Boolean,
    settingsSummary: String,
    references: List<UiAttachment>,
    isPreparing: Boolean,
    error: String?,
    intentStatusText: String?,
    showIntentChoice: Boolean,
    onChooseEditIntent: () -> Unit,
    onChooseNewIntent: () -> Unit,
    forceExpanded: Boolean = false,
    onDraftChange: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onRemoveReference: (String) -> Unit,
    onOpenReference: (UiAttachment) -> Unit,
    onAddReference: () -> Unit,
    onGenerate: () -> Unit,
    onStop: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val expanded = forceExpanded ||
        focused ||
        isGenerating ||
        references.isNotEmpty() ||
        isPreparing ||
        error != null

    LaunchedEffect(expanded) {
        if (expanded && focused) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        if (intentStatusText != null || showIntentChoice) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .testTag("image_intent_status"),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                ),
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    if (intentStatusText != null) {
                        Text(
                            text = intentStatusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (showIntentChoice) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = onChooseEditIntent,
                                modifier = Modifier.testTag("image_intent_choose_edit"),
                            ) {
                                Text(text = stringResource(R.string.image_intent_choose_edit))
                            }
                            TextButton(
                                onClick = onChooseNewIntent,
                                modifier = Modifier.testTag("image_intent_choose_new"),
                            ) {
                                Text(text = stringResource(R.string.image_intent_choose_new))
                            }
                        }
                    }
                }
            }
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag(if (expanded) "image_composer_expanded" else "image_composer_collapsed")
                .animateContentSize(),
            shape = RoundedCornerShape(27.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            BasicTextField(
                value = draft,
                onValueChange = onDraftChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("image_composer_input")
                    .focusRequester(focusRequester)
                    .onFocusChanged { focused = it.isFocused },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                ),
                minLines = if (expanded) 2 else 1,
                maxLines = if (expanded) 5 else 1,
                enabled = !isGenerating,
                decorationBox = { innerTextField ->
                    if (expanded) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            if (isPreparing) {
                                Text(
                                    text = stringResource(R.string.attachment_preparing),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(6.dp))
                            }
                            if (references.isNotEmpty()) {
                                ReferenceImageRow(
                                    references = references,
                                    onRemove = onRemoveReference,
                                    onOpen = onOpenReference,
                                )
                                Spacer(Modifier.height(8.dp))
                            }
                            if (error != null) {
                                Text(
                                    text = error,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                Spacer(Modifier.height(6.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 64.dp)
                                    .padding(horizontal = 4.dp),
                            ) {
                                if (draft.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.image_prompt_placeholder),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                innerTextField()
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(onClick = onAddReference, enabled = !isGenerating) {
                                    Icon(
                                        imageVector = Icons.Outlined.Add,
                                        contentDescription = stringResource(R.string.image_reference_add),
                                        modifier = Modifier.size(22.dp),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                ImageSettingsChip(
                                    summary = settingsSummary,
                                    enabled = !isGenerating,
                                    onClick = onOpenSettings,
                                )
                                Spacer(Modifier.width(8.dp))
                                ImageSendButton(
                                    draft = draft,
                                    isGenerating = isGenerating,
                                    compact = false,
                                    onGenerate = onGenerate,
                                    onStop = onStop,
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = onAddReference,
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = stringResource(R.string.image_reference_add),
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 6.dp)
                                    .heightIn(min = 30.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (draft.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.image_prompt_placeholder),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                innerTextField()
                            }
                            ImageSendButton(
                                draft = draft,
                                isGenerating = isGenerating,
                                compact = true,
                                onGenerate = onGenerate,
                                onStop = onStop,
                            )
                        }
                    }
                },
            )
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun ImageSettingsChip(
    summary: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.testTag("image_settings_button"),
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 38.dp)
                .padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Tune,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = summary,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ImageSendButton(
    draft: String,
    isGenerating: Boolean,
    compact: Boolean,
    onGenerate: () -> Unit,
    onStop: () -> Unit,
) {
    FilledIconButton(
        onClick = if (isGenerating) onStop else onGenerate,
        enabled = isGenerating || draft.isNotBlank(),
        modifier = Modifier.size(if (compact) 38.dp else 46.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) {
        Icon(
            imageVector = if (isGenerating) Icons.Outlined.Stop else Icons.Outlined.AutoAwesome,
            contentDescription = stringResource(
                if (isGenerating) R.string.stop else R.string.image_generate,
            ),
            modifier = Modifier.size(if (compact) 18.dp else 21.dp),
        )
    }
}

private fun Modifier.clearFocusOnTap(
    focusManager: FocusManager,
    onTap: () -> Unit = {},
): Modifier =
    pointerInput(focusManager) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            val up = waitForUpOrCancellation()
            if (up != null) {
                focusManager.clearFocus()
                onTap()
            }
        }
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Composer(
    draft: String,
    isGenerating: Boolean,
    effort: EffortLevel,
    effortSupported: Boolean,
    supportedEfforts: Set<EffortLevel>?,
    webSearchEnabled: Boolean,
    webSearchSupported: Boolean,
    toolStatus: String?,
    visionNotice: String?,
    onWebSearchToggle: () -> Unit,
    onDismissWebNotice: () -> Unit,
    forceExpanded: Boolean = false,
    pendingAttachments: List<UiAttachment>,
    isPreparingAttachments: Boolean,
    attachmentError: String?,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onEffortChange: (EffortLevel) -> Unit,
    onWebSearchChange: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onAttach: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val expanded = forceExpanded ||
        focused ||
        pendingAttachments.isNotEmpty() ||
        isPreparingAttachments ||
        attachmentError != null

    LaunchedEffect(expanded) {
        if (expanded && focused) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        toolStatus?.let { status ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .testTag("tool_status"),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                ),
            ) {
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
        visionNotice?.let { notice ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .testTag("vision_notice"),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                ),
            ) {
                Text(
                    text = notice,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
        Surface(
            modifier = Modifier.animateContentSize(),
            shape = RoundedCornerShape(27.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            BasicTextField(
                value = draft,
                onValueChange = {
                    onDismissWebNotice()
                    onDraftChange(it)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("composer_input")
                    .focusRequester(focusRequester)
                    .onFocusChanged { focused = it.isFocused },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                ),
                minLines = 1,
                maxLines = if (expanded) 6 else 1,
                decorationBox = { innerTextField ->
                    if (expanded) {
                        Column(
                            modifier = Modifier.padding(
                                start = 10.dp,
                                end = 10.dp,
                                top = 12.dp,
                                bottom = 8.dp,
                            ),
                        ) {
                            if (isPreparingAttachments) {
                                Text(
                                    text = stringResource(R.string.attachment_preparing),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(6.dp))
                            }
                            if (pendingAttachments.isNotEmpty()) {
                                PendingAttachmentRow(
                                    attachments = pendingAttachments,
                                    onRemove = onRemoveAttachment,
                                )
                                Spacer(Modifier.height(8.dp))
                            }
                            if (attachmentError != null) {
                                Text(
                                    text = attachmentError,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                Spacer(Modifier.height(6.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 44.dp)
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                            ) {
                                if (draft.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.message_placeholder),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                innerTextField()
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AttachButton(
                                    onAttach = onAttach,
                                    buttonSize = 44.dp,
                                    iconSize = 24.dp,
                                )
                                Spacer(Modifier.weight(1f))
                                if (webSearchSupported) {
                                    WebSearchButton(
                                        enabled = webSearchEnabled,
                                        supported = true,
                                        onClick = onWebSearchToggle,
                                    )
                                    Spacer(Modifier.width(4.dp))
                                }
                                EffortChip(
                                    effort = effort,
                                    enabled = effortSupported,
                                    supportedEfforts = supportedEfforts,
                                    onEffortChange = onEffortChange,
                                )
                                Spacer(Modifier.width(8.dp))
                                SendButton(
                                    draft = draft,
                                    isGenerating = isGenerating,
                                    onSend = {
                                        onDismissWebNotice()
                                        onSend()
                                    },
                                    onStop = onStop,
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AttachButton(
                                onAttach = onAttach,
                                buttonSize = 34.dp,
                                iconSize = 20.dp,
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 6.dp)
                                    .heightIn(min = 30.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (draft.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.message_placeholder),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                innerTextField()
                            }
                            SendButton(
                                draft = draft,
                                isGenerating = isGenerating,
                                compact = true,
                                onSend = {
                                    onDismissWebNotice()
                                    onSend()
                                },
                                onStop = onStop,
                            )
                        }
                    }
                },
            )
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun EffortGauge(
    effort: EffortLevel,
    options: List<EffortLevel>,
    size: Dp,
    enabled: Boolean,
) {
    val color = if (enabled) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    }
    val fraction = remember(effort, options) {
        if (options.size <= 1) {
            0.5f
        } else {
            options.indexOf(effort).coerceAtLeast(0).toFloat() / (options.size - 1)
        }
    }
    Canvas(modifier = Modifier.size(size)) {
        val strokeWidth = 2.dp.toPx()
        val radius = size.toPx() / 2f - strokeWidth
        val center = Offset(size.toPx() / 2f, size.toPx() / 2f)
        val arcSize = Size(radius * 2f, radius * 2f)
        val arcTopLeft = Offset(center.x - radius, center.y - radius)
        val startAngle = 135f
        val sweep = 270f
        drawArc(
            color = color.copy(alpha = 0.28f),
            startAngle = startAngle,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
        )
        drawArc(
            color = color,
            startAngle = startAngle,
            sweepAngle = sweep * fraction,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
        )
        val angle = (startAngle + sweep * fraction) * PI.toFloat() / 180f
        val needleLength = radius * 0.58f
        drawLine(
            color = color,
            start = center,
            end = Offset(
                center.x + cos(angle) * needleLength,
                center.y + sin(angle) * needleLength,
            ),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun WebSearchButton(
    enabled: Boolean,
    supported: Boolean,
    onClick: () -> Unit,
    compact: Boolean = false,
) {
    val size = if (compact) 34.dp else 40.dp
    val iconSize = if (compact) 18.dp else 20.dp
    val active = enabled && supported
    val toggleDescription = stringResource(R.string.web_search_toggle)
    val tint = when {
        active -> MaterialTheme.colorScheme.primary
        supported -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
    }
    Box {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .size(size)
                .testTag("web_search_button")
                .semantics {
                    contentDescription = toggleDescription
                },
            shape = CircleShape,
            color = if (active) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
            } else {
                Color.Transparent
            },
            contentColor = tint,
            border = BorderStroke(
                1.dp,
                if (active) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(
                        alpha = if (supported) 1f else 0.5f,
                    )
                },
            ),
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Public,
                    contentDescription = null,
                    modifier = Modifier.size(iconSize),
                    tint = tint,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EffortChip(
    effort: EffortLevel,
    enabled: Boolean,
    supportedEfforts: Set<EffortLevel>?,
    compact: Boolean = false,
    onEffortChange: (EffortLevel) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val options = remember(supportedEfforts) {
        supportedEfforts
            ?.sortedBy { it.ordinal }
            ?.ifEmpty { EffortLevel.entries }
            ?: EffortLevel.entries
    }
    val description = if (enabled) {
        stringResource(R.string.effort_selected_description, stringResource(effort.labelRes()))
    } else {
        stringResource(R.string.effort_unavailable_description)
    }
    val size = if (compact) 34.dp else 40.dp

    Surface(
        onClick = { if (enabled) expanded = true },
        enabled = enabled,
        modifier = Modifier
            .size(size)
            .testTag("effort_button")
            .semantics { contentDescription = description },
        shape = CircleShape,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            1.dp,
            if (enabled) {
                MaterialTheme.colorScheme.outlineVariant
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            },
        ),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            EffortGauge(
                effort = effort,
                options = options,
                size = if (compact) 18.dp else 20.dp,
                enabled = enabled,
            )
        }
    }

    if (expanded) {
        EffortPickerSheet(
            effort = effort,
            options = options,
            onSelect = { level ->
                expanded = false
                onEffortChange(level)
            },
            onDismiss = { expanded = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EffortPickerSheet(
    effort: EffortLevel,
    options: List<EffortLevel>,
    onSelect: (EffortLevel) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        EffortSheetContent(
            effort = effort,
            options = options,
            onSelect = onSelect,
            onDismiss = onDismiss,
        )
    }
}

@Composable
fun EffortSheetContent(
    effort: EffortLevel,
    options: List<EffortLevel>,
    onSelect: (EffortLevel) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.effort_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.close),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp),
        ) {
            items(items = options, key = { it.storageKey }) { level ->
                val selected = level == effort
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(level) }
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(level.labelRes()),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(level.descriptionRes()),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (selected) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (level != options.last()) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.effort_help),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SendButton(
    draft: String,
    isGenerating: Boolean,
    compact: Boolean = false,
    onSend: () -> Unit,
    onStop: () -> Unit,
) {
    val description = stringResource(if (isGenerating) R.string.stop else R.string.send)

    FilledIconButton(
        onClick = if (isGenerating) onStop else onSend,
        enabled = isGenerating || draft.isNotBlank(),
        modifier = Modifier.size(if (compact) 38.dp else 46.dp),
        shape = CircleShape,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) {
        Icon(
            imageVector = if (isGenerating) {
                Icons.Outlined.Stop
            } else {
                Icons.AutoMirrored.Outlined.Send
            },
            contentDescription = description,
            modifier = Modifier.size(if (compact) 18.dp else 21.dp),
        )
    }
}

private enum class HistoryFilter {
    ALL,
    PINNED,
}

@Composable
private fun DrawerContent(
    history: List<ConversationSummary>,
    historySearchQuery: String,
    historySearchResults: List<ConversationSummary>,
    drafts: List<DraftRecord>,
    conversationDraftIds: Set<String>,
    activeDraftId: String?,
    selectedId: String?,
    generatingConversationIds: Set<String>,
    onNewChat: () -> Unit,
    onNewGraphicsChat: () -> Unit,
    onSelect: (String) -> Unit,
    onSelectDraft: (String) -> Unit,
    onDeleteDraft: (String) -> Unit,
    onDeleteConversationDraft: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onSetPinned: (String, Boolean) -> Unit,
    onHistorySearchQueryChange: (String) -> Unit,
    onExport: (String, ConversationExportFormat) -> Unit,
    onOpenWorkspace: () -> Unit,
    onSettings: () -> Unit,
    onClose: () -> Unit,
    speedDialExpanded: Boolean,
    onSpeedDialExpandedChange: (Boolean) -> Unit,
) {
    var menuForId by remember { mutableStateOf<String?>(null) }
    var draftMenuForId by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<ConversationSummary?>(null) }
    var deleteTarget by remember { mutableStateOf<ConversationSummary?>(null) }
    var historyFilter by rememberSaveable { mutableStateOf(HistoryFilter.ALL) }
    var searchExpanded by rememberSaveable {
        mutableStateOf(historySearchQuery.isNotBlank())
    }
    val searchFocusRequester = remember { FocusRequester() }
    val sourceHistory = if (historySearchQuery.isBlank()) history else historySearchResults
    val hasPinnedConversations = history.any { it.pinned }
    val effectiveFilter = if (hasPinnedConversations) historyFilter else HistoryFilter.ALL
    val visibleHistory = if (effectiveFilter == HistoryFilter.PINNED) {
        sourceHistory.filter { it.pinned }
    } else {
        sourceHistory
    }
    val normalizedSearch = normalizeSearchText(historySearchQuery)
    val visibleDrafts = if (effectiveFilter == HistoryFilter.PINNED) {
        emptyList()
    } else {
        drafts.filter { draft ->
            normalizedSearch.isBlank() ||
                normalizeSearchText(draft.previewText).contains(normalizedSearch)
        }
    }
    val blurRadius by animateDpAsState(
        targetValue = if (speedDialExpanded) 7.dp else 0.dp,
        animationSpec = tween(durationMillis = 180),
        label = "drawerBlur",
    )
    val scrimAlpha by animateFloatAsState(
        targetValue = if (speedDialExpanded) 0.32f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "drawerScrim",
    )

    LaunchedEffect(searchExpanded) {
        if (searchExpanded) {
            delay(60)
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    ModalDrawerSheet(
        modifier = Modifier.width(310.dp),
        drawerShape = RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surface,
        drawerContentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (blurRadius.value > 0f) {
                            Modifier.blur(blurRadius)
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.brand_short),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (hasPinnedConversations) {
                        IconButton(
                            onClick = {
                                historyFilter = if (effectiveFilter == HistoryFilter.PINNED) {
                                    HistoryFilter.ALL
                                } else {
                                    HistoryFilter.PINNED
                                }
                            },
                            modifier = Modifier.testTag("history_pinned_filter"),
                        ) {
                            Icon(
                                imageVector = if (effectiveFilter == HistoryFilter.PINNED) {
                                    Icons.Filled.PushPin
                                } else {
                                    Icons.Outlined.PushPin
                                },
                                contentDescription = stringResource(
                                    if (effectiveFilter == HistoryFilter.PINNED) {
                                        R.string.history_pinned_filter_all
                                    } else {
                                        R.string.history_pinned_filter_show
                                    },
                                ),
                                tint = if (effectiveFilter == HistoryFilter.PINNED) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            val next = !searchExpanded
                            searchExpanded = next
                            if (!next && historySearchQuery.isNotEmpty()) {
                                onHistorySearchQueryChange("")
                            }
                        },
                        modifier = Modifier.testTag("history_search_toggle"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = stringResource(
                                if (searchExpanded) {
                                    R.string.history_search_close
                                } else {
                                    R.string.history_search_open
                                },
                            ),
                            tint = if (searchExpanded) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                AnimatedVisibility(visible = searchExpanded) {
                    Column {
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = historySearchQuery,
                            onValueChange = onHistorySearchQueryChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(searchFocusRequester)
                                .testTag("history_search_field"),
                            placeholder = { Text(stringResource(R.string.history_search)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = null,
                                )
                            },
                            trailingIcon = if (historySearchQuery.isNotEmpty()) {
                                {
                                    IconButton(
                                        onClick = { onHistorySearchQueryChange("") },
                                        modifier = Modifier.testTag("history_search_clear"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = stringResource(R.string.clear_search),
                                        )
                                    }
                                }
                            } else {
                                {
                                    IconButton(
                                        onClick = { searchExpanded = false },
                                        modifier = Modifier.testTag("history_search_collapse"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = stringResource(
                                                R.string.history_search_close,
                                            ),
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }

                if (!searchExpanded) {
                    Spacer(Modifier.height(8.dp))
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (visibleDrafts.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.draft_section),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 10.dp),
                        )
                        Spacer(Modifier.height(6.dp))
                        visibleDrafts.forEach { draft ->
                            Box {
                                HistoryRow(
                                    title = draft.title.ifBlank {
                                        stringResource(R.string.draft_section)
                                    },
                                    kind = if (draft.mode == ComposerMode.IMAGE.storageKey) {
                                        ConversationKind.IMAGE
                                    } else {
                                        ConversationKind.CHAT
                                    },
                                    isGenerating = false,
                                    selected = activeDraftId == draft.id,
                                    pinned = false,
                                    showDraftBadge = true,
                                    menuTestTag = "draft_menu_${draft.id}",
                                    onClick = { onSelectDraft(draft.id) },
                                    onMenu = { draftMenuForId = draft.id },
                                )
                                DropdownMenu(
                                    expanded = draftMenuForId == draft.id,
                                    onDismissRequest = { draftMenuForId = null },
                                    modifier = Modifier.width(220.dp),
                                    containerColor = MaterialTheme.colorScheme.surface,
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.delete_draft)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.Delete,
                                                contentDescription = null,
                                            )
                                        },
                                        onClick = {
                                            draftMenuForId = null
                                            onDeleteDraft(draft.id)
                                        },
                                        modifier = Modifier.testTag("draft_delete_${draft.id}"),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    if (visibleHistory.isNotEmpty()) {
                        Text(
                            text = stringResource(
                                if (historySearchQuery.isNotBlank()) {
                                    R.string.history_results
                                } else {
                                    R.string.recent
                                },
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 10.dp),
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    if (visibleHistory.isEmpty() && visibleDrafts.isEmpty()) {
                        val emptyText = when {
                            history.isEmpty() && historySearchQuery.isBlank() -> R.string.history_empty
                            effectiveFilter == HistoryFilter.PINNED &&
                                historySearchQuery.isBlank() -> R.string.history_no_pinned
                            else -> R.string.history_no_results
                        }
                        Text(
                            text = stringResource(emptyText),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp),
                        )
                    }
                    visibleHistory.forEach { item ->
                        Box {
                            HistoryRow(
                                title = item.title,
                                kind = item.kind,
                                isGenerating = item.id in generatingConversationIds,
                                selected = selectedId == item.id,
                                pinned = item.pinned,
                                showDraftBadge = item.id in conversationDraftIds,
                                menuTestTag = "history_menu_${item.id}",
                                onClick = { onSelect(item.id) },
                                onMenu = { menuForId = item.id },
                            )
                            DropdownMenu(
                                expanded = menuForId == item.id,
                                onDismissRequest = { menuForId = null },
                                modifier = Modifier.width(240.dp),
                                containerColor = MaterialTheme.colorScheme.surface,
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(
                                                if (item.pinned) {
                                                    R.string.unpin_conversation
                                                } else {
                                                    R.string.pin_conversation
                                                },
                                            ),
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.PushPin,
                                            contentDescription = null,
                                        )
                                    },
                                    onClick = {
                                        menuForId = null
                                        onSetPinned(item.id, !item.pinned)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.rename)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = null,
                                        )
                                    },
                                    onClick = {
                                        menuForId = null
                                        renameTarget = item
                                    },
                                )
                                if (item.id in conversationDraftIds) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.delete_draft)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.Delete,
                                                contentDescription = null,
                                            )
                                        },
                                        onClick = {
                                            menuForId = null
                                            onDeleteConversationDraft(item.id)
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.export_markdown)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Description,
                                            contentDescription = null,
                                        )
                                    },
                                    onClick = {
                                        menuForId = null
                                        onExport(item.id, ConversationExportFormat.MARKDOWN)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.export_json)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Save,
                                            contentDescription = null,
                                        )
                                    },
                                    onClick = {
                                        menuForId = null
                                        onExport(item.id, ConversationExportFormat.JSON)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.delete)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = null,
                                        )
                                    },
                                    onClick = {
                                        menuForId = null
                                        deleteTarget = item
                                    },
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        DrawerNavRow(
                            text = stringResource(R.string.workspace),
                            icon = Icons.Outlined.Folder,
                            onClick = onOpenWorkspace,
                            modifier = Modifier.testTag("drawer_workspace"),
                        )
                        DrawerNavRow(
                            text = stringResource(R.string.settings),
                            icon = Icons.Outlined.Settings,
                            onClick = onSettings,
                        )
                    }
                    Spacer(Modifier.width(60.dp))
                }
            }

            if (scrimAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            MaterialTheme.colorScheme.scrim.copy(alpha = scrimAlpha),
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onSpeedDialExpandedChange(false) }
                        .testTag("new_chat_speed_dial_scrim"),
                )
            }

            NewChatSpeedDial(
                expanded = speedDialExpanded,
                onExpand = { onSpeedDialExpandedChange(true) },
                onCollapse = { onSpeedDialExpandedChange(false) },
                onNewChat = onNewChat,
                onNewGraphicsChat = onNewGraphicsChat,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            )
        }
    }

    renameTarget?.let { target ->
        RenameConversationDialog(
            target = target,
            onDismiss = { renameTarget = null },
            onRename = { title ->
                onRename(target.id, title)
                renameTarget = null
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.delete_conversation)) },
            text = { Text(stringResource(R.string.delete_conversation_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(target.id)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun RenameConversationDialog(
    target: ConversationSummary,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
) {
    var title by rememberSaveable(target.id) { mutableStateOf(target.title) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename_conversation)) },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(stringResource(R.string.conversation_title)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onRename(title) },
                enabled = title.isNotBlank(),
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun NewChatSpeedDial(
    expanded: Boolean,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    onNewChat: () -> Unit,
    onNewGraphicsChat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.testTag("new_chat_speed_dial"),
        horizontalAlignment = Alignment.End,
    ) {
        SpeedDialMiniAction(
            visible = expanded,
            label = stringResource(R.string.new_chat),
            icon = Icons.Outlined.Cloud,
            testTag = "new_chat_mini_chat",
            enterDelayMillis = 35,
            onClick = {
                onCollapse()
                onNewChat()
            },
            modifier = Modifier.padding(bottom = 10.dp),
        )
        SpeedDialMiniAction(
            visible = expanded,
            label = stringResource(R.string.new_graphics_chat),
            icon = Icons.Outlined.Image,
            testTag = "new_chat_mini_graphics",
            enterDelayMillis = 0,
            onClick = {
                onCollapse()
                onNewGraphicsChat()
            },
            modifier = Modifier.padding(bottom = 10.dp),
        )
        MainNewChatButton(
            expanded = expanded,
            onExpand = onExpand,
            onCollapse = onCollapse,
            onNewChat = onNewChat,
        )
    }
}

@Composable
private fun SpeedDialMiniAction(
    visible: Boolean,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    testTag: String,
    enterDelayMillis: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(
            animationSpec = tween(durationMillis = 170, delayMillis = enterDelayMillis),
        ) + slideInVertically(
            animationSpec = tween(durationMillis = 200, delayMillis = enterDelayMillis),
            initialOffsetY = { it },
        ) + scaleIn(
            animationSpec = tween(durationMillis = 180, delayMillis = enterDelayMillis),
            initialScale = 0.8f,
        ),
        exit = fadeOut(
            animationSpec = tween(durationMillis = 120),
        ) + slideOutVertically(
            animationSpec = tween(durationMillis = 150),
            targetOffsetY = { it },
        ) + scaleOut(
            animationSpec = tween(durationMillis = 140),
            targetScale = 0.85f,
        ),
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .clickable(role = Role.Button, onClick = onClick)
                .testTag(testTag),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 2.dp,
                shadowElevation = 2.dp,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(10.dp))
            Surface(
                modifier = Modifier.size(46.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shadowElevation = 4.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MainNewChatButton(
    expanded: Boolean,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    onNewChat: () -> Unit,
) {
    val description = stringResource(
        if (expanded) R.string.speed_dial_close else R.string.new_chat,
    )
    val longClickLabel = stringResource(
        if (expanded) R.string.close else R.string.new_chat_long_press,
    )

    Box(
        modifier = Modifier
            .height(56.dp)
            .animateContentSize()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.primary)
            .combinedClickable(
                onClick = { if (expanded) onCollapse() else onNewChat() },
                onLongClick = { if (expanded) onCollapse() else onExpand() },
                onLongClickLabel = longClickLabel,
                role = Role.Button,
            )
            .semantics { contentDescription = description }
            .testTag("new_chat_button"),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .height(56.dp)
                .padding(horizontal = if (expanded) 20.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            AnimatedContent(
                targetState = expanded,
                transitionSpec = {
                    if (targetState) {
                        (
                            fadeIn(tween(durationMillis = 160, delayMillis = 40)) +
                                scaleIn(
                                    animationSpec = tween(durationMillis = 180, delayMillis = 40),
                                    initialScale = 0.7f,
                                )
                            ) togetherWith (
                            fadeOut(tween(durationMillis = 100)) +
                                scaleOut(tween(durationMillis = 100), targetScale = 0.7f)
                            )
                    } else {
                        (
                            fadeIn(tween(durationMillis = 140)) +
                                scaleIn(tween(durationMillis = 160), initialScale = 0.7f)
                            ) togetherWith (
                            fadeOut(tween(durationMillis = 90)) +
                                scaleOut(tween(durationMillis = 90), targetScale = 0.7f)
                            )
                    }
                },
                contentAlignment = Alignment.Center,
                label = "newChatButtonIcon",
            ) { open ->
                if (open) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_new_chat),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
            AnimatedVisibility(visible = expanded) {
                Row {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.speed_dial_open_label),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(
    title: String,
    kind: ConversationKind,
    isGenerating: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onMenu: () -> Unit,
    pinned: Boolean = false,
    showDraftBadge: Boolean = false,
    menuTestTag: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
            )
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ConversationKindIcon(
            kind = kind,
            tint = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (showDraftBadge) {
            Text(
                text = stringResource(R.string.draft_badge),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                modifier = Modifier
                    .padding(start = 4.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            )
            Spacer(Modifier.width(4.dp))
        }
        if (isGenerating) {
            GeneratingDots()
            Spacer(Modifier.width(4.dp))
        }
        if (pinned) {
            Icon(
                imageVector = Icons.Outlined.PushPin,
                contentDescription = stringResource(R.string.pinned_conversation),
                modifier = Modifier.size(15.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        IconButton(
            onClick = onMenu,
            modifier = Modifier
                .size(36.dp)
                .then(
                    if (menuTestTag != null) Modifier.testTag(menuTestTag) else Modifier,
                ),
        ) {
            Icon(
                imageVector = Icons.Outlined.MoreVert,
                contentDescription = stringResource(R.string.more_options),
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ConversationKindIcon(
    kind: ConversationKind,
    tint: Color,
) {
    val description = stringResource(kind.descriptionRes())
    when (kind) {
        ConversationKind.CHAT -> Icon(
            painter = painterResource(R.drawable.ic_history_chat),
            contentDescription = description,
            modifier = Modifier.size(18.dp),
            tint = tint,
        )
        ConversationKind.IMAGE -> Icon(
            imageVector = Icons.Outlined.Image,
            contentDescription = description,
            modifier = Modifier.size(18.dp),
            tint = tint,
        )
        ConversationKind.MIXED -> Icon(
            painter = painterResource(R.drawable.ic_history_mixed),
            contentDescription = description,
            modifier = Modifier.size(18.dp),
            tint = tint,
        )
    }
}

@Composable
private fun GeneratingDots() {
    val transition = rememberInfiniteTransition(label = "history-generating")
    val description = stringResource(R.string.history_generating)
    Row(
        modifier = Modifier.semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(3) { index ->
            val alpha by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 420, delayMillis = index * 140),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "history-dot-$index",
            )
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .background(
                        MaterialTheme.colorScheme.primary.copy(alpha = alpha),
                        CircleShape,
                    ),
            )
        }
    }
}

private fun ConversationKind.descriptionRes(): Int = when (this) {
    ConversationKind.CHAT -> R.string.history_kind_chat
    ConversationKind.IMAGE -> R.string.history_kind_image
    ConversationKind.MIXED -> R.string.history_kind_mixed
}

@Composable
private fun DrawerNavRow(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelSheet(
    choices: List<ModelChoice>,
    selected: ModelSelection,
    imageSelected: ModelSelection,
    initialTab: ComposerMode,
    favoriteModelKeys: Set<String>,
    onSelect: (ModelChoice) -> Unit,
    onToggleFavorite: (ModelChoice) -> Unit,
    onManageProviders: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        ModelSheetContent(
            choices = choices,
            selected = selected,
            imageSelected = imageSelected,
            initialTab = initialTab,
            favoriteModelKeys = favoriteModelKeys,
            onSelect = onSelect,
            onToggleFavorite = onToggleFavorite,
            onManageProviders = onManageProviders,
        )
    }
}

@Composable
fun ModelSheetContent(
    choices: List<ModelChoice>,
    selected: ModelSelection,
    onSelect: (ModelChoice) -> Unit,
    onManageProviders: () -> Unit,
    imageSelected: ModelSelection = ModelSelection(),
    initialTab: ComposerMode = ComposerMode.CHAT,
    favoriteModelKeys: Set<String> = emptySet(),
    onToggleFavorite: (ModelChoice) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }
    var selectedProviderId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedTab by rememberSaveable { mutableStateOf(initialTab) }
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val tabChoices = remember(choices, selectedTab) {
        choices.filter { choice ->
            if (selectedTab == ComposerMode.IMAGE) {
                choice.imageModel != null
            } else {
                choice.imageModel == null
            }
        }
    }
    val providerOptions = remember(tabChoices) {
        tabChoices
            .map { it.providerId to it.providerName }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
    }
    val activeProviderId = selectedProviderId?.takeIf { id ->
        providerOptions.any { it.first == id }
    }
    val normalizedQuery = query.trim().lowercase()
    val filtered = remember(tabChoices, normalizedQuery, favoriteModelKeys, activeProviderId) {
        val providerChoices = if (activeProviderId == null) {
            tabChoices
        } else {
            tabChoices.filter { it.providerId == activeProviderId }
        }
        val matching = if (normalizedQuery.isEmpty()) {
            providerChoices
        } else {
            providerChoices.filter { choice ->
                choice.displayName.lowercase().contains(normalizedQuery) ||
                    choice.providerName.lowercase().contains(normalizedQuery) ||
                    choice.modelId.lowercase().contains(normalizedQuery) ||
                    choice.accountLabel?.lowercase()?.contains(normalizedQuery) == true
            }
        }
        FavoriteModels.orderByFavorite(
            items = matching,
            favorites = favoriteModelKeys,
            key = { it.favoriteKey },
        )
    }
    val selectedForTab = if (selectedTab == ComposerMode.IMAGE) imageSelected else selected
    val listState = rememberLazyListState()
    val selectedChoice = remember(tabChoices, selectedForTab) {
        tabChoices.firstOrNull { choice ->
            choice.providerId == selectedForTab.providerId &&
                choice.modelId == selectedForTab.modelId &&
                choice.accountId == selectedForTab.accountId
        }
    }
    val showPinned = selectedChoice != null &&
        normalizedQuery.isEmpty() &&
        (activeProviderId == null || selectedChoice.providerId == activeProviderId)
    val pinnedChoice = selectedChoice.takeIf { showPinned }
    val listChoices = remember(filtered, selectedChoice, showPinned) {
        val pinned = selectedChoice ?: return@remember filtered
        if (showPinned) {
            filtered.filterNot { choice ->
                choice.providerId == pinned.providerId &&
                    choice.modelId == pinned.modelId &&
                    choice.accountId == pinned.accountId
            }
        } else {
            filtered
        }
    }

    LaunchedEffect(selectedTab) {
        selectedProviderId = null
    }

    LaunchedEffect(normalizedQuery, selectedTab, activeProviderId) {
        listState.scrollToItem(0)
    }

    LaunchedEffect(searchExpanded) {
        if (searchExpanded) {
            delay(80)
            runCatching { searchFocusRequester.requestFocus() }
            keyboardController?.show()
        } else {
            keyboardController?.hide()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.model_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = {
                    if (filtersExpanded) {
                        filtersExpanded = false
                        selectedProviderId = null
                    } else {
                        filtersExpanded = true
                    }
                },
                modifier = Modifier.testTag("model_sheet_filters_toggle"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.FilterList,
                    contentDescription = stringResource(
                        if (filtersExpanded) {
                            R.string.model_sheet_filters_hide
                        } else {
                            R.string.model_sheet_filters_show
                        },
                    ),
                    tint = if (filtersExpanded) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            IconButton(
                onClick = {
                    if (searchExpanded) {
                        searchExpanded = false
                        query = ""
                    } else {
                        searchExpanded = true
                    }
                },
                modifier = Modifier.testTag("model_sheet_search_toggle"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = stringResource(
                        if (searchExpanded) R.string.close_search else R.string.search_models,
                    ),
                    tint = if (searchExpanded) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            IconButton(onClick = onManageProviders) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.model_sheet_manage),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        AnimatedVisibility(
            visible = searchExpanded,
            enter = expandVertically(
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                expandFrom = Alignment.Top,
            ) + fadeIn(tween(durationMillis = 160)),
            exit = shrinkVertically(
                animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                shrinkTowards = Alignment.Top,
            ) + fadeOut(tween(durationMillis = 120)),
        ) {
            Column(modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(searchFocusRequester)
                        .testTag("model_sheet_search_field"),
                    placeholder = { Text(stringResource(R.string.search_models)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                        )
                    },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = { query = "" },
                                modifier = Modifier.testTag("model_sheet_search_clear"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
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
        }
        Spacer(Modifier.height(4.dp))
        TabRow(
            selectedTabIndex = if (selectedTab == ComposerMode.IMAGE) 1 else 0,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary,
        ) {
            Tab(
                selected = selectedTab == ComposerMode.CHAT,
                onClick = { selectedTab = ComposerMode.CHAT },
                text = { Text(stringResource(R.string.chat_model_tab)) },
            )
            Tab(
                selected = selectedTab == ComposerMode.IMAGE,
                onClick = { selectedTab = ComposerMode.IMAGE },
                text = { Text(stringResource(R.string.image_model_tab)) },
            )
        }
        AnimatedVisibility(
            visible = filtersExpanded,
            enter = expandVertically(
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                expandFrom = Alignment.Top,
            ) + fadeIn(tween(durationMillis = 160)),
            exit = shrinkVertically(
                animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                shrinkTowards = Alignment.Top,
            ) + fadeOut(tween(durationMillis = 120)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(top = 10.dp, bottom = 2.dp)
                    .testTag("model_sheet_provider_chips"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProviderFilterChip(
                    label = stringResource(R.string.provider_filter_all),
                    selected = activeProviderId == null,
                    testTag = "model_sheet_provider_chip_all",
                    onClick = { selectedProviderId = null },
                )
                providerOptions.forEach { (providerId, providerName) ->
                    ProviderFilterChip(
                        label = providerName,
                        selected = activeProviderId == providerId,
                        testTag = "model_sheet_provider_chip_$providerId",
                        onClick = {
                            selectedProviderId = if (activeProviderId == providerId) {
                                null
                            } else {
                                providerId
                            }
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        if (pinnedChoice == null && filtered.isEmpty()) {
            Text(
                text = stringResource(
                    if (selectedTab == ComposerMode.IMAGE && tabChoices.isEmpty()) {
                        R.string.image_models_empty
                    } else {
                        R.string.no_models_match
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (pinnedChoice != null) {
                    item(key = "pinned_selected_model") {
                        ModelChoiceRow(
                            choice = pinnedChoice,
                            selected = true,
                            favorite = pinnedChoice.favoriteKey in favoriteModelKeys,
                            currentModel = true,
                            onSelect = { onSelect(pinnedChoice) },
                            onToggleFavorite = { onToggleFavorite(pinnedChoice) },
                        )
                    }
                    if (listChoices.isNotEmpty()) {
                        item(key = "pinned_selected_divider") {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 4.dp),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                        }
                    }
                }
                items(
                    items = listChoices,
                    key = { choice ->
                        "${choice.providerId}|${choice.modelId}|${choice.accountId}"
                    },
                ) { choice ->
                    ModelChoiceRow(
                        choice = choice,
                        selected = selectedForTab.providerId == choice.providerId &&
                            selectedForTab.modelId == choice.modelId &&
                            selectedForTab.accountId == choice.accountId,
                        favorite = choice.favoriteKey in favoriteModelKeys,
                        onSelect = { onSelect(choice) },
                        onToggleFavorite = { onToggleFavorite(choice) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ProviderFilterChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                maxLines = 1,
                softWrap = false,
            )
        },
        modifier = Modifier.testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surface,
            labelColor = MaterialTheme.colorScheme.onSurface,
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
        ),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ModelChoiceRow(
    choice: ModelChoice,
    selected: Boolean,
    favorite: Boolean,
    onSelect: () -> Unit,
    onToggleFavorite: () -> Unit,
    currentModel: Boolean = false,
) {
    val shape = RoundedCornerShape(12.dp)
    val haptics = LocalHapticFeedback.current
    val toggleLabel = stringResource(
        if (favorite) R.string.favorite_remove else R.string.favorite_add,
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(
                onClick = onSelect,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggleFavorite()
                },
            )
            .semantics {
                this.selected = selected
                role = Role.RadioButton
                customActions = listOf(
                    CustomAccessibilityAction(toggleLabel) {
                        onToggleFavorite()
                        true
                    },
                )
            },
        shape = shape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        border = BorderStroke(
            1.dp,
            if (selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = choice.displayName,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    ),
                )
                Text(
                    text = buildString {
                        append(choice.providerName)
                        choice.accountLabel?.let {
                            append(" · ")
                            append(it)
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            if (currentModel || favorite) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (currentModel) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = stringResource(R.string.current_model),
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (favorite) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = stringResource(R.string.favorite_model),
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

private fun ChatUiState.hasImageChoice(): Boolean = modelChoices.any { choice ->
    choice.imageModel != null &&
        choice.providerId == activeImageSelection.providerId &&
        choice.modelId == activeImageSelection.modelId &&
        choice.accountId == activeImageSelection.accountId
}

private fun ChatUiState.imageModelOptions(): ImageModelInfo? =
    modelChoices.firstOrNull { choice ->
        choice.imageModel != null &&
            choice.providerId == activeImageSelection.providerId &&
            choice.modelId == activeImageSelection.modelId &&
            choice.accountId == activeImageSelection.accountId
    }?.imageModel
