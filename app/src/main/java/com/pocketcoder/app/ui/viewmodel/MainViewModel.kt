package com.pocketcoder.app.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pocketcoder.app.data.model.AiProvider
import com.pocketcoder.app.data.model.AppSettings
import com.pocketcoder.app.data.model.ChangeAction
import com.pocketcoder.app.data.model.ChatMessage
import com.pocketcoder.app.data.model.DefaultModels
import com.pocketcoder.app.data.model.EditorDocument
import com.pocketcoder.app.data.model.EditorSource
import com.pocketcoder.app.data.model.GitHubArtifact
import com.pocketcoder.app.data.model.GitHubBranch
import com.pocketcoder.app.data.model.GitHubContentItem
import com.pocketcoder.app.data.model.GitHubRepo
import com.pocketcoder.app.data.model.GitHubUser
import com.pocketcoder.app.data.model.GitHubWorkflowRun
import com.pocketcoder.app.data.model.LocalFileEntry
import com.pocketcoder.app.data.model.MessageRole
import com.pocketcoder.app.data.model.ModelOption
import com.pocketcoder.app.data.model.PendingCommitBundle
import com.pocketcoder.app.data.model.ProposedChange
import com.pocketcoder.app.data.model.RepoFile
import com.pocketcoder.app.data.model.RepoTreeEntry
import com.pocketcoder.app.data.model.ThemeMode
import com.pocketcoder.app.data.remote.AiApiClient
import com.pocketcoder.app.data.remote.GitHubApiClient
import com.pocketcoder.app.data.storage.LocalFileRepository
import com.pocketcoder.app.data.storage.SecureSettingsStore
import com.pocketcoder.app.domain.AiResponseParser
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class AppTab(val label: String) {
    CHAT("Chat"),
    REPO("Repo"),
    FILES("Files"),
    SETTINGS("Settings")
}

data class MainUiState(
    val activeTab: AppTab = AppTab.CHAT,
    val settings: AppSettings = AppSettings(),
    val geminiModels: List<ModelOption> = DefaultModels.gemini,
    val groqModels: List<ModelOption> = DefaultModels.groq,
    val openRouterModels: List<ModelOption> = DefaultModels.openRouter,
    val customModels: List<ModelOption> = DefaultModels.custom,
    val isRefreshingModels: Boolean = false,
    val isTestingAi: Boolean = false,
    val aiStatusText: String? = null,
    val aiStatusIsError: Boolean = false,

    // GitHub state
    val githubUser: GitHubUser? = null,
    val isVerifyingGitHub: Boolean = false,
    val githubStatusText: String? = null,
    val githubStatusIsError: Boolean = false,
    val repos: List<GitHubRepo> = emptyList(),
    val isLoadingRepos: Boolean = false,
    val repoError: String? = null,
    val activeRepo: GitHubRepo? = null,
    val branches: List<GitHubBranch> = emptyList(),
    val activeBranch: String = "main",
    val currentDirPath: String = "",
    val directoryItems: List<GitHubContentItem> = emptyList(),
    val isLoadingDir: Boolean = false,
    val repoTree: List<RepoTreeEntry> = emptyList(),
    val isLoadingTree: Boolean = false,

    // GitHub Actions CI state (for Self-Improve & app APK builds)
    val showActionsSheet: Boolean = false,
    val workflowRuns: List<GitHubWorkflowRun> = emptyList(),
    val runArtifacts: Map<Long, List<GitHubArtifact>> = emptyMap(),
    val isLoadingActions: Boolean = false,
    val actionsError: String? = null,
    val isFetchingCiLog: Boolean = false,

    // Chat & pinned context
    val messages: List<ChatMessage> = emptyList(),
    val isSendingChat: Boolean = false,
    val pinnedFiles: List<RepoFile> = emptyList(),
    val pendingCommitBundle: PendingCommitBundle? = null,
    val isCommitting: Boolean = false,

    // Local & Repo Editor
    val localFiles: List<LocalFileEntry> = emptyList(),
    val activeDocument: EditorDocument? = null,
    val isLoadingFile: Boolean = false
)

sealed interface UiEvent {
    data class Toast(val message: String, val isError: Boolean = false) : UiEvent
    data class ShareFile(val file: File, val mimeType: String) : UiEvent
    data class RequestSafSave(val suggestedName: String, val content: String) : UiEvent
    data class OpenUrl(val url: String) : UiEvent
}

