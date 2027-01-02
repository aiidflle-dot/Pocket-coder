package com.pocketcoder.app.data.remote

import com.pocketcoder.app.data.model.AiProvider
import com.pocketcoder.app.data.model.AiReply
import com.pocketcoder.app.data.model.AppSettings
import com.pocketcoder.app.data.model.ChatMessage
import com.pocketcoder.app.data.model.DefaultModels
import com.pocketcoder.app.data.model.MessageRole
import com.pocketcoder.app.data.model.ModelOption
import com.pocketcoder.app.domain.AiResponseParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

data class NormalizedTurn(
    val role: MessageRole,
    val text: String
)

private class ProviderHttpException(
    val code: Int,
    override val message: String
) : IOException(message) {
    val isRetryableFallback: Boolean
        get() = code in setOf(402, 404, 408, 413, 429, 500, 502, 503, 504)
}

/**
 * Direct client supporting Google Gemini Free Tier, Groq Cloud Free Tier,
 * OpenRouter Free Models, and Custom OpenAI-compatible endpoints (including local Ollama).
 * Includes smart auto-fallback across configured providers/models on rate limits (429/503).
 */
class AiApiClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun sendChat(
        settings: AppSettings,
        history: List<ChatMessage>,
        repoContextSummary: String?
    ): Result<AiReply> = withContext(Dispatchers.IO) {
        runCatching {
            val candidates = buildCandidateChain(settings)
            if (candidates.isEmpty()) {
                throw IllegalStateException(
                    "Add a free API key in Settings first (Gemini, Groq, OpenRouter, or a Custom/local endpoint)."
                )
            }
            val systemPrompt = buildSystemPrompt(repoContextSummary)
            val errors = mutableListOf<String>()

            candidates.forEachIndexed { index, (provider, model) ->
                try {
                    val replyText = when (provider) {
                        AiProvider.GEMINI -> callGemini(
                            apiKey = settings.geminiApiKey.trim(),
                            model = model,
                            systemPrompt = systemPrompt,
                            history = history
                        )
                        AiProvider.GROQ -> callOpenAiCompatible(
                            baseUrl = "https://api.groq.com/openai/v1",
                            apiKey = settings.groqApiKey.trim(),
                            model = model,
                            systemPrompt = systemPrompt,
                            history = history,
                            maxTokens = 4096,
                            providerLabel = "Groq",
                            includeOpenRouterHeaders = false
                        )
                        AiProvider.OPENROUTER -> callOpenAiCompatible(
                            baseUrl = "https://openrouter.ai/api/v1",
                            apiKey = settings.openRouterApiKey.trim(),
                            model = model,
                            systemPrompt = systemPrompt,
                            history = history,
                            maxTokens = 8192,
                            providerLabel = "OpenRouter",
                            includeOpenRouterHeaders = true
                        )
                        AiProvider.CUSTOM -> callOpenAiCompatible(
                            baseUrl = settings.customBaseUrl.trim().trimEnd('/'),
                            apiKey = settings.customApiKey.trim(),
                            model = model,
                            systemPrompt = systemPrompt,
                            history = history,
                            maxTokens = 8192,
                            providerLabel = "Custom",
                            includeOpenRouterHeaders = false
                        )
                    }
                    return@runCatching AiReply(
                        text = replyText,
                        provider = provider,
                        model = model,
                        usedFallback = index > 0
                    )
                } catch (e: ProviderHttpException) {
                    errors.add("${provider.shortName}/$model: ${e.message}")
                    if (!settings.autoFallbackProviders || !e.isRetryableFallback) {
                        throw e
                    }
                } catch (e: Exception) {
                    errors.add("${provider.shortName}/$model: ${e.message ?: "error"}")
                    if (!settings.autoFallbackProviders || index == candidates.lastIndex) {
                        throw e
                    }
                }
            }
            throw IOException(
                "All configured AI providers failed:\n" + errors.takeLast(4).joinToString("\n• ", prefix = "• ")
            )
        }
    }

    suspend fun testConnection(settings: AppSettings): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val provider = settings.provider
            if (!settings.isProviderConfigured(provider)) {
                throw IllegalStateException("Configure ${provider.shortName} credentials first.")
            }
            val model = settings.modelFor(provider).trim()
            val probe = listOf(
                ChatMessage(
                    id = "probe",
                    role = MessageRole.USER,
                    text = "Reply with OK only.",
                    timestampMs = System.currentTimeMillis()
                )
            )
            val reply = when (provider) {
                AiProvider.GEMINI -> callGemini(settings.geminiApiKey.trim(), model, "Respond concisely.", probe)
                AiProvider.GROQ -> callOpenAiCompatible(
                    "https://api.groq.com/openai/v1",
                    settings.groqApiKey.trim(),
                    model,
                    "Respond concisely.",
                    probe,
                    256,
                    "Groq",
                    false
                )
                AiProvider.OPENROUTER -> callOpenAiCompatible(
                    "https://openrouter.ai/api/v1",
                    settings.openRouterApiKey.trim(),
                    model,
                    "Respond concisely.",
                    probe,
                    256,
                    "OpenRouter",
                    true
                )
                AiProvider.CUSTOM -> callOpenAiCompatible(
                    settings.customBaseUrl.trim().trimEnd('/'),
                    settings.customApiKey.trim(),
                    model,
                    "Respond concisely.",
                    probe,
                    256,
                    "Custom",
                    false
                )
            }
            "Connected to ${provider.shortName} / $model (${reply.take(40).trim()})"
        }
    }

    suspend fun fetchModels(settings: AppSettings): Result<List<ModelOption>> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (settings.provider) {
                    AiProvider.GEMINI -> fetchGeminiModels(settings.geminiApiKey.trim())
                    AiProvider.GROQ -> fetchOpenAiModels(
                        baseUrl = "https://api.groq.com/openai/v1",
                        apiKey = settings.groqApiKey.trim(),
                        providerLabel = "Groq",
                        filterFreeOnly = false
                    )
                    AiProvider.OPENROUTER -> fetchOpenAiModels(
                        baseUrl = "https://openrouter.ai/api/v1",
                        apiKey = "",
                        providerLabel = "OpenRouter",
                        filterFreeOnly = true
                    )
                    AiProvider.CUSTOM -> fetchOpenAiModels(
                        baseUrl = settings.customBaseUrl.trim().trimEnd('/'),
                        apiKey = settings.customApiKey.trim(),
                        providerLabel = "Custom",
                        filterFreeOnly = false
                    )
                }
            }
        }

    internal fun buildCandidateChain(settings: AppSettings): List<Pair<AiProvider, String>> {
        val chain = mutableListOf<Pair<AiProvider, String>>()
        fun addUnique(provider: AiProvider, model: String) {
            val clean = model.trim()
            if (clean.isEmpty()) return
            val entry = provider to clean
            if (entry !in chain) chain.add(entry)
        }

        val active = settings.provider
        if (settings.isProviderConfigured(active)) {
            addUnique(active, settings.modelFor(active))
        }
        if (!settings.autoFallbackProviders) {
            return chain
        }

        // Secondary free models within the active provider first.
        when (active) {
            AiProvider.GEMINI -> if (settings.isProviderConfigured(AiProvider.GEMINI)) {
                DefaultModels.gemini.forEach { addUnique(AiProvider.GEMINI, it.id) }
            }
            AiProvider.OPENROUTER -> if (settings.isProviderConfigured(AiProvider.OPENROUTER)) {
                addUnique(AiProvider.OPENROUTER, "openrouter/free")
                DefaultModels.openRouter.forEach { addUnique(AiProvider.OPENROUTER, it.id) }
            }
            else -> Unit
        }

        // Then rotate through any other configured provider.
        AiProvider.entries.filter { it != active && settings.isProviderConfigured(it) }.forEach { other ->
            addUnique(other, settings.modelFor(other))
            if (other == AiProvider.GEMINI) {
                addUnique(other, "gemini-3.5-flash-lite")
            } else if (other == AiProvider.OPENROUTER) {
                addUnique(other, "openrouter/free")
            }
        }
        return chain
    }

    private fun callGemini(
        apiKey: String,
        model: String,
        systemPrompt: String,
        history: List<ChatMessage>
    ): String {
        val cleanModel = model.removePrefix("models/")
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent"
        val turns = normalizeConversationTurns(history, maxTurns = 16)
        if (turns.isEmpty()) throw IllegalStateException("No user message to send.")

        val contents = buildJsonArray {
            turns.forEach { turn ->
                val role = if (turn.role == MessageRole.ASSISTANT) "model" else "user"
                add(
                    buildJsonObject {
                        put("role", role)
                        put(
                            "parts",
                            buildJsonArray {
                                add(buildJsonObject { put("text", turn.text) })
                            }
                        )
                    }
                )
            }
        }

        val payload = buildJsonObject {
            put(
                "systemInstruction",
                buildJsonObject {
                    put(
                        "parts",
                        buildJsonArray {
                            add(buildJsonObject { put("text", systemPrompt) })
                        }
                    )
                }
            )
            put("contents", contents)
            put(
                "generationConfig",
                buildJsonObject {
                    put("maxOutputTokens", 8192)
                }
            )
        }

        val request = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw ProviderHttpException(response.code, formatProviderError("Gemini", response.code, body))
            }
            val root = json.parseToJsonElement(body).jsonObject
            val candidates = root["candidates"]?.jsonArray
            if (candidates.isNullOrEmpty()) {
                val blockReason = root["promptFeedback"]?.jsonObject?.get("blockReason")?.jsonPrimitive?.contentOrNull
                throw IOException(blockReason?.let { "Gemini blocked prompt: $it" } ?: "Gemini returned an empty response.")
            }
            val parts = candidates[0].jsonObject["content"]?.jsonObject?.get("parts")?.jsonArray
                ?: throw IOException("Gemini response had no content parts.")
            val text = parts.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                .joinToString("")
            if (text.isBlank()) throw IOException("Gemini returned blank text.")
            return text
        }
    }

    private fun callOpenAiCompatible(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        history: List<ChatMessage>,
        maxTokens: Int,
        providerLabel: String,
        includeOpenRouterHeaders: Boolean
    ): String {
        val cleanBase = baseUrl.trimEnd('/')
        val url = if (cleanBase.endsWith("/chat/completions")) cleanBase else "$cleanBase/chat/completions"
        val turns = normalizeConversationTurns(history, maxTurns = 16)
        if (turns.isEmpty()) throw IllegalStateException("No user message to send.")

        val messages = buildJsonArray {
            add(
                buildJsonObject {
                    put("role", "system")
                    put("content", systemPrompt)
                }
            )
            turns.forEach { turn ->
                val role = if (turn.role == MessageRole.ASSISTANT) "assistant" else "user"
                add(
                    buildJsonObject {
                        put("role", role)
                        put("content", turn.text)
                    }
                )
            }
        }

        val payload = buildJsonObject {
            put("model", model)
            put("messages", messages)
            put("max_tokens", maxTokens)
        }

        val builder = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMedia))
        if (apiKey.isNotBlank()) {
            builder.header("Authorization", "Bearer $apiKey")
        }
        if (includeOpenRouterHeaders) {
            builder.header("HTTP-Referer", "https://github.com/aiidflle-dot/Pocket-coder")
            builder.header("X-Title", "PocketCoder Android")
        }

        client.newCall(builder.build()).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw ProviderHttpException(response.code, formatProviderError(providerLabel, response.code, body))
            }
            val root = json.parseToJsonElement(body).jsonObject
            val choices = root["choices"]?.jsonArray
            if (choices.isNullOrEmpty()) {
                val err = root["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
                throw IOException(err ?: "$providerLabel returned no choices.")
            }
            val contentElement = choices[0].jsonObject["message"]?.jsonObject?.get("content")
            val text = when (contentElement) {
                is JsonArray -> contentElement.mapNotNull {
                    it.jsonObject["text"]?.jsonPrimitive?.contentOrNull
                }.joinToString("")
                else -> contentElement?.jsonPrimitive?.contentOrNull.orEmpty()
            }
            if (text.isBlank()) throw IOException("$providerLabel returned blank text.")
            return text
        }
    }

    private fun fetchGeminiModels(apiKey: String): List<ModelOption> {
        if (apiKey.isEmpty()) throw IllegalStateException("Paste your Gemini API key first to list models.")
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models")
            .header("x-goog-api-key", apiKey)
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw ProviderHttpException(response.code, formatProviderError("Gemini", response.code, body))
            }
            val models = json.parseToJsonElement(body).jsonObject["models"]?.jsonArray
                ?: return emptyList()
            return models.mapNotNull { elem ->
                val obj = elem.jsonObject
                val methods = obj["supportedGenerationMethods"]?.jsonArray
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
                if ("generateContent" !in methods) return@mapNotNull null
                val rawName = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val id = rawName.removePrefix("models/")
                if (id.contains("tts") || id.contains("embedding") || id.contains("imagen") || id.contains("aqa")) {
                    return@mapNotNull null
                }
                val display = obj["displayName"]?.jsonPrimitive?.contentOrNull ?: id
                ModelOption(id = id, label = display, subtitle = id)
            }.sortedWith(
                compareByDescending<ModelOption> {
                    it.id.contains("helium") || it.id.contains("hydrogen") || it.id.contains("3.8-flash")
                }.thenBy { it.id }
            )
        }
    }

    private fun fetchOpenAiModels(
        baseUrl: String,
        apiKey: String,
        providerLabel: String,
        filterFreeOnly: Boolean
    ): List<ModelOption> {
        val url = "${baseUrl.trimEnd('/')}/models"
        val builder = Request.Builder().url(url).get()
        if (apiKey.isNotBlank()) builder.header("Authorization", "Bearer $apiKey")
        client.newCall(builder.build()).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw ProviderHttpException(response.code, formatProviderError(providerLabel, response.code, body))
            }
            val data = json.parseToJsonElement(body).jsonObject["data"]?.jsonArray
                ?: return emptyList()
            return data.mapNotNull { elem ->
                val obj = elem.jsonObject
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                if (filterFreeOnly) {
                    val pricing = obj["pricing"]?.jsonObject
                    val promptPrice = pricing?.get("prompt")?.jsonPrimitive?.contentOrNull
                    val compPrice = pricing?.get("completion")?.jsonPrimitive?.contentOrNull
                    val isFree = id == "openrouter/free" ||
                        id.endsWith(":free") ||
                        (promptPrice == "0" && compPrice == "0")
                    if (!isFree) return@mapNotNull null
                } else {
                    // Filter out audio/whisper/tts/guard models on Groq
                    val lower = id.lowercase()
                    if (lower.contains("whisper") || lower.contains("tts") || lower.contains("guard") || lower.contains("embed")) {
                        return@mapNotNull null
                    }
                }
                val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: id
                val ctx = obj["context_length"]?.jsonPrimitive?.contentOrNull
                    ?: obj["context_window"]?.jsonPrimitive?.contentOrNull
                val subtitle = if (ctx != null) "$id · ${formatContext(ctx)}" else id
                ModelOption(id = id, label = name, subtitle = subtitle)
            }.sortedWith(
                compareByDescending<ModelOption> {
                    it.id == "openrouter/free" || it.id.contains("qwen") || it.id.contains("coder")
                }.thenBy { it.label.lowercase() }
            )
        }
    }

    private fun buildSystemPrompt(repoContextSummary: String?): String = buildString {
        append(AiResponseParser.SYSTEM_PROMPT_TEMPLATE)
        if (!repoContextSummary.isNullOrBlank()) {
            append("\n\n---\nActive workspace context:\n")
            append(repoContextSummary)
        }
    }

    private fun formatProviderError(provider: String, code: Int, body: String): String {
        val apiMessage = runCatching {
            val obj = json.parseToJsonElement(body) as? JsonObject
            obj?.get("error")?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
        }.getOrNull()

        val hint = when (code) {
            401 -> "Check your $provider API key in Settings."
            402 -> "Selected model needs credits. Switch to a free model or enable Auto-Fallback."
            403 -> "Access denied. Check key permissions or region availability."
            404 -> "Model retired or not found. Tap 'Refresh Models' in Settings."
            413 -> "Context too large for this model. Unpin a file or switch to Gemini/OpenRouter."
            429 -> "Rate limit hit. Enable Auto-Fallback with a backup provider in Settings."
            else -> null
        }
        return buildString {
            append("$provider HTTP $code")
            if (!apiMessage.isNullOrBlank()) append(": ${apiMessage.take(180)}")
            if (hint != null) append("\n$hint")
        }
    }

    private fun formatContext(ctxRaw: String): String {
        val tokens = ctxRaw.toLongOrNull() ?: return "$ctxRaw ctx"
        return when {
            tokens >= 1_000_000 -> "${tokens / 1_000_000}M ctx"
            tokens >= 1_000 -> "${tokens / 1_000}K ctx"
            else -> "$tokens ctx"
        }
    }

    companion object {
        /**
         * Ensures chat turns strictly alternate starting with USER (fixes Gemini 400 errors
         * when history slices start with a model turn or errors leave consecutive user turns).
         */
        fun normalizeConversationTurns(
            history: List<ChatMessage>,
            maxTurns: Int = 16
        ): List<NormalizedTurn> {
            val filtered = history
                .filter { it.role != MessageRole.SYSTEM && !it.isError && it.text.isNotBlank() }
                .takeLast(maxTurns)

            val merged = mutableListOf<NormalizedTurn>()
            for (msg in filtered) {
                val role = if (msg.role == MessageRole.ASSISTANT) MessageRole.ASSISTANT else MessageRole.USER
                val formatted = if (role == MessageRole.ASSISTANT && msg.proposedChanges.isNotEmpty()) {
                    val summary = msg.proposedChanges.joinToString(", ") {
                        "${it.action.name.lowercase()}:${it.path}"
                    }
                    "${msg.text}\n[Proposed changes: $summary]"
                } else {
                    msg.text
                }
                if (merged.isEmpty() && role == MessageRole.ASSISTANT) {
                    // Drop leading assistant turn — Gemini requires starting with user.
                    continue
                }
                if (merged.isNotEmpty() && merged.last().role == role) {
                    val prev = merged.removeAt(merged.lastIndex)
                    merged.add(prev.copy(text = "${prev.text}\n\n$formatted"))
                } else {
                    merged.add(NormalizedTurn(role = role, text = formatted))
                }
            }
            return merged
        }
    }
}
