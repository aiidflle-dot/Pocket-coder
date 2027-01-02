package com.pocketcoder.app.data.remote

import com.pocketcoder.app.data.model.AiProvider
import com.pocketcoder.app.data.model.AppSettings
import com.pocketcoder.app.data.model.ChatMessage
import com.pocketcoder.app.data.model.MessageRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiApiClientTest {

    private fun msg(role: MessageRole, text: String, isError: Boolean = false) = ChatMessage(
        id = "$role-$text",
        role = role,
        text = text,
        timestampMs = 0L,
        isError = isError
    )

    @Test
    fun normalizeDropsLeadingAssistantAndMergesConsecutiveSameRole() {
        val history = listOf(
            msg(MessageRole.ASSISTANT, "orphan greeting"),
            msg(MessageRole.USER, "first"),
            msg(MessageRole.ASSISTANT, "failed", isError = true),
            msg(MessageRole.USER, "second"),
            msg(MessageRole.ASSISTANT, "answer")
        )
        val turns = AiApiClient.normalizeConversationTurns(history)
        assertEquals(2, turns.size)
        assertEquals(MessageRole.USER, turns[0].role)
        assertTrue(turns[0].text.contains("first"))
        assertTrue(turns[0].text.contains("second"))
        assertEquals(MessageRole.ASSISTANT, turns[1].role)
        assertEquals("answer", turns[1].text)
    }

    @Test
    fun candidateChainRotatesAcrossConfiguredProvidersWhenFallbackEnabled() {
        val settings = AppSettings(
            provider = AiProvider.GEMINI,
            geminiApiKey = "gem-key",
            geminiModel = "gemini-helium",
            groqApiKey = "groq-key",
            groqModel = "qwen/qwen3.8-27b",
            openRouterApiKey = "or-key",
            openRouterModel = "openrouter/free",
            autoFallbackProviders = true
        )
        val chain = AiApiClient().buildCandidateChain(settings)
        assertEquals(AiProvider.GEMINI to "gemini-helium", chain.first())
        assertTrue(chain.any { it.first == AiProvider.GROQ })
        assertTrue(chain.any { it.first == AiProvider.OPENROUTER })
    }

    @Test
    fun candidateChainStaysSingleProviderWhenFallbackDisabled() {
        val settings = AppSettings(
            provider = AiProvider.GEMINI,
            geminiApiKey = "gem-key",
            geminiModel = "gemini-helium",
            groqApiKey = "groq-key",
            autoFallbackProviders = false
        )
        val chain = AiApiClient().buildCandidateChain(settings)
        assertEquals(listOf(AiProvider.GEMINI to "gemini-helium"), chain)
    }
}
