package com.pocketcoder.app.data.remote

import android.util.Base64
import com.pocketcoder.app.data.model.ChangeAction
import com.pocketcoder.app.data.model.CommitResult
import com.pocketcoder.app.data.model.GitHubArtifact
import com.pocketcoder.app.data.model.GitHubBranch
import com.pocketcoder.app.data.model.GitHubContentItem
import com.pocketcoder.app.data.model.GitHubRepo
import com.pocketcoder.app.data.model.GitHubUser
import com.pocketcoder.app.data.model.GitHubWorkflowRun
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
import java.util.concurrent.TimeUnit

/**
 * GitHub REST API v3 client supporting repo creation & browsing, blob fallback for >1MB files,
 * slash-safe branch refs, atomic multi-file commits with SHA tracking, PR creation,
 * and GitHub Actions CI monitoring + failed log retrieval.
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
                    scopes = response.header("X-OAuth-Scopes")?.takeIf { it.isNotBlank() } ?: "fine-grained / scoped"
                )
            }
        }
    }

    suspend fun listRepos(token: String): Result<List<GitHubRepo>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = requireToken(token)
            val all = mutableListOf<GitHubRepo>()
            for (page in 1..2) {
                val url = "$apiBase/user/repos?sort=updated&per_page=100&page=$page&affiliation=owner,collaborator,organization_member"
                val request = baseRequest(url, clean).get().build()
                val batch = client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) throw IOException(formatError(response.code, body))
                    json.parseToJsonElement(body).jsonArray.map { parseRepo(it.jsonObject) }
                }
                all.addAll(batch)
                if (batch.size < 100) break
            }
            all
        }
    }

    suspend fun createRepo(
        token: String,
        name: String,
        description: String,
        isPrivate: Boolean,
        autoInit: Boolean = true
    ): Result<GitHubRepo> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = requireToken(token)
            val cleanName = name.trim()
            if (cleanName.isEmpty()) throw IllegalArgumentException("Repository name cannot be empty.")
            val payload = buildJsonObject {
                put("name", cleanName)
                if (description.isNotBlank()) put("description", description.trim())
                put("private", isPrivate)
                put("auto_init", autoInit)
            }
            val request = baseRequest("$apiBase/user/repos", clean)
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IOException(formatError(response.code, body))
                parseRepo(json.parseToJsonElement(body).jsonObject)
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
                    json.parseToJsonElement(body).jsonArray.map { elem ->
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
                json.parseToJsonElement(body).jsonArray.mapNotNull { elem ->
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
            val clean = token.trim()
            // Resolve commit SHA first so branch names containing '/' work reliably.
            val refOrSha = runCatching { getBranchHeadSha(clean, owner, repo, branch) }
                .getOrDefault(branch)
            val url = "$apiBase/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/git/trees/${encodeSegment(refOrSha)}?recursive=1"
            val request = baseRequest(url, clean).get().build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.code == 404 || response.code == 409) {
                    return@runCatching emptyList()
                }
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
            val clean = token.trim()
            val url = "$apiBase/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/contents/${encodePath(path)}?ref=${encodeSegment(branch)}"
            val request = baseRequest(url, clean).get().build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IOException(formatError(response.code, body))
                val obj = json.parseToJsonElement(body).jsonObject
                val sha = obj["sha"]?.jsonPrimitive?.contentOrNull
                val encoding = obj["encoding"]?.jsonPrimitive?.contentOrNull
                val rawContent = obj["content"]?.jsonPrimitive?.contentOrNull

                val decoded = when {
                    rawContent != null && encoding == "base64" && rawContent.isNotEmpty() -> {
                        decodeBase64Text(rawContent, path)
                    }
                    encoding == "none" && !sha.isNullOrBlank() -> {
                        readBlobText(clean, owner, repo, sha, path)
                    }
                    rawContent != null && rawContent.isNotEmpty() -> {
                        decodeBase64Text(rawContent, path)
                    }
                    else -> ""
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

    private fun readBlobText(token: String, owner: String, repo: String, sha: String, path: String): String {
        val url = "$apiBase/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/git/blobs/${encodeSegment(sha)}"
        return client.newCall(baseRequest(url, token).get().build()).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException(formatError(response.code, body))
            val obj = json.parseToJsonElement(body).jsonObject
            val encoded = obj["content"]?.jsonPrimitive?.contentOrNull.orEmpty()
            decodeBase64Text(encoded, path)
        }
    }

    suspend fun readFileIfExists(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        path: String
    ): RepoFile? = withContext(Dispatchers.IO) {
        readFile(token, owner, repo, branch, path).getOrNull()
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

    suspend fun createPullRequest(
        token: String,
        owner: String,
        repo: String,
        headBranch: String,
        baseBranch: String,
        title: String,
        bodyText: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = requireToken(token)
            val url = "$apiBase/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/pulls"
            val payload = buildJsonObject {
                put("title", title.trim().ifBlank { "Changes from PocketCoder" })
                put("body", bodyText)
                put("head", headBranch)
                put("base", baseBranch)
            }
            val request = baseRequest(url, clean)
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IOException(formatError(response.code, body))
                json.parseToJsonElement(body).jsonObject["html_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
            }
        }
    }

    suspend fun commitChanges(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        message: String,
        changes: List<ProposedChange>
    ): Result<CommitResult> = withContext(Dispatchers.IO) {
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

    // -------------------------------------------------------------------------
    // GitHub Actions CI (for self-improvement & automated APK build loops)
    // -------------------------------------------------------------------------

    suspend fun listWorkflowRuns(
        token: String,
        owner: String,
        repo: String
    ): Result<List<GitHubWorkflowRun>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "$apiBase/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/actions/runs?per_page=15"
            val request = baseRequest(url, token.trim()).get().build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IOException(formatError(response.code, body))
                val runs = json.parseToJsonElement(body).jsonObject["workflow_runs"]?.jsonArray
                    ?: return@runCatching emptyList()
                runs.map { elem ->
                    val obj = elem.jsonObject
                    GitHubWorkflowRun(
                        id = obj["id"]?.jsonPrimitive?.longOrNull ?: 0L,
                        name = obj["name"]?.jsonPrimitive?.contentOrNull ?: "Workflow",
                        headBranch = obj["head_branch"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        headSha = obj["head_sha"]?.jsonPrimitive?.contentOrNull?.take(7).orEmpty(),
                        status = obj["status"]?.jsonPrimitive?.contentOrNull ?: "unknown",
                        conclusion = obj["conclusion"]?.jsonPrimitive?.contentOrNull,
                        htmlUrl = obj["html_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        createdAt = obj["created_at"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        workflowId = obj["workflow_id"]?.jsonPrimitive?.longOrNull ?: 0L,
                        displayTitle = obj["display_title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    )
                }
            }
        }
    }

    suspend fun listRunArtifacts(
        token: String,
        owner: String,
        repo: String,
        runId: Long
    ): Result<List<GitHubArtifact>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "$apiBase/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/actions/runs/$runId/artifacts"
            val request = baseRequest(url, token.trim()).get().build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IOException(formatError(response.code, body))
                val artifacts = json.parseToJsonElement(body).jsonObject["artifacts"]?.jsonArray
                    ?: return@runCatching emptyList()
                artifacts.map { elem ->
                    val obj = elem.jsonObject
                    GitHubArtifact(
                        id = obj["id"]?.jsonPrimitive?.longOrNull ?: 0L,
                        name = obj["name"]?.jsonPrimitive?.contentOrNull ?: "artifact",
                        sizeBytes = obj["size_in_bytes"]?.jsonPrimitive?.longOrNull ?: 0L,
                        expired = obj["expired"]?.jsonPrimitive?.booleanOrNull ?: false
                    )
                }
            }
        }
    }

    suspend fun triggerWorkflowDispatch(
        token: String,
        owner: String,
        repo: String,
        workflowId: Long,
        ref: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = requireToken(token)
            val url = "$apiBase/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/actions/workflows/$workflowId/dispatches"
            val payload = buildJsonObject { put("ref", ref) }
            client.newCall(baseRequest(url, clean).post(payload.toString().toRequestBody(jsonMedia)).build())
                .execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) throw IOException(formatError(response.code, body))
                }
        }
    }

    suspend fun rerunFailedJobs(
        token: String,
        owner: String,
        repo: String,
        runId: Long
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = requireToken(token)
            val url = "$apiBase/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/actions/runs/$runId/rerun-failed-jobs"
            client.newCall(baseRequest(url, clean).post("{}".toRequestBody(jsonMedia)).build())
                .execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) throw IOException(formatError(response.code, body))
                }
        }
    }

    suspend fun fetchFailedRunLogExcerpt(
        token: String,
        owner: String,
        repo: String,
        runId: Long
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = requireToken(token)
            val jobsUrl = "$apiBase/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/actions/runs/$runId/jobs"
            val failedJobId = client.newCall(baseRequest(jobsUrl, clean).get().build()).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IOException(formatError(response.code, body))
                val jobs = json.parseToJsonElement(body).jsonObject["jobs"]?.jsonArray
                    ?: throw IOException("No jobs found for run $runId")
                val target = jobs.firstOrNull {
                    it.jsonObject["conclusion"]?.jsonPrimitive?.contentOrNull == "failure"
                } ?: jobs.firstOrNull()
                    ?: throw IOException("No job details found.")
                target.jsonObject["id"]?.jsonPrimitive?.longOrNull
                    ?: throw IOException("Job ID missing.")
            }

            val logUrl = "$apiBase/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/actions/jobs/$failedJobId/logs"
            client.newCall(baseRequest(logUrl, clean).get().build()).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IOException(formatError(response.code, raw))
                val lines = raw.lines()
                lines.takeLast(120).joinToString("\n").take(10_000)
            }
        }
    }

    // -------------------------------------------------------------------------
    // Commit internals
    // -------------------------------------------------------------------------

    private fun commitSingleChange(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        message: String,
        change: ProposedChange
    ): CommitResult {
        val url = "$apiBase/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/contents/${encodePath(change.path)}"
        // Always check for existing file SHA if missing so consecutive commits never 422.
        val resolvedSha = if (!change.originalSha.isNullOrBlank()) {
            change.originalSha
        } else {
            fetchFileShaOrNull(token, owner, repo, branch, change.path)
        }

        return when (change.action) {
            ChangeAction.WRITE -> {
                val base64 = Base64.encodeToString(
                    change.newContent.toByteArray(Charsets.UTF_8),
                    Base64.NO_WRAP
                )
                val payload = buildJsonObject {
                    put("message", message)
                    put("content", base64)
                    put("branch", branch)
                    if (!resolvedSha.isNullOrBlank()) {
                        put("sha", resolvedSha)
                    }
                }
                val request = baseRequest(url, token)
                    .put(payload.toString().toRequestBody(jsonMedia))
                    .build()
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) throw IOException(formatError(response.code, body))
                    val obj = json.parseToJsonElement(body).jsonObject
                    val commitSha = obj["commit"]?.jsonObject?.get("sha")?.jsonPrimitive?.contentOrNull?.take(7) ?: "committed"
                    val newFileSha = obj["content"]?.jsonObject?.get("sha")?.jsonPrimitive?.contentOrNull
                    val shaMap = if (!newFileSha.isNullOrBlank()) mapOf(change.path to newFileSha) else emptyMap()
                    CommitResult(shortSha = commitSha, fileShas = shaMap)
                }
            }
            ChangeAction.DELETE -> {
                val sha = resolvedSha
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
                    val commitSha = json.parseToJsonElement(body).jsonObject["commit"]
                        ?.jsonObject?.get("sha")?.jsonPrimitive?.contentOrNull?.take(7) ?: "deleted"
                    CommitResult(shortSha = commitSha)
                }
            }
        }
    }

    private fun fetchFileShaOrNull(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        path: String
    ): String? {
        val url = "$apiBase/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/contents/${encodePath(path)}?ref=${encodeSegment(branch)}"
        return runCatching {
            client.newCall(baseRequest(url, token).get().build()).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string().orEmpty()
                json.parseToJsonElement(body).jsonObject["sha"]?.jsonPrimitive?.contentOrNull
            }
        }.getOrNull()
    }

    private fun commitAtomicBatch(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        message: String,
        changes: List<ProposedChange>
    ): CommitResult {
        val repoBase = "$apiBase/repos/${encodeSegment(owner)}/${encodeSegment(repo)}"
        val headCommitSha = getBranchHeadSha(token, owner, repo, branch)

        val baseTreeSha = client.newCall(
            baseRequest("$repoBase/git/commits/$headCommitSha", token).get().build()
        ).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException(formatError(response.code, body))
            json.parseToJsonElement(body).jsonObject["tree"]
                ?.jsonObject?.get("sha")?.jsonPrimitive?.contentOrNull
                ?: throw IOException("Could not resolve base tree SHA")
        }

        val newFileShas = mutableMapOf<String, String>()
        val treeEntries = buildJsonArray {
            for (change in changes) {
                when (change.action) {
                    ChangeAction.WRITE -> {
                        val blobSha = createBlob(token, repoBase, change.newContent)
                        newFileShas[change.path] = blobSha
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

        return CommitResult(shortSha = newCommitSha.take(7), fileShas = newFileShas)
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
            .header("User-Agent", "PocketCoder-Android/2.0")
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

    private fun decodeBase64Text(encoded: String, path: String): String {
        val bytes = Base64.decode(encoded.replace("\n", "").replace("\r", ""), Base64.DEFAULT)
        if (looksBinary(bytes)) {
            throw IOException("'$path' appears to be a binary file and cannot be opened in the text editor.")
        }
        return String(bytes, Charsets.UTF_8)
    }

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
            403 -> "Insufficient permissions or rate limit. Ensure PAT has 'repo' and 'workflow' scopes."
            404 -> "Repository, branch, or file not found (or PAT lacks access to private repo)."
            409 -> "Conflict on branch. Reload the file before committing."
            422 -> "Validation failed (branch/repo may already exist or file SHA is outdated)."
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

    private fun looksBinary(bytes: ByteArray): Boolean =
        bytes.take(1024).any { it == 0.toByte() }
}
