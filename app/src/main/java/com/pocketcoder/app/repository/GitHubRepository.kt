package com.pocketcoder.app.repository

import com.pocketcoder.app.data.remote.GitHubApiClient
import com.pocketcoder.app.domain.GitHubRepo

interface GitHubRepository {
    suspend fun getRepo(owner: String, repo: String): GitHubRepo
}

class GitHubRepositoryImpl(
    private val apiClient: GitHubApiClient
) : GitHubRepository {
    override suspend fun getRepo(owner: String, repo: String): GitHubRepo {
        return apiClient.getRepo(owner, repo)
    }
}
