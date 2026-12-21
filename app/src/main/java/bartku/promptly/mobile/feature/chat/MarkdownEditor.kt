package bartku.promptly.mobile.feature.chat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.FormatStrikethrough
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import bartku.promptly.mobile.R
import bartku.promptly.mobile.data.settings.EditorToolbarLayout
import bartku.promptly.mobile.feature.chat.markdown.MarkdownPreview
import bartku.promptly.mobile.feature.chat.pdf.PdfDocumentRenderer
import bartku.promptly.mobile.ui.theme.LocalPromptlyDarkTheme
import bartku.promptly.mobile.ui.theme.MenuDanger
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val ANY_LINE_PREFIX = Regex("^(?:[-*+]\\s+|\\d+[.)]\\s+|>\\s?)")

fun shouldOpenMarkdownInPreview(fileName: String, content: String): Boolean {
    val normalized = fileName.trim().lowercase()
    val markdown = normalized.endsWith(".md") || normalized.endsWith(".markdown")
    return markdown && content.isNotBlank()
}

@Composable
fun UnsavedChangesDialog(
    fileName: String,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        modifier = Modifier.testTag("unsaved_changes_dialog"),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(stringResource(R.string.editor_unsaved)) },
        text = { Text(stringResource(R.string.unsaved_changes_message, fileName)) },
        confirmButton = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onDiscard,
                    modifier = Modifier.testTag("unsaved_changes_discard"),
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(stringResource(R.string.unsaved_changes_discard))
                }
                Button(
                    onClick = onSave,
                    modifier = Modifier.testTag("unsaved_changes_save"),
                ) {
                    Text(stringResource(R.string.save))
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.testTag("unsaved_changes_cancel"),
            ) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
private val BULLET_PREFIX = Regex("^[-*+]\\s+")
private val NUMBERED_PREFIX = Regex("^\\d+[.)]\\s+")
private val QUOTE_PREFIX = Regex("^>\\s?")
private val HEADING_PREFIX = Regex("^#{1,6}\\s+")
private const val DEFAULT_EDITOR_FONT_SIZE = 14f

data class MarkdownEditorMenuAction(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    val testTag: String,
    val destructive: Boolean = false,
)

private data class EditorToolbarAction(
    val description: String,
    val testTag: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val active: Boolean = false,
    val icon: ImageVector? = null,
    val text: String? = null,
)

@Stable
class MarkdownEditorState(
    initialContent: String,
    initialPreview: Boolean = false,
) {
    var preview by mutableStateOf(initialPreview)
    var searchOpen by mutableStateOf(false)
    var searchQuery by mutableStateOf("")
    var currentMatch by mutableStateOf(0)
    var menuExpanded by mutableStateOf(false)
    var showAppearance by mutableStateOf(false)
    var fieldValue by mutableStateOf(
        TextFieldValue(
            text = initialContent,
            selection = TextRange(initialContent.length),
        ),
    )
    val editorFocusRequester = FocusRequester()

    internal fun syncContent(content: String) {
        if (fieldValue.text != content) {
            fieldValue = TextFieldValue(
                text = content,
                selection = TextRange(content.length.coerceAtLeast(0)),
            )
        }
    }

    fun openSearch() {
        searchOpen = true
    }

    fun closeSearch() {
        searchOpen = false
        searchQuery = ""
        currentMatch = 0
    }

    fun goToMatch(delta: Int) {
        val list = findMatches(
            text = fieldValue.text,
            query = searchQuery,
            active = searchOpen,
        )
        if (list.isEmpty()) return
        currentMatch = ((currentMatch + delta) % list.size + list.size) % list.size
        if (!preview) {
            val range = list[currentMatch]
            fieldValue = fieldValue.copy(
                selection = TextRange(
                    range.first,
                    (range.last + 1).coerceAtMost(fieldValue.text.length),
                ),
            )
            runCatching { editorFocusRequester.requestFocus() }
        }
    }
}

private fun findMatches(
    text: String,
    query: String,
    active: Boolean = true,
): List<IntRange> {
    if (!active || query.isEmpty() || text.isEmpty()) return emptyList()
    val result = mutableListOf<IntRange>()
    var index = 0
    while (index <= text.length) {
        val found = text.indexOf(query, startIndex = index, ignoreCase = true)
        if (found < 0) break
        result += found until (found + query.length)
        index = found + query.length.coerceAtLeast(1)
    }
    return result
}

