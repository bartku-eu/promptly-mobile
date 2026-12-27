package bartku.promptly.mobile.feature.chat.markdown

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bartku.promptly.mobile.R
import bartku.promptly.mobile.feature.chat.LocalConversationImages
import bartku.promptly.mobile.feature.chat.ShareUtils
import bartku.promptly.mobile.feature.chat.pdf.PdfDocumentRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Renders a chat message as Markdown. The raw text is never interpreted as
 * HTML, JavaScript or remote content; links are styled but not opened
 * automatically.
 */
private val LocalCompactMarkdownText = staticCompositionLocalOf { false }

@Composable
private fun markdownBodyStyle(): TextStyle {
    val base = MaterialTheme.typography.bodyLarge
    return if (LocalCompactMarkdownText.current) {
        base.copy(lineHeight = 21.sp)
    } else {
        base
    }
}

@Composable
fun MarkdownMessage(
    text: String,
    color: Color,
    isUser: Boolean,
    isStreaming: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onEditFile: ((String, String) -> Unit)? = null,
) {
    val displayText = rememberStreamingSample(text, isStreaming)
    val blocks = remember(displayText) { MarkdownParser.parse(displayText) }
    CompositionLocalProvider(LocalCompactMarkdownText provides compact) {
        MarkdownBlocks(
            blocks = blocks,
            color = color,
            isUser = isUser,
            modifier = modifier,
            onEditFile = onEditFile,
        )
    }
}

/** Renders Markdown for previews (editor, workspace) without chat callbacks. */
@Composable
fun MarkdownPreview(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onBackground,
) {
    val blocks = remember(text) { MarkdownParser.parse(text) }
    MarkdownBlocks(
        blocks = blocks,
        color = color,
        isUser = false,
        modifier = modifier,
    )
}

/**
 * While a response streams, re-parse at a fixed cadence instead of on every
 * token. The final text is rendered immediately once streaming stops.
 */
@Composable
private fun rememberStreamingSample(text: String, streaming: Boolean): String {
    if (!streaming) return text
    val latest by rememberUpdatedState(text)
    val sampled by produceState(initialValue = text) {
        while (true) {
            delay(60)
            value = latest
        }
    }
    return sampled
}

@Composable
private fun MarkdownBlocks(
    blocks: List<MarkdownBlock>,
    color: Color,
    isUser: Boolean,
    modifier: Modifier = Modifier,
    spacing: Dp = 8.dp,
    onEditFile: ((String, String) -> Unit)? = null,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) {
        blocks.forEach { block ->
            MarkdownBlockView(
                block = block,
                color = color,
                isUser = isUser,
                onEditFile = onEditFile,
            )
        }
    }
}

@Composable
private fun MarkdownBlockView(
    block: MarkdownBlock,
    color: Color,
    isUser: Boolean,
    onEditFile: ((String, String) -> Unit)? = null,
) {
    when (block) {
        is MarkdownBlock.Paragraph -> MarkdownText(
            inlines = block.inlines,
            color = color,
            isUser = isUser,
            style = markdownBodyStyle(),
        )

        is MarkdownBlock.Heading -> MarkdownText(
            inlines = block.inlines,
            color = color,
            isUser = isUser,
            style = headingStyle(block.level),
        )

        is MarkdownBlock.CodeBlock -> {
            if (block.code.isNotBlank() || block.closed) {
                CodeBlockView(block, onEditFile)
            }
        }

        is MarkdownBlock.Quote -> QuoteBlock(block, color, isUser)

        is MarkdownBlock.BulletList -> ListBlock(
            items = block.items,
            ordered = false,
            start = 1,
            color = color,
            isUser = isUser,
        )

        is MarkdownBlock.OrderedList -> ListBlock(
            items = block.items,
            ordered = true,
            start = block.start,
            color = color,
            isUser = isUser,
        )

        is MarkdownBlock.Table -> TableBlock(block, color, isUser)

        is MarkdownBlock.Image -> Text(
            text = block.description.ifBlank { block.url },
            style = markdownBodyStyle(),
            color = color,
        )

        MarkdownBlock.Rule -> HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier.padding(vertical = 2.dp),
        )
    }
}

@Composable
private fun headingStyle(level: Int) = when (level) {
    1 -> MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold)
    2 -> MaterialTheme.typography.titleLarge
    3 -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
    else -> markdownBodyStyle().copy(fontWeight = FontWeight.SemiBold)
}

