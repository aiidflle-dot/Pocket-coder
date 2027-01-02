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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketcoder.app.data.model.GitHubContentItem
import com.pocketcoder.app.data.model.GitHubRepo
import com.pocketcoder.app.ui.components.EmptyStatePanel
import com.pocketcoder.app.ui.components.StatusBadge
import com.pocketcoder.app.ui.theme.LocalPocketColors
import com.pocketcoder.app.ui.viewmodel.MainUiState

@Composable
fun RepoScreen(
    state: MainUiState,
    onRefreshRepos: () -> Unit,
    onOpenManualRepo: (String) -> Unit,
    onCreateRepo: (name: String, description: String, isPrivate: Boolean) -> Unit,
    onOpenSelfRepo: () -> Unit,
    onOpenActions: () -> Unit,
    onSelectRepo: (GitHubRepo) -> Unit,
    onClearRepo: () -> Unit,
    onSelectBranch: (String) -> Unit,
    onCreateBranch: (String) -> Unit,
    onNavigateDir: (String) -> Unit,
    onNavigateUp: () -> Unit,
    onOpenFile: (String) -> Unit,
    onCreateRepoFile: (String) -> Unit,
    onPinFile: (String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeRepo = state.activeRepo
    if (activeRepo == null) {
        RepoPickerView(
            state = state,
            onRefreshRepos = onRefreshRepos,
            onOpenManualRepo = onOpenManualRepo,
            onCreateRepo = onCreateRepo,
            onOpenSelfRepo = onOpenSelfRepo,
            onSelectRepo = onSelectRepo,
            onOpenSettings = onOpenSettings,
            modifier = modifier
        )
    } else {
        RepoBrowserView(
            repo = activeRepo,
            state = state,
            onBackToRepos = onClearRepo,
            onOpenActions = onOpenActions,
            onSelectBranch = onSelectBranch,
            onCreateBranch = onCreateBranch,
            onNavigateDir = onNavigateDir,
            onNavigateUp = onNavigateUp,
            onRefreshDir = { onNavigateDir(state.currentDirPath) },
            onOpenFile = onOpenFile,
            onCreateRepoFile = onCreateRepoFile,
            onPinFile = onPinFile,
            modifier = modifier
        )
    }
}

@Composable
private fun RepoPickerView(
    state: MainUiState,
    onRefreshRepos: () -> Unit,
    onOpenManualRepo: (String) -> Unit,
    onCreateRepo: (name: String, description: String, isPrivate: Boolean) -> Unit,
    onOpenSelfRepo: () -> Unit,
    onSelectRepo: (GitHubRepo) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var showManualDialog by remember { mutableStateOf(false) }
    var showCreateRepoDialog by remember { mutableStateOf(false) }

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
                        Text("GitHub Repos", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = state.githubUser?.let { "Signed in as @${it.login}" }
                                ?: "Browse, create & edit repositories",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row {
                        IconButton(onClick = { showCreateRepoDialog = true }) {
                            Icon(Icons.Outlined.CreateNewFolder, contentDescription = "Create new GitHub repo")
                        }
                        IconButton(onClick = { showManualDialog = true }) {
                            Icon(Icons.Outlined.Add, contentDescription = "Open owner/repo")
                        }
                        IconButton(onClick = onRefreshRepos) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Refresh repositories")
                        }
                    }
                }

                // Quick action pills
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showCreateRepoDialog = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Outlined.CreateNewFolder, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("New App Repo", fontSize = 11.5.sp)
                    }
                    OutlinedButton(
                        onClick = onOpenSelfRepo,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Outlined.RocketLaunch, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Improve PocketCoder", fontSize = 11.5.sp)
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
                    placeholder = { Text("Search repos...") },
                    leadingIcon = { Icon(Icons.Outlined.Search, null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        val filteredRepos = remember(state.repos, searchQuery) {
            if (searchQuery.isBlank()) state.repos
            else state.repos.filter {
                it.fullName.contains(searchQuery, ignoreCase = true) ||
                    (it.description?.contains(searchQuery, ignoreCase = true) == true)
            }
        }

        when {
            state.isLoadingRepos -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            filteredRepos.isEmpty() -> {
                EmptyStatePanel(
                    icon = Icons.Outlined.FolderOpen,
                    title = if (state.settings.githubToken.isBlank()) "Connect GitHub" else "No repositories found",
                    subtitle = state.repoError
                        ?: "Use 1-Tap Token Setup in Settings to link GitHub, create new app repos, or open a public owner/repo.",
                    action = {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = onOpenSettings) { Text("Settings") }
                            OutlinedButton(onClick = { showManualDialog = true }) { Text("owner/repo") }
                        }
                    }
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredRepos, key = { it.id }) { repo ->
                        RepoCard(repo = repo, onClick = { onSelectRepo(repo) })
                    }
                }
            }
        }
    }

    if (showManualDialog) {
        var repoInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showManualDialog = false },
            title = { Text("Open repository") },
            text = {
                OutlinedTextField(
                    value = repoInput,
                    onValueChange = { repoInput = it },
                    placeholder = { Text("owner/repo-name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showManualDialog = false
                        onOpenManualRepo(repoInput)
                    },
                    enabled = repoInput.contains('/')
                ) { Text("Open") }
            },
            dismissButton = {
                TextButton(onClick = { showManualDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showCreateRepoDialog) {
        var repoName by remember { mutableStateOf("") }
        var repoDesc by remember { mutableStateOf("") }
        var isPrivate by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showCreateRepoDialog = false },
            title = { Text("Create New GitHub Repo") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = repoName,
                        onValueChange = { repoName = it },
                        label = { Text("Repository name") },
                        placeholder = { Text("my-android-app") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = repoDesc,
                        onValueChange = { repoDesc = it },
                        label = { Text("Description (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { isPrivate = !isPrivate }
                    ) {
                        Checkbox(checked = isPrivate, onCheckedChange = { isPrivate = it })
                        Spacer(Modifier.width(4.dp))
                        Text("Private repository", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCreateRepoDialog = false
                        onCreateRepo(repoName, repoDesc, isPrivate)
                    },
                    enabled = repoName.isNotBlank()
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateRepoDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun RepoCard(repo: GitHubRepo, onClick: () -> Unit) {
    val pocketColors = LocalPocketColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(13.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (repo.isPrivate) Icons.Outlined.Lock else Icons.Outlined.Public,
                        contentDescription = null,
                        tint = if (repo.isPrivate) pocketColors.accentAmber else pocketColors.accentBlue,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = repo.fullName,
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StatusBadge(
                    text = repo.defaultBranch,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = pocketColors.subtleText
                )
            }
            if (!repo.description.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = repo.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!repo.language.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = repo.language,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun RepoBrowserView(
    repo: GitHubRepo,
    state: MainUiState,
    onBackToRepos: () -> Unit,
    onOpenActions: () -> Unit,
    onSelectBranch: (String) -> Unit,
    onCreateBranch: (String) -> Unit,
    onNavigateDir: (String) -> Unit,
    onNavigateUp: () -> Unit,
    onRefreshDir: () -> Unit,
    onOpenFile: (String) -> Unit,
    onCreateRepoFile: (String) -> Unit,
    onPinFile: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val pocketColors = LocalPocketColors.current
    var showBranchMenu by remember { mutableStateOf(false) }
    var showNewBranchDialog by remember { mutableStateOf(false) }
    var showNewFileDialog by remember { mutableStateOf(false) }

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
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBackToRepos) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "All repos")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = repo.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = repo.owner,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box {
                        OutlinedButton(
                            onClick = { showBranchMenu = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Outlined.Code, null, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = state.activeBranch,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        DropdownMenu(
                            expanded = showBranchMenu,
                            onDismissRequest = { showBranchMenu = false }
                        ) {
                            state.branches.forEach { branch ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = branch.name,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = if (branch.name == state.activeBranch) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        showBranchMenu = false
                                        onSelectBranch(branch.name)
                                    }
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("+ Create new branch...") },
                                onClick = {
                                    showBranchMenu = false
                                    showNewBranchDialog = true
                                }
                            )
                        }
                    }
                    IconButton(onClick = onOpenActions) {
                        Icon(
                            Icons.Outlined.Build,
                            contentDescription = "GitHub Actions CI & APKs",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = { showNewFileDialog = true }) {
                        Icon(Icons.Outlined.Add, contentDescription = "New repo file")
                    }
                    IconButton(onClick = onRefreshDir) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh directory")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = repo.name,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = pocketColors.accentBlue,
                        modifier = Modifier.clickable { onNavigateDir("") }
                    )
                    if (state.currentDirPath.isNotEmpty()) {
                        val segments = state.currentDirPath.split('/')
                        segments.forEachIndexed { idx, seg ->
                            Text(" / ", color = pocketColors.subtleText, fontSize = 12.sp)
                            val pathSoFar = segments.take(idx + 1).joinToString("/")
                            Text(
                                text = seg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = if (idx == segments.lastIndex) MaterialTheme.colorScheme.onSurface else pocketColors.accentBlue,
                                modifier = Modifier.clickable { onNavigateDir(pathSoFar) }
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        if (state.isLoadingDir || state.isLoadingFile) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (state.repoError != null) {
            EmptyStatePanel(
                icon = Icons.Outlined.FolderOpen,
                title = "Could not load folder",
                subtitle = state.repoError,
                action = { Button(onClick = onRefreshDir) { Text("Retry") } }
            )
        } else if (state.directoryItems.isEmpty()) {
            EmptyStatePanel(
                icon = Icons.Outlined.FolderOpen,
                title = "Empty directory",
                subtitle = "Tap + above to create a new file in this repository, or ask Chat to scaffold a whole app.",
                action = { Button(onClick = { showNewFileDialog = true }) { Text("Create File") } }
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                if (state.currentDirPath.isNotEmpty()) {
                    item(key = "..") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onNavigateUp)
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.Folder, null, tint = pocketColors.subtleText, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Text("..", fontFamily = FontFamily.Monospace, color = pocketColors.subtleText)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
                items(state.directoryItems, key = { it.path }) { item ->
                    val pinned = state.pinnedFiles.any { it.path == item.path }
                    ContentRow(
                        item = item,
                        isPinned = pinned,
                        onClick = {
                            if (item.isDirectory) onNavigateDir(item.path)
                            else onOpenFile(item.path)
                        },
                        onPin = { onPinFile(item.path) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }

    if (showNewBranchDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewBranchDialog = false },
            title = { Text("New branch from ${state.activeBranch}") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("feat/my-change") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNewBranchDialog = false
                        onCreateBranch(name)
                    },
                    enabled = name.isNotBlank()
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewBranchDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showNewFileDialog) {
        val prefix = if (state.currentDirPath.isBlank()) "" else "${state.currentDirPath}/"
        var pathInput by remember { mutableStateOf(prefix) }
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = { Text("New file in ${repo.name}") },
            text = {
                OutlinedTextField(
                    value = pathInput,
                    onValueChange = { pathInput = it },
                    placeholder = { Text("src/Main.kt") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNewFileDialog = false
                        onCreateRepoFile(pathInput)
                    },
                    enabled = pathInput.isNotBlank() && !pathInput.endsWith('/')
                ) { Text("Open Editor") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ContentRow(
    item: GitHubContentItem,
    isPinned: Boolean,
    onClick: () -> Unit,
    onPin: () -> Unit
) {
    val pocketColors = LocalPocketColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 6.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (item.isDirectory) Icons.Outlined.Folder else Icons.Outlined.Description,
            contentDescription = null,
            tint = if (item.isDirectory) pocketColors.accentAmber else pocketColors.accentBlue,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!item.isDirectory) {
                Text(
                    text = formatBytes(item.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = pocketColors.subtleText
                )
            }
        }
        if (!item.isDirectory) {
            IconButton(onClick = onPin, enabled = !isPinned) {
                Icon(
                    imageVector = if (isPinned) Icons.Outlined.CheckCircle else Icons.Outlined.AddCircleOutline,
                    contentDescription = "Pin to Chat context",
                    tint = if (isPinned) pocketColors.accentGreen else pocketColors.subtleText,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
}
