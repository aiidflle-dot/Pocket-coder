package com.pocketcoder.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.WrapText
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pocketcoder.app.data.model.ChangeAction
import com.pocketcoder.app.data.model.DiffLine
import com.pocketcoder.app.data.model.DiffLineType
import com.pocketcoder.app.data.model.PendingCommitBundle
import com.pocketcoder.app.domain.DiffEngine
import com.pocketcoder.app.ui.components.StatusBadge
import com.pocketcoder.app.ui.theme.LocalPocketColors

@Composable
fun DiffReviewDialog(
    bundle: PendingCommitBundle,
    defaultBranchName: String?,
    isCommitting: Boolean,
    onDismiss: () -> Unit,
    onCommit: (commitMessage: String, newBranchName: String?, openPullRequest: Boolean) -> Unit
) {
    val pocketColors = LocalPocketColors.current
    var selectedFileIdx by remember(bundle) { mutableIntStateOf(0) }
    var wrapLines by remember { mutableStateOf(true) }
    var showFullFile by remember { mutableStateOf(false) }
    var commitMessage by remember(bundle) { mutableStateOf(bundle.defaultCommitMessage) }
    var createBranch by remember { mutableStateOf(false) }
    var openPullRequest by remember { mutableStateOf(false) }
    var branchName by remember(bundle) {
        mutableStateOf("pocketcoder/${System.currentTimeMillis() % 10000}")
    }

    val safeIdx = selectedFileIdx.coerceIn(0, (bundle.changes.size - 1).coerceAtLeast(0))
    val activeChange = bundle.changes[safeIdx]
    val diffResult = remember(activeChange, showFullFile) {
        if (activeChange.action == ChangeAction.DELETE) {
            DiffEngine.compute(activeChange.originalContent ?: "", "", fullFile = true)
        } else {
            DiffEngine.compute(
                oldText = activeChange.originalContent,
                newText = activeChange.newContent,
                fullFile = showFullFile
            )
        }
    }

    val isDefaultBranch = defaultBranchName != null && bundle.branch == defaultBranchName && !createBranch

    Dialog(
        onDismissRequest = { if (!isCommitting) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 2.dp) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onDismiss, enabled = !isCommitting) {
                                Icon(Icons.Outlined.Close, contentDescription = "Close diff")
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Diff Preview", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${bundle.owner}/${bundle.repo}@${bundle.branch}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = pocketColors.accentBlue,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { wrapLines = !wrapLines }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.WrapText,
                                    contentDescription = "Toggle wrap",
                                    tint = if (wrapLines) MaterialTheme.colorScheme.primary else pocketColors.subtleText
                                )
                            }
                        }

                        if (bundle.changes.size > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                bundle.changes.forEachIndexed { idx, change ->
                                    FilterChip(
                                        selected = idx == safeIdx,
                                        onClick = { selectedFileIdx = idx },
                                        label = {
                                            Text(
                                                text = change.fileName,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 11.sp
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                StatusBadge(
                                    text = when {
                                        activeChange.action == ChangeAction.DELETE -> "DELETE"
                                        activeChange.isNewFile -> "NEW"
                                        else -> "EDIT"
                                    },
                                    containerColor = when {
                                        activeChange.action == ChangeAction.DELETE -> pocketColors.diffRemovedBg
                                        activeChange.isNewFile -> pocketColors.diffHunkBg
                                        else -> MaterialTheme.colorScheme.primaryContainer
                                    },
                                    contentColor = when {
                                        activeChange.action == ChangeAction.DELETE -> pocketColors.diffRemovedText
                                        activeChange.isNewFile -> pocketColors.diffHunkText
                                        else -> MaterialTheme.colorScheme.primary
                                    }
                                )
                                Text(
                                    text = activeChange.path,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "+${diffResult.addedCount}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = pocketColors.accentGreen
                                )
                                Text(
                                    text = "-${diffResult.removedCount}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = pocketColors.diffRemovedText
                                )
                                if (!activeChange.isNewFile && activeChange.action == ChangeAction.WRITE) {
                                    Text(
                                        text = if (showFullFile) "Hunks" else "Full",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = pocketColors.accentBlue,
                                        modifier = Modifier
                                            .clickable { showFullFile = !showFullFile }
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        if (diffResult.isTruncated) {
                            Surface(
                                color = pocketColors.accentAmber.copy(alpha = 0.16f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Large file diff preview truncated for performance. The full file will still be committed.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = pocketColors.accentAmber,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                                )
                            }
                        }
                        if (activeChange.action == ChangeAction.DELETE && activeChange.originalContent == null) {
                            Surface(
                                color = pocketColors.diffRemovedBg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "This file will be permanently deleted from '${bundle.branch}' (original content was not cached).",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = pocketColors.diffRemovedText,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(pocketColors.codeBackground)
                ) {
                    if (diffResult.lines.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "No line differences detected.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = pocketColors.subtleText
                            )
                        }
                    } else if (wrapLines) {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(diffResult.lines) { line ->
                                DiffLineRow(line = line, wrap = true)
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                items(diffResult.lines) { line ->
                                    DiffLineRow(line = line, wrap = false)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 2.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isDefaultBranch) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = pocketColors.accentAmber.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, pocketColors.accentAmber.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = "Direct push to default branch '${bundle.branch}'. Toggle below to commit to a new branch (+ optional PR).",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = pocketColors.accentAmber,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = commitMessage,
                            onValueChange = { commitMessage = it },
                            label = { Text("Commit message") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            textStyle = MaterialTheme.typography.bodyMedium
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { createBranch = !createBranch }
                        ) {
                            Checkbox(
                                checked = createBranch,
                                onCheckedChange = { createBranch = it },
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Create a new branch before committing",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        if (createBranch) {
                            OutlinedTextField(
                                value = branchName,
                                onValueChange = { branchName = it },
                                label = { Text("New branch name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable { openPullRequest = !openPullRequest }
                            ) {
                                Checkbox(
                                    checked = openPullRequest,
                                    onCheckedChange = { openPullRequest = it },
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Open a Pull Request into '${bundle.branch}'",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }

                        Button(
                            onClick = {
                                onCommit(
                                    commitMessage,
                                    if (createBranch) branchName else null,
                                    createBranch && openPullRequest
                                )
                            },
                            enabled = !isCommitting && commitMessage.isNotBlank() && (!createBranch || branchName.isNotBlank()),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            if (isCommitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Pushing to GitHub...")
                            } else {
                                Icon(Icons.Outlined.Upload, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (bundle.changes.size == 1) "Commit & Push"
                                    else "Commit & Push (${bundle.changes.size} files)"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiffLineRow(line: DiffLine, wrap: Boolean) {
    val pocketColors = LocalPocketColors.current
    val (bg, textColor, barColor, prefix) = when (line.type) {
        DiffLineType.ADDED -> Quad(pocketColors.diffAddedBg, pocketColors.diffAddedText, pocketColors.diffAddedBar, "+")
        DiffLineType.REMOVED -> Quad(pocketColors.diffRemovedBg, pocketColors.diffRemovedText, pocketColors.diffRemovedBar, "-")
        DiffLineType.HUNK_HEADER -> Quad(pocketColors.diffHunkBg, pocketColors.diffHunkText, pocketColors.accentBlue, " ")
        DiffLineType.CONTEXT -> Quad(Color.Transparent, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f), Color.Transparent, " ")
    }

    Row(
        modifier = Modifier
            .then(if (wrap) Modifier.fillMaxWidth() else Modifier)
            .height(IntrinsicSize.Min)
            .background(bg)
            .padding(vertical = if (line.type == DiffLineType.HUNK_HEADER) 4.dp else 1.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(barColor)
        )
        if (line.type != DiffLineType.HUNK_HEADER) {
            val lineNum = line.newLineNumber ?: line.oldLineNumber
            Text(
                text = lineNum?.toString()?.padStart(3, ' ') ?: "   ",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.5.sp,
                color = pocketColors.subtleText.copy(alpha = 0.65f),
                modifier = Modifier.padding(start = 5.dp, end = 4.dp)
            )
            Text(
                text = prefix,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = textColor,
                modifier = Modifier.padding(end = 4.dp)
            )
        } else {
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = line.content.ifEmpty { " " },
            fontFamily = FontFamily.Monospace,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            color = textColor,
            softWrap = wrap,
            modifier = if (wrap) {
                Modifier.weight(1f).padding(end = 10.dp)
            } else {
                Modifier.padding(end = 16.dp)
            }
        )
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