@Composable
fun rememberMarkdownEditorState(
    initialContent: String,
    initialPreview: Boolean = false,
): MarkdownEditorState = remember { MarkdownEditorState(initialContent, initialPreview) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarkdownEditorPane(
    content: String,
    onContentChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    state: MarkdownEditorState? = null,
    initialPreview: Boolean = false,
    fontSizeSp: Float = DEFAULT_EDITOR_FONT_SIZE,
    onFontSizeChange: (Float) -> Unit = {},
    toolbarLayout: EditorToolbarLayout = EditorToolbarLayout.SCROLL,
    onToolbarLayoutChange: (EditorToolbarLayout) -> Unit = {},
) {
    val editorState = state ?: remember { MarkdownEditorState(content, initialPreview) }
    val context = LocalContext.current
    val clipboard = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme
    val safeFontSize = fontSizeSp.coerceIn(12f, 24f)
    val lineHeightSp = safeFontSize * 1.45f
    val lineHeightDp = with(density) { lineHeightSp.sp.toDp() }
    val toolbarClearance = if (toolbarLayout == EditorToolbarLayout.TWO_ROWS) 112.dp else 60.dp
    val topInsetLines = ceil(toolbarClearance / lineHeightDp).toInt().coerceAtLeast(2)
    val topInsetDp = lineHeightDp * topInsetLines
    val matches = remember(
        editorState.searchOpen,
        editorState.searchQuery,
        editorState.fieldValue.text,
    ) {
        findMatches(
            text = editorState.fieldValue.text,
            query = editorState.searchQuery,
            active = editorState.searchOpen,
        )
    }
    val transformation = remember(
        colors.primary,
        colors.secondary,
        colors.tertiary,
        colors.onSurfaceVariant,
        topInsetLines,
        matches,
        editorState.currentMatch,
    ) {
        MarkdownEditorVisualTransformation(
            topInsetLines = topInsetLines,
            headingColor = colors.primary,
            markerColor = colors.secondary,
            codeColor = colors.tertiary,
            linkColor = colors.primary,
            mutedColor = colors.onSurfaceVariant,
            matches = matches,
            currentMatch = editorState.currentMatch,
        )
    }

    LaunchedEffect(content) {
        editorState.syncContent(content)
    }
    LaunchedEffect(matches.size) {
        if (editorState.currentMatch >= matches.size) editorState.currentMatch = 0
    }

    fun updateText(newText: String, selection: TextRange) {
        editorState.fieldValue = TextFieldValue(text = newText, selection = selection)
        onContentChange(newText)
    }

    fun selectionBounds(): Pair<Int, Int> {
        val start = minOf(
            editorState.fieldValue.selection.start,
            editorState.fieldValue.selection.end,
        ).coerceIn(0, editorState.fieldValue.text.length)
        val end = maxOf(
            editorState.fieldValue.selection.start,
            editorState.fieldValue.selection.end,
        ).coerceIn(0, editorState.fieldValue.text.length)
        return start to end
    }

    fun clipboardText(): String? {
        val clip = clipboard?.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        return clip.getItemAt(0).coerceToText(context)?.toString()
    }

    fun copySelection() {
        val (start, end) = selectionBounds()
        if (start == end) return
        clipboard?.setPrimaryClip(
            ClipData.newPlainText(
                "Promptly",
                editorState.fieldValue.text.substring(start, end),
            ),
        )
    }

    fun cutSelection() {
        val (start, end) = selectionBounds()
        if (start == end) return
        copySelection()
        val text = editorState.fieldValue.text
        updateText(
            text.substring(0, start) + text.substring(end),
            TextRange(start),
        )
    }

    fun pasteClipboard() {
        val pasted = clipboardText() ?: return
        val (start, end) = selectionBounds()
        val text = editorState.fieldValue.text
        val newText = text.substring(0, start) + pasted + text.substring(end)
        updateText(newText, TextRange(start + pasted.length))
    }

    fun wrapSelection(prefix: String, suffix: String) {
        val text = editorState.fieldValue.text
        val (start, end) = selectionBounds()
        val newText = if (start == end) {
            text.substring(0, start) + prefix + suffix + text.substring(end)
        } else {
            text.substring(0, start) + prefix + text.substring(start, end) + suffix +
                text.substring(end)
        }
        val selection = if (start == end) {
            TextRange(start + prefix.length)
        } else {
            TextRange(start + prefix.length, end + prefix.length)
        }
        updateText(newText, selection)
    }

    fun transformSelectedLines(transform: (List<String>) -> List<String>) {
        val text = editorState.fieldValue.text
        val (start, end) = selectionBounds()
        val lineStart = if (start == 0) 0 else text.lastIndexOf('\n', start - 1) + 1
        val nextBreak = text.indexOf('\n', end.coerceAtMost(text.length))
        val lineEnd = if (nextBreak < 0) text.length else nextBreak
        val block = text.substring(lineStart, lineEnd)
        val newBlock = transform(block.split('\n')).joinToString("\n")
        val newText = text.substring(0, lineStart) + newBlock + text.substring(lineEnd)
        updateText(
            newText,
            TextRange(lineStart, lineStart + newBlock.length),
        )
    }

    fun toggleHeading() {
        transformSelectedLines { lines ->
            val firstHeadingLevel = lines
                .firstOrNull { it.isNotBlank() }
                ?.let { HEADING_PREFIX.find(it.trimStart())?.value?.trim()?.length }
                ?: 0
            val nextLevel = when (firstHeadingLevel) {
                1 -> 2
                2 -> 3
                3 -> 0
                else -> 1
            }
            lines.map { line ->
                if (line.isBlank()) return@map line
                val indent = line.takeWhile { it == ' ' || it == '\t' }
                val rest = line.substring(indent.length).replace(HEADING_PREFIX, "")
                if (nextLevel == 0) {
                    indent + rest
                } else {
                    "$indent${"#".repeat(nextLevel)} $rest"
                }
            }
        }
    }

    fun splitIndent(line: String): Pair<String, String> {
        val indent = line.takeWhile { it == ' ' || it == '\t' }
        return indent to line.substring(indent.length)
    }

    fun applyLinePrefix(
        targetRegex: Regex,
        prefix: (index: Int) -> String,
    ) {
        transformSelectedLines { lines ->
            val nonBlank = lines.filter { it.isNotBlank() }
            val allTarget = nonBlank.isNotEmpty() && nonBlank.all { line ->
                targetRegex.containsMatchIn(splitIndent(line).second)
            }
            var index = 0
            lines.map { line ->
                if (line.isBlank()) return@map line
                val (indent, rest) = splitIndent(line)
                val stripped = rest.replace(ANY_LINE_PREFIX, "")
                if (allTarget) {
                    indent + stripped
                } else {
                    index++
                    indent + prefix(index) + stripped
                }
            }
        }
    }

    fun insertLink() {
        val text = editorState.fieldValue.text
        val (start, end) = selectionBounds()
        val label = if (start == end) "text" else text.substring(start, end)
        val url = "url"
        val inserted = "[$label]($url)"
        val newText = text.substring(0, start) + inserted + text.substring(end)
        val urlStart = start + 1 + label.length + 2
        updateText(newText, TextRange(urlStart, urlStart + url.length))
    }

    fun insertCodeBlock() {
        val text = editorState.fieldValue.text
        val (start, end) = selectionBounds()
        val prefix = "```\n"
        val suffix = "\n```"
        val selected = if (start == end) "" else text.substring(start, end)
        val inserted = prefix + selected + suffix
        val newText = text.substring(0, start) + inserted + text.substring(end)
        val selection = if (start == end) {
            TextRange(start + prefix.length)
        } else {
            TextRange(start + prefix.length, start + prefix.length + selected.length)
        }
        updateText(newText, selection)
    }

    Box(modifier = modifier.fillMaxWidth()) {
        if (editorState.preview) {
            if (content.isBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.TopStart,
                ) {
                    Text(
                        text = stringResource(R.string.editor_preview_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                val baseFontScale = density.fontScale
                CompositionLocalProvider(
                    LocalDensity provides Density(
                        density = density.density,
                        fontScale = baseFontScale * (safeFontSize / DEFAULT_EDITOR_FONT_SIZE),
                    ),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp)
                            .testTag("markdown_preview"),
                    ) {
                        MarkdownPreview(text = content)
                    }
                }
            }
        } else {
            val hasSelection = editorState.fieldValue.selection.start !=
                editorState.fieldValue.selection.end
            val toolbarActions = listOf(
                EditorToolbarAction(
                    description = stringResource(R.string.editor_cut),
                    testTag = "editor_toolbar_cut",
                    onClick = ::cutSelection,
                    enabled = hasSelection,
                    icon = Icons.Outlined.ContentCut,
                ),
                EditorToolbarAction(
                    description = stringResource(R.string.editor_copy),
                    testTag = "editor_toolbar_copy",
                    onClick = ::copySelection,
                    enabled = hasSelection,
                    icon = Icons.Outlined.ContentCopy,
                ),
                EditorToolbarAction(
                    description = stringResource(R.string.editor_paste),
                    testTag = "editor_toolbar_paste",
                    onClick = ::pasteClipboard,
                    icon = Icons.Outlined.ContentPaste,
                ),
                EditorToolbarAction(
                    description = stringResource(R.string.editor_bold),
                    testTag = "editor_toolbar_bold",
                    onClick = { wrapSelection("**", "**") },
                    icon = Icons.Outlined.FormatBold,
                ),
                EditorToolbarAction(
                    description = stringResource(R.string.editor_italic),
                    testTag = "editor_toolbar_italic",
                    onClick = { wrapSelection("*", "*") },
                    icon = Icons.Outlined.FormatItalic,
                ),
                EditorToolbarAction(
                    description = stringResource(R.string.editor_heading),
                    testTag = "editor_toolbar_heading",
                    onClick = ::toggleHeading,
                    icon = Icons.Outlined.Title,
                ),
                EditorToolbarAction(
                    description = stringResource(R.string.editor_bullet_list),
                    testTag = "editor_toolbar_bullet",
                    onClick = { applyLinePrefix(BULLET_PREFIX) { "- " } },
                    icon = Icons.Outlined.FormatListBulleted,
                ),
                EditorToolbarAction(
                    description = stringResource(R.string.editor_inline_code),
                    testTag = "editor_toolbar_inline_code",
                    onClick = { wrapSelection("`", "`") },
                    icon = Icons.Outlined.Code,
                ),
                EditorToolbarAction(
                    description = stringResource(R.string.editor_link),
                    testTag = "editor_toolbar_link",
                    onClick = ::insertLink,
                    icon = Icons.Outlined.Link,
                ),
                EditorToolbarAction(
                    description = stringResource(R.string.editor_strikethrough),
                    testTag = "editor_toolbar_strikethrough",
                    onClick = { wrapSelection("~~", "~~") },
                    icon = Icons.Outlined.FormatStrikethrough,
                ),
                EditorToolbarAction(
                    description = stringResource(R.string.editor_numbered_list),
                    testTag = "editor_toolbar_numbered",
                    onClick = { applyLinePrefix(NUMBERED_PREFIX) { index -> "$index. " } },
                    icon = Icons.Outlined.FormatListNumbered,
                ),
                EditorToolbarAction(
                    description = stringResource(R.string.editor_quote),
                    testTag = "editor_toolbar_quote",
                    onClick = { applyLinePrefix(QUOTE_PREFIX) { "> " } },
                    icon = Icons.Outlined.FormatQuote,
                ),
                EditorToolbarAction(
                    description = stringResource(R.string.editor_code_block),
                    testTag = "editor_toolbar_code_block",
                    onClick = ::insertCodeBlock,
                    text = "```",
                ),
            )
            val toolbarExtendAction = EditorToolbarAction(
                description = stringResource(
                    if (toolbarLayout == EditorToolbarLayout.TWO_ROWS) {
                        R.string.editor_toolbar_collapse
                    } else {
                        R.string.editor_toolbar_expand
                    },
                ),
                testTag = "editor_toolbar_extend",
                onClick = {
                    onToolbarLayoutChange(
                        if (toolbarLayout == EditorToolbarLayout.TWO_ROWS) {
                            EditorToolbarLayout.SCROLL
                        } else {
                            EditorToolbarLayout.TWO_ROWS
                        },
                    )
                },
                active = toolbarLayout == EditorToolbarLayout.TWO_ROWS,
                icon = if (toolbarLayout == EditorToolbarLayout.TWO_ROWS) {
                    Icons.Outlined.UnfoldLess
                } else {
                    Icons.Outlined.UnfoldMore
                },
            )
            BasicTextField(
                value = editorState.fieldValue,
                onValueChange = { updated ->
                    editorState.fieldValue = updated
                    onContentChange(updated.text)
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp)
                    .focusRequester(editorState.editorFocusRequester)
                    .testTag("markdown_editor_input"),
                textStyle = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = safeFontSize.sp,
                    lineHeight = lineHeightSp.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                visualTransformation = transformation,
                decorationBox = { innerTextField ->
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (editorState.fieldValue.text.isEmpty()) {
                            Text(
                                text = stringResource(R.string.editor_placeholder),
                                style = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = safeFontSize.sp,
                                    lineHeight = lineHeightSp.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.padding(top = topInsetDp),
                            )
                        }
                        innerTextField()
                    }
                },
            )
            MarkdownFormattingToolbar(
                actions = toolbarActions,
                extendAction = toolbarExtendAction,
                layout = toolbarLayout,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 8.dp)
                    .padding(top = 8.dp)
                    .zIndex(2f),
            )
        }
    }
}