class MainViewModel(
    private val settingsStore: SecureSettingsStore,
    private val localFiles: LocalFileRepository,
    private val aiClient: AiApiClient,
    private val gitHubClient: GitHubApiClient
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 12)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    init {
        val loadedSettings = settingsStore.loadSettings()
        val loadedHistory = settingsStore.loadChatHistory()
        _uiState.update {
            it.copy(
                settings = loadedSettings,
                messages = loadedHistory
            )
        }
        viewModelScope.launch {
            localFiles.ensureWelcomeFile()
            refreshLocalFiles(openFirstIfNone = true)
        }
        if (loadedSettings.githubToken.isNotBlank()) {
            verifyGitHubToken(silent = true)
            restoreLastRepoIfSaved()
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun openExternalUrl(url: String) {
        _events.tryEmit(UiEvent.OpenUrl(url))
    }

    // -------------------------------------------------------------------------
    // Settings
    // -------------------------------------------------------------------------

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        _uiState.update { current ->
            val updated = transform(current.settings)
            settingsStore.saveSettings(updated)
            current.copy(settings = updated)
        }
    }

    fun setProvider(provider: AiProvider) = updateSettings { it.copy(provider = provider) }
    fun setThemeMode(mode: ThemeMode) = updateSettings { it.copy(themeMode = mode) }

    fun testAiConnection() {
        val settings = _uiState.value.settings
        _uiState.update { it.copy(isTestingAi = true, aiStatusText = null, aiStatusIsError = false) }
        viewModelScope.launch {
            aiClient.testConnection(settings).fold(
                onSuccess = { msg ->
                    _uiState.update {
                        it.copy(isTestingAi = false, aiStatusText = msg, aiStatusIsError = false)
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isTestingAi = false,
                            aiStatusText = err.message ?: "Connection failed",
                            aiStatusIsError = true
                        )
                    }
                }
            )
        }
    }

    fun refreshProviderModels() {
        val settings = _uiState.value.settings
        _uiState.update { it.copy(isRefreshingModels = true, aiStatusText = null, aiStatusIsError = false) }
        viewModelScope.launch {
            aiClient.fetchModels(settings).fold(
                onSuccess = { models ->
                    if (models.isEmpty()) {
                        _uiState.update {
                            it.copy(
                                isRefreshingModels = false,
                                aiStatusText = "No matching models returned.",
                                aiStatusIsError = true
                            )
                        }
                    } else {
                        _uiState.update { state ->
                            val label = settings.provider.shortName
                            when (settings.provider) {
                                AiProvider.GEMINI -> state.copy(
                                    geminiModels = models,
                                    isRefreshingModels = false,
                                    aiStatusText = "Loaded ${models.size} $label models.",
                                    aiStatusIsError = false
                                )
                                AiProvider.GROQ -> state.copy(
                                    groqModels = models,
                                    isRefreshingModels = false,
                                    aiStatusText = "Loaded ${models.size} $label models.",
                                    aiStatusIsError = false
                                )
                                AiProvider.OPENROUTER -> state.copy(
                                    openRouterModels = models,
                                    isRefreshingModels = false,
                                    aiStatusText = "Loaded ${models.size} free $label models.",
                                    aiStatusIsError = false
                                )
                                AiProvider.CUSTOM -> state.copy(
                                    customModels = models,
                                    isRefreshingModels = false,
                                    aiStatusText = "Loaded ${models.size} $label models.",
                                    aiStatusIsError = false
                                )
                            }
                        }
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isRefreshingModels = false,
                            aiStatusText = err.message ?: "Failed to load models",
                            aiStatusIsError = true
                        )
                    }
                }
            )
        }
    }

    fun verifyGitHubToken(silent: Boolean = false) {
        val token = _uiState.value.settings.githubToken
        if (token.isBlank()) {
            if (!silent) {
                _uiState.update {
                    it.copy(githubStatusText = "Paste a GitHub PAT first.", githubStatusIsError = true)
                }
            }
            return
        }
        _uiState.update {
            it.copy(
                isVerifyingGitHub = true,
                githubStatusText = if (silent) it.githubStatusText else null,
                githubStatusIsError = false
            )
        }
        viewModelScope.launch {
            gitHubClient.verifyToken(token).fold(
                onSuccess = { user ->
                    _uiState.update {
                        it.copy(
                            githubUser = user,
                            isVerifyingGitHub = false,
                            githubStatusText = "Signed in as @${user.login} (${user.scopes})",
                            githubStatusIsError = false
                        )
                    }
                    loadRepos()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            githubUser = null,
                            isVerifyingGitHub = false,
                            githubStatusText = err.message ?: "Token verification failed",
                            githubStatusIsError = true
                        )
                    }
                }
            )
        }
    }

    fun clearSecrets() {
        settingsStore.clearSecrets()
        _uiState.update {
            it.copy(
                settings = it.settings.copy(
                    geminiApiKey = "",
                    groqApiKey = "",
                    openRouterApiKey = "",
                    customApiKey = "",
                    githubToken = ""
                ),
                githubUser = null,
                repos = emptyList(),
                aiStatusText = "All saved keys cleared from device.",
                aiStatusIsError = false,
                githubStatusText = null
            )
        }
    }

    fun clearChatHistory() {
        settingsStore.clearChatHistory()
        _uiState.update { it.copy(messages = emptyList()) }
        emitToast("Chat cleared")
    }

    // -------------------------------------------------------------------------
    // GitHub Browsing, Creation & Self-Improve Shortcut
    // -------------------------------------------------------------------------

    fun loadRepos() {
        val token = _uiState.value.settings.githubToken
        if (token.isBlank()) {
            _uiState.update {
                it.copy(repoError = "Connect a GitHub PAT in Settings to manage your repositories, or open a public owner/repo.")
            }
            return
        }
        _uiState.update { it.copy(isLoadingRepos = true, repoError = null) }
        viewModelScope.launch {
            gitHubClient.listRepos(token).fold(
                onSuccess = { repos ->
                    _uiState.update { it.copy(repos = repos, isLoadingRepos = false, repoError = null) }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingRepos = false,
                            repoError = err.message ?: "Could not load repositories"
                        )
                    }
                }
            )
        }
    }

    fun createNewGitHubRepo(name: String, description: String, isPrivate: Boolean) {
        val token = _uiState.value.settings.githubToken
        if (token.isBlank()) {
            emitToast("Add a GitHub PAT in Settings first", isError = true)
            return
        }
        _uiState.update { it.copy(isLoadingRepos = true, repoError = null) }
        viewModelScope.launch {
            gitHubClient.createRepo(token, name, description, isPrivate, autoInit = true).fold(
                onSuccess = { repo ->
                    _uiState.update { state ->
                        state.copy(
                            isLoadingRepos = false,
                            repos = listOf(repo) + state.repos.filterNot { it.id == repo.id }
                        )
                    }
                    selectRepo(repo)
                    emitToast("Created ${repo.fullName}")
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isLoadingRepos = false, repoError = err.message) }
                    emitToast(err.message ?: "Failed to create repository", isError = true)
                }
            )
        }
    }

    fun openSelfRepoAndFocusChat() {
        val selfRepo = _uiState.value.settings.selfRepoFullName
        if (selfRepo.isBlank() || !selfRepo.contains('/')) {
            emitToast("Set your PocketCoder repo (owner/repo) in Settings", isError = true)
            return
        }
        openRepoByFullName(selfRepo, switchToChat = true)
    }

    fun openRepoByFullName(fullNameInput: String, switchToChat: Boolean = false) {
        val parts = fullNameInput.trim().removePrefix("https://github.com/").removeSuffix(".git")
            .split('/').filter { it.isNotBlank() }
        if (parts.size < 2) {
            emitToast("Enter repository as owner/repo", isError = true)
            return
        }
        val owner = parts[0]
        val repoName = parts[1]
        _uiState.update { it.copy(isLoadingRepos = true, repoError = null) }
        viewModelScope.launch {
            gitHubClient.getRepo(_uiState.value.settings.githubToken, owner, repoName).fold(
                onSuccess = { repo ->
                    _uiState.update {
                        it.copy(
                            isLoadingRepos = false,
                            activeTab = if (switchToChat) AppTab.CHAT else it.activeTab
                        )
                    }
                    selectRepo(repo)
                    if (switchToChat) emitToast("Loaded ${repo.fullName} for Self-Improve")
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isLoadingRepos = false, repoError = err.message) }
                    emitToast(err.message ?: "Failed to open $owner/$repoName", isError = true)
                }
            )
        }
    }

    fun selectRepo(repo: GitHubRepo, branchOverride: String? = null) {
        val branch = branchOverride ?: repo.defaultBranch
        settingsStore.saveLastRepo(repo.fullName, branch)
        _uiState.update {
            it.copy(
                activeRepo = repo,
                activeBranch = branch,
                currentDirPath = "",
                directoryItems = emptyList(),
                branches = emptyList(),
                repoTree = emptyList(),
                workflowRuns = emptyList(),
                runArtifacts = emptyMap(),
                pinnedFiles = if (it.activeRepo?.fullName == repo.fullName) it.pinnedFiles else emptyList()
            )
        }
        loadBranches(repo)
        loadDirectory(repo, branch, "")
        loadRepoTree(repo, branch)
    }

    fun clearActiveRepo() {
        _uiState.update {
            it.copy(
                activeRepo = null,
                directoryItems = emptyList(),
                currentDirPath = "",
                branches = emptyList(),
                repoTree = emptyList(),
                workflowRuns = emptyList()
            )
        }
    }

    fun selectBranch(branchName: String) {
        val repo = _uiState.value.activeRepo ?: return
        settingsStore.saveLastRepo(repo.fullName, branchName)
        _uiState.update {
            it.copy(
                activeBranch = branchName,
                currentDirPath = "",
                directoryItems = emptyList(),
                pinnedFiles = emptyList()
            )
        }
        loadDirectory(repo, branchName, "")
        loadRepoTree(repo, branchName)
    }

    fun createNewBranch(newBranchName: String) {
        val repo = _uiState.value.activeRepo ?: return
        val base = _uiState.value.activeBranch
        val clean = newBranchName.trim().replace(' ', '-')
        if (clean.isBlank()) return
        viewModelScope.launch {
            gitHubClient.createBranch(
                _uiState.value.settings.githubToken,
                repo.owner,
                repo.name,
                base,
                clean
            ).fold(
                onSuccess = { created ->
                    emitToast("Created branch $created")
                    loadBranches(repo)
                    selectBranch(created)
                },
                onFailure = { err ->
                    emitToast(err.message ?: "Failed to create branch", isError = true)
                }
            )
        }
    }

    fun navigateDirectory(path: String) {
        val repo = _uiState.value.activeRepo ?: return
        loadDirectory(repo, _uiState.value.activeBranch, path)
    }

    fun navigateUpDirectory() {
        val current = _uiState.value.currentDirPath
        if (current.isEmpty()) return
        val parent = current.substringBeforeLast('/', "")
        navigateDirectory(parent)
    }

    fun openRepoFileInEditor(path: String) {
        val repo = _uiState.value.activeRepo ?: return
        val branch = _uiState.value.activeBranch
        _uiState.update { it.copy(isLoadingFile = true) }
        viewModelScope.launch {
            gitHubClient.readFile(
                _uiState.value.settings.githubToken,
                repo.owner,
                repo.name,
                branch,
                path
            ).fold(
                onSuccess = { file ->
                    val doc = EditorDocument(
                        id = "gh:${repo.fullName}:$branch:${file.path}",
                        source = EditorSource.GITHUB,
                        title = file.fileName,
                        path = file.path,
                        content = file.content,
                        originalContent = file.content,
                        repoFullName = repo.fullName,
                        branch = branch,
                        sha = file.sha,
                        isNewRepoFile = false
                    )
                    _uiState.update {
                        it.copy(
                            isLoadingFile = false,
                            activeDocument = doc,
                            activeTab = AppTab.FILES
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isLoadingFile = false) }
                    emitToast(err.message ?: "Could not open file", isError = true)
                }
            )
        }
    }

    fun createNewRepoFile(relativePath: String) {
        val repo = _uiState.value.activeRepo ?: run {
            emitToast("Select a GitHub repository first", isError = true)
            return
        }
        val safePath = AiResponseParser.sanitizeRepoPath(relativePath) ?: run {
            emitToast("Invalid file path", isError = true)
            return
        }
        val branch = _uiState.value.activeBranch
        val doc = EditorDocument(
            id = "gh:${repo.fullName}:$branch:$safePath",
            source = EditorSource.GITHUB,
            title = safePath.substringAfterLast('/'),
            path = safePath,
            content = "",
            originalContent = "",
            repoFullName = repo.fullName,
            branch = branch,
            sha = null,
            isNewRepoFile = true
        )
        _uiState.update { it.copy(activeDocument = doc, activeTab = AppTab.FILES) }
    }

    fun pinFileToContext(path: String) {
        val repo = _uiState.value.activeRepo ?: return
        val branch = _uiState.value.activeBranch
        if (_uiState.value.pinnedFiles.any { it.path == path && it.branch == branch }) {
            emitToast("Already in AI context")
            return
        }
        viewModelScope.launch {
            gitHubClient.readFile(
                _uiState.value.settings.githubToken,
                repo.owner,
                repo.name,
                branch,
                path
            ).fold(
                onSuccess = { file ->
                    _uiState.update { state ->
                        val updated = state.pinnedFiles.filterNot { it.path == file.path } + file
                        state.copy(pinnedFiles = updated)
                    }
                    emitToast("Added ${file.fileName} to Chat context")
                },
                onFailure = { err ->
                    emitToast(err.message ?: "Could not pin file", isError = true)
                }
            )
        }
    }

    fun unpinFile(path: String) {
        _uiState.update { state ->
            state.copy(pinnedFiles = state.pinnedFiles.filterNot { it.path == path })
        }
    }

    // -------------------------------------------------------------------------
    // GitHub Actions CI & Self-Repair Loop
    // -------------------------------------------------------------------------

    fun openActionsSheet() {
        if (_uiState.value.activeRepo == null) {
            emitToast("Select a repository first", isError = true)
            return
        }
        _uiState.update { it.copy(showActionsSheet = true) }
        loadWorkflowRuns()
    }

    fun dismissActionsSheet() {
        _uiState.update { it.copy(showActionsSheet = false) }
    }

    fun loadWorkflowRuns() {
        val repo = _uiState.value.activeRepo ?: return
        val token = _uiState.value.settings.githubToken
        _uiState.update { it.copy(isLoadingActions = true, actionsError = null) }
        viewModelScope.launch {
            gitHubClient.listWorkflowRuns(token, repo.owner, repo.name).fold(
                onSuccess = { runs ->
                    _uiState.update { it.copy(workflowRuns = runs, isLoadingActions = false) }
                    // Fetch artifacts for the latest 3 completed successful runs
                    runs.filter { it.conclusion == "success" }.take(3).forEach { run ->
                        gitHubClient.listRunArtifacts(token, repo.owner, repo.name, run.id)
                            .onSuccess { list ->
                                _uiState.update { state ->
                                    state.copy(runArtifacts = state.runArtifacts + (run.id to list))
                                }
                            }
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingActions = false,
                            actionsError = err.message ?: "Could not load GitHub Actions runs"
                        )
                    }
                }
            )
        }
    }

    fun triggerCiBuild(workflowId: Long) {
        val repo = _uiState.value.activeRepo ?: return
        val branch = _uiState.value.activeBranch
        viewModelScope.launch {
            gitHubClient.triggerWorkflowDispatch(
                _uiState.value.settings.githubToken,
                repo.owner,
                repo.name,
                workflowId,
                branch
            ).fold(
                onSuccess = {
                    emitToast("Triggered build on $branch")
                    loadWorkflowRuns()
                },
                onFailure = { err ->
                    emitToast(err.message ?: "Could not trigger workflow", isError = true)
                }
            )
        }
    }

    fun rerunCiFailedJobs(runId: Long) {
        val repo = _uiState.value.activeRepo ?: return
        viewModelScope.launch {
            gitHubClient.rerunFailedJobs(
                _uiState.value.settings.githubToken,
                repo.owner,
                repo.name,
                runId
            ).fold(
                onSuccess = {
                    emitToast("Re-running failed jobs")
                    loadWorkflowRuns()
                },
                onFailure = { err ->
                    emitToast(err.message ?: "Could not re-run jobs", isError = true)
                }
            )
        }
    }

    fun sendCiFailureToAi(run: GitHubWorkflowRun) {
        val repo = _uiState.value.activeRepo ?: return
        _uiState.update { it.copy(isFetchingCiLog = true) }
        viewModelScope.launch {
            gitHubClient.fetchFailedRunLogExcerpt(
                _uiState.value.settings.githubToken,
                repo.owner,
                repo.name,
                run.id
            ).fold(
                onSuccess = { logExcerpt ->
                    _uiState.update {
                        it.copy(
                            isFetchingCiLog = false,
                            showActionsSheet = false,
                            activeTab = AppTab.CHAT
                        )
                    }
                    val prompt = """The GitHub Actions build '${run.name}' failed on branch `${run.headBranch}` (commit `${run.headSha}`).
Please diagnose the error from the log tail below, request any files you need via <<<READ_FILE>>>, and propose a fix via <<<FILE>>> blocks.

```
$logExcerpt
```"""
                    sendChatMessage(prompt)
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isFetchingCiLog = false) }
                    emitToast(err.message ?: "Could not fetch CI log", isError = true)
                }
            )
        }
    }

    private fun restoreLastRepoIfSaved() {
        val (savedFullName, savedBranch) = settingsStore.loadLastRepo()
        if (savedFullName.isNullOrBlank()) return
        val parts = savedFullName.split('/')
        if (parts.size != 2) return
        viewModelScope.launch {
            gitHubClient.getRepo(_uiState.value.settings.githubToken, parts[0], parts[1])
                .onSuccess { repo ->
                    selectRepo(repo, savedBranch ?: repo.defaultBranch)
                }
        }
    }

    private fun loadBranches(repo: GitHubRepo) {
        viewModelScope.launch {
            gitHubClient.listBranches(_uiState.value.settings.githubToken, repo.owner, repo.name)
                .onSuccess { list ->
                    _uiState.update { it.copy(branches = list) }
                }
        }
    }

    private fun loadDirectory(repo: GitHubRepo, branch: String, path: String) {
        _uiState.update { it.copy(isLoadingDir = true, currentDirPath = path, repoError = null) }
        viewModelScope.launch {
            gitHubClient.listContents(
                _uiState.value.settings.githubToken,
                repo.owner,
                repo.name,
                branch,
                path
            ).fold(
                onSuccess = { items ->
                    _uiState.update { it.copy(directoryItems = items, isLoadingDir = false) }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(isLoadingDir = false, repoError = err.message ?: "Failed to load folder")
                    }
                }
            )
        }
    }

    private fun loadRepoTree(repo: GitHubRepo, branch: String) {
        _uiState.update { it.copy(isLoadingTree = true) }
        viewModelScope.launch {
            gitHubClient.listTreeFiles(
                _uiState.value.settings.githubToken,
                repo.owner,
                repo.name,
                branch
            ).fold(
                onSuccess = { entries ->
                    _uiState.update { it.copy(repoTree = entries.take(400), isLoadingTree = false) }
                },
                onFailure = {
                    _uiState.update { it.copy(isLoadingTree = false) }
                }
            )
        }
    }

    // -------------------------------------------------------------------------
    // AI Chat & Agentic Edit Loop
    // -------------------------------------------------------------------------

    fun sendChatMessage(prompt: String, autoStepCount: Int = 0) {
        val text = prompt.trim()
        if (text.isEmpty() || _uiState.value.isSendingChat) return

        val stateSnapshot = _uiState.value
        val attachedPaths = stateSnapshot.pinnedFiles.map { it.path }
        val userMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = MessageRole.USER,
            text = text,
            timestampMs = System.currentTimeMillis(),
            attachedPaths = if (autoStepCount == 0) attachedPaths else emptyList()
        )
        val updatedHistory = stateSnapshot.messages + userMsg
        _uiState.update { it.copy(messages = updatedHistory, isSendingChat = true) }
        settingsStore.saveChatHistory(updatedHistory)

        viewModelScope.launch {
            val contextSummary = buildContextSummary(_uiState.value)
            val result = aiClient.sendChat(
                settings = _uiState.value.settings,
                history = updatedHistory,
                repoContextSummary = contextSummary
            )
            result.fold(
                onSuccess = { reply ->
                    val parsed = AiResponseParser.parse(reply.text)
                    val enrichedChanges = enrichProposedChanges(parsed.changes)
                    val assistantText = buildString {
                        if (parsed.prose.isNotBlank()) {
                            append(parsed.prose)
                        } else if (enrichedChanges.isNotEmpty()) {
                            append("Proposed ${enrichedChanges.size} file change(s) ready to review.")
                        } else if (parsed.readRequests.isNotEmpty()) {
                            append("Need to inspect ${parsed.readRequests.joinToString(", ")} to continue.")
                        } else {
                            append(reply.text.trim())
                        }
                    }
                    val modelLabel = "${reply.provider.shortName} · ${reply.model.substringAfterLast('/')}"
                    val assistantMsg = ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = MessageRole.ASSISTANT,
                        text = assistantText,
                        timestampMs = System.currentTimeMillis(),
                        proposedChanges = enrichedChanges,
                        readRequests = parsed.readRequests,
                        suggestedCommitMessage = parsed.suggestedCommitMessage,
                        modelUsed = if (reply.usedFallback) "$modelLabel (fallback)" else modelLabel
                    )
                    val newHistory = _uiState.value.messages + assistantMsg
                    _uiState.update { it.copy(messages = newHistory, isSendingChat = false) }
                    settingsStore.saveChatHistory(newHistory)

                    if (reply.usedFallback) {
                        emitToast("Primary hit limit — answered via $modelLabel")
                    }

                    if (
                        _uiState.value.settings.autoFetchReadRequests &&
                        parsed.readRequests.isNotEmpty() &&
                        parsed.changes.isEmpty() &&
                        _uiState.value.activeRepo != null &&
                        autoStepCount < 3
                    ) {
                        fetchAndSendReadRequests(parsed.readRequests, autoStepCount + 1)
                    }
                },
                onFailure = { err ->
                    val errMsg = ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = MessageRole.ASSISTANT,
                        text = err.message ?: "Request failed.",
                        timestampMs = System.currentTimeMillis(),
                        isError = true
                    )
                    val newHistory = _uiState.value.messages + errMsg
                    _uiState.update { it.copy(messages = newHistory, isSendingChat = false) }
                    settingsStore.saveChatHistory(newHistory)
                }
            )
        }
    }

    fun fetchAndSendReadRequests(paths: List<String>, autoStepCount: Int = 1) {
        val repo = _uiState.value.activeRepo ?: run {
            emitToast("Select a GitHub repository first", isError = true)
            return
        }
        val branch = _uiState.value.activeBranch
        val token = _uiState.value.settings.githubToken
        viewModelScope.launch {
            val loadedNames = mutableListOf<String>()
            val missingNames = mutableListOf<String>()
            for (path in paths.take(5)) {
                val file = gitHubClient.readFileIfExists(token, repo.owner, repo.name, branch, path)
                if (file != null) {
                    _uiState.update { state ->
                        val updated = state.pinnedFiles.filterNot { it.path == file.path } + file
                        state.copy(pinnedFiles = updated)
                    }
                    loadedNames.add(path)
                } else {
                    missingNames.add(path)
                }
            }
            val followUp = buildString {
                if (loadedNames.isNotEmpty()) {
                    append("I loaded these files into context: ${loadedNames.joinToString(", ")}.")
                }
                if (missingNames.isNotEmpty()) {
                    if (isNotEmpty()) append(" ")
                    append("These files were not found: ${missingNames.joinToString(", ")}.")
                }
                append(" Please continue with the task.")
            }
            sendChatMessage(followUp, autoStepCount = autoStepCount)
        }
    }

    private suspend fun enrichProposedChanges(changes: List<ProposedChange>): List<ProposedChange> {
        val state = _uiState.value
        val repo = state.activeRepo ?: return changes
        val branch = state.activeBranch
        val token = state.settings.githubToken

        return changes.map { change ->
            val pinned = state.pinnedFiles.find { it.path == change.path && it.branch == branch }
            val existing = pinned ?: gitHubClient.readFileIfExists(token, repo.owner, repo.name, branch, change.path)
            if (existing != null) {
                change.copy(
                    originalContent = existing.content,
                    originalSha = existing.sha,
                    isNewFile = false
                )
            } else {
                change.copy(
                    originalContent = null,
                    originalSha = null,
                    isNewFile = change.action == ChangeAction.WRITE
                )
            }
        }
    }

    private fun buildContextSummary(state: MainUiState): String? {
        val repo = state.activeRepo ?: return null
        val isCompactProvider = state.settings.provider == AiProvider.GROQ
        val maxTreeItems = if (isCompactProvider) 100 else 300
        val maxCharsPerFile = if (isCompactProvider) 10_000 else 28_000

        return buildString {
            appendLine("Repository: ${repo.fullName}")
            appendLine("Branch: ${state.activeBranch} (default: ${repo.defaultBranch})")
            if (repo.fullName.equals(state.settings.selfRepoFullName, ignoreCase = true)) {
                appendLine("NOTE: This IS PocketCoder's own repository (self-improvement mode). Keep Kotlin/Compose SDK 35 compatible, Android Keystore encryption intact, and preserve .github/workflows/build.yml.")
            }
            if (!repo.description.isNullOrBlank()) {
                appendLine("Description: ${repo.description}")
            }
            if (state.repoTree.isNotEmpty()) {
                appendLine("Files in repository (showing ${minOf(state.repoTree.size, maxTreeItems)} of ${state.repoTree.size}):")
                state.repoTree.take(maxTreeItems).forEach { entry ->
                    appendLine("- ${entry.path}")
                }
            }
            if (state.pinnedFiles.isNotEmpty()) {
                appendLine()
                appendLine("Loaded file contents:")
                state.pinnedFiles.forEach { file ->
                    val trimmed = if (file.content.length > maxCharsPerFile) {
                        file.content.take(maxCharsPerFile) + "\n... [truncated for context limit]"
                    } else {
                        file.content
                    }
                    appendLine("<<<FILE path=\"${file.path}\">>>")
                    appendLine(trimmed)
                    appendLine("<<<END_FILE>>>")
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Diff Preview, Commit/Push & Optional PR Creation
    // -------------------------------------------------------------------------

    fun openDiffForChanges(
        changes: List<ProposedChange>,
        suggestedMessage: String? = null,
        sourceMessageId: String? = null
    ) {
        val repo = _uiState.value.activeRepo ?: run {
            emitToast("Select a GitHub repository in the Repo tab first", isError = true)
            return
        }
        val branch = _uiState.value.activeBranch
        val defaultMsg = suggestedMessage?.takeIf { it.isNotBlank() }
            ?: if (changes.size == 1) {
                val c = changes.first()
                when {
                    c.action == ChangeAction.DELETE -> "chore: delete ${c.path}"
                    c.isNewFile -> "feat: add ${c.path}"
                    else -> "chore: update ${c.path}"
                }
            } else {
                "chore: update ${changes.size} files via PocketCoder"
            }

        _uiState.update {
            it.copy(
                pendingCommitBundle = PendingCommitBundle(
                    owner = repo.owner,
                    repo = repo.name,
                    branch = branch,
                    changes = changes,
                    defaultCommitMessage = defaultMsg,
                    sourceMessageId = sourceMessageId
                )
            )
        }
    }

    fun openDiffForEditorDocument() {
        val doc = _uiState.value.activeDocument ?: return
        if (doc.source != EditorSource.GITHUB) return
        val parts = doc.repoFullName?.split('/') ?: return
        if (parts.size != 2) return
        val branch = doc.branch ?: _uiState.value.activeBranch
        val change = ProposedChange(
            path = doc.path,
            action = ChangeAction.WRITE,
            newContent = doc.content,
            originalContent = if (doc.isNewRepoFile) null else doc.originalContent,
            originalSha = doc.sha,
            isNewFile = doc.isNewRepoFile
        )
        _uiState.update {
            it.copy(
                pendingCommitBundle = PendingCommitBundle(
                    owner = parts[0],
                    repo = parts[1],
                    branch = branch,
                    changes = listOf(change),
                    defaultCommitMessage = if (doc.isNewRepoFile) "feat: add ${doc.path}" else "chore: update ${doc.path}"
                )
            )
        }
    }

    fun openProposedChangeInEditor(change: ProposedChange) {
        val repo = _uiState.value.activeRepo
        if (repo != null && change.action == ChangeAction.WRITE) {
            val branch = _uiState.value.activeBranch
            val doc = EditorDocument(
                id = "gh:${repo.fullName}:$branch:${change.path}",
                source = EditorSource.GITHUB,
                title = change.fileName,
                path = change.path,
                content = change.newContent,
                originalContent = change.originalContent ?: "",
                repoFullName = repo.fullName,
                branch = branch,
                sha = change.originalSha,
                isNewRepoFile = change.isNewFile
            )
            _uiState.update { it.copy(activeDocument = doc, activeTab = AppTab.FILES) }
        } else {
            viewModelScope.launch {
                val entry = localFiles.writeFile(change.fileName, change.newContent)
                refreshLocalFiles(openFirstIfNone = false)
                openLocalFile(entry.relativePath)
                _uiState.update { it.copy(activeTab = AppTab.FILES) }
            }
        }
    }

    fun dismissDiffSheet() {
        _uiState.update { it.copy(pendingCommitBundle = null) }
    }

    fun commitPendingBundle(
        commitMessage: String,
        createBranchName: String?,
        openPullRequest: Boolean = false
    ) {
        val bundle = _uiState.value.pendingCommitBundle ?: return
        val token = _uiState.value.settings.githubToken
        if (token.isBlank()) {
            emitToast("Add a GitHub PAT with repo + workflow scopes in Settings", isError = true)
            return
        }
        _uiState.update { it.copy(isCommitting = true) }
        viewModelScope.launch {
            val baseBranch = bundle.branch
            var targetBranch = baseBranch
            val creatingBranch = !createBranchName.isNullOrBlank()
            if (creatingBranch) {
                val cleanBranch = createBranchName!!.trim().replace(' ', '-')
                val branchResult = gitHubClient.createBranch(
                    token = token,
                    owner = bundle.owner,
                    repo = bundle.repo,
                    baseBranch = baseBranch,
                    newBranchName = cleanBranch
                )
                if (branchResult.isFailure) {
                    _uiState.update { it.copy(isCommitting = false) }
                    emitToast(branchResult.exceptionOrNull()?.message ?: "Branch creation failed", isError = true)
                    return@launch
                }
                targetBranch = cleanBranch
            }

            gitHubClient.commitChanges(
                token = token,
                owner = bundle.owner,
                repo = bundle.repo,
                branch = targetBranch,
                message = commitMessage,
                changes = bundle.changes
            ).fold(
                onSuccess = { result ->
                    val committedPaths = bundle.changes.map { it.path }.toSet()
                    var prNote = ""
                    if (creatingBranch && openPullRequest) {
                        gitHubClient.createPullRequest(
                            token = token,
                            owner = bundle.owner,
                            repo = bundle.repo,
                            headBranch = targetBranch,
                            baseBranch = baseBranch,
                            title = commitMessage,
                            bodyText = "Automated pull request created from PocketCoder Android."
                        ).onSuccess { prUrl ->
                            prNote = " · PR opened"
                            if (prUrl.isNotBlank()) _events.tryEmit(UiEvent.OpenUrl(prUrl))
                        }.onFailure { err ->
                            prNote = " · PR failed: ${err.message?.take(40)}"
                        }
                    }

                    _uiState.update { state ->
                        val updatedMessages = if (bundle.sourceMessageId != null) {
                            state.messages.map { msg ->
                                if (msg.id == bundle.sourceMessageId) {
                                    msg.copy(
                                        proposedChanges = msg.proposedChanges.map { c ->
                                            if (c.path in committedPaths) {
                                                c.copy(
                                                    committed = true,
                                                    originalSha = result.fileShas[c.path] ?: c.originalSha
                                                )
                                            } else c
                                        }
                                    )
                                } else msg
                            }
                        } else state.messages

                        // Critical bug fix: keep EditorDocument.sha updated after commit!
                        val updatedDoc = state.activeDocument?.let { doc ->
                            if (doc.source == EditorSource.GITHUB && doc.path in committedPaths) {
                                doc.copy(
                                    originalContent = doc.content,
                                    branch = targetBranch,
                                    sha = result.fileShas[doc.path] ?: doc.sha,
                                    isNewRepoFile = false
                                )
                            } else doc
                        }
                        settingsStore.saveChatHistory(updatedMessages)
                        state.copy(
                            isCommitting = false,
                            pendingCommitBundle = null,
                            activeBranch = targetBranch,
                            messages = updatedMessages,
                            activeDocument = updatedDoc
                        )
                    }

                    _uiState.value.activeRepo?.let { repo ->
                        loadBranches(repo)
                        loadDirectory(repo, targetBranch, _uiState.value.currentDirPath)
                        loadRepoTree(repo, targetBranch)
                    }
                    refreshPinnedFiles(bundle.owner, bundle.repo, targetBranch, committedPaths)
                    emitToast("Pushed ${result.shortSha} to $targetBranch$prNote")
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isCommitting = false) }
                    emitToast(err.message ?: "Commit failed", isError = true)
                }
            )
        }
    }

    private fun refreshPinnedFiles(owner: String, repo: String, branch: String, paths: Set<String>) {
        val token = _uiState.value.settings.githubToken
        viewModelScope.launch {
            val currentPinned = _uiState.value.pinnedFiles
            val updated = currentPinned.mapNotNull { file ->
                if (file.path in paths) {
                    gitHubClient.readFileIfExists(token, owner, repo, branch, file.path)
                } else file
            }
            _uiState.update { it.copy(pinnedFiles = updated) }
        }
    }

    // -------------------------------------------------------------------------
    // Local File Viewer / Editor & Phone Storage Export
    // -------------------------------------------------------------------------

    fun refreshLocalFiles(openFirstIfNone: Boolean = false) {
        viewModelScope.launch {
            val list = localFiles.listFiles()
            _uiState.update { it.copy(localFiles = list) }
            if (openFirstIfNone && _uiState.value.activeDocument == null && list.isNotEmpty()) {
                openLocalFile(list.first().relativePath)
            }
        }
    }

    fun openLocalFile(relativePath: String) {
        viewModelScope.launch {
            runCatching { localFiles.readFile(relativePath) }.fold(
                onSuccess = { content ->
                    val doc = EditorDocument(
                        id = "local:$relativePath",
                        source = EditorSource.LOCAL,
                        title = relativePath.substringAfterLast('/'),
                        path = relativePath,
                        content = content,
                        originalContent = content
                    )
                    _uiState.update { it.copy(activeDocument = doc) }
                },
                onFailure = { err ->
                    emitToast(err.message ?: "Could not open file", isError = true)
                }
            )
        }
    }

    fun updateActiveDocumentContent(newContent: String) {
        _uiState.update { state ->
            state.copy(activeDocument = state.activeDocument?.copy(content = newContent))
        }
    }

    fun saveActiveDocumentLocally() {
        val doc = _uiState.value.activeDocument ?: return
        viewModelScope.launch {
            val targetPath = if (doc.source == EditorSource.LOCAL) doc.path else doc.title
            runCatching { localFiles.writeFile(targetPath, doc.content) }.fold(
                onSuccess = { entry ->
                    _uiState.update { state ->
                        val updatedDoc = if (doc.source == EditorSource.LOCAL) {
                            doc.copy(originalContent = doc.content, path = entry.relativePath, title = entry.name)
                        } else doc
                        state.copy(activeDocument = updatedDoc)
                    }
                    refreshLocalFiles(openFirstIfNone = false)
                    emitToast(
                        if (doc.source == EditorSource.LOCAL) "Saved ${entry.name}"
                        else "Saved copy to local files: ${entry.name}"
                    )
                },
                onFailure = { err ->
                    emitToast(err.message ?: "Save failed", isError = true)
                }
            )
        }
    }

    fun createLocalFile(fileName: String) {
        val clean = fileName.trim().replace('/', '_').replace('\\', '_')
        if (clean.isEmpty()) return
        viewModelScope.launch {
            runCatching { localFiles.writeFile(clean, "") }.fold(
                onSuccess = { entry ->
                    refreshLocalFiles(openFirstIfNone = false)
                    openLocalFile(entry.relativePath)
                    emitToast("Created ${entry.name}")
                },
                onFailure = { err ->
                    emitToast(err.message ?: "Could not create file", isError = true)
                }
            )
        }
    }

    fun deleteLocalFile(relativePath: String) {
        viewModelScope.launch {
            localFiles.deleteFile(relativePath)
            _uiState.update { state ->
                val cleared = if (state.activeDocument?.source == EditorSource.LOCAL &&
                    state.activeDocument.path == relativePath
                ) null else state.activeDocument
                state.copy(activeDocument = cleared)
            }
            refreshLocalFiles(openFirstIfNone = true)
            emitToast("Deleted ${relativePath.substringAfterLast('/')}")
        }
    }

    fun importLocalFileFromUri(uri: Uri) {
        viewModelScope.launch {
            runCatching { localFiles.importFromUri(uri) }.fold(
                onSuccess = { (path, content) ->
                    refreshLocalFiles(openFirstIfNone = false)
                    _uiState.update {
                        it.copy(
                            activeDocument = EditorDocument(
                                id = "local:$path",
                                source = EditorSource.LOCAL,
                                title = path.substringAfterLast('/'),
                                path = path,
                                content = content,
                                originalContent = content
                            ),
                            activeTab = AppTab.FILES
                        )
                    }
                    emitToast("Imported $path")
                },
                onFailure = { err ->
                    emitToast(err.message ?: "Import failed", isError = true)
                }
            )
        }
    }

    fun exportActiveToDownloads() {
        val doc = _uiState.value.activeDocument ?: return
        viewModelScope.launch {
            runCatching { localFiles.exportToDownloads(doc.title, doc.content) }.fold(
                onSuccess = { location -> emitToast("Exported to $location") },
                onFailure = { err ->
                    if (err is UnsupportedOperationException) {
                        _events.emit(UiEvent.RequestSafSave(doc.title, doc.content))
                    } else {
                        emitToast(err.message ?: "Export failed", isError = true)
                    }
                }
            )
        }
    }

    fun exportContentToUri(uri: Uri, content: String) {
        viewModelScope.launch {
            runCatching { localFiles.exportToUri(uri, content) }.fold(
                onSuccess = { emitToast("Exported file successfully") },
                onFailure = { err -> emitToast(err.message ?: "Export failed", isError = true) }
            )
        }
    }

    fun shareActiveDocument() {
        val doc = _uiState.value.activeDocument ?: return
        viewModelScope.launch {
            runCatching { localFiles.writeShareCacheFile(doc.title, doc.content) }.fold(
                onSuccess = { file ->
                    _events.emit(
                        UiEvent.ShareFile(file, LocalFileRepository.guessMimeType(doc.title))
                    )
                },
                onFailure = { err -> emitToast(err.message ?: "Share failed", isError = true) }
            )
        }
    }

    fun pinActiveEditorFileToChat() {
        val doc = _uiState.value.activeDocument ?: return
        val repo = _uiState.value.activeRepo
        val file = RepoFile(
            owner = doc.repoFullName?.substringBefore('/') ?: repo?.owner ?: "local",
            repo = doc.repoFullName?.substringAfter('/') ?: repo?.name ?: "scratch",
            branch = doc.branch ?: _uiState.value.activeBranch,
            path = doc.path,
            content = doc.content,
            sha = doc.sha
        )
        _uiState.update { state ->
            val updated = state.pinnedFiles.filterNot { it.path == file.path } + file
            state.copy(pinnedFiles = updated, activeTab = AppTab.CHAT)
        }
        emitToast("Attached ${doc.title} to Chat")
    }

    private fun emitToast(message: String, isError: Boolean = false) {
        _events.tryEmit(UiEvent.Toast(message, isError))
    }
}

class MainViewModelFactory(
    private val settingsStore: SecureSettingsStore,
    private val localFiles: LocalFileRepository,
    private val aiClient: AiApiClient,
    private val gitHubClient: GitHubApiClient
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return MainViewModel(settingsStore, localFiles, aiClient, gitHubClient) as T
    }
}
