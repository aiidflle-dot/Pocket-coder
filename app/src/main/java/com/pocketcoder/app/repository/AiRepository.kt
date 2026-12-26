package com.pocketcoder.app.repository

import com.pocketcoder.app.data.remote.AiApiClient
import com.pocketcoder.app.domain.AiResponse

interface AiRepository {
    suspend fun getResponse(prompt: String): AiResponse
}

class AiRepositoryImpl(
    private val apiClient: AiApiClient
) : AiRepository {
    override suspend fun getResponse(prompt: String): AiResponse {
        return apiClient.getResponse(prompt)
    }
}
