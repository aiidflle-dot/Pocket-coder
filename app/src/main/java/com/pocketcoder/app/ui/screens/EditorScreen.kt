package com.pocketcoder.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.automirrored.outlined.WrapText
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Difference
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketcoder.app.data.model.EditorSource
import com.pocketcoder.app.domain.CodeHighlighter
import com.pocketcoder.app.ui.components.EmptyStatePanel
import com.pocketcoder.app.ui.components.StatusBadge
import com.pocketcoder.app.ui.theme.LocalPocketColors
import com.pocketcoder.app.ui.viewmodel.MainUiState

private val QUICK_SYMBOLS = listOf(
    "⇥" to "    ",
    "{" to "{",
    "}" to "}",
    "(" to "(",
    ")" to ")",
    "[" to "[",
    "]" to "]",
    "=" to "=",
    ";" to ";",
    ":" to ":",
    "\"" to "\"",
    "'" to "'",
    "<" to "<",
    ">" to ">",
    "/" to "/",
    "_" to "_",
    "->" to " -> ",
    "$" to "$"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    state: MainUiState,
    onContentChange: (String) -> Unit,
    onSaveLocal: () -> Unit,
    onReviewRepoDiff: () -> Unit,
    onOpenLocalFile: (String) -> Unit,
    onCreateLocalFile: (String) -> Unit,
    onDeleteLocalFile: (String) -> Unit,
    onImportFromPhone: () -> Unit,
    onExportDownloads: () -> Unit,
    onExportSaveAs: () -> Unit,
    onShareFile: () -> Unit,
    onAttachToChat: () -> Unit,
    onToggleWrap: () -> Unit,
    onToggleLineNumbers: () -> Unit,
    onAdjustFontSize: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val doc = state.activeDocument
    val pocketColors = LocalPocketColors.current
    var showLocalDrawer by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showNewFileDialog by remember { mutableStateOf(false) }

    var fieldValue by remember(doc?.id) {
        mutableStateOf(TextFieldValue(doc?.content.orEmpty()))
    }
    val undoStack = remember(doc?.id) { mutableStateListOf<String>() }
    val redoStack = remember(doc?.id) { mutableStateListOf<String>() }

    fun pushEdit(newValue: TextFieldValue) {
        if (newValue.text != fieldValue.text) {
            if (undoStack.size >= 30) undoStack.removeAt(0)
            undoStack.add(fieldValue.text)
            redoStack.clear()
            fieldValue = newValue
            onContentChange(newValue.text)
        } else {
            fieldValue = newValue
        }
    }

    LaunchedEffect(doc?.id, doc?.originalContent) {
        if (doc != null && doc.content != fieldValue.text) {
            val safeCursor = fieldValue.selection.start.coerceIn(0, doc.content.length)
            fieldValue = TextFieldValue(text = doc.content, selection = TextRange(safeCursor))
        }
    }

    val ext = doc?.title?.substringAfterLast('.', "txt").orEmpty()
    val syntaxColors = pocketColors.syntax
    val visualTransformation = remember(ext, syntaxColors) {
        VisualTransformation { annotated ->
            val highlighted = CodeHighlighter.highlight(annotated.text, ext, syntaxColors)
            TransformedText(highlighted, OffsetMapping.Identity)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Compact Editor Toolbar
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 1.dp) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { showLocalDrawer = true }) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = "Open local files")
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { showLocalDrawer = true }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = doc?.title ?: "Files & Editor",
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (doc?.isDirty == true) {
                                Spacer(Modifier.width(6.dp))
                                Text("●", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp)
                            }
                        }
                        if (doc != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                StatusBadge(
                                    text = if (doc.source == EditorSource.GITHUB) "GITHUB" else "LOCAL",
                                    containerColor = if (doc.source == EditorSource.GITHUB) pocketColors.diffHunkBg else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = if (doc.source == EditorSource.GITHUB) pocketColors.diffHunkText else pocketColors.subtleText
                                )
                                Text(
                                    text = doc.branch?.let { "$it · ${doc.path}" } ?: doc.path,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = pocketColors.subtleText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (doc != null) {
                        IconButton(
                            onClick = {
                                if (undoStack.isNotEmpty()) {
                                    val prev = undoStack.removeAt(undoStack.lastIndex)
                                    redoStack.add(fieldValue.text)
                                    val cursor = fieldValue.selection.start.coerceIn(0, prev.length)
                                    fieldValue = TextFieldValue(prev, TextRange(cursor))
                                    onContentChange(prev)
                                }
                            },
                            enabled = undoStack.isNotEmpty(),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.Undo,
                                contentDescription = "Undo",
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                if (redoStack.isNotEmpty()) {
                                    val next = redoStack.removeAt(redoStack.lastIndex)
                                    undoStack.add(fieldValue.text)
                                    val cursor = fieldValue.selection.start.coerceIn(0, next.length)
                                    fieldValue = TextFieldValue(next, TextRange(cursor))
                                    onContentChange(next)
                                }
                            },
                            enabled = redoStack.isNotEmpty(),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.Redo,
                                contentDescription = "Redo",
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        if (doc.source == EditorSource.GITHUB) {
                            IconButton(onClick = onReviewRepoDiff) {
                                Icon(
                                    imageVector = Icons.Outlined.Difference,
                                    contentDescription = "Review diff and commit",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        } else {
                            IconButton(onClick = onSaveLocal) {
                                Icon(
                                    imageVector = Icons.Outlined.Save,
                                    contentDescription = "Save local file",
                                    tint = if (doc.isDirty) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Box {
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = "More actions")
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("New Local File") },
                                leadingIcon = { Icon(Icons.Outlined.Add, null) },
                                onClick = {
                                    showMoreMenu = false
                                    showNewFileDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Import from Phone") },
                                leadingIcon = { Icon(Icons.Outlined.UploadFile, null) },
                                onClick = {
                                    showMoreMenu = false
                                    onImportFromPhone()
                                }
                            )
                            if (doc != null) {
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Export to Downloads") },
                                    leadingIcon = { Icon(Icons.Outlined.Download, null) },
                                    onClick = {
                                        showMoreMenu = false
                                        onExportDownloads()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Save As (Choose Folder)") },
                                    leadingIcon = { Icon(Icons.Outlined.Save, null) },
                                    onClick = {
                                        showMoreMenu = false
                                        onExportSaveAs()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Share File") },
                                    leadingIcon = { Icon(Icons.Outlined.Share, null) },
                                    onClick = {
                                        showMoreMenu = false
                                        onShareFile()
                                    }
                                )
                                if (doc.source == EditorSource.GITHUB) {
                                    DropdownMenuItem(
                                        text = { Text("Save Copy Locally") },
                                        leadingIcon = { Icon(Icons.Outlined.Save, null) },
                                        onClick = {
                                            showMoreMenu = false
                                            onSaveLocal()
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Attach to AI Chat") },
                                    leadingIcon = { Icon(Icons.Outlined.AutoAwesome, null) },
                                    onClick = {
                                        showMoreMenu = false
                                        onAttachToChat()
                                    }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = {
                                        Text(if (state.settings.wordWrapCode) "Disable Word Wrap" else "Enable Word Wrap")
                                    },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.WrapText, null) },
                                    onClick = {
                                        showMoreMenu = false
                                        onToggleWrap()
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(if (state.settings.showLineNumbers) "Hide Line Numbers" else "Show Line Numbers")
                                    },
                                    onClick = {
                                        showMoreMenu = false
                                        onToggleLineNumbers()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Font Size + (${state.settings.editorFontSizeSp.toInt()}sp)") },
                                    onClick = { onAdjustFontSize(1f) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Font Size -") },
                                    onClick = { onAdjustFontSize(-1f) }
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        if (doc == null) {
            EmptyStatePanel(
                icon = Icons.Outlined.Description,
                title = "No file open",
                subtitle = "Create a local scratchpad file, import from your phone storage, or open any file from your GitHub repository.",
                action = {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { showNewFileDialog = true }) { Text("New File") }
                        TextButton(onClick = { showLocalDrawer = true }) { Text("Browse Local") }
                    }
                }
            )
        } else {
            val fontSize = state.settings.editorFontSizeSp.sp
            val lineHeight = (state.settings.editorFontSizeSp * 1.45f).sp
            val verticalScroll = rememberScrollState()
            val horizontalScroll = rememberScrollState()
            val lineCount = remember(fieldValue.text) {
                fieldValue.text.count { it == '\n' } + 1
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(pocketColors.codeBackground)
                    .verticalScroll(verticalScroll)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp)
                ) {
                    if (state.settings.showLineNumbers && !state.settings.wordWrapCode) {
                        val gutterText = remember(lineCount) {
                            (1..lineCount).joinToString("\n")
                        }
                        Text(
                            text = gutterText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            color = pocketColors.subtleText.copy(alpha = 0.6f),
                            modifier = Modifier
                                .padding(start = 8.dp, end = 8.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .then(
                                if (state.settings.wordWrapCode) Modifier
                                else Modifier.horizontalScroll(horizontalScroll)
                            )
                            .padding(end = 14.dp)
                    ) {
                        BasicTextField(
                            value = fieldValue,
                            onValueChange = { updated -> pushEdit(updated) },
                            modifier = Modifier.fillMaxWidth(),
                            textStyle = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = fontSize,
                                lineHeight = lineHeight,
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            visualTransformation = visualTransformation
                        )
                    }
                }
            }

            // Mobile-friendly code symbol helper bar right above soft keyboard
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    QUICK_SYMBOLS.forEach { (label, insertion) ->
                        Surface(
                            modifier = Modifier.clickable {
                                val text = fieldValue.text
                                val start = fieldValue.selection.start.coerceIn(0, text.length)
                                val end = fieldValue.selection.end.coerceIn(0, text.length)
                                val replaced = text.replaceRange(start, end, insertion)
                                val nextCursor = start + insertion.length
                                pushEdit(TextFieldValue(replaced, TextRange(nextCursor)))
                            },
                            shape = RoundedCornerShape(7.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = label,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLocalDrawer) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showLocalDrawer = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Local Files", style = MaterialTheme.typography.titleMedium)
                    Row {
                        TextButton(onClick = {
                            showLocalDrawer = false
                            onImportFromPhone()
                        }) { Text("Import") }
                        Button(
                            onClick = {
                                showLocalDrawer = false
                                showNewFileDialog = true
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.height(34.dp)
                        ) { Text("+ New") }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (state.localFiles.isEmpty()) {
                    Text(
                        text = "No local files yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    LazyColumn(modifier = Modifier.height(300.dp)) {
                        items(state.localFiles, key = { it.relativePath }) { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onOpenLocalFile(entry.relativePath)
                                        showLocalDrawer = false
                                    }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.Description,
                                    null,
                                    tint = pocketColors.accentBlue,
                                    modifier = Modifier.size(19.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.name,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${entry.sizeBytes} B",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = pocketColors.subtleText
                                    )
                                }
                                IconButton(onClick = { onDeleteLocalFile(entry.relativePath) }) {
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        contentDescription = "Delete ${entry.name}",
                                        tint = pocketColors.subtleText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }

    if (showNewFileDialog) {
        var fileName by remember { mutableStateOf("snippet.kt") }
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = { Text("New Local File") },
            text = {
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text("Filename") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNewFileDialog = false
                        onCreateLocalFile(fileName)
                    },
                    enabled = fileName.isNotBlank()
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) { Text("Cancel") }
            }
        )
    }
}
