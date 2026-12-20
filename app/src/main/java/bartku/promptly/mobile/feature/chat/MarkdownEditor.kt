package bartku.promptly.mobile.feature.chat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.FormatStrikethrough
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import bartku.promptly.mobile.R
import bartku.promptly.mobile.feature.chat.markdown.MarkdownPreview

private const val EDITOR_TOP_INSET_LINES = 3
private const val EDITOR_LINE_HEIGHT_SP = 22

private val ANY_LINE_PREFIX = Regex("^(?:[-*+]\\s+|\\d+[.)]\\s+|>\\s?)")
private val BULLET_PREFIX = Regex("^[-*+]\\s+")
private val NUMBERED_PREFIX = Regex("^\\d+[.)]\\s+")
private val QUOTE_PREFIX = Regex("^>\\s?")
private val HEADING_PREFIX = Regex("^#{1,6}\\s+")

@Composable
fun MarkdownEditorPane(
    content: String,
    onContentChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    initialPreview: Boolean = false,
) {
    var preview by rememberSaveable { mutableStateOf(initialPreview) }
    var fieldValue by remember {
        mutableStateOf(
            TextFieldValue(
                text = content,
                selection = TextRange(content.length),
            ),
        )
    }
    val context = LocalContext.current
    val clipboard = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }
    val colors = MaterialTheme.colorScheme
    val transformation = remember(
        colors.primary,
        colors.secondary,
        colors.tertiary,
        colors.onSurfaceVariant,
    ) {
        MarkdownEditorVisualTransformation(
            topInsetLines = EDITOR_TOP_INSET_LINES,
            headingColor = colors.primary,
            markerColor = colors.secondary,
            codeColor = colors.tertiary,
            linkColor = colors.primary,
            mutedColor = colors.onSurfaceVariant,
        )
    }

    LaunchedEffect(content) {
        if (fieldValue.text != content) {
            fieldValue = TextFieldValue(
                text = content,
                selection = TextRange(content.length.coerceAtLeast(0)),
            )
        }
    }

    fun updateText(newText: String, selection: TextRange) {
        fieldValue = TextFieldValue(text = newText, selection = selection)
        onContentChange(newText)
    }

    fun selectionBounds(): Pair<Int, Int> {
        val start = minOf(fieldValue.selection.start, fieldValue.selection.end)
            .coerceIn(0, fieldValue.text.length)
        val end = maxOf(fieldValue.selection.start, fieldValue.selection.end)
            .coerceIn(0, fieldValue.text.length)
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
                fieldValue.text.substring(start, end),
            ),
        )
    }

    fun cutSelection() {
        val (start, end) = selectionBounds()
        if (start == end) return
        copySelection()
        val text = fieldValue.text
        updateText(
            text.substring(0, start) + text.substring(end),
            TextRange(start),
        )
    }

    fun pasteClipboard() {
        val pasted = clipboardText() ?: return
        val (start, end) = selectionBounds()
        val text = fieldValue.text
        val newText = text.substring(0, start) + pasted + text.substring(end)
        updateText(newText, TextRange(start + pasted.length))
    }

    fun wrapSelection(prefix: String, suffix: String) {
        val text = fieldValue.text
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
        val text = fieldValue.text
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
        val text = fieldValue.text
        val (start, end) = selectionBounds()
        val label = if (start == end) "text" else text.substring(start, end)
        val url = "url"
        val inserted = "[$label]($url)"
        val newText = text.substring(0, start) + inserted + text.substring(end)
        val urlStart = start + 1 + label.length + 2
        updateText(newText, TextRange(urlStart, urlStart + url.length))
    }

    fun insertCodeBlock() {
        val text = fieldValue.text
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

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = !preview,
                onClick = { preview = false },
                label = { Text(stringResource(R.string.editor_edit)) },
                modifier = Modifier.testTag("markdown_editor_tab_edit"),
            )
            FilterChip(
                selected = preview,
                onClick = { preview = true },
                label = { Text(stringResource(R.string.editor_preview)) },
                modifier = Modifier.testTag("markdown_editor_tab_preview"),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(14.dp),
                ),
        ) {
            if (preview) {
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
            } else {
                val hasSelection = fieldValue.selection.start != fieldValue.selection.end
                BasicTextField(
                    value = fieldValue,
                    onValueChange = { updated ->
                        fieldValue = updated
                        onContentChange(updated.text)
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp)
                        .padding(bottom = 16.dp)
                        .testTag("markdown_editor_input"),
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp,
                        lineHeight = EDITOR_LINE_HEIGHT_SP.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    visualTransformation = transformation,
                    decorationBox = { innerTextField ->
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (fieldValue.text.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.editor_placeholder),
                                    style = TextStyle(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 14.sp,
                                        lineHeight = EDITOR_LINE_HEIGHT_SP.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    modifier = Modifier.padding(top = 66.dp),
                                )
                            }
                            innerTextField()
                        }
                    },
                )
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 8.dp)
                        .padding(top = 8.dp)
                        .zIndex(2f)
                        .testTag("markdown_format_toolbar"),
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                    tonalElevation = 0.dp,
                    shadowElevation = 8.dp,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        EditorToolbarIcon(
                            icon = Icons.Outlined.ContentCut,
                            description = stringResource(R.string.editor_cut),
                            tag = "editor_toolbar_cut",
                            enabled = hasSelection,
                            onClick = ::cutSelection,
                        )
                        EditorToolbarIcon(
                            icon = Icons.Outlined.ContentCopy,
                            description = stringResource(R.string.editor_copy),
                            tag = "editor_toolbar_copy",
                            enabled = hasSelection,
                            onClick = ::copySelection,
                        )
                        EditorToolbarIcon(
                            icon = Icons.Outlined.ContentPaste,
                            description = stringResource(R.string.editor_paste),
                            tag = "editor_toolbar_paste",
                            onClick = ::pasteClipboard,
                        )
                        EditorToolbarDivider()
                        EditorToolbarIcon(
                            icon = Icons.Outlined.FormatBold,
                            description = stringResource(R.string.editor_bold),
                            tag = "editor_toolbar_bold",
                            onClick = { wrapSelection("**", "**") },
                        )
                        EditorToolbarIcon(
                            icon = Icons.Outlined.FormatItalic,
                            description = stringResource(R.string.editor_italic),
                            tag = "editor_toolbar_italic",
                            onClick = { wrapSelection("*", "*") },
                        )
                        EditorToolbarIcon(
                            icon = Icons.Outlined.Title,
                            description = stringResource(R.string.editor_heading),
                            tag = "editor_toolbar_heading",
                            onClick = ::toggleHeading,
                        )
                        EditorToolbarIcon(
                            icon = Icons.Outlined.FormatListBulleted,
                            description = stringResource(R.string.editor_bullet_list),
                            tag = "editor_toolbar_bullet",
                            onClick = {
                                applyLinePrefix(BULLET_PREFIX) { "- " }
                            },
                        )
                        EditorToolbarIcon(
                            icon = Icons.Outlined.Code,
                            description = stringResource(R.string.editor_inline_code),
                            tag = "editor_toolbar_inline_code",
                            onClick = { wrapSelection("`", "`") },
                        )
                        EditorToolbarIcon(
                            icon = Icons.Outlined.Link,
                            description = stringResource(R.string.editor_link),
                            tag = "editor_toolbar_link",
                            onClick = ::insertLink,
                        )
                        EditorToolbarDivider()
                        EditorToolbarIcon(
                            icon = Icons.Outlined.FormatStrikethrough,
                            description = stringResource(R.string.editor_strikethrough),
                            tag = "editor_toolbar_strikethrough",
                            onClick = { wrapSelection("~~", "~~") },
                        )
                        EditorToolbarIcon(
                            icon = Icons.Outlined.FormatListNumbered,
                            description = stringResource(R.string.editor_numbered_list),
                            tag = "editor_toolbar_numbered",
                            onClick = {
                                applyLinePrefix(NUMBERED_PREFIX) { index -> "$index. " }
                            },
                        )
                        EditorToolbarIcon(
                            icon = Icons.Outlined.FormatQuote,
                            description = stringResource(R.string.editor_quote),
                            tag = "editor_toolbar_quote",
                            onClick = {
                                applyLinePrefix(QUOTE_PREFIX) { "> " }
                            },
                        )
                        EditorToolbarCodeBlockButton(
                            description = stringResource(R.string.editor_code_block),
                            onClick = ::insertCodeBlock,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorToolbarIcon(
    icon: ImageVector,
    description: String,
    tag: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(38.dp)
            .testTag(tag),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun EditorToolbarCodeBlockButton(
    description: String,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(38.dp)
            .testTag("editor_toolbar_code_block"),
    ) {
        Text(
            text = "```",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

@Composable
private fun EditorToolbarDivider() {
    Box(
        modifier = Modifier
            .padding(horizontal = 3.dp)
            .width(1.dp)
            .height(20.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    )
}

private class MarkdownEditorVisualTransformation(
    private val topInsetLines: Int,
    private val headingColor: Color,
    private val markerColor: Color,
    private val codeColor: Color,
    private val linkColor: Color,
    private val mutedColor: Color,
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
        if (raw.isEmpty()) {
            return TransformedText(builder.toAnnotatedString(), offsetMapping(raw.length))
        }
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
) {
    val context = LocalContext.current
    var content by rememberSaveable { mutableStateOf(initialContent) }
    var name by rememberSaveable { mutableStateOf(fileName.ifBlank { "dokument.md" }) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onDismiss,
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
                    IconButton(
                        onClick = {
                            val saved = ShareUtils.shareBytes(
                                context = context,
                                fileName = if (name.endsWith(".md", true) || name.contains('.')) {
                                    name
                                } else {
                                    "$name.md"
                                },
                                mimeType = ShareUtils.mimeTypeFor(name),
                                bytes = content.toByteArray(Charsets.UTF_8),
                            )
                            if (!saved) onShareFailed()
                        },
                        modifier = Modifier.testTag("markdown_editor_share"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = stringResource(R.string.editor_share),
                        )
                    }
                    IconButton(
                        onClick = {
                            onSaveToWorkspace(
                                name.ifBlank { "dokument.md" },
                                content,
                            )
                            onDismiss()
                        },
                        modifier = Modifier.testTag("markdown_editor_save"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Save,
                            contentDescription = stringResource(R.string.save_to_workspace),
                        )
                    }
                }
                Spacer(Modifier.width(4.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .testTag("markdown_editor_name"),
                    label = { Text(stringResource(R.string.workspace_new_name)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
                MarkdownEditorPane(
                    content = content,
                    onContentChange = { content = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(top = 4.dp),
                )
            }
        }
    }
}
