package com.pocketcoder.app.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class AiProvider(val displayName: String, val keyUrl: String) {
    GEMINI(
        displayName = "Google Gemini (Free Tier)",
        keyUrl = "https://aistudio.google.com/app/apikey"
    ),
    OPENROUTER(
        displayName = "OpenRouter (Free Models)",
        keyUrl = "https://openrouter.ai/keys"
    )
}

@Serializable
enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

data class ModelOption(
    val id: String,
    val label: String,
    val subtitle: String = ""
)

object DefaultModels {
    val gemini = listOf(
        ModelOption("gemini-3.8-flash", "Gemini 3.8 Flash", "Recommended free coding & agent model"),
        ModelOption("gemini-helium", "Gemini Helium", "Free high-volume coding model"),
        ModelOption("gemini-3.6-flash", "Gemini 3.6 Flash", "Fast everyday assistant"),
        ModelOption("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite", "Lightest & highest rate quota")
    )

    val openRouter = listOf(
        ModelOption("openrouter/free", "Free Models Router", "Auto-routes to a live \$0 model"),
        ModelOption("z-ai/glm-5.3:free", "GLM 5.3 (free)", "Strong open coding & reasoning"),
        ModelOption("nvidia/nemotron-3-ultra-550b-a55b:free", "Nemotron 3 Ultra (free)", "Large reasoning model"),
        ModelOption("google/gemma-4-31b-it:free", "Gemma 4 31B (free)", "Google open-weights 31B"),
        ModelOption("google/gemma-4-26b-a4b-it:free", "Gemma 4 26B A4B (free)", "Fast MoE open model")
    )
}

data class AppSettings(
    val provider: AiProvider = AiProvider.GEMINI,
    val geminiApiKey: String = "",
    val geminiModel: String = DefaultModels.gemini.first().id,
    val openRouterApiKey: String = "",
    val openRouterModel: String = DefaultModels.openRouter.first().id,
    val githubToken: String = "",
    val themeMode: ThemeMode = ThemeMode.DARK,
    val autoFetchReadRequests: Boolean = false,
    val wordWrapCode: Boolean = false,
    val showLineNumbers: Boolean = true,
    val editorFontSizeSp: Float = 13f
) {
    val activeApiKey: String
        get() = when (provider) {
            AiProvider.GEMINI -> geminiApiKey
            AiProvider.OPENROUTER -> openRouterApiKey
        }

    val activeModel: String
        get() = when (provider) {
            AiProvider.GEMINI -> geminiModel
            AiProvider.OPENROUTER -> openRouterModel
        }
}

data class GitHubUser(
    val login: String,
    val name: String?,
    val avatarUrl: String?,
    val scopes: String = ""
)

data class GitHubRepo(
    val id: Long,
    val name: String,
    val fullName: String,
    val owner: String,
    val description: String?,
    val defaultBranch: String,
    val isPrivate: Boolean,
    val language: String?,
    val updatedAt: String
)

data class GitHubBranch(
    val name: String,
    val commitSha: String,
    val isProtected: Boolean = false
)

data class GitHubContentItem(
    val name: String,
    val path: String,
    val type: String, // "file" or "dir"
    val size: Long,
    val sha: String
) {
    val isDirectory: Boolean get() = type == "dir"
}

data class RepoFile(
    val owner: String,
    val repo: String,
    val branch: String,
    val path: String,
    val content: String,
    val sha: String? // null when file is brand-new
) {
    val fileName: String get() = path.substringAfterLast('/')
    val fullRepo: String get() = "$owner/$repo"
}

@Serializable
enum class ChangeAction {
    WRITE,
    DELETE
}

@Serializable
data class ProposedChange(
    val path: String,
    val action: ChangeAction,
    val newContent: String = "",
    val originalContent: String? = null,
    val originalSha: String? = null,
    val isNewFile: Boolean = false,
    val committed: Boolean = false
) {
    val fileName: String get() = path.substringAfterLast('/')
}

@Serializable
enum class MessageRole {
    USER,
    ASSISTANT,
    SYSTEM
}

@Serializable
data class ChatMessage(
    val id: String,
    val role: MessageRole,
    val text: String,
    val timestampMs: Long,
    val proposedChanges: List<ProposedChange> = emptyList(),
    val readRequests: List<String> = emptyList(),
    val suggestedCommitMessage: String? = null,
    val attachedPaths: List<String> = emptyList(),
    val isError: Boolean = false
)

data class ParsedAiResponse(
    val prose: String,
    val changes: List<ProposedChange>,
    val readRequests: List<String>,
    val suggestedCommitMessage: String?
)

enum class EditorSource {
    LOCAL,
    GITHUB
}

data class EditorDocument(
    val id: String,
    val source: EditorSource,
    val title: String,
    val path: String, // relative local path or repo path
    val content: String,
    val originalContent: String,
    val repoFullName: String? = null,
    val branch: String? = null,
    val sha: String? = null,
    val isNewRepoFile: Boolean = false
) {
    val isDirty: Boolean get() = content != originalContent
}

data class LocalFileEntry(
    val name: String,
    val relativePath: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long
)

enum class DiffLineType {
    CONTEXT,
    ADDED,
    REMOVED,
    HUNK_HEADER
}

data class DiffLine(
    val type: DiffLineType,
    val oldLineNumber: Int?,
    val newLineNumber: Int?,
    val content: String
)

data class DiffResult(
    val lines: List<DiffLine>,
    val addedCount: Int,
    val removedCount: Int,
    val isTruncated: Boolean = false
)

data class PendingCommitBundle(
    val owner: String,
    val repo: String,
    val branch: String,
    val changes: List<ProposedChange>,
    val defaultCommitMessage: String,
    val sourceMessageId: String? = null
)

data class RepoTreeEntry(
    val path: String,
    val size: Long
)
