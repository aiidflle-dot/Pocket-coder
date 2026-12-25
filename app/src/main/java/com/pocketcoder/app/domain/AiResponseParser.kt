package com.pocketcoder.app.domain

import com.pocketcoder.app.data.model.ChangeAction
import com.pocketcoder.app.data.model.ParsedAiResponse
import com.pocketcoder.app.data.model.ProposedChange

/**
 * Parses structured file edit blocks emitted by the AI assistant.
 * Using explicit delimiter tags works reliably across both Gemini free-tier
 * and OpenRouter free models regardless of JSON tool-calling quirks.
 */
object AiResponseParser {

    const val SYSTEM_PROMPT_TEMPLATE = """You are PocketCoder, a concise, expert AI coding assistant running inside an Android smartphone app.
Optimize explanations for small mobile screens: stay direct, clear, and well-structured.

When modifying or creating files in the user's GitHub repository, wrap EACH complete file in this exact format:
<<<FILE path="relative/path/to/file.ext" action="write">>>
<complete updated file contents — no markdown code fences inside, no truncation, no placeholders>
<<<END_FILE>>>

To delete a file:
<<<FILE path="relative/path/to/file.ext" action="delete">>>
<<<END_FILE>>>

If you need to inspect additional files from the active repository before making edits, request them like this:
<<<READ_FILE path="relative/path/to/file.ext">>>

When proposing file changes, include a short conventional commit message:
<<<COMMIT_MSG>>>fix: concise description of change<<<END_COMMIT_MSG>>>

Rules:
- Always output the FULL file content inside write blocks so the app can compute a clean unified diff and commit directly to GitHub.
- Do NOT put triple backticks inside <<<FILE>>> blocks.
- Use relative repository paths with forward slashes only. Never use leading slashes or '..'.
- Keep conversational prose outside the delimiter tags."""

    private val fileBlockRegex = Regex(
        pattern = """<<<FILE\s+path="([^"]+)"(?:\s+action="([^"]+)")?\s*>>>\r?\n?(.*?)<<<END_FILE>>>""",
        options = setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )

    private val readFileRegex = Regex(
        pattern = """<<<READ_FILE\s+path="([^"]+)"\s*>>>""",
        options = setOf(RegexOption.IGNORE_CASE)
    )

    private val commitMsgRegex = Regex(
        pattern = """<<<COMMIT_MSG>>>\s*(.*?)\s*<<<END_COMMIT_MSG>>>""",
        options = setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )

    fun parse(rawText: String): ParsedAiResponse {
        val changes = mutableListOf<ProposedChange>()
        val readRequests = mutableListOf<String>()
        var suggestedCommitMessage: String? = null

        fileBlockRegex.findAll(rawText).forEach { match ->
            val rawPath = match.groupValues[1].trim()
            val safePath = sanitizeRepoPath(rawPath) ?: return@forEach
            val actionStr = match.groupValues[2].trim().lowercase()
            val action = if (actionStr == "delete") ChangeAction.DELETE else ChangeAction.WRITE
            var content = match.groupValues[3]
                .replace("\r\n", "\n")
                .replace("\r", "\n")
            if (content.endsWith("\n")) {
                content = content.dropLast(1)
            }
            // Strip accidental outer markdown fences if a model ignores instructions.
            content = unwrapAccidentalFence(content)
            // Deduplicate by keeping latest block for same path.
            changes.removeAll { it.path == safePath }
            changes.add(
                ProposedChange(
                    path = safePath,
                    action = action,
                    newContent = if (action == ChangeAction.DELETE) "" else content
                )
            )
        }

        readFileRegex.findAll(rawText).forEach { match ->
            val safePath = sanitizeRepoPath(match.groupValues[1].trim()) ?: return@forEach
            if (safePath !in readRequests) {
                readRequests.add(safePath)
            }
        }

        commitMsgRegex.find(rawText)?.let { match ->
            val candidate = match.groupValues[1].trim().lineSequence().firstOrNull()?.trim()
            if (!candidate.isNullOrBlank()) {
                suggestedCommitMessage = candidate.take(120)
            }
        }

        val cleanedProse = rawText
            .replace(fileBlockRegex, "")
            .replace(readFileRegex, "")
            .replace(commitMsgRegex, "")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()

        return ParsedAiResponse(
            prose = cleanedProse,
            changes = changes,
            readRequests = readRequests,
            suggestedCommitMessage = suggestedCommitMessage
        )
    }

    /**
     * Normalizes a repository-relative path and rejects absolute paths or traversal segments.
     */
    fun sanitizeRepoPath(rawPath: String): String? {
        val normalized = rawPath.replace('\\', '/').trim().removePrefix("./")
        if (normalized.isEmpty() || normalized.startsWith("/") || normalized.contains('\u0000')) {
            return null
        }
        val segments = normalized.split('/')
        if (segments.any { it.isEmpty() || it == "." || it == ".." }) {
            return null
        }
        return segments.joinToString("/")
    }

    private fun unwrapAccidentalFence(content: String): String {
        val trimmed = content.trim()
        if (!trimmed.startsWith("```")) return content
        val lines = trimmed.lines()
        if (lines.size >= 3 && lines.last().trim() == "```") {
            return lines.subList(1, lines.lastIndex).joinToString("\n")
        }
        return content
    }
}
