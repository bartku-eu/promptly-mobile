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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import bartku.promptly.mobile.R
import bartku.promptly.mobile.core.domain.AccountStatus
import bartku.promptly.mobile.core.domain.EffortLevel
import bartku.promptly.mobile.data.settings.NotificationContentMode
import bartku.promptly.mobile.data.settings.ThemeMode
import bartku.promptly.mobile.ui.common.labelRes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val GITHUB_URL = "https://github.com/baciany"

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

            item { SectionHeader(stringResource(R.string.section_default_models)) }
            item {
                SettingsCard {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.default_chat_model),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.default_chat_model_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Switch(
                                checked = state.defaultChatModelEnabled,
                                onCheckedChange = onDefaultChatModelEnabledChange,
                            )
                        }
                        if (state.defaultChatModelEnabled) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("default_chat_model_select")
                                    .clickable { showDefaultChatPicker = true }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectedDefaultLabel(
                                            state.defaultChatModelOptions,
                                            state.defaultChatModel,
                                        ) ?: stringResource(R.string.default_model_not_selected),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    val selected = state.defaultChatModelOptions.firstOrNull {
                                        it.selection == state.defaultChatModel
                                    }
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
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.default_image_model),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.default_image_model_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Switch(
                                checked = state.defaultImageModelEnabled,
                                onCheckedChange = onDefaultImageModelEnabledChange,
                            )
                        }
                        if (state.defaultImageModelEnabled) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("default_image_model_select")
                                    .clickable { showDefaultImagePicker = true }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectedDefaultLabel(
                                            state.defaultImageModelOptions,
                                            state.defaultImageModel,
                                        ) ?: stringResource(R.string.default_model_not_selected),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    val selected = state.defaultImageModelOptions.firstOrNull {
                                        it.selection == state.defaultImageModel
                                    }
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
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.chat_image_model),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.chat_image_model_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Switch(
                                checked = state.chatImageModelEnabled,
                                onCheckedChange = onChatImageModelEnabledChange,
                                modifier = Modifier.testTag("chat_image_model_switch"),
                            )
                        }
                        if (state.chatImageModelEnabled) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("chat_image_model_select")
                                    .clickable { showChatImagePicker = true }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectedDefaultLabel(
                                            state.chatImageModelOptions,
                                            state.chatImageModel,
                                        ) ?: stringResource(R.string.default_model_not_selected),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    val selected = state.chatImageModelOptions.firstOrNull {
                                        it.selection == state.chatImageModel
                                    }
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
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.chat_image_tools),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.chat_image_tools_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Switch(
                                checked = state.chatImageToolsEnabled,
                                onCheckedChange = onChatImageToolsEnabledChange,
                                modifier = Modifier.testTag("chat_image_tools_switch"),
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.image_intent_llm),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.image_intent_llm_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Switch(
                                checked = state.imageIntentLlmRouterEnabled,
                                onCheckedChange = onImageIntentLlmRouterEnabledChange,
                                modifier = Modifier.testTag("image_intent_llm_switch"),
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.image_router_model),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.image_router_model_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Switch(
                                checked = state.imageRouterModelEnabled,
                                onCheckedChange = onImageRouterModelEnabledChange,
                                modifier = Modifier.testTag("image_router_model_switch"),
                            )
                        }
                        if (state.imageRouterModelEnabled) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("image_router_model_select")
                                    .clickable { showImageRouterPicker = true }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectedDefaultLabel(
                                            state.imageRouterModelOptions,
                                            state.imageRouterModel,
                                        ) ?: stringResource(R.string.default_model_not_selected),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    val selected = state.imageRouterModelOptions.firstOrNull {
                                        it.selection == state.imageRouterModel
                                    }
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
                    }
                }
            }

            item { SectionHeader(stringResource(R.string.section_effort)) }
            item {
                SettingsCard {
                    Column {
                        ExpandableChoiceRow(
                            selectedLabel = stringResource(state.defaultEffort.labelRes()),
                            subtitle = stringResource(R.string.effort_default_body),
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

            item { SectionHeader(stringResource(R.string.section_web_search)) }
            item {
                SettingsCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.web_search_default),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.web_search_default_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = state.defaultWebSearchEnabled,
                            onCheckedChange = onDefaultWebSearchChange,
                        )
                    }
                }
            }

            item { SectionHeader(stringResource(R.string.section_appearance)) }
            item {
                SettingsCard {
                    Column {
                        ExpandableChoiceRow(
                            selectedLabel = stringResource(state.themeMode.labelRes()),
                            subtitle = stringResource(R.string.section_appearance),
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
                    }
                }
            }

            item { SectionHeader(stringResource(R.string.section_language)) }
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

            item { SectionHeader(stringResource(R.string.section_author)) }
            item {
                AuthorCard(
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

            item {
                Text(
                    text = stringResource(
                        R.string.about_build_footer,
                        state.buildId,
                        state.phase,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 8.dp)
                        .testTag("about_build_footer"),
                )
            }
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
    selection: bartku.promptly.mobile.data.settings.ModelSelection,
): String? = options.firstOrNull { it.selection == selection }?.label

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
        Icon(
            imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun NotificationContentMode.labelRes(): Int = when (this) {
    NotificationContentMode.GENERIC -> R.string.notification_content_generic
    NotificationContentMode.CONVERSATION -> R.string.notification_content_conversation
    NotificationContentMode.PREVIEW -> R.string.notification_content_preview
    NotificationContentMode.FULL -> R.string.notification_content_full
}

@Composable
private fun AuthorCard(
    onGithubClick: () -> Unit,
    onComingSoon: () -> Unit,
) {
    SettingsCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.author_studio),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SocialButton(
                    iconRes = R.drawable.ic_social_pinterest,
                    label = stringResource(R.string.social_pinterest),
                    onClick = onComingSoon,
                )
                SocialButton(
                    iconRes = R.drawable.ic_social_facebook,
                    label = stringResource(R.string.social_facebook),
                    onClick = onComingSoon,
                )
                SocialButton(
                    iconRes = R.drawable.ic_social_x,
                    label = stringResource(R.string.social_x),
                    onClick = onComingSoon,
                )
                SocialButton(
                    iconRes = R.drawable.ic_social_github,
                    label = stringResource(R.string.social_github),
                    onClick = onGithubClick,
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.copyright_author),
                style = MaterialTheme.typography.bodyMedium,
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
    Surface(
        onClick = onClick,
        modifier = Modifier.size(52.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = label,
                modifier = Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp),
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