@Composable
private fun MarkdownText(
    inlines: List<MarkdownInline>,
    color: Color,
    isUser: Boolean,
    style: TextStyle,
) {
    val inlineCodeBackground = if (isUser) {
        color.copy(alpha = 0.12f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val linkColor = MaterialTheme.colorScheme.primary
    val annotated = remember(inlines, inlineCodeBackground, linkColor) {
        buildInlineText(inlines, inlineCodeBackground, linkColor)
    }
    Text(
        text = annotated,
        style = style,
        color = color,
    )
}

private fun buildInlineText(
    inlines: List<MarkdownInline>,
    inlineCodeBackground: Color,
    linkColor: Color,
): AnnotatedString = buildAnnotatedString {
    appendInlines(inlines, inlineCodeBackground, linkColor)
}

private fun AnnotatedString.Builder.appendInlines(
    inlines: List<MarkdownInline>,
    inlineCodeBackground: Color,
    linkColor: Color,
) {
    inlines.forEach { inline ->
        when (inline) {
            is MarkdownInline.Text -> append(inline.text)

            is MarkdownInline.Code -> {
                pushStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = inlineCodeBackground,
                    ),
                )
                append(inline.text)
                pop()
            }

            is MarkdownInline.Emphasis -> {
                val style = when (inline.style) {
                    EmphasisStyle.BOLD -> SpanStyle(fontWeight = FontWeight.SemiBold)
                    EmphasisStyle.ITALIC -> SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
                    EmphasisStyle.STRIKETHROUGH -> SpanStyle(
                        textDecoration = TextDecoration.LineThrough,
                    )
                }
                pushStyle(style)
                appendInlines(inline.children, inlineCodeBackground, linkColor)
                pop()
            }

            is MarkdownInline.Link -> {
                pushLink(
                    LinkAnnotation.Url(
                        url = inline.url,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline,
                            ),
                        ),
                    ),
                )
                appendInlines(inline.children, inlineCodeBackground, linkColor)
                pop()
            }

            MarkdownInline.LineBreak -> append('\n')
        }
    }
}

@Composable
private fun QuoteBlock(
    block: MarkdownBlock.Quote,
    color: Color,
    isUser: Boolean,
) {
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val lineWidth = 3.dp.toPx()
                drawRoundRect(
                    color = lineColor,
                    size = Size(lineWidth, size.height),
                    cornerRadius = CornerRadius(lineWidth / 2f),
                )
            }
            .padding(start = 13.dp),
    ) {
        MarkdownBlocks(
            blocks = block.blocks,
            color = color,
            isUser = isUser,
            spacing = 6.dp,
        )
    }
}

@Composable
private fun ListBlock(
    items: List<List<MarkdownBlock>>,
    ordered: Boolean,
    start: Int,
    color: Color,
    isUser: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        items.forEachIndexed { index, item ->
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (ordered) "${start + index}." else "•",
                    style = markdownBodyStyle(),
                    color = color,
                    modifier = Modifier.width(24.dp),
                )
                MarkdownBlocks(
                    blocks = item,
                    color = color,
                    isUser = isUser,
                    modifier = Modifier.weight(1f),
                    spacing = 4.dp,
                )
            }
        }
    }
}

@Composable
private fun TableBlock(
    table: MarkdownBlock.Table,
    color: Color,
    isUser: Boolean,
) {
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, borderColor, RoundedCornerShape(8.dp)),
    ) {
        TableRow(table.header, color, isUser, header = true)
        table.rows.forEach { row ->
            HorizontalDivider(color = borderColor)
            TableRow(row, color, isUser, header = false)
        }
    }
}

@Composable
private fun TableRow(
    cells: List<List<MarkdownInline>>,
    color: Color,
    isUser: Boolean,
    header: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (header) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
            ),
    ) {
        cells.forEach { cell ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                MarkdownText(
                    inlines = cell,
                    color = color,
                    isUser = isUser,
                    style = if (header) {
                        MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                )
            }
        }
    }
}

