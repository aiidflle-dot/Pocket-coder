package com.pocketcoder.app.data.remote

import com.pocketcoder.app.data.model.AiProvider
import com.pocketcoder.app.data.model.AppSettings
import com.pocketcoder.app.data.model.ChatMessage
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

/**
 * Direct client for free-tier Google Gemini API and OpenRouter free models.
 * Sends API keys strictly via HTTP headers directly from the device to the selected provider.
 */
class AiApiClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun sendChat(
        settings: AppSettings,
        history: List<ChatMessage>,
        repoContextSummary: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val apiKey = settings.activeApiKey.trim()
            if (apiKey.isEmpty()) {
                throw IllegalStateException("Add a free ${settings.provider.displayName} API key in Settings first.")
            }
            val model = settings.activeModel.trim()
            if (model.isEmpty()) {
                throw IllegalStateException("Select or enter a model ID in Settings.")
            }
            val systemPrompt = buildSystemPrompt(repoContextSummary)
            when (settings.provider) {
                AiProvider.GEMINI -> callGemini(apiKey, model, systemPrompt, history)
                AiProvider.OPENROUTER -> callOpenRouter(apiKey, model, systemPrompt, history)
            }
        }
    }

    suspend fun testConnection(settings: AppSettings): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val apiKey = settings.activeApiKey.trim()
            if (apiKey.isEmpty()) throw IllegalStateException("Paste an API key first.")
            val model = settings.activeModel.trim()
            val probe = listOf(
                ChatMessage(
                    id = "probe",
                    role = MessageRole.USER,
                    text = "Reply with OK only.",
                    timestampMs = System.currentTimeMillis()
                )
            )
            val reply = when (settings.provider) {
                AiProvider.GEMINI -> callGemini(apiKey, model, "Respond concisely.", probe)
                AiProvider.OPENROUTER -> callOpenRouter(apiKey, model, "Respond concisely.", probe)
            }
            "Connected to $model (${reply.take(40).trim()})"
        }
    }

    suspend fun fetchModels(provider: AiProvider, apiKey: String): Result<List<ModelOption>> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (provider) {
                    AiProvider.GEMINI -> fetchGeminiModels(apiKey.trim())
                    AiProvider.OPENROUTER -> fetchOpenRouterFreeModels()
                }
            }
        }

    private fun callGemini(
        apiKey: String,
        model: String,
        systemPrompt: String,
        history: List<ChatMessage>
    ): String {
        val cleanModel = model.removePrefix("models/")
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent"

        val contents = buildJsonArray {
            history
                .filter { it.role != MessageRole.SYSTEM && !it.isError }
                .takeLast(16)
                .forEach { msg ->
                    val role = if (msg.role == MessageRole.ASSISTANT) "model" else "user"
                    add(
                        buildJsonObject {
                            put("role", role)
                            put(
                                "parts",
                                buildJsonArray {
                                    add(buildJsonObject { put("text", formatHistoryMessage(msg)) })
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
                throw IOException(formatProviderError("Gemini", response.code, body))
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

    private fun callOpenRouter(
        apiKey: String,
        model: String,
        systemPrompt: String,
        history: List<ChatMessage>
    ): String {
        val url = "https://openrouter.ai/api/v1/chat/completions"

        val messages = buildJsonArray {
            add(
                buildJsonObject {
                    put("role", "system")
                    put("content", systemPrompt)
                }
            )
            history
                .filter { it.role != MessageRole.SYSTEM && !it.isError }
                .takeLast(16)
                .forEach { msg ->
                    val role = if (msg.role == MessageRole.ASSISTANT) "assistant" else "user"
                    add(
                        buildJsonObject {
                            put("role", role)
                            put("content", formatHistoryMessage(msg))
                        }
                    )
                }
        }

        val payload = buildJsonObject {
            put("model", model)
            put("messages", messages)
            put("max_tokens", 8192)
        }

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .header("HTTP-Referer", "https://github.com/pocketcoder-android")
            .header("X-Title", "PocketCoder Android")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException(formatProviderError("OpenRouter", response.code, body))
            }
            val root = json.parseToJsonElement(body).jsonObject
            val choices = root["choices"]?.jsonArray
            if (choices.isNullOrEmpty()) {
                val err = root["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
                throw IOException(err ?: "OpenRouter returned no choices.")
            }
            val contentElement = choices[0].jsonObject["message"]?.jsonObject?.get("content")
            val text = when (contentElement) {
                is JsonArray -> contentElement.mapNotNull {
                    it.jsonObject["text"]?.jsonPrimitive?.contentOrNull
                }.joinToString("")
                else -> contentElement?.jsonPrimitive?.contentOrNull.orEmpty()
            }
            if (text.isBlank()) throw IOException("OpenRouter returned blank text.")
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
                throw IOException(formatProviderError("Gemini", response.code, body))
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
                // Skip specialized audio/TTS/embedding/image-only variants for coding chat.
                if (id.contains("tts") || id.contains("embedding") || id.contains("imagen") || id.contains("aqa")) {
                    return@mapNotNull null
                }
                val display = obj["displayName"]?.jsonPrimitive?.contentOrNull ?: id
                ModelOption(id = id, label = display, subtitle = id)
            }.sortedByDescending { it.id.contains("flash") || it.id.contains("helium") }
        }
    }

    private fun fetchOpenRouterFreeModels(): List<ModelOption> {
        val request = Request.Builder()
            .url("https://openrouter.ai/api/v1/models")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException(formatProviderError("OpenRouter", response.code, body))
            }
            val data = json.parseToJsonElement(body).jsonObject["data"]?.jsonArray
                ?: return emptyList()
            val freeModels = data.mapNotNull { elem ->
                val obj = elem.jsonObject
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val pricing = obj["pricing"]?.jsonObject
                val promptPrice = pricing?.get("prompt")?.jsonPrimitive?.contentOrNull
                val compPrice = pricing?.get("completion")?.jsonPrimitive?.contentOrNull
                val isFree = id == "openrouter/free" ||
                    id.endsWith(":free") ||
                    (promptPrice == "0" && compPrice == "0")
                if (!isFree) return@mapNotNull null
                val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: id
                val ctx = obj["context_length"]?.jsonPrimitive?.contentOrNull
                val subtitle = if (ctx != null) "$id · ${formatContext(ctx)}" else id
                ModelOption(id = id, label = name, subtitle = subtitle)
            }.sortedWith(
                compareByDescending<ModelOption> { it.id == "openrouter/free" }
                    .thenBy { it.label.lowercase() }
            )
            return freeModels
        }
    }

    private fun formatHistoryMessage(msg: ChatMessage): String {
        if (msg.role == MessageRole.ASSISTANT && msg.proposedChanges.isNotEmpty()) {
            val summary = msg.proposedChanges.joinToString(", ") { "${it.action.name.lowercase()}:${it.path}" }
            return "${msg.text}\n[Proposed changes: $summary]"
        }
        return msg.text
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
            401 -> "Check that your $provider API key is valid and copied completely."
            402 -> "Selected model may require credits. Switch to a free-tier model or openrouter/free."
            403 -> "Access denied. Verify your API key permissions or region availability."
            404 -> "Model not found or retired. Tap 'Refresh Models' in Settings."
            429 -> "Free-tier rate limit reached. Wait a moment or switch to a Lite/alternate free model."
            else -> null
        }
        return buildString {
            append("$provider HTTP $code")
            if (!apiMessage.isNullOrBlank()) append(": $apiMessage")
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
}