@Composable
fun MarkdownEditorSearchRow(
    state: MarkdownEditorState,
    modifier: Modifier = Modifier,
) {
    val matches = remember(
        state.searchOpen,
        state.searchQuery,
        state.fieldValue.text,
    ) {
        findMatches(
            text = state.fieldValue.text,
            query = state.searchQuery,
            active = state.searchOpen,
        )
    }
    val searchFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { searchFocusRequester.requestFocus() }
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("editor_header_search_row"),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .background(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(20.dp),
                    ),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicTextField(
                    value = state.searchQuery,
                    onValueChange = {
                        state.searchQuery = it
                        state.currentMatch = 0
                    },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(searchFocusRequester)
                        .testTag("editor_search_field"),
                    decorationBox = { inner ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (state.searchQuery.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.editor_search_placeholder),
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                inner()
                            }
                        }
                    },
                )
            }
            if (state.searchQuery.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (matches.isEmpty()) {
                        stringResource(R.string.editor_search_no_results)
                    } else {
                        stringResource(
                            R.string.editor_search_count,
                            state.currentMatch + 1,
                            matches.size,
                        )
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("editor_search_count"),
                )
            }
            IconButton(
                onClick = { state.goToMatch(-1) },
                enabled = matches.isNotEmpty(),
                modifier = Modifier.size(36.dp).testTag("editor_search_previous"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowUp,
                    contentDescription = stringResource(R.string.editor_search_previous),
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                onClick = { state.goToMatch(1) },
                enabled = matches.isNotEmpty(),
                modifier = Modifier.size(36.dp).testTag("editor_search_next"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.editor_search_next),
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                onClick = { state.closeSearch() },
                modifier = Modifier.size(36.dp).testTag("editor_search_close"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.editor_search_close),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarkdownEditorFabOverlay(
    state: MarkdownEditorState,
    modifier: Modifier = Modifier,
    fontSizeSp: Float = DEFAULT_EDITOR_FONT_SIZE,
    onFontSizeChange: (Float) -> Unit = {},
    actionsAfterSearch: List<MarkdownEditorMenuAction> = emptyList(),
    actionsAfterAppearance: List<MarkdownEditorMenuAction> = emptyList(),
) {
    val safeFontSize = fontSizeSp.coerceIn(12f, 24f)
    val actions = buildList {
        add(
            MarkdownEditorMenuAction(
                label = stringResource(
                    if (state.preview) R.string.editor_toggle_edit else R.string.editor_toggle_preview,
                ),
                icon = if (state.preview) Icons.Outlined.Edit else Icons.Outlined.Visibility,
                onClick = {
                    state.preview = !state.preview
                },
                testTag = "editor_action_toggle_preview",
            ),
        )
        add(
            MarkdownEditorMenuAction(
                label = stringResource(R.string.editor_search),
                icon = Icons.Outlined.Search,
                onClick = { state.openSearch() },
                testTag = "editor_action_search",
            ),
        )
        addAll(actionsAfterSearch)
        add(
            MarkdownEditorMenuAction(
                label = stringResource(R.string.editor_appearance),
                icon = Icons.Outlined.Tune,
                onClick = { state.showAppearance = true },
                testTag = "editor_action_appearance",
            ),
        )
        addAll(actionsAfterAppearance)
    }
    val darkTheme = LocalPromptlyDarkTheme.current
    Box(modifier = modifier.fillMaxSize()) {
        if (state.menuExpanded) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Color.Black.copy(alpha = if (darkTheme) 0.40f else 0.48f),
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { state.menuExpanded = false }
                    .testTag("editor_fab_scrim"),
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(16.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AnimatedVisibility(
                visible = state.menuExpanded,
                enter = fadeIn() + slideInVertically(initialOffsetY = { it / 3 }),
                exit = fadeOut(androidx.compose.animation.core.tween(100)),
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    actions.forEach { action ->
                        EditorFabActionRow(
                            action = action,
                            onClick = {
                                state.menuExpanded = false
                                action.onClick()
                            },
                        )
                    }
                }
            }
            Surface(
                onClick = { state.menuExpanded = !state.menuExpanded },
                modifier = Modifier
                    .size(56.dp)
                    .testTag("markdown_editor_fab"),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shadowElevation = 6.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (state.menuExpanded) Icons.Outlined.Close else Icons.Outlined.Menu,
                        contentDescription = stringResource(
                            if (state.menuExpanded) R.string.close else R.string.more_options,
                        ),
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
    }
    if (state.showAppearance) {
        EditorAppearanceSheet(
            fontSizeSp = safeFontSize,
            onFontSizeChange = onFontSizeChange,
            onDismiss = { state.showAppearance = false },
        )
    }
}

@Composable
private fun EditorFabActionRow(
    action: MarkdownEditorMenuAction,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End,
    ) {
        Text(
            text = action.label,
            style = MaterialTheme.typography.labelLarge.copy(
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.75f),
                    offset = Offset(0f, 1f),
                    blurRadius = 4f,
                ),
            ),
            color = Color.White,
            maxLines = 1,
            modifier = Modifier.padding(end = 10.dp),
        )
        Surface(
            onClick = onClick,
            modifier = Modifier
                .size(46.dp)
                .testTag(action.testTag),
            shape = RoundedCornerShape(16.dp),
            color = if (action.destructive) {
                MenuDanger
            } else {
                MaterialTheme.colorScheme.primary
            },
            contentColor = if (action.destructive) {
                Color.White
            } else {
                MaterialTheme.colorScheme.onPrimary
            },
            shadowElevation = 3.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = action.icon,
                    contentDescription = action.label,
                    modifier = Modifier.size(21.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorAppearanceSheet(
    fontSizeSp: Float,
    onFontSizeChange: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    var sliderValue by remember(fontSizeSp) { mutableFloatStateOf(fontSizeSp) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.editor_appearance),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.editor_font_size),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    onClick = {
                        sliderValue = (sliderValue - 1f).coerceIn(12f, 24f)
                        onFontSizeChange(sliderValue)
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("editor_font_decrease"),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "−",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Slider(
                    value = sliderValue,
                    onValueChange = { sliderValue = it.coerceIn(12f, 24f) },
                    onValueChangeFinished = { onFontSizeChange(sliderValue) },
                    valueRange = 12f..24f,
                    steps = 11,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                        .testTag("editor_font_slider"),
                )
                Surface(
                    onClick = {
                        sliderValue = (sliderValue + 1f).coerceIn(12f, 24f)
                        onFontSizeChange(sliderValue)
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("editor_font_increase"),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "+",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            Text(
                text = stringResource(
                    R.string.editor_font_size_value,
                    sliderValue.roundToInt(),
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    onClick = {
                        sliderValue = DEFAULT_EDITOR_FONT_SIZE
                        onFontSizeChange(DEFAULT_EDITOR_FONT_SIZE)
                    },
                    modifier = Modifier.testTag("editor_font_reset"),
                ) {
                    Text(stringResource(R.string.editor_reset))
                }
                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("editor_appearance_close"),
                ) {
                    Text(stringResource(R.string.close))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarkdownExportSheet(
    onDismiss: () -> Unit,
    onExportPdf: () -> Unit,
    onShareMarkdown: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.editor_export_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onDismiss()
                        onExportPdf()
                    }
                    .padding(horizontal = 24.dp, vertical = 14.dp)
                    .testTag("editor_export_pdf"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.PictureAsPdf,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(16.dp))
                Text(stringResource(R.string.editor_export_pdf))
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onDismiss()
                        onShareMarkdown()
                    }
                    .padding(horizontal = 24.dp, vertical = 14.dp)
                    .testTag("editor_export_share_md"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(16.dp))
                Text(stringResource(R.string.editor_export_share_md))
            }
        }
    }
}

@Composable
private fun MarkdownFormattingToolbar(
    actions: List<EditorToolbarAction>,
    extendAction: EditorToolbarAction,
    layout: EditorToolbarLayout,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    Surface(
        modifier = modifier.testTag("markdown_format_toolbar"),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        ),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val density = LocalDensity.current
            val innerWidth = (maxWidth - 8.dp).coerceAtLeast(0.dp)
            val cellWidth = innerWidth / 7f
            val cellPx = with(density) { cellWidth.toPx() }
            val viewportWidth = cellWidth * 6f
            val twoRows = layout == EditorToolbarLayout.TWO_ROWS
            LaunchedEffect(layout, scrollState, cellPx) {
                if (layout == EditorToolbarLayout.SCROLL) {
                    snapshotFlow { scrollState.value to scrollState.isScrollInProgress }
                        .filter { (_, inProgress) -> !inProgress }
                        .collect {
                            delay(40)
                            if (scrollState.isScrollInProgress) return@collect
                            val max = scrollState.maxValue
                            if (max <= 0) return@collect
                            val target = ((scrollState.value / cellPx).roundToInt() * cellPx)
                                .coerceIn(0f, max.toFloat())
                                .toInt()
                            if (kotlin.math.abs(target - scrollState.value) > 1) {
                                try {
                                    scrollState.animateScrollTo(target)
                                } catch (_: CancellationException) {
                                    currentCoroutineContext().ensureActive()
                                }
                            }
                        }
                } else if (scrollState.value != 0) {
                    scrollState.scrollTo(0)
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(viewportWidth)
                                .height(40.dp)
                                .clipToBounds()
                                .then(
                                    if (twoRows) {
                                        Modifier
                                    } else {
                                        Modifier.testTag("editor_toolbar_scroll")
                                    },
                                ),
                        ) {
                            if (twoRows) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    actions.take(6).forEach { action ->
                                        EditorToolbarSlot(
                                            action = action,
                                            modifier = Modifier
                                                .width(cellWidth)
                                                .height(40.dp),
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.horizontalScroll(scrollState),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    actions.forEach { action ->
                                        EditorToolbarSlot(
                                            action = action,
                                            modifier = Modifier
                                                .width(cellWidth)
                                                .height(40.dp),
                                        )
                                    }
                                }
                            }
                        }
                        EditorToolbarSlot(
                            action = extendAction,
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp),
                        )
                    }
                    EditorToolbarSeparator(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = cellWidth - 0.5.dp),
                    )
                }
                AnimatedVisibility(
                    visible = twoRows,
                    enter = expandVertically(
                        expandFrom = Alignment.Top,
                        animationSpec = tween(220),
                    ) + fadeIn(tween(180)),
                    exit = shrinkVertically(
                        shrinkTowards = Alignment.Top,
                        animationSpec = tween(180),
                    ) + fadeOut(tween(120)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp)
                            .height(40.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        actions.drop(6).forEach { action ->
                            EditorToolbarSlot(
                                action = action,
                                modifier = Modifier
                                    .width(cellWidth)
                                    .height(40.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorToolbarSeparator(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .width(1.dp)
            .height(20.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    )
}

@Composable
private fun EditorToolbarSlot(
    action: EditorToolbarAction,
    modifier: Modifier = Modifier,
) {
    val contentColor = if (action.active) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        IconButton(
            onClick = action.onClick,
            enabled = action.enabled,
            modifier = Modifier
                .size(38.dp)
                .testTag(action.testTag),
        ) {
            if (action.icon != null) {
                Icon(
                    imageVector = action.icon,
                    contentDescription = action.description,
                    modifier = Modifier.size(18.dp),
                    tint = contentColor,
                )
            } else {
                Text(
                    text = action.text ?: "",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                    maxLines = 1,
                )
            }
        }
    }
}

private class MarkdownEditorVisualTransformation(
    private val topInsetLines: Int,
    private val headingColor: Color,
    private val markerColor: Color,
    private val codeColor: Color,
    private val linkColor: Color,
    private val mutedColor: Color,
    private val matches: List<IntRange> = emptyList(),
    private val currentMatch: Int = 0,
) : VisualTransformation {
    private val prefix = "\n".repeat(topInsetLines.coerceAtLeast(0))
    private val prefixLength = prefix.length
    private val headingRegex = Regex("(?m)^#{1,6} .*$")
    private val fenceRegex = Regex("(?m)^```.*$")
    private val inlineCodeRegex = Regex("`[^`\\n]+`")
    private val linkRegex = Regex("!?\\[[^\\]\\n]*]\\([^)\\n]*\\)")
    private val listMarkerRegex = Regex("(?m)^(\\s*)(?:[-*+]|\\d+[.)]|>)\\s")

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val builder = AnnotatedString.Builder(prefix + raw)
        fun spanStyle(regex: Regex, style: SpanStyle, group: Int = 0) {
            regex.findAll(raw).forEach { match ->
                val range = match.groups[group]?.range ?: return@forEach
                if (range.first >= 0 && range.last >= range.first) {
                    builder.addStyle(
                        style = style,
                        start = prefixLength + range.first,
                        end = prefixLength + range.last + 1,
                    )
                }
            }
        }
        if (raw.isNotEmpty()) {
            spanStyle(fenceRegex, SpanStyle(color = mutedColor))
            spanStyle(inlineCodeRegex, SpanStyle(color = codeColor))
            spanStyle(linkRegex, SpanStyle(color = linkColor))
            listMarkerRegex.findAll(raw).forEach { match ->
                val range = match.range
                val markerStart = prefixLength + range.first + match.groups[1]!!.value.length
                val markerEnd = prefixLength + range.last + 1
                builder.addStyle(
                    style = SpanStyle(color = markerColor, fontWeight = FontWeight.SemiBold),
                    start = markerStart,
                    end = markerEnd,
                )
            }
            spanStyle(
                headingRegex,
                SpanStyle(color = headingColor, fontWeight = FontWeight.SemiBold),
            )
        }
        if (matches.isNotEmpty()) {
            val highlight = SpanStyle(background = Color(0x66FFEB3B))
            val current = SpanStyle(background = Color(0x99FF9800))
            matches.forEachIndexed { index, range ->
                val start = (prefixLength + range.first).coerceIn(0, prefixLength + raw.length)
                val end = (prefixLength + range.last + 1).coerceIn(start, prefixLength + raw.length)
                if (end > start) {
                    builder.addStyle(
                        style = if (index == currentMatch) current else highlight,
                        start = start,
                        end = end,
                    )
                }
            }
        }
        return TransformedText(builder.toAnnotatedString(), offsetMapping(raw.length))
    }

    private fun offsetMapping(originalLength: Int): OffsetMapping = if (prefixLength == 0) {
        OffsetMapping.Identity
    } else {
        object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int =
                (offset + prefixLength).coerceIn(0, prefixLength + originalLength)

            override fun transformedToOriginal(offset: Int): Int =
                (offset - prefixLength).coerceIn(0, originalLength)
        }
    }
}

@Composable
fun MarkdownEditorDialog(
    fileName: String,
    initialContent: String,
    onDismiss: () -> Unit,
    onSaveToWorkspace: (String, String) -> Unit,
    onShareFailed: () -> Unit = {},
    fontSizeSp: Float = DEFAULT_EDITOR_FONT_SIZE,
    onFontSizeChange: (Float) -> Unit = {},
    isWorkspaceDocument: (String) -> Boolean = { false },
    isFavorite: (String) -> Boolean = { false },
    onToggleFavorite: (String) -> Unit = {},
    toolbarLayout: EditorToolbarLayout = EditorToolbarLayout.SCROLL,
    onToolbarLayoutChange: (EditorToolbarLayout) -> Unit = {},
    conversationImages: Map<Int, ByteArray> = emptyMap(),
    openMarkdownInPreview: Boolean = true,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val initialName = remember { fileName.ifBlank { "dokument.md" } }
    var content by rememberSaveable { mutableStateOf(initialContent) }
    var name by rememberSaveable { mutableStateOf(initialName) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var pendingSaveAsContent by remember { mutableStateOf<String?>(null) }
    var pendingPdfBytes by remember { mutableStateOf<ByteArray?>(null) }
    val editorState = remember {
        MarkdownEditorState(
            initialContent,
            initialPreview = openMarkdownInPreview &&
                shouldOpenMarkdownInPreview(initialName, initialContent),
        )
    }
    val safeName = name.ifBlank { "dokument.md" }
    val isDirty = content != initialContent || name != initialName
    val requestClose: () -> Unit = {
        if (isDirty) showUnsavedDialog = true else onDismiss()
    }
    val documentExists = isWorkspaceDocument(safeName)
    val favorite = isFavorite(safeName)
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
                Toast.makeText(
                    context,
                    context.getString(
                        if (saved) R.string.editor_saved else R.string.editor_save_failed,
                    ),
                    Toast.LENGTH_SHORT,
                ).show()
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
                Toast.makeText(
                    context,
                    context.getString(
                        if (saved) R.string.editor_export_done else R.string.editor_export_failed,
                    ),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    val actionsAfterSearch = listOf(
        MarkdownEditorMenuAction(
            label = stringResource(R.string.save_to_workspace),
            icon = Icons.Outlined.Save,
            onClick = {
                showUnsavedDialog = false
                onSaveToWorkspace(safeName, content)
                onDismiss()
            },
            testTag = "editor_action_save",
        ),
        MarkdownEditorMenuAction(
            label = stringResource(R.string.editor_save_as),
            icon = Icons.Outlined.Description,
            onClick = {
                val targetName = if (safeName.contains('.')) safeName else "$safeName.md"
                pendingSaveAsContent = content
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
    val actionsAfterAppearance = if (documentExists) {
        listOf(
            MarkdownEditorMenuAction(
                label = stringResource(
                    if (favorite) R.string.editor_favorite_remove else R.string.editor_favorite_add,
                ),
                icon = Icons.Outlined.Star,
                onClick = { onToggleFavorite(safeName) },
                testTag = "editor_action_favorite",
            ),
        )
    } else {
        emptyList()
    }
    Dialog(
        onDismissRequest = requestClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (editorState.menuExpanded) {
                                Modifier.blur(8.dp)
                            } else {
                                Modifier
                            },
                        )
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surface,
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = requestClose,
                                    modifier = Modifier.testTag("markdown_editor_close"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = stringResource(R.string.close),
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.editor_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                                    .testTag("markdown_editor_name"),
                                label = { Text(stringResource(R.string.workspace_new_name)) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                            )
                            AnimatedVisibility(
                                visible = editorState.searchOpen,
                            ) {
                                MarkdownEditorSearchRow(state = editorState)
                            }
                        }
                    }
                    MarkdownEditorPane(
                        content = content,
                        onContentChange = { content = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        state = editorState,
                        fontSizeSp = fontSizeSp,
                        onFontSizeChange = onFontSizeChange,
                        toolbarLayout = toolbarLayout,
                        onToolbarLayoutChange = onToolbarLayoutChange,
                    )
                }
                MarkdownEditorFabOverlay(
                    state = editorState,
                    fontSizeSp = fontSizeSp,
                    onFontSizeChange = onFontSizeChange,
                    actionsAfterSearch = actionsAfterSearch,
                    actionsAfterAppearance = actionsAfterAppearance,
                )
            }
        }
    }
    if (showUnsavedDialog) {
        UnsavedChangesDialog(
            fileName = safeName,
            onSave = {
                showUnsavedDialog = false
                onSaveToWorkspace(safeName, content)
                onDismiss()
            },
            onDiscard = {
                showUnsavedDialog = false
                onDismiss()
            },
            onCancel = { showUnsavedDialog = false },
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
                                markdown = content,
                                images = conversationImages,
                            )
                        }.getOrNull()
                    }
                    if (bytes == null) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.editor_export_failed),
                            Toast.LENGTH_SHORT,
                        ).show()
                    } else {
                        pendingPdfBytes = bytes
                        val pdfName = safeName.substringBeforeLast('.', safeName) + ".pdf"
                        pdfLauncher.launch(pdfName)
                    }
                }
            },
            onShareMarkdown = {
                val shared = ShareUtils.shareBytes(
                    context = context,
                    fileName = safeName,
                    mimeType = ShareUtils.mimeTypeFor(safeName),
                    bytes = content.toByteArray(Charsets.UTF_8),
                )
                if (!shared) onShareFailed()
            },
        )
    }
}
