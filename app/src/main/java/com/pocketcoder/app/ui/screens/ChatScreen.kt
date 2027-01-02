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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Difference
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketcoder.app.data.model.ChangeAction
import com.pocketcoder.app.data.model.ChatMessage
import com.pocketcoder.app.data.model.MessageRole
import com.pocketcoder.app.data.model.ProposedChange
import com.pocketcoder.app.domain.DiffEngine
import com.pocketcoder.app.ui.components.CompactKeyDot
import com.pocketcoder.app.ui.components.EmptyStatePanel
import com.pocketcoder.app.ui.components.MarkdownText
import com.pocketcoder.app.ui.components.StatusBadge
import com.pocketcoder.app.ui.theme.LocalPocketColors
import com.pocketcoder.app.ui.viewmodel.MainUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    state: MainUiState,
    onSendPrompt: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRepo: () -> Unit,
    onOpenSelfRepo: () -> Unit,
    onOpenActions: () -> Unit,
    onPinFile: (String) -> Unit,
    onUnpinFile: (String) -> Unit,
    onReviewChanges: (List<ProposedChange>, String?, String) -> Unit,
    onOpenChangeInEditor: (ProposedChange) -> Unit,
    onLoadReadRequests: (List<String>) -> Unit,
    onClearChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    var showFilePicker by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val pocketColors = LocalPocketColors.current

    LaunchedEffect(state.messages.size, state.isSendingChat) {
        val target = state.messages.size + if (state.isSendingChat) 1 else 0
        if (target > 0) {
            listState.animateScrollToItem(target - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 1.dp) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "PocketCoder v2",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CompactKeyDot(
                                label = "${state.settings.provider.shortName} · ${state.settings.configuredProviderCount} ready",
                                isReady = state.settings.configuredProviderCount > 0
                            )
                            CompactKeyDot(
                                label = state.activeRepo?.name ?: "No repo",
                                isReady = state.activeRepo != null
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.activeRepo != null) {
                            IconButton(onClick = onOpenActions) {
                                Icon(
                                    imageVector = Icons.Outlined.Build,
                                    contentDescription = "CI Builds & APKs",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        if (state.messages.isNotEmpty()) {
                            IconButton(onClick = onClearChat) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Clear chat",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = "Settings",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Active repo, self-improve, & pinned context chip bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssistChip(
                        onClick = onOpenRepo,
                        label = {
                            Text(
                                text = state.activeRepo?.let { "${it.name}@${state.activeBranch}" }
                                    ?: "Select repo",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Outlined.FolderOpen, null, modifier = Modifier.size(15.dp))
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    )

                    if (state.activeRepo == null) {
                        AssistChip(
                            onClick = onOpenSelfRepo,
                            label = { Text("Self-Improve", fontSize = 11.sp) },
                            leadingIcon = {
                                Icon(Icons.Outlined.RocketLaunch, null, modifier = Modifier.size(14.dp))
                            },
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                        )
                    } else {
                        AssistChip(
                            onClick = { showFilePicker = true },
                            label = { Text("+ File", fontSize = 11.sp) },
                            leadingIcon = {
                                Icon(Icons.Outlined.Add, null, modifier = Modifier.size(14.dp))
                            },
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                        )
                    }

                    state.pinnedFiles.forEach { file ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, pocketColors.accentBlue.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = pocketColors.accentBlue,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = file.fileName,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1
                                )
                                Spacer(Modifier.width(2.dp))
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Remove ${file.fileName}",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { onUnpinFile(file.path) }
                                        .padding(1.dp)
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        if (state.messages.isEmpty() && !state.isSendingChat) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.Center
            ) {
                EmptyStatePanel(
                    icon = Icons.Outlined.AutoAwesome,
                    title = "Build Apps & Improve PocketCoder",
                    subtitle = if (state.settings.configuredProviderCount == 0) {
                        "Add free keys for Gemini, Groq, or OpenRouter (or a local Ollama URL) in Settings, and link GitHub in 1 tap."
                    } else {
                        "Scaffold full apps with CI APK builds, auto-fallback across providers, or open PocketCoder's own repo to upgrade itself."
                    },
                    action = if (state.settings.configuredProviderCount == 0) {
                        {
                            Button(onClick = onOpenSettings) {
                                Icon(Icons.Outlined.Settings, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Configure AI & GitHub")
                            }
                        }
                    } else null
                )

                val quickPrompts = listOf(
                    "Scaffold a new Android Kotlin Compose app with .github/workflows/build.yml",
                    "Inspect this repo and propose a useful feature improvement",
                    "Review my pinned file for bugs and simplify it"
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 8.dp)
                ) {
                    quickPrompts.forEach { sample ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { inputText = sample },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Code,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = sample,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(state.messages, key = { it.id }) { msg ->
                    ChatMessageBubble(
                        message = msg,
                        onReviewChanges = { changes, commitMsg ->
                            onReviewChanges(changes, commitMsg, msg.id)
                        },
                        onOpenChangeInEditor = onOpenChangeInEditor,
                        onLoadReadRequests = onLoadReadRequests
                    )
                }
                if (state.isSendingChat) {
                    item(key = "thinking") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Thinking with ${state.settings.provider.shortName} · ${state.settings.activeModel.substringAfterLast('/')}...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    modifier = Modifier.weight(1f),
                    placeholder = {
                        Text(
                            text = if (state.activeRepo != null) "Build or edit ${state.activeRepo.name}..."
                            else "Ask a coding question...",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    maxLines = 4,
                    shape = RoundedCornerShape(20.dp),
                    textStyle = MaterialTheme.typography.bodyMedium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    )
                )
                FilledIconButton(
                    onClick = {
                        val trimmed = inputText.trim()
                        if (trimmed.isNotEmpty()) {
                            onSendPrompt(trimmed)
                            inputText = ""
                        }
                    },
                    enabled = inputText.isNotBlank() && !state.isSendingChat,
                    modifier = Modifier.size(46.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    if (showFilePicker) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var search by remember { mutableStateOf("") }
        ModalBottomSheet(
            onDismissRequest = { showFilePicker = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text("Attach repo file to Chat", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Filter file path...") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.height(10.dp))
                val filtered = remember(state.repoTree, search) {
                    if (search.isBlank()) state.repoTree
                    else state.repoTree.filter { it.path.contains(search, ignoreCase = true) }
                }
                if (state.isLoadingTree) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) { CircularProgressIndicator(modifier = Modifier.size(24.dp)) }
                } else if (filtered.isEmpty()) {
                    Text(
                        text = "No matching files found in tree.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                    ) {
                        items(filtered, key = { it.path }) { entry ->
                            val alreadyPinned = state.pinnedFiles.any { it.path == entry.path }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !alreadyPinned) {
                                        onPinFile(entry.path)
                                        showFilePicker = false
                                    }
                                    .padding(vertical = 11.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (alreadyPinned) Icons.Outlined.CheckCircle else Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = if (alreadyPinned) pocketColors.accentGreen else pocketColors.accentBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = entry.path,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessage,
    onReviewChanges: (List<ProposedChange>, String?) -> Unit,
    onOpenChangeInEditor: (ProposedChange) -> Unit,
    onLoadReadRequests: (List<String>) -> Unit
) {
    val isUser = message.role == MessageRole.USER
    val pocketColors = LocalPocketColors.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        if (isUser) {
            Surface(
                modifier = Modifier.widthIn(max = 310.dp),
                shape = RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
            ) {
                Column(modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp)) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    if (message.attachedPaths.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Context: ${message.attachedPaths.joinToString(", ") { it.substringAfterLast('/') }}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
                        )
                    }
                }
            }
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(0.96f),
                shape = RoundedCornerShape(4.dp, 16.dp, 16.dp, 16.dp),
                color = if (message.isError) pocketColors.diffRemovedBg else MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    1.dp,
                    if (message.isError) pocketColors.diffRemovedBar.copy(alpha = 0.5f)
                    else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!message.modelUsed.isNullOrBlank()) {
                        Text(
                            text = message.modelUsed,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = if (message.modelUsed.contains("fallback")) pocketColors.accentAmber else pocketColors.subtleText
                        )
                    }

                    MarkdownText(
                        text = message.text,
                        textColor = if (message.isError) pocketColors.diffRemovedText else MaterialTheme.colorScheme.onSurface
                    )

                    if (message.readRequests.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, pocketColors.accentBlue.copy(alpha = 0.4f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Requested files from repo",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = pocketColors.accentBlue
                                )
                                Text(
                                    text = message.readRequests.joinToString("\n"),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                OutlinedButton(
                                    onClick = { onLoadReadRequests(message.readRequests) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text("Load & Send Back", fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    if (message.proposedChanges.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            message.proposedChanges.forEach { change ->
                                ProposedChangeCard(
                                    change = change,
                                    onViewDiff = {
                                        onReviewChanges(listOf(change), message.suggestedCommitMessage)
                                    },
                                    onEdit = { onOpenChangeInEditor(change) }
                                )
                            }
                            val uncommitted = message.proposedChanges.filterNot { it.committed }
                            if (uncommitted.size > 1) {
                                Button(
                                    onClick = {
                                        onReviewChanges(uncommitted, message.suggestedCommitMessage)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary
                                    )
                                ) {
                                    Icon(Icons.Outlined.Upload, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Review & Commit All (${uncommitted.size} files)")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProposedChangeCard(
    change: ProposedChange,
    onViewDiff: () -> Unit,
    onEdit: () -> Unit
) {
    val pocketColors = LocalPocketColors.current
    val diffStats = remember(change.originalContent, change.newContent, change.action) {
        if (change.action == ChangeAction.DELETE) {
            val removed = DiffEngine.splitLines(change.originalContent.orEmpty()).size
            0 to removed
        } else {
            val diff = DiffEngine.compute(change.originalContent, change.newContent, fullFile = false)
            diff.addedCount to diff.removedCount
        }
    }

    val (badgeText, badgeBg, badgeFg) = when {
        change.committed -> Triple("PUSHED", pocketColors.diffAddedBg, pocketColors.accentGreen)
        change.action == ChangeAction.DELETE -> Triple("DELETE", pocketColors.diffRemovedBg, pocketColors.diffRemovedText)
        change.isNewFile -> Triple("NEW", pocketColors.diffHunkBg, pocketColors.diffHunkText)
        else -> Triple("MODIFIED", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = pocketColors.codeBackground,
        border = BorderStroke(1.dp, pocketColors.codeBorder)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = change.path,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(8.dp))
                StatusBadge(text = badgeText, containerColor = badgeBg, contentColor = badgeFg)
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "+${diffStats.first}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        color = pocketColors.accentGreen
                    )
                    Text(
                        text = "-${diffStats.second}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        color = pocketColors.diffRemovedText
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (change.action == ChangeAction.WRITE) {
                        TextButton(
                            onClick = onEdit,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Icon(Icons.Outlined.Edit, null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Edit", fontSize = 12.sp)
                        }
                    }
                    Button(
                        onClick = onViewDiff,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(Icons.Outlined.Difference, null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (change.committed) "Diff" else "Review Diff", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