@Composable
private fun CodeBlockView(
    block: MarkdownBlock.CodeBlock,
    onEditFile: ((String, String) -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val conversationImages = LocalConversationImages.current
    val fileName = remember(block.fileName) {
        block.fileName?.let { CodeFileTypes.sanitizeFileName(it, block.language) }
    }
    val isFile = fileName != null
    val isPdfFile = remember(fileName) {
        fileName?.endsWith(".pdf", ignoreCase = true) == true
    }
    val fileType = remember(fileName, block.language) {
        if (fileName != null) {
            CodeFileTypes.forFileName(fileName)
        } else {
            CodeFileTypes.forLanguage(block.language)
        }
    }
    var expanded by remember(block.code, fileName) { mutableStateOf(!isFile) }
    val previewScroll = rememberScrollState()
    var copied by remember(block.code) { mutableStateOf(false) }
    var saveState by remember(block.code) { mutableStateOf<SaveState?>(null) }
    var pendingPdfBytes by remember(block.code, fileName) { mutableStateOf<ByteArray?>(null) }
    var preparingPdf by remember(block.code, fileName) { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(fileType.mimeType),
    ) { uri ->
        if (uri == null) {
            pendingPdfBytes = null
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val bytes = if (isPdfFile) {
                pendingPdfBytes
            } else {
                block.code.toByteArray(Charsets.UTF_8)
            }
            pendingPdfBytes = null
            val saved = if (bytes == null) {
                false
            } else {
                withContext(Dispatchers.IO) {
                    runCatching {
                        val stream = context.contentResolver.openOutputStream(uri)
                            ?: return@runCatching false
                        stream.use { output ->
                            output.write(bytes)
                        }
                        true
                    }.getOrDefault(false)
                }
            }
            saveState = if (saved) SaveState.SAVED else SaveState.FAILED
        }
    }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1600)
            copied = false
        }
    }
    LaunchedEffect(saveState) {
        if (saveState != null) {
            delay(2000)
            saveState = null
        }
    }

    val palette = remember(colors) {
        SyntaxPalette(
            keyword = colors.primary,
            string = colors.tertiary,
            comment = colors.onSurfaceVariant.copy(alpha = 0.85f),
            number = colors.secondary,
            literal = colors.secondary,
            tag = colors.primary,
            attribute = colors.secondary,
            annotation = colors.tertiary,
            key = colors.primary,
        )
    }
    val codeText = remember(block.code, block.language, palette) {
        buildCodeText(block.code, block.language, palette)
    }
    val languageLabel = block.language
        ?.uppercase()
        ?.takeIf { it.isNotBlank() }
        ?: "CODE"
    val visible = !isFile || expanded

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = colors.surfaceContainerLow,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp)
                    .padding(start = 12.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isFile) {
                    Icon(
                        imageVector = if (isPdfFile) {
                            Icons.Outlined.PictureAsPdf
                        } else {
                            Icons.Outlined.Description
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = colors.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = fileName.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (isPdfFile) {
                                stringResource(R.string.file_card_pdf_label)
                            } else {
                                languageLabel
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                } else {
                    Text(
                        text = languageLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (copied) {
                    Text(
                        text = stringResource(R.string.code_block_copied),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.primary,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                when (saveState) {
                    SaveState.SAVED -> Text(
                        text = stringResource(R.string.code_block_saved),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.primary,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )

                    SaveState.FAILED -> Text(
                        text = stringResource(R.string.code_block_save_failed),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )

                    null -> Unit
                }
                if (block.closed) {
                    val isEditableText = isFile && !isPdfFile && (
                        fileType.mimeType.startsWith("text/") ||
                            fileType.extension in setOf("md", "txt", "kt", "java", "json", "yaml", "yml", "html", "css", "js", "ts", "py", "xml", "sql", "sh")
                        )
                    if (isEditableText && onEditFile != null) {
                        IconButton(
                            onClick = {
                                onEditFile(
                                    fileName ?: CodeFileTypes.suggestedFileName(block.language),
                                    block.code,
                                )
                            },
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("file_card_edit"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = stringResource(R.string.file_card_edit_markdown),
                                modifier = Modifier.size(18.dp),
                                tint = colors.onSurfaceVariant,
                            )
                        }
                    }
                    if (isFile && !isPdfFile) {
                        IconButton(
                            onClick = { expanded = !expanded },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = if (expanded) {
                                    Icons.Outlined.ExpandLess
                                } else {
                                    Icons.Outlined.ExpandMore
                                },
                                contentDescription = stringResource(
                                    if (expanded) R.string.file_card_hide else R.string.file_card_preview,
                                ),
                                modifier = Modifier.size(18.dp),
                                tint = colors.onSurfaceVariant,
                            )
                        }
                    }
                    if (!isPdfFile) {
                        IconButton(
                            onClick = {
                                copyToClipboard(context, block.code)
                                copied = true
                            },
                            modifier = if (isFile) Modifier.size(36.dp) else Modifier,
                        ) {
                            Icon(
                                imageVector = if (copied) {
                                    Icons.Outlined.Check
                                } else {
                                    Icons.Outlined.ContentCopy
                                },
                                contentDescription = stringResource(
                                    if (copied) R.string.code_block_copied else R.string.code_block_copy,
                                ),
                                modifier = Modifier.size(18.dp),
                                tint = colors.onSurfaceVariant,
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            if (isPdfFile) {
                                if (!preparingPdf) {
                                    preparingPdf = true
                                    scope.launch {
                                        val bytes = withContext(Dispatchers.IO) {
                                            runCatching {
                                                PdfDocumentRenderer.render(
                                                    context = context,
                                                    markdown = block.code,
                                                    images = conversationImages,
                                                )
                                            }.getOrNull()
                                        }
                                        preparingPdf = false
                                        if (bytes == null) {
                                            saveState = SaveState.FAILED
                                        } else {
                                            pendingPdfBytes = bytes
                                            launcher.launch(
                                                fileName
                                                    ?: CodeFileTypes.suggestedFileName(block.language),
                                            )
                                        }
                                    }
                                }
                            } else {
                                launcher.launch(
                                    fileName ?: CodeFileTypes.suggestedFileName(block.language),
                                )
                            }
                        },
                        modifier = if (isFile) Modifier.size(36.dp) else Modifier,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FileDownload,
                            contentDescription = stringResource(
                                when {
                                    isPdfFile -> R.string.file_card_save_pdf
                                    isFile -> R.string.file_card_save
                                    else -> R.string.code_block_download
                                },
                            ),
                            modifier = Modifier.size(18.dp),
                            tint = colors.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = {
                            if (isFile) {
                                scope.launch {
                                    val bytes = if (isPdfFile) {
                                        withContext(Dispatchers.IO) {
                                            runCatching {
                                                PdfDocumentRenderer.render(
                                                    context = context,
                                                    markdown = block.code,
                                                    images = conversationImages,
                                                )
                                            }.getOrNull()
                                        }
                                    } else {
                                        block.code.toByteArray(Charsets.UTF_8)
                                    }
                                    if (bytes != null) {
                                        ShareUtils.shareBytes(
                                            context = context,
                                            fileName = fileName
                                                ?: if (isPdfFile) {
                                                    CodeFileTypes.suggestedFileName("pdf")
                                                } else {
                                                    CodeFileTypes.suggestedFileName(block.language)
                                                },
                                            mimeType = if (isPdfFile) {
                                                "application/pdf"
                                            } else {
                                                fileType.mimeType
                                            },
                                            bytes = bytes,
                                        )
                                    }
                                }
                            } else {
                                ShareUtils.shareBytes(
                                    context = context,
                                    fileName = CodeFileTypes.suggestedFileName(block.language),
                                    mimeType = fileType.mimeType,
                                    bytes = block.code.toByteArray(Charsets.UTF_8),
                                )
                            }
                        },
                        modifier = if (isFile) Modifier.size(36.dp) else Modifier,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = stringResource(R.string.file_card_share),
                            modifier = Modifier.size(18.dp),
                            tint = colors.onSurfaceVariant,
                        )
                    }
                }
            }
            if (visible) {
                HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.7f))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (isFile) {
                                Modifier
                                    .heightIn(max = 360.dp)
                                    .verticalScroll(previewScroll)
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    Text(
                        text = codeText,
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                        ),
                        color = colors.onSurface,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

private enum class SaveState {
    SAVED,
    FAILED,
}

private fun copyToClipboard(context: Context, code: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    manager.setPrimaryClip(ClipData.newPlainText("Promptly code", code))
}

private data class SyntaxPalette(
    val keyword: Color,
    val string: Color,
    val comment: Color,
    val number: Color,
    val literal: Color,
    val tag: Color,
    val attribute: Color,
    val annotation: Color,
    val key: Color,
) {
    fun colorFor(token: HighlightToken): Color = when (token) {
        HighlightToken.KEYWORD -> keyword
        HighlightToken.STRING -> string
        HighlightToken.COMMENT -> comment
        HighlightToken.NUMBER -> number
        HighlightToken.LITERAL -> literal
        HighlightToken.TAG -> tag
        HighlightToken.ATTRIBUTE -> attribute
        HighlightToken.ANNOTATION -> annotation
        HighlightToken.KEY -> key
    }
}

private fun buildCodeText(
    code: String,
    language: String?,
    palette: SyntaxPalette,
): AnnotatedString = buildAnnotatedString {
    append(code)
    SyntaxHighlighter.highlight(code, language).forEach { span ->
        if (span.start >= 0 && span.end <= length && span.end > span.start) {
            addStyle(
                style = SpanStyle(color = palette.colorFor(span.token)),
                start = span.start,
                end = span.end,
            )
        }
    }
}
