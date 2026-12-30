package bartku.promptly.mobile.feature.settings

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import bartku.promptly.mobile.R
import bartku.promptly.mobile.core.domain.AccountStatus
import bartku.promptly.mobile.core.domain.EffortLevel
import bartku.promptly.mobile.data.settings.AiResponseStyle
import bartku.promptly.mobile.data.settings.EditorToolbarLayout
import bartku.promptly.mobile.data.settings.ModelSelection
import bartku.promptly.mobile.data.settings.NotificationContentMode
import bartku.promptly.mobile.data.settings.ThemeMode
import bartku.promptly.mobile.ui.common.labelRes
import bartku.promptly.mobile.ui.components.BrandMark
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val WEBSITE_URL = "https://bartku.eu"
private const val GITHUB_URL = "https://github.bartku.eu"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit = {},
    onThemeModeChange: (ThemeMode) -> Unit = {},
    onDefaultEffortChange: (EffortLevel) -> Unit = {},
    onDefaultWebSearchChange: (Boolean) -> Unit = {},
    onLanguageChange: (String) -> Unit = {},
    onAddAccount: (providerId: String, label: String, apiKey: String, onResult: (Boolean) -> Unit) -> Unit =
        { _, _, _, _ -> },
    onValidateAccount: (String) -> Unit = {},
    onDisconnectAccount: (String) -> Unit = {},
    onRefreshModels: () -> Unit = {},
    onClearFeedback: () -> Unit = {},
    onModelRefreshNoticeConsumed: () -> Unit = {},
    onClearLocalData: () -> Unit = {},
    onResponseNotificationsChange: (Boolean) -> Unit = {},
    onNotificationContentChange: (NotificationContentMode) -> Unit = {},
    onNotificationPermissionResult: (Boolean) -> Unit = {},
    onRefreshNotificationPermission: () -> Unit = {},
    onDefaultChatModelEnabledChange: (Boolean) -> Unit = {},
    onDefaultChatModelChange: (bartku.promptly.mobile.data.settings.ModelSelection) -> Unit = {},
    onDefaultImageModelEnabledChange: (Boolean) -> Unit = {},
    onDefaultImageModelChange: (bartku.promptly.mobile.data.settings.ModelSelection) -> Unit = {},
    onChatImageToolsEnabledChange: (Boolean) -> Unit = {},
    onShowReasoningChange: (Boolean) -> Unit = {},
    onEditorToolbarLayoutChange: (EditorToolbarLayout) -> Unit = {},
    onResponseStyleChange: (AiResponseStyle) -> Unit = {},
    onImageIntentLlmRouterEnabledChange: (Boolean) -> Unit = {},
    onChatImageModelEnabledChange: (Boolean) -> Unit = {},
    onChatImageModelChange: (bartku.promptly.mobile.data.settings.ModelSelection) -> Unit = {},
    onImageRouterModelEnabledChange: (Boolean) -> Unit = {},
    onImageRouterModelChange: (bartku.promptly.mobile.data.settings.ModelSelection) -> Unit = {},
) {
    var showAddAccount by rememberSaveable { mutableStateOf(false) }
    var pendingDisconnectId by rememberSaveable { mutableStateOf<String?>(null) }
    var showClearDataDialog by rememberSaveable { mutableStateOf(false) }
    var showDefaultChatPicker by rememberSaveable { mutableStateOf(false) }
    var showDefaultImagePicker by rememberSaveable { mutableStateOf(false) }
    var showChatImagePicker by rememberSaveable { mutableStateOf(false) }
    var showImageRouterPicker by rememberSaveable { mutableStateOf(false) }
    var effortExpanded by rememberSaveable { mutableStateOf(false) }
    var toolbarLayoutExpanded by rememberSaveable { mutableStateOf(false) }
    var responseStyleExpanded by rememberSaveable { mutableStateOf(false) }
    var themeExpanded by rememberSaveable { mutableStateOf(false) }
    var languageExpanded by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        onNotificationPermissionResult(granted)
    }

    LaunchedEffect(Unit) {
        onRefreshNotificationPermission()
    }

    fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onResponseNotificationsChange(true)
        }
    }

    fun openNotificationSettings() {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                },
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { SectionHeader(stringResource(R.string.section_providers)) }
            item {
                SettingsCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        if (state.accounts.isEmpty()) {
                            Text(
                                text = stringResource(R.string.providers_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.providers_empty_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            state.accounts.forEachIndexed { index, account ->
                                AccountRow(
                                    account = account,
                                    busy = state.busy,
                                    onValidate = { onValidateAccount(account.id) },
                                    onDisconnect = { pendingDisconnectId = account.id },
                                )
                                if (index < state.accounts.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(vertical = 6.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                onClick = {
                                    onClearFeedback()
                                    showAddAccount = true
                                },
                                enabled = state.providers.isNotEmpty() && !state.busy,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(
                                    horizontal = 10.dp,
                                    vertical = 10.dp,
                                ),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.add_account),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            OutlinedButton(
                                onClick = onRefreshModels,
                                enabled = !state.busy && state.accounts.isNotEmpty(),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(
                                    horizontal = 10.dp,
                                    vertical = 10.dp,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("refresh_models_button"),
                            ) {
                                if (state.busy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.refresh_models_short),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        if (state.feedback != null) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = state.feedback,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (state.feedbackIsError) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            )
                        }
                    }
                }
            }

            item { SectionHeader(stringResource(R.string.section_chat)) }
            item {
                SettingsCard {
                    Column {
                        DefaultModelSetting(
                            title = stringResource(R.string.default_chat_model),
                            body = stringResource(R.string.default_chat_model_body),
                            enabled = state.defaultChatModelEnabled,
                            onEnabledChange = onDefaultChatModelEnabledChange,
                            options = state.defaultChatModelOptions,
                            selection = state.defaultChatModel,
                            selectTestTag = "default_chat_model_select",
                            onSelectClick = { showDefaultChatPicker = true },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsSwitchRow(
                            title = stringResource(R.string.chat_image_tools),
                            body = stringResource(R.string.chat_image_tools_body),
                            checked = state.chatImageToolsEnabled,
                            onCheckedChange = onChatImageToolsEnabledChange,
                            switchModifier = Modifier.testTag("chat_image_tools_switch"),
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsSwitchRow(
                            title = stringResource(R.string.show_reasoning),
                            body = stringResource(R.string.show_reasoning_body),
                            checked = state.showReasoning,
                            onCheckedChange = onShowReasoningChange,
                            switchModifier = Modifier.testTag("show_reasoning_switch"),
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        DefaultModelSetting(
                            title = stringResource(R.string.chat_image_model),
                            body = stringResource(R.string.chat_image_model_body),
                            enabled = state.chatImageModelEnabled,
                            onEnabledChange = onChatImageModelEnabledChange,
                            options = state.chatImageModelOptions,
                            selection = state.chatImageModel,
                            selectTestTag = "chat_image_model_select",
                            onSelectClick = { showChatImagePicker = true },
                            switchModifier = Modifier.testTag("chat_image_model_switch"),
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsSwitchRow(
                            title = stringResource(R.string.web_search_default),
                            body = stringResource(R.string.web_search_default_body),
                            checked = state.defaultWebSearchEnabled,
                            onCheckedChange = onDefaultWebSearchChange,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ExpandableChoiceRow(
                            selectedLabel = stringResource(R.string.effort_setting),
                            subtitle = stringResource(R.string.effort_default_body),
                            trailingValue = stringResource(state.defaultEffort.labelRes()),
                            expanded = effortExpanded,
                            onToggle = { effortExpanded = !effortExpanded },
                            modifier = Modifier.testTag("effort_default_toggle"),
                        )
                        if (effortExpanded) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            EffortLevel.entries.forEachIndexed { index, level ->
                                SettingsRadioRow(
                                    label = stringResource(level.labelRes()),
                                    selected = state.defaultEffort == level,
                                    onClick = {
                                        onDefaultEffortChange(level)
                                        effortExpanded = false
                                    },
                                )
                                if (index < EffortLevel.entries.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { SectionHeader(stringResource(R.string.section_graphics)) }
            item {
                SettingsCard {
                    Column {
                        DefaultModelSetting(
                            title = stringResource(R.string.default_image_model),
                            body = stringResource(R.string.default_image_model_body),
                            enabled = state.defaultImageModelEnabled,
                            onEnabledChange = onDefaultImageModelEnabledChange,
                            options = state.defaultImageModelOptions,
                            selection = state.defaultImageModel,
                            selectTestTag = "default_image_model_select",
                            onSelectClick = { showDefaultImagePicker = true },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsSwitchRow(
                            title = stringResource(R.string.image_intent_llm),
                            body = stringResource(R.string.image_intent_llm_body),
                            checked = state.imageIntentLlmRouterEnabled,
                            onCheckedChange = onImageIntentLlmRouterEnabledChange,
                            switchModifier = Modifier.testTag("image_intent_llm_switch"),
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        DefaultModelSetting(
                            title = stringResource(R.string.image_router_model),
                            body = stringResource(R.string.image_router_model_body),
                            enabled = state.imageRouterModelEnabled,
                            onEnabledChange = onImageRouterModelEnabledChange,
                            options = state.imageRouterModelOptions,
                            selection = state.imageRouterModel,
                            selectTestTag = "image_router_model_select",
                            onSelectClick = { showImageRouterPicker = true },
                            switchModifier = Modifier.testTag("image_router_model_switch"),
                        )
                    }
                }
            }

            item { SectionHeader(stringResource(R.string.section_editor)) }
            item {
                SettingsCard {
                    Column {
                        ExpandableChoiceRow(
                            selectedLabel = stringResource(R.string.editor_toolbar_layout),
                            subtitle = stringResource(R.string.editor_toolbar_settings),
                            trailingValue = stringResource(
                                when (state.editorToolbarLayout) {
                                    EditorToolbarLayout.SCROLL ->
                                        R.string.editor_toolbar_scroll
                                    EditorToolbarLayout.TWO_ROWS ->
                                        R.string.editor_toolbar_two_rows
                                },
                            ),
                            expanded = toolbarLayoutExpanded,
                            onToggle = { toolbarLayoutExpanded = !toolbarLayoutExpanded },
                            modifier = Modifier.testTag("editor_toolbar_layout_toggle"),
                        )
                        if (toolbarLayoutExpanded) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SettingsRadioRow(
                                label = stringResource(R.string.editor_toolbar_scroll),
                                selected = state.editorToolbarLayout == EditorToolbarLayout.SCROLL,
                                onClick = {
                                    onEditorToolbarLayoutChange(EditorToolbarLayout.SCROLL)
                                    toolbarLayoutExpanded = false
                                },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SettingsRadioRow(
                                label = stringResource(R.string.editor_toolbar_two_rows),
                                selected = state.editorToolbarLayout == EditorToolbarLayout.TWO_ROWS,
                                onClick = {
                                    onEditorToolbarLayoutChange(EditorToolbarLayout.TWO_ROWS)
                                    toolbarLayoutExpanded = false
                                },
                            )
                        }
                    }
                }
            }

            item { SectionHeader(stringResource(R.string.section_notifications)) }
            item {
                NotificationsCard(
                    state = state,
                    onCheckedChange = { enabled ->
                        if (enabled && !state.notificationPermissionGranted) {
                            requestNotificationPermission()
                        } else {
                            onResponseNotificationsChange(enabled)
                        }
                    },
                    onContentChange = onNotificationContentChange,
                    onRequestPermission = ::requestNotificationPermission,
                    onOpenSettings = ::openNotificationSettings,
                )
            }

            item { SectionHeader(stringResource(R.string.section_appearance_language)) }
            item {
                val languageSummary = when {
                    state.languageTag.isBlank() -> stringResource(R.string.language_system)
                    state.languageTag.startsWith("en", ignoreCase = true) ->
                        stringResource(R.string.language_english)
                    state.languageTag.startsWith("pl", ignoreCase = true) ->
                        stringResource(R.string.language_polish)
                    else -> state.languageTag
                }
                SettingsCard {
                    Column {
                        ExpandableChoiceRow(
                            selectedLabel = stringResource(state.responseStyle.labelRes()),
                            subtitle = stringResource(R.string.response_style_setting),
                            expanded = responseStyleExpanded,
                            onToggle = { responseStyleExpanded = !responseStyleExpanded },
                            modifier = Modifier.testTag("response_style_toggle"),
                        )
                        if (responseStyleExpanded) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            AiResponseStyle.entries.forEachIndexed { index, style ->
                                SettingsRadioRow(
                                    label = stringResource(style.labelRes()),
                                    selected = state.responseStyle == style,
                                    onClick = {
                                        onResponseStyleChange(style)
                                        responseStyleExpanded = false
                                    },
                                )
                                if (index < AiResponseStyle.entries.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ExpandableChoiceRow(
                            selectedLabel = stringResource(state.themeMode.labelRes()),
                            subtitle = stringResource(R.string.theme_setting),
                            expanded = themeExpanded,
                            onToggle = { themeExpanded = !themeExpanded },
                            modifier = Modifier.testTag("theme_selector_toggle"),
                        )
                        if (themeExpanded) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            ThemeMode.entries.forEachIndexed { index, mode ->
                                SettingsRadioRow(
                                    label = stringResource(mode.labelRes()),
                                    selected = state.themeMode == mode,
                                    onClick = {
                                        onThemeModeChange(mode)
                                        themeExpanded = false
                                    },
                                )
                                if (index < ThemeMode.entries.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ExpandableChoiceRow(
                            selectedLabel = languageSummary,
                            subtitle = stringResource(R.string.section_language),
                            expanded = languageExpanded,
                            onToggle = { languageExpanded = !languageExpanded },
                            modifier = Modifier.testTag("language_selector_toggle"),
                        )
                        if (languageExpanded) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            LanguageRow(
                                label = stringResource(R.string.language_system),
                                selected = state.languageTag.isBlank(),
                                onClick = {
                                    onLanguageChange("")
                                    languageExpanded = false
                                },
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                            LanguageRow(
                                label = stringResource(R.string.language_english),
                                selected = state.languageTag.startsWith("en", ignoreCase = true),
                                onClick = {
                                    onLanguageChange("en")
                                    languageExpanded = false
                                },
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                            LanguageRow(
                                label = stringResource(R.string.language_polish),
                                selected = state.languageTag.startsWith("pl", ignoreCase = true),
                                onClick = {
                                    onLanguageChange("pl")
                                    languageExpanded = false
                                },
                            )
                        }
                    }
                }
            }

            item { SectionHeader(stringResource(R.string.section_privacy)) }
            item {
                SettingsCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.privacy_local_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        TextButton(
                            onClick = { showClearDataDialog = true },
                            enabled = !state.busy,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                                disabledContentColor = MaterialTheme.colorScheme.error.copy(
                                    alpha = 0.38f,
                                ),
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(text = stringResource(R.string.clear_local_data))
                        }
                    }
                }
            }

            item { SectionHeader(stringResource(R.string.section_info)) }
            item {
                AppInfoCard(
                    buildId = state.buildId,
                    phase = state.phase,
                )
            }
            item {
                AuthorCard(
                    onWebsiteClick = { uriHandler.openUri(WEBSITE_URL) },
                    onGithubClick = { uriHandler.openUri(GITHUB_URL) },
                    onComingSoon = {
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.link_coming_soon),
                            )
                        }
                    },
                )
            }

            item { Spacer(Modifier.height(8.dp)) }
        }
    }

        state.modelRefreshNotice?.let { notice ->
            LaunchedEffect(notice) {
                delay(3500)
                onModelRefreshNoticeConsumed()
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("model_refresh_overlay")
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onModelRefreshNoticeConsumed,
                    ),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Surface(
                    modifier = Modifier
                        .padding(horizontal = 24.dp, vertical = 28.dp)
                        .testTag("model_refresh_notice"),
                    shape = RoundedCornerShape(18.dp),
                    color = if (state.modelRefreshNoticeIsError) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.inverseSurface
                    },
                    contentColor = if (state.modelRefreshNoticeIsError) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.inverseOnSurface
                    },
                ) {
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                    )
                }
            }
        }
    }

    if (showAddAccount) {
        AddAccountDialog(
            providers = state.providers,
            busy = state.busy,
            feedback = state.feedback,
            feedbackIsError = state.feedbackIsError,
            onDismiss = {
                if (!state.busy) {
                    showAddAccount = false
                    onClearFeedback()
                }
            },
            onConnect = { providerId, label, key ->
                onAddAccount(providerId, label, key) { success ->
                    if (success) showAddAccount = false
                }
            },
        )
    }

    pendingDisconnectId?.let { accountId ->
        AlertDialog(
            onDismissRequest = { pendingDisconnectId = null },
            title = { Text(stringResource(R.string.disconnect_title)) },
            text = { Text(stringResource(R.string.disconnect_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDisconnectAccount(accountId)
                        pendingDisconnectId = null
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(stringResource(R.string.disconnect))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDisconnectId = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showClearDataDialog) {
        AlertDialog(
            onDismissRequest = { showClearDataDialog = false },
            title = { Text(stringResource(R.string.clear_local_data_title)) },
            text = { Text(stringResource(R.string.clear_local_data_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearLocalData()
                        showClearDataDialog = false
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(stringResource(R.string.clear_local_data_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDataDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showDefaultChatPicker) {
        DefaultModelPickerDialog(
            title = stringResource(R.string.default_chat_model),
            options = state.defaultChatModelOptions,
            selected = state.defaultChatModel,
            onSelect = {
                onDefaultChatModelChange(it)
                showDefaultChatPicker = false
            },
            onDismiss = { showDefaultChatPicker = false },
        )
    }
    if (showDefaultImagePicker) {
        DefaultModelPickerDialog(
            title = stringResource(R.string.default_image_model),
            options = state.defaultImageModelOptions,
            selected = state.defaultImageModel,
            onSelect = {
                onDefaultImageModelChange(it)
                showDefaultImagePicker = false
            },
            onDismiss = { showDefaultImagePicker = false },
        )
    }
    if (showChatImagePicker) {
        DefaultModelPickerDialog(
            title = stringResource(R.string.chat_image_model),
            options = state.chatImageModelOptions,
            selected = state.chatImageModel,
            onSelect = {
                onChatImageModelChange(it)
                showChatImagePicker = false
            },
            onDismiss = { showChatImagePicker = false },
        )
    }
    if (showImageRouterPicker) {
        DefaultModelPickerDialog(
            title = stringResource(R.string.image_router_model),
            options = state.imageRouterModelOptions,
            selected = state.imageRouterModel,
            onSelect = {
                onImageRouterModelChange(it)
                showImageRouterPicker = false
            },
            onDismiss = { showImageRouterPicker = false },
        )
    }
}

private fun selectedDefaultLabel(
    options: List<DefaultModelOptionUi>,
    selection: ModelSelection,
): String? = options.firstOrNull { it.selection == selection }?.label

@Composable
private fun SettingsSwitchRow(
    title: String,
    body: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchModifier: Modifier = Modifier,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = switchModifier,
        )
    }
}

@Composable
private fun DefaultModelSelectorRow(
    options: List<DefaultModelOptionUi>,
    selection: ModelSelection,
    testTag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = selectedDefaultLabel(options, selection)
                    ?: stringResource(R.string.default_model_not_selected),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            val selected = options.firstOrNull { it.selection == selection }
            if (selected != null) {
                Text(
                    text = selected.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Icon(
            imageVector = Icons.Outlined.ExpandMore,
            contentDescription = stringResource(R.string.default_model_select),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DefaultModelSetting(
    title: String,
    body: String,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    options: List<DefaultModelOptionUi>,
    selection: ModelSelection,
    selectTestTag: String,
    onSelectClick: () -> Unit,
    switchModifier: Modifier = Modifier,
) {
    SettingsSwitchRow(
        title = title,
        body = body,
        checked = enabled,
        onCheckedChange = onEnabledChange,
        switchModifier = switchModifier,
    )
    if (enabled) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        DefaultModelSelectorRow(
            options = options,
            selection = selection,
            testTag = selectTestTag,
            onClick = onSelectClick,
        )
    }
}

@Composable
private fun DefaultModelPickerDialog(
    title: String,
    options: List<DefaultModelOptionUi>,
    selected: bartku.promptly.mobile.data.settings.ModelSelection,
    onSelect: (bartku.promptly.mobile.data.settings.ModelSelection) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val normalized = query.trim().lowercase()
    val filtered = remember(options, normalized) {
        if (normalized.isEmpty()) {
            options
        } else {
            options.filter { option ->
                option.label.lowercase().contains(normalized) ||
                    option.subtitle.lowercase().contains(normalized) ||
                    option.selection.modelId.orEmpty().lowercase().contains(normalized) ||
                    option.selection.providerId.orEmpty().lowercase().contains(normalized)
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                if (options.isEmpty()) {
                    Text(stringResource(R.string.default_model_empty))
                } else {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("default_model_search"),
                        placeholder = { Text(stringResource(R.string.search_models)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    if (filtered.isEmpty()) {
                        Text(
                            text = stringResource(R.string.no_models_match),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
                            items(
                                count = filtered.size,
                                key = { index -> filtered[index].selection.toString() },
                            ) { index ->
                                val option = filtered[index]
                                val isSelected = option.selection == selected
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelect(option.selection) }
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = { onSelect(option.selection) },
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = option.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = option.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        },
    )
}

@Composable
private fun AccountRow(
    account: AccountUi,
    busy: Boolean,
    onValidate: () -> Unit,
    onDisconnect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = account.label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = account.providerName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(8.dp))
                AccountStatusChip(account.status)
            }
        }
        IconButton(onClick = onValidate, enabled = !busy) {
            Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = stringResource(R.string.validate),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onDisconnect, enabled = !busy) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = stringResource(R.string.disconnect),
                tint = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun AccountStatusChip(status: AccountStatus) {
    val color = when (status) {
        AccountStatus.CONNECTED -> MaterialTheme.colorScheme.primary
        AccountStatus.INVALID, AccountStatus.EXPIRED -> MaterialTheme.colorScheme.error
        AccountStatus.UNVERIFIED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val label = when (status) {
        AccountStatus.CONNECTED -> R.string.status_connected
        AccountStatus.INVALID -> R.string.status_invalid
        AccountStatus.EXPIRED -> R.string.status_expired
        AccountStatus.UNVERIFIED -> R.string.status_unverified
    }

    Surface(
        shape = RoundedCornerShape(7.dp),
        color = color.copy(alpha = 0.12f),
        contentColor = color,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(color, CircleShape),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(label),
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun ModelRow(model: ModelSummaryUi) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = model.displayName,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${model.providerName} · ${model.modelId}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AddAccountDialog(
    providers: List<ProviderChoiceUi>,
    busy: Boolean,
    feedback: String?,
    feedbackIsError: Boolean,
    onDismiss: () -> Unit,
    onConnect: (providerId: String, label: String, apiKey: String) -> Unit,
) {
    var selectedProviderId by rememberSaveable { mutableStateOf("") }
    var label by rememberSaveable { mutableStateOf("") }
    var apiKey by rememberSaveable { mutableStateOf("") }
    var providerMenuExpanded by remember { mutableStateOf(false) }

    val selectedProvider = providers.firstOrNull { it.id == selectedProviderId }
        ?: providers.firstOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_account_title)) },
        text = {
            Column {
                Box {
                    OutlinedButton(
                        onClick = { providerMenuExpanded = true },
                        enabled = providers.size > 1 && !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = selectedProvider?.displayName.orEmpty(),
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(
                            imageVector = Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = providerMenuExpanded,
                        onDismissRequest = { providerMenuExpanded = false },
                    ) {
                        providers.forEach { provider ->
                            DropdownMenuItem(
                                text = { Text(provider.displayName) },
                                onClick = {
                                    selectedProviderId = provider.id
                                    providerMenuExpanded = false
                                },
                            )
                        }
                    }
                }

                selectedProvider?.let { provider ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = provider.description,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (provider.isDevelopmentOnly) {
                        Text(
                            text = stringResource(R.string.dev_provider_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(stringResource(R.string.account_label)) },
                    placeholder = { Text(stringResource(R.string.account_label_placeholder)) },
                    singleLine = true,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text(stringResource(R.string.api_key)) },
                    singleLine = true,
                    enabled = !busy,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (feedback != null && feedbackIsError) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = feedback,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    selectedProvider?.let { provider ->
                        onConnect(provider.id, label.trim(), apiKey)
                    }
                },
                enabled = !busy && selectedProvider != null && apiKey.isNotBlank(),
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(stringResource(R.string.connect))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun NotificationsCard(
    state: SettingsUiState,
    onCheckedChange: (Boolean) -> Unit,
    onContentChange: (NotificationContentMode) -> Unit,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var contentExpanded by rememberSaveable { mutableStateOf(false) }
    SettingsCard {
        Column {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.response_notifications),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.response_notifications_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = state.notificationsEnabled,
                        onCheckedChange = onCheckedChange,
                    )
                }
                if (!state.notificationPermissionGranted) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.notification_permission_missing),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Row {
                        TextButton(onClick = onRequestPermission) {
                            Text(text = stringResource(R.string.notification_permission_allow))
                        }
                        TextButton(onClick = onOpenSettings) {
                            Text(text = stringResource(R.string.notification_permission_open))
                        }
                    }
                }
            }
            if (state.notificationsEnabled) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ExpandableChoiceRow(
                    selectedLabel = stringResource(state.notificationContentMode.labelRes()),
                    subtitle = stringResource(R.string.notification_content),
                    expanded = contentExpanded,
                    onToggle = { contentExpanded = !contentExpanded },
                    modifier = Modifier.testTag("notification_content_toggle"),
                )
                if (contentExpanded) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    NotificationContentMode.entries.forEachIndexed { index, mode ->
                        SettingsRadioRow(
                            label = stringResource(mode.labelRes()),
                            selected = state.notificationContentMode == mode,
                            onClick = {
                                onContentChange(mode)
                                contentExpanded = false
                            },
                        )
                        if (index < NotificationContentMode.entries.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandableChoiceRow(
    selectedLabel: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    trailingValue: String? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = selectedLabel,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        if (trailingValue != null) {
            Text(
                text = trailingValue,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(8.dp))
        }
        Icon(
            imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun AiResponseStyle.labelRes(): Int = when (this) {
    AiResponseStyle.CLASSIC -> R.string.response_style_classic
    AiResponseStyle.EXPANDED -> R.string.response_style_expanded
    AiResponseStyle.PLAIN -> R.string.response_style_plain
}

private fun NotificationContentMode.labelRes(): Int = when (this) {
    NotificationContentMode.GENERIC -> R.string.notification_content_generic
    NotificationContentMode.CONVERSATION -> R.string.notification_content_conversation
    NotificationContentMode.PREVIEW -> R.string.notification_content_preview
    NotificationContentMode.FULL -> R.string.notification_content_full
}

@Composable
private fun AppInfoCard(
    buildId: String,
    phase: String,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                BrandMark(size = 48.dp, cornerRadius = 12.dp)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.about_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.about_build_footer, buildId, phase),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("about_build_footer"),
            )
        }
    }
}

@Composable
private fun AuthorCard(
    onWebsiteClick: () -> Unit,
    onGithubClick: () -> Unit,
    onComingSoon: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.author_studio),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SocialButton(
                    iconRes = R.drawable.ic_social_website,
                    label = stringResource(R.string.social_website),
                    onClick = onWebsiteClick,
                )
                Spacer(Modifier.width(12.dp))
                SocialButton(
                    iconRes = R.drawable.ic_social_facebook,
                    label = stringResource(R.string.social_facebook),
                    onClick = onComingSoon,
                )
                Spacer(Modifier.width(12.dp))
                SocialButton(
                    iconRes = R.drawable.ic_social_x,
                    label = stringResource(R.string.social_x),
                    onClick = onComingSoon,
                )
                Spacer(Modifier.width(12.dp))
                SocialButton(
                    iconRes = R.drawable.ic_social_github,
                    label = stringResource(R.string.social_github),
                    onClick = onGithubClick,
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.copyright_author),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun SocialButton(
    iconRes: Int,
    label: String,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(44.dp)
            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = label,
            modifier = Modifier.size(22.dp),
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp),
    )
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(content = content)
    }
}

@Composable
private fun SettingsRadioRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton,
            )
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun LanguageRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    SettingsRadioRow(label = label, selected = selected, onClick = onClick)
}
