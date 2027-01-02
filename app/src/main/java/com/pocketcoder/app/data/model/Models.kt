package com.pocketcoder.app.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class AiProvider(
    val displayName: String,
    val shortName: String,
    val keyUrl: String,
    val keyPlaceholder: String
) {
    GEMINI(
        displayName = "Google Gemini (Free Tier)",
        shortName = "Gemini",
        keyUrl = "https://aistudio.google.com/app/apikey",
        keyPlaceholder = "AIza..."
    ),
    GROQ(
        displayName = "Groq Cloud (Ultra-Fast Free)",
        shortName = "Groq",
        keyUrl = "https://console.groq.com/keys",
        keyPlaceholder = "gsk_..."
    ),
    OPENROUTER(
        displayName = "OpenRouter (Free Models)",
        shortName = "OpenRouter",
        keyUrl = "https://openrouter.ai/keys",
        keyPlaceholder = "sk-or-v1-..."
    ),
    CUSTOM(
        displayName = "Custom OpenAI-Compatible",
        shortName = "Custom",
        keyUrl = "https://ollama.com",
        keyPlaceholder = "Optional API key"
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
        ModelOption("gemini-helium", "Gemini Helium", "Latest free coding & agent model"),
        ModelOption("gemini-4-hydrogen", "Gemini 4 Hydrogen", "Strong free Gemini 4 model"),
        ModelOption("gemini-3.8-flash", "Gemini 3.8 Flash", "Smart, fast coding workhorse"),
        ModelOption("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite", "Lightest & highest quota")
    )

    val groq = listOf(
        ModelOption("qwen/qwen3.8-27b", "Qwen 3.8 27B", "Fast open coding model (refresh for live list)"),
        ModelOption("openai/gpt-oss-120b", "GPT-OSS 120B", "Large open reasoning model on Groq"),
        ModelOption("openai/gpt-oss-20b", "GPT-OSS 20B", "Fast lightweight Groq model")
    )

    val openRouter = listOf(
        ModelOption("openrouter/free", "Free Models Router", "Auto-routes to a live \$0 model"),
        ModelOption("z-ai/glm-5.3:free", "GLM 5.3 (free)", "Strong open coding & reasoning"),
        ModelOption("nvidia/nemotron-3-ultra-550b-a55b:free", "Nemotron 3 Ultra (free)", "Large reasoning model"),
        ModelOption("google/gemma-4-31b-it:free", "Gemma 4 31B (free)", "Google open-weights 31B"),
        ModelOption("google/gemma-4-26b-a4b-it:free", "Gemma 4 26B A4B (free)", "Fast MoE open model")
    )

    val custom = listOf(
        ModelOption("qwen2.5-coder:7b", "Ollama Qwen2.5 Coder 7B", "Local unlimited (127.0.0.1:11434/v1)"),
        ModelOption("deepseek-coder", "DeepSeek Coder", "Custom OpenAI-compatible endpoint")
    )
}

data class AppSettings(
    val provider: AiProvider = AiProvider.GEMINI,
    val geminiApiKey: String = "",
    val geminiModel: String = DefaultModels.gemini.first().id,
    val groqApiKey: String = "",
    val groqModel: String = DefaultModels.groq.first().id,
    val openRouterApiKey: String = "",
    val openRouterModel: String = DefaultModels.openRouter.first().id,
    val customBaseUrl: String = "http://127.0.0.1:11434/v1",
    val customApiKey: String = "",
    val customModel: String = DefaultModels.custom.first().id,
    val autoFallbackProviders: Boolean = true,
    val selfRepoFullName: String = "aiidflle-dot/Pocket-coder",
    val githubToken: String = "",
    val themeMode: ThemeMode = ThemeMode.DARK,
    val autoFetchReadRequests: Boolean = true,
    val wordWrapCode: Boolean = false,
    val showLineNumbers: Boolean = true,
    val editorFontSizeSp: Float = 13f
) {
    fun apiKeyFor(target: AiProvider): String = when (target) {
        AiProvider.GEMINI -> geminiApiKey
        AiProvider.GROQ -> groqApiKey
        AiProvider.OPENROUTER -> openRouterApiKey
        AiProvider.CUSTOM -> customApiKey
    }

    fun modelFor(target: AiProvider): String = when (target) {
        AiProvider.GEMINI -> geminiModel
        AiProvider.GROQ -> groqModel
        AiProvider.OPENROUTER -> openRouterModel
        AiProvider.CUSTOM -> customModel
    }

    fun isProviderConfigured(target: AiProvider): Boolean = when (target) {
        AiProvider.GEMINI -> geminiApiKey.isNotBlank()
        AiProvider.GROQ -> groqApiKey.isNotBlank()
        AiProvider.OPENROUTER -> openRouterApiKey.isNotBlank()
        AiProvider.CUSTOM -> customBaseUrl.isNotBlank() && customModel.isNotBlank() &&
            (customApiKey.isNotBlank() || customBaseUrl.contains("127.0.0.1") || customBaseUrl.contains("localhost"))
    }

    val activeApiKey: String get() = apiKeyFor(provider)
    val activeModel: String get() = modelFor(provider)
    val configuredProviderCount: Int get() = AiProvider.entries.count { isProviderConfigured(it) }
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
    val type: String,
    val size: Long,
    val sha: String
) {
    val isDirectory: Boolean get() = type == "dir"
}

data class GitHubWorkflowRun(
    val id: Long,
    val name: String,
    val headBranch: String,
    val headSha: String,
    val status: String, // queued, in_progress, completed
    val conclusion: String?, // success, failure, cancelled, etc.
    val htmlUrl: String,
    val createdAt: String,
    val workflowId: Long,
    val displayTitle: String
)

data class GitHubArtifact(
    val id: Long,
    val name: String,
    val sizeBytes: Long,
    val expired: Boolean
)

data class RepoFile(
    val owner: String,
    val repo: String,
    val branch: String,
    val path: String,
    val content: String,
    val sha: String?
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
    val modelUsed: String? = null,
    val isError: Boolean = false
)

data class ParsedAiResponse(
    val prose: String,
    val changes: List<ProposedChange>,
    val readRequests: List<String>,
    val suggestedCommitMessage: String?
)

data class AiReply(
    val text: String,
    val provider: AiProvider,
    val model: String,
    val usedFallback: Boolean = false
)

data class CommitResult(
    val shortSha: String,
    val fileShas: Map<String, String> = emptyMap(),
    val pullRequestUrl: String? = null
)

enum class EditorSource {
    LOCAL,
    GITHUB
}

data class EditorDocument(
    val id: String,
    val source: EditorSource,
    val title: String,
    val path: String,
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
