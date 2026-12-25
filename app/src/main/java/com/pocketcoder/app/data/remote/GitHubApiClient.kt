package com.pocketcoder.app.data.remote

import android.util.Base64
import com.pocketcoder.app.data.model.ChangeAction
import com.pocketcoder.app.data.model.GitHubBranch
import com.pocketcoder.app.data.model.GitHubContentItem
import com.pocketcoder.app.data.model.GitHubRepo
import com.pocketcoder.app.data.model.GitHubUser
import com.pocketcoder.app.data.model.ProposedChange
import com.pocketcoder.app.data.model.RepoFile
import com.pocketcoder.app.data.model.RepoTreeEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

/**
 * GitHub REST API v3 client supporting repository browsing, file reads,
 * branch creation, single-file commits, and atomic multi-file Git Data API commits.
 */
class GitHubApiClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val apiBase = "https://api.github.com"

    suspend fun verifyToken(token: String): Result<GitHubUser> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = token.trim()
            if (clean.isEmpty()) throw IllegalStateException("Paste a GitHub Personal Access Token first.")
            val request = baseRequest("$apiBase/user", clean).get().build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IOException(formatError(response.code, body))
                val obj = json.parseToJsonElement(body).jsonObject
                GitHubUser(
                    login = obj["login"]?.jsonPrimitive?.contentOrNull ?: "unknown",
                    name = obj["name"]?.jsonPrimitive?.contentOrNull,
                    avatarUrl = obj["avatar_url"]?.jsonPrimitive?.contentOrNull,
                    scopes = response.header("X-OAuth-Scopes") ?: "fine-grained / scoped"
                )
            }
        }
    }

    suspend fun listRepos(token: String): Result<List<GitHubRepo>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = requireToken(token)
            val url = "$apiBase/user/repos?sort=updated&per_page=100&affiliation=owner,collaborator,organization_member"
            val request = baseRequest(url, clean).get().build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IOException(formatError(response.code, body))
                val array = json.parseToJsonElement(body).jsonArray
                array.map { parseRepo(it.jsonObject) }
            }
        }
    }

    suspend fun getRepo(token: String, owner: String, repo: String): Result<GitHubRepo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "$apiBase/repos/${encodeSegment(owner)}/${encodeSegment(repo)}"
                val request = baseRequest(url, token.trim()).get().build()
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) throw IOException(formatError(response.code, body))
                    parseRepo(json.parseToJsonElement(body).jsonObject)
                }
            }
        }

    suspend fun listBranches(token: String, owner: String, repo: String): Result<List<GitHubBranch>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "$apiBase/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/branches?per_page=100"
                val request = baseRequest(url, token.trim()).get().build()
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) throw IOException(formatError(response.code, body))
                    val array = json.parseToJsonElement(body).jsonArray
                    array.map { elem ->
                        val obj = elem.jsonObject
                        GitHubBranch(
                            name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                            commitSha = obj["commit"]?.jsonObject?.get("sha")?.jsonPrimitive?.contentOrNull.orEmpty(),
                            isProtected = obj["protected"]?.jsonPrimitive?.booleanOrNull ?: false
                        )
                    }
                }
            }
        }

    suspend fun listContents(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        path: String
    ): Result<List<GitHubContentItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedPath = if (path.isBlank()) "" else "/${encodePath(path)}"
            val url = "$apiBase/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/contents$encodedPath?ref=${encodeSegment(branch)}"
            val request = baseRequest(url, token.trim()).get().build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.code == 404 && path.isBlank()) {
                    return@runCatching emptyList()
                }
                if (!response.isSuccessful) throw IOException(formatError(response.code, body))
                val array = json.parseToJsonElement(body).jsonArray
                array.mapNotNull { elem ->
                    val obj = elem.jsonObject
                    val type = obj["type"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    if (type != "file" && type != "dir") return@mapNotNull null
                    GitHubContentItem(
                        name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        path = obj["path"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        type = type,
                        size = obj["size"]?.jsonPrimitive?.longOrNull ?: 0L,
                        sha = obj["sha"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    )
                }.sortedWith(compareBy<GitHubContentItem> { !it.isDirectory }.thenBy { it.name.lowercase() })
            }
        }
    }

    suspend fun listTreeFiles(
        token: String,
        owner: String,
        repo: String,
        branch: String
    ): Result<List<RepoTreeEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "$apiBase/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/git/trees/${encodeSegment(branch)}?recursive=1"
            val request = baseRequest(url, token.trim()).get().build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IOException(formatError(response.code, body))
                val tree = json.parseToJsonElement(body).jsonObject["tree"]?.jsonArray
                    ?: return@runCatching emptyList()
                tree.mapNotNull { elem ->
                    val obj = elem.jsonObject
                    if (obj["type"]?.jsonPrimitive?.contentOrNull != "blob") return@mapNotNull null
                    RepoTreeEntry(
                        path = obj["path"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                        size = obj["size"]?.jsonPrimitive?.longOrNull ?: 0L
                    )
                }
            }
        }
    }

    suspend fun readFile(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        path: String
    ): Result<RepoFile> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "$apiBase/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/contents/${encodePath(path)}?ref=${encodeSegment(branch)}"
            val request = baseRequest(url, token.trim()).get().build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IOException(formatError(response.code, body))
                val obj = json.parseToJsonElement(body).jsonObject
                val sha = obj["sha"]?.jsonPrimitive?.contentOrNull
                val encoded = obj["content"]?.jsonPrimitive?.contentOrNull
                val decoded = if (encoded != null) {
                    val bytes = Base64.decode(encoded.replace("\n", "").replace("\r", ""), Base64.DEFAULT)
                    if (looksBinary(bytes)) {
                        throw IOException("'$path' appears to be a binary file and cannot be opened in the text editor.")
                    }
                    String(bytes, StandardCharsets.UTF_8)
                } else {
                    ""
                }
                RepoFile(
                    owner = owner,
                    repo = repo,
                    branch = branch,
                    path = path,
                    content = decoded,
                    sha = sha
                )
            }
        }
    }

    suspend fun readFileIfExists(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        path: String
    ): RepoFile? = withContext(Dispatchers.IO) {
        val url = "$apiBase/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/contents/${encodePath(path)}?ref=${encodeSegment(branch)}"
        val request = baseRequest(url, token.trim()).get().build()
        runCatching {
            client.newCall(request).execute().use { response ->
                if (response.code == 404) return@use null
                if (!response.isSuccessful) return@use null
                val body = response.body?.string().orEmpty()
                val obj = json.parseToJsonElement(body).jsonObject
                val sha = obj["sha"]?.jsonPrimitive?.contentOrNull
                val encoded = obj["content"]?.jsonPrimitive?.contentOrNull ?: ""
                val bytes = Base64.decode(encoded.replace("\n", "").replace("\r", ""), Base64.DEFAULT)
                RepoFile(
                    owner = owner,
                    repo = repo,
                    branch = branch,
                    path = path,
                    content = String(bytes, StandardCharsets.UTF_8),
                    sha = sha
                )
            }
        }.getOrNull()
    }

    suspend fun createBranch(
        token: String,
        owner: String,
        repo: String,
        baseBranch: String,
        newBranchName: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = requireToken(token)
            val baseSha = getBranchHeadSha(clean, owner, repo, baseBranch)
            val url = "$apiBase/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/git/refs"
            val payload = buildJsonObject {
                put("ref", "refs/heads/$newBranchName")
                put("sha", baseSha)
            }
            val request = baseRequest(url, clean)
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IOException(formatError(response.code, body))
                newBranchName
            }
        }
    }

    /**
     * Commits one or more file changes to the target branch.
     * - Single file changes use the Contents API (works even on brand-new empty repositories).
     * - Multi-file changes use the Git Data API to create one atomic commit.
     */
    suspend fun commitChanges(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        message: String,
        changes: List<ProposedChange>
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = requireToken(token)
            if (changes.isEmpty()) throw IllegalArgumentException("No changes to commit.")
            val commitMessage = message.trim().ifBlank { "chore: update files from PocketCoder" }

            if (changes.size == 1) {
                commitSingleChange(clean, owner, repo, branch, commitMessage, changes.first())
            } else {
                commitAtomicBatch(clean, owner, repo, branch, commitMessage, changes)
            }
        }
    }

    private fun commitSingleChange(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        message: String,
        change: ProposedChange
    ): String {
        val url = "$apiBase/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/contents/${encodePath(change.path)}"
        return when (change.action) {
            ChangeAction.WRITE -> {
                val base64 = Base64.encodeToString(
                    change.newContent.toByteArray(StandardCharsets.UTF_8),
                    Base64.NO_WRAP
                )
                val payload = buildJsonObject {
                    put("message", message)
                    put("content", base64)
                    put("branch", branch)
                    if (!change.originalSha.isNullOrBlank()) {
                        put("sha", change.originalSha)
                    }
                }
                val request = baseRequest(url, token)
                    .put(payload.toString().toRequestBody(jsonMedia))
                    .build()
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) throw IOException(formatError(response.code, body))
                    json.parseToJsonElement(body).jsonObject["commit"]
                        ?.jsonObject?.get("sha")?.jsonPrimitive?.contentOrNull?.take(7) ?: "committed"
                }
            }
            ChangeAction.DELETE -> {
                val sha = change.originalSha
                    ?: throw IOException("Missing file SHA required to delete '${change.path}'.")
                val payload = buildJsonObject {
                    put("message", message)
                    put("sha", sha)
                    put("branch", branch)
                }
                val request = baseRequest(url, token)
                    .delete(payload.toString().toRequestBody(jsonMedia))
                    .build()
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) throw IOException(formatError(response.code, body))
                    json.parseToJsonElement(body).jsonObject["commit"]
                        ?.jsonObject?.get("sha")?.jsonPrimitive?.contentOrNull?.take(7) ?: "deleted"
                }
            }
        }
    }

    private fun commitAtomicBatch(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        message: String,
        changes: List<ProposedChange>
    ): String {
        val repoBase = "$apiBase/repos/${encodeSegment(owner)}/${encodeSegment(repo)}"
        val headCommitSha = getBranchHeadSha(token, owner, repo, branch)

        // Fetch base tree SHA
        val baseTreeSha = client.newCall(
            baseRequest("$repoBase/git/commits/$headCommitSha", token).get().build()
        ).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException(formatError(response.code, body))
            json.parseToJsonElement(body).jsonObject["tree"]
                ?.jsonObject?.get("sha")?.jsonPrimitive?.contentOrNull
                ?: throw IOException("Could not resolve base tree SHA")
        }

        // Create tree entries (creating blobs for WRITE entries, null sha for DELETE entries)
        val treeEntries = buildJsonArray {
            for (change in changes) {
                when (change.action) {
                    ChangeAction.WRITE -> {
                        val blobSha = createBlob(token, repoBase, change.newContent)
                        add(
                            buildJsonObject {
                                put("path", change.path)
                                put("mode", "100644")
                                put("type", "blob")
                                put("sha", blobSha)
                            }
                        )
                    }
                    ChangeAction.DELETE -> {
                        add(
                            buildJsonObject {
                                put("path", change.path)
                                put("mode", "100644")
                                put("type", "blob")
                                put("sha", JsonNull)
                            }
                        )
                    }
                }
            }
        }

        // Create new tree
        val treePayload = buildJsonObject {
            put("base_tree", baseTreeSha)
            put("tree", treeEntries)
        }
        val newTreeSha = client.newCall(
            baseRequest("$repoBase/git/trees", token)
                .post(treePayload.toString().toRequestBody(jsonMedia))
                .build()
        ).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException(formatError(response.code, body))
            json.parseToJsonElement(body).jsonObject["sha"]?.jsonPrimitive?.contentOrNull
                ?: throw IOException("GitHub did not return new tree SHA")
        }

        // Create commit
        val commitPayload = buildJsonObject {
            put("message", message)
            put("tree", newTreeSha)
            put("parents", buildJsonArray { add(headCommitSha) })
        }
        val newCommitSha = client.newCall(
            baseRequest("$repoBase/git/commits", token)
                .post(commitPayload.toString().toRequestBody(jsonMedia))
                .build()
        ).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException(formatError(response.code, body))
            json.parseToJsonElement(body).jsonObject["sha"]?.jsonPrimitive?.contentOrNull
                ?: throw IOException("GitHub did not return new commit SHA")
        }

        // Advance branch ref
        val refPayload = buildJsonObject {
            put("sha", newCommitSha)
            put("force", false)
        }
        val encodedBranch = encodePath(branch)
        client.newCall(
            baseRequest("$repoBase/git/refs/heads/$encodedBranch", token)
                .patch(refPayload.toString().toRequestBody(jsonMedia))
                .build()
        ).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException(formatError(response.code, body))
        }

        return newCommitSha.take(7)
    }

    private fun createBlob(token: String, repoBase: String, content: String): String {
        val payload = buildJsonObject {
            put("content", content)
            put("encoding", "utf-8")
        }
        return client.newCall(
            baseRequest("$repoBase/git/blobs", token)
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
        ).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException(formatError(response.code, body))
            json.parseToJsonElement(body).jsonObject["sha"]?.jsonPrimitive?.contentOrNull
                ?: throw IOException("GitHub did not return blob SHA")
        }
    }

    private fun getBranchHeadSha(token: String, owner: String, repo: String, branch: String): String {
        val url = "$apiBase/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/git/ref/heads/${encodePath(branch)}"
        return client.newCall(baseRequest(url, token).get().build()).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException(formatError(response.code, body))
            json.parseToJsonElement(body).jsonObject["object"]
                ?.jsonObject?.get("sha")?.jsonPrimitive?.contentOrNull
                ?: throw IOException("Could not resolve branch HEAD SHA for '$branch'")
        }
    }

    private fun baseRequest(url: String, token: String): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "PocketCoder-Android")
        if (token.isNotBlank()) {
            builder.header("Authorization", "Bearer $token")
        }
        return builder
    }

    private fun parseRepo(obj: JsonObject): GitHubRepo = GitHubRepo(
        id = obj["id"]?.jsonPrimitive?.longOrNull ?: 0L,
        name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        fullName = obj["full_name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        owner = obj["owner"]?.jsonObject?.get("login")?.jsonPrimitive?.contentOrNull.orEmpty(),
        description = obj["description"]?.jsonPrimitive?.contentOrNull,
        defaultBranch = obj["default_branch"]?.jsonPrimitive?.contentOrNull ?: "main",
        isPrivate = obj["private"]?.jsonPrimitive?.booleanOrNull ?: false,
        language = obj["language"]?.jsonPrimitive?.contentOrNull,
        updatedAt = obj["updated_at"]?.jsonPrimitive?.contentOrNull.orEmpty()
    )

    private fun requireToken(token: String): String {
        val clean = token.trim()
        if (clean.isEmpty()) {
            throw IllegalStateException("Add a GitHub Personal Access Token (PAT) in Settings first.")
        }
        return clean
    }

    private fun formatError(code: Int, body: String): String {
        val msg = runCatching {
            (json.parseToJsonElement(body) as? JsonObject)
                ?.get("message")?.jsonPrimitive?.contentOrNull
        }.getOrNull()
        val hint = when (code) {
            401 -> "Invalid or expired GitHub PAT. Update it in Settings."
            403 -> "Insufficient permissions or API rate limit. Ensure PAT has Contents: Read & Write."
            404 -> "Repository, branch, or file not found (or PAT lacks access to private repo)."
            409 -> "Conflict on branch. Pull/reload the file before committing."
            422 -> "Validation failed (branch may already exist or file SHA is outdated)."
            else -> null
        }
        return buildString {
            append("GitHub HTTP $code")
            if (!msg.isNullOrBlank()) append(": $msg")
            if (hint != null) append("\n$hint")
        }
    }

    private fun encodeSegment(segment: String): String =
        URLEncoder.encode(segment, "UTF-8").replace("+", "%20")

    private fun encodePath(path: String): String =
        path.trim('/').split('/').joinToString("/") { encodeSegment(it) }

    private fun looksBinary(bytes: ByteArray): Boolean {
        val sample = bytes.take(1024)
        return sample.any { it == 0.toByte() }
    }
}
