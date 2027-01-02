package com.pocketcoder.app.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pocketcoder.app.ui.screens.ActionsSheet
import com.pocketcoder.app.ui.screens.ChatScreen
import com.pocketcoder.app.ui.screens.DiffReviewDialog
import com.pocketcoder.app.ui.screens.EditorScreen
import com.pocketcoder.app.ui.screens.RepoScreen
import com.pocketcoder.app.ui.screens.SettingsScreen
import com.pocketcoder.app.ui.theme.LocalPocketColors
import com.pocketcoder.app.ui.viewmodel.AppTab
import com.pocketcoder.app.ui.viewmodel.MainViewModel
import com.pocketcoder.app.ui.viewmodel.UiEvent

@Composable
fun PocketCoderRoot(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val pocketColors = LocalPocketColors.current

    var pendingSafContent by remember { mutableStateOf<String?>(null) }

    val safCreateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val content = pendingSafContent
        pendingSafContent = null
        if (uri != null && content != null) {
            viewModel.exportContentToUri(uri, content)
        }
    }

    val safOpenLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importLocalFileFromUri(uri)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.Toast -> {
                    snackbarHostState.showSnackbar(
                        message = event.message,
                        duration = if (event.isError) SnackbarDuration.Long else SnackbarDuration.Short
                    )
                }
                is UiEvent.RequestSafSave -> {
                    pendingSafContent = event.content
                    safCreateLauncher.launch(event.suggestedName)
                }
                is UiEvent.ShareFile -> {
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        event.file
                    )
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = event.mimeType
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(sendIntent, "Share ${event.file.name}"))
                }
                is UiEvent.OpenUrl -> {
                    runCatching {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(event.url))
                        context.startActivity(intent)
                    }
                }
            }
        }
    }

    val isKeyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        bottomBar = {
            if (!isKeyboardOpen) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 2.dp
                ) {
                    AppTab.entries.forEach { tab ->
                        val selected = state.activeTab == tab
                        val icon = when (tab) {
                            AppTab.CHAT -> if (selected) Icons.Filled.ChatBubble else Icons.Outlined.ChatBubbleOutline
                            AppTab.REPO -> if (selected) Icons.Filled.FolderOpen else Icons.Outlined.FolderOpen
                            AppTab.FILES -> if (selected) Icons.Filled.Code else Icons.Outlined.Code
                            AppTab.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
                        }
                        NavigationBarItem(
                            selected = selected,
                            onClick = { viewModel.selectTab(tab) },
                            icon = { Icon(icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = pocketColors.subtleText,
                                unselectedTextColor = pocketColors.subtleText
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (state.activeTab) {
                AppTab.CHAT -> ChatScreen(
                    state = state,
                    onSendPrompt = { viewModel.sendChatMessage(it) },
                    onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                    onOpenRepo = { viewModel.selectTab(AppTab.REPO) },
                    onOpenSelfRepo = { viewModel.openSelfRepoAndFocusChat() },
                    onOpenActions = { viewModel.openActionsSheet() },
                    onPinFile = { viewModel.pinFileToContext(it) },
                    onUnpinFile = { viewModel.unpinFile(it) },
                    onReviewChanges = { changes, msg, msgId ->
                        viewModel.openDiffForChanges(changes, msg, msgId)
                    },
                    onOpenChangeInEditor = { viewModel.openProposedChangeInEditor(it) },
                    onLoadReadRequests = { viewModel.fetchAndSendReadRequests(it) },
                    onClearChat = { viewModel.clearChatHistory() }
                )

                AppTab.REPO -> RepoScreen(
                    state = state,
                    onRefreshRepos = { viewModel.loadRepos() },
                    onOpenManualRepo = { viewModel.openRepoByFullName(it) },
                    onCreateRepo = { name, desc, priv -> viewModel.createNewGitHubRepo(name, desc, priv) },
                    onOpenSelfRepo = { viewModel.openSelfRepoAndFocusChat() },
                    onOpenActions = { viewModel.openActionsSheet() },
                    onSelectRepo = { viewModel.selectRepo(it) },
                    onClearRepo = { viewModel.clearActiveRepo() },
                    onSelectBranch = { viewModel.selectBranch(it) },
                    onCreateBranch = { viewModel.createNewBranch(it) },
                    onNavigateDir = { viewModel.navigateDirectory(it) },
                    onNavigateUp = { viewModel.navigateUpDirectory() },
                    onOpenFile = { viewModel.openRepoFileInEditor(it) },
                    onCreateRepoFile = { viewModel.createNewRepoFile(it) },
                    onPinFile = { viewModel.pinFileToContext(it) },
                    onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) }
                )

                AppTab.FILES -> EditorScreen(
                    state = state,
                    onContentChange = { viewModel.updateActiveDocumentContent(it) },
                    onSaveLocal = { viewModel.saveActiveDocumentLocally() },
                    onReviewRepoDiff = { viewModel.openDiffForEditorDocument() },
                    onOpenLocalFile = { viewModel.openLocalFile(it) },
                    onCreateLocalFile = { viewModel.createLocalFile(it) },
                    onDeleteLocalFile = { viewModel.deleteLocalFile(it) },
                    onImportFromPhone = { safOpenLauncher.launch(arrayOf("text/*", "application/json", "*/*")) },
                    onExportDownloads = { viewModel.exportActiveToDownloads() },
                    onExportSaveAs = {
                        state.activeDocument?.let { doc ->
                            pendingSafContent = doc.content
                            safCreateLauncher.launch(doc.title)
                        }
                    },
                    onShareFile = { viewModel.shareActiveDocument() },
                    onAttachToChat = { viewModel.pinActiveEditorFileToChat() },
                    onToggleWrap = {
                        viewModel.updateSettings { it.copy(wordWrapCode = !it.wordWrapCode) }
                    },
                    onToggleLineNumbers = {
                        viewModel.updateSettings { it.copy(showLineNumbers = !it.showLineNumbers) }
                    },
                    onAdjustFontSize = { delta ->
                        viewModel.updateSettings {
                            it.copy(editorFontSizeSp = (it.editorFontSizeSp + delta).coerceIn(10f, 20f))
                        }
                    }
                )

                AppTab.SETTINGS -> SettingsScreen(
                    state = state,
                    onUpdateSettings = { viewModel.updateSettings(it) },
                    onSetProvider = { viewModel.setProvider(it) },
                    onSetThemeMode = { viewModel.setThemeMode(it) },
                    onTestAiConnection = { viewModel.testAiConnection() },
                    onRefreshModels = { viewModel.refreshProviderModels() },
                    onVerifyGitHub = { viewModel.verifyGitHubToken() },
                    onOpenUrl = { viewModel.openExternalUrl(it) },
                    onOpenSelfRepo = { viewModel.openSelfRepoAndFocusChat() },
                    onClearSecrets = { viewModel.clearSecrets() },
                    onClearChat = { viewModel.clearChatHistory() }
                )
            }
        }
    }

    if (state.showActionsSheet) {
        ActionsSheet(
            state = state,
            onDismiss = { viewModel.dismissActionsSheet() },
            onRefresh = { viewModel.loadWorkflowRuns() },
            onTriggerBuild = { viewModel.triggerCiBuild(it) },
            onRerunFailed = { viewModel.rerunCiFailedJobs(it) },
            onFixWithAi = { viewModel.sendCiFailureToAi(it) },
            onOpenUrl = { viewModel.openExternalUrl(it) }
        )
    }

    state.pendingCommitBundle?.let { bundle ->
        DiffReviewDialog(
            bundle = bundle,
            defaultBranchName = state.activeRepo?.defaultBranch,
            isCommitting = state.isCommitting,
            onDismiss = { viewModel.dismissDiffSheet() },
            onCommit = { msg, newBranch, openPr ->
                viewModel.commitPendingBundle(msg, newBranch, openPr)
            }
        )
    }
}
