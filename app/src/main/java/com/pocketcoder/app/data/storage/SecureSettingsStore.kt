package com.pocketcoder.app.data.storage

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.pocketcoder.app.data.model.AiProvider
import com.pocketcoder.app.data.model.AppSettings
import com.pocketcoder.app.data.model.ChatMessage
import com.pocketcoder.app.data.model.DefaultModels
import com.pocketcoder.app.data.model.ThemeMode
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Persists app settings locally and encrypts all API keys and GitHub PAT using
 * hardware-backed Android Keystore AES-256-GCM. Also keeps saved chat history compact.
 */
class SecureSettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun loadSettings(): AppSettings {
        val provider = runCatching {
            AiProvider.valueOf(prefs.getString(KEY_PROVIDER, AiProvider.GEMINI.name) ?: AiProvider.GEMINI.name)
        }.getOrDefault(AiProvider.GEMINI)

        val themeMode = runCatching {
            ThemeMode.valueOf(prefs.getString(KEY_THEME_MODE, ThemeMode.DARK.name) ?: ThemeMode.DARK.name)
        }.getOrDefault(ThemeMode.DARK)

        return AppSettings(
            provider = provider,
            geminiApiKey = decrypt(prefs.getString(KEY_GEMINI_API_KEY, null)),
            geminiModel = prefs.getString(KEY_GEMINI_MODEL, DefaultModels.gemini.first().id)
                ?.takeIf { it.isNotBlank() } ?: DefaultModels.gemini.first().id,
            groqApiKey = decrypt(prefs.getString(KEY_GROQ_API_KEY, null)),
            groqModel = prefs.getString(KEY_GROQ_MODEL, DefaultModels.groq.first().id)
                ?.takeIf { it.isNotBlank() } ?: DefaultModels.groq.first().id,
            openRouterApiKey = decrypt(prefs.getString(KEY_OPENROUTER_API_KEY, null)),
            openRouterModel = prefs.getString(KEY_OPENROUTER_MODEL, DefaultModels.openRouter.first().id)
                ?.takeIf { it.isNotBlank() } ?: DefaultModels.openRouter.first().id,
            customBaseUrl = prefs.getString(KEY_CUSTOM_BASE_URL, "http://127.0.0.1:11434/v1")
                ?.takeIf { it.isNotBlank() } ?: "http://127.0.0.1:11434/v1",
            customApiKey = decrypt(prefs.getString(KEY_CUSTOM_API_KEY, null)),
            customModel = prefs.getString(KEY_CUSTOM_MODEL, DefaultModels.custom.first().id)
                ?.takeIf { it.isNotBlank() } ?: DefaultModels.custom.first().id,
            autoFallbackProviders = prefs.getBoolean(KEY_AUTO_FALLBACK, true),
            selfRepoFullName = prefs.getString(KEY_SELF_REPO, "aiidflle-dot/Pocket-coder")
                ?.takeIf { it.isNotBlank() } ?: "aiidflle-dot/Pocket-coder",
            githubToken = decrypt(prefs.getString(KEY_GITHUB_TOKEN, null)),
            themeMode = themeMode,
            autoFetchReadRequests = prefs.getBoolean(KEY_AUTO_FETCH_READS, true),
            wordWrapCode = prefs.getBoolean(KEY_WORD_WRAP, false),
            showLineNumbers = prefs.getBoolean(KEY_SHOW_LINE_NUMBERS, true),
            editorFontSizeSp = prefs.getFloat(KEY_FONT_SIZE, 13f).coerceIn(10f, 20f)
        )
    }

    fun saveSettings(settings: AppSettings) {
        prefs.edit()
            .putString(KEY_PROVIDER, settings.provider.name)
            .putString(KEY_GEMINI_API_KEY, encrypt(settings.geminiApiKey.trim()))
            .putString(KEY_GEMINI_MODEL, settings.geminiModel.trim())
            .putString(KEY_GROQ_API_KEY, encrypt(settings.groqApiKey.trim()))
            .putString(KEY_GROQ_MODEL, settings.groqModel.trim())
            .putString(KEY_OPENROUTER_API_KEY, encrypt(settings.openRouterApiKey.trim()))
            .putString(KEY_OPENROUTER_MODEL, settings.openRouterModel.trim())
            .putString(KEY_CUSTOM_BASE_URL, settings.customBaseUrl.trim())
            .putString(KEY_CUSTOM_API_KEY, encrypt(settings.customApiKey.trim()))
            .putString(KEY_CUSTOM_MODEL, settings.customModel.trim())
            .putBoolean(KEY_AUTO_FALLBACK, settings.autoFallbackProviders)
            .putString(KEY_SELF_REPO, settings.selfRepoFullName.trim())
            .putString(KEY_GITHUB_TOKEN, encrypt(settings.githubToken.trim()))
            .putString(KEY_THEME_MODE, settings.themeMode.name)
            .putBoolean(KEY_AUTO_FETCH_READS, settings.autoFetchReadRequests)
            .putBoolean(KEY_WORD_WRAP, settings.wordWrapCode)
            .putBoolean(KEY_SHOW_LINE_NUMBERS, settings.showLineNumbers)
            .putFloat(KEY_FONT_SIZE, settings.editorFontSizeSp.coerceIn(10f, 20f))
            .apply()
    }

    fun saveLastRepo(fullName: String?, branch: String?) {
        prefs.edit()
            .putString(KEY_LAST_REPO, fullName)
            .putString(KEY_LAST_BRANCH, branch)
            .apply()
    }

    fun loadLastRepo(): Pair<String?, String?> =
        prefs.getString(KEY_LAST_REPO, null) to prefs.getString(KEY_LAST_BRANCH, null)

    fun saveChatHistory(messages: List<ChatMessage>) {
        // Keep last 60 messages and trim bloated originalContent snapshots on older entries
        // so SharedPreferences stays fast even after generating large multi-file apps.
        val trimmed = messages.takeLast(60)
        val compact = trimmed.mapIndexed { idx, msg ->
            val keepFullOriginal = idx >= trimmed.size - 8
            if (keepFullOriginal || msg.proposedChanges.isEmpty()) msg
            else msg.copy(
                proposedChanges = msg.proposedChanges.map { change ->
                    change.copy(originalContent = change.originalContent?.take(4_000))
                }
            )
        }
        runCatching {
            val encoded = json.encodeToString(compact)
            prefs.edit().putString(KEY_CHAT_HISTORY, encoded).apply()
        }
    }

    fun loadChatHistory(): List<ChatMessage> {
        val raw = prefs.getString(KEY_CHAT_HISTORY, null) ?: return emptyList()
        return runCatching {
            json.decodeFromString<List<ChatMessage>>(raw)
        }.getOrDefault(emptyList())
    }

    fun clearSecrets() {
        prefs.edit()
            .remove(KEY_GEMINI_API_KEY)
            .remove(KEY_GROQ_API_KEY)
            .remove(KEY_OPENROUTER_API_KEY)
            .remove(KEY_CUSTOM_API_KEY)
            .remove(KEY_GITHUB_TOKEN)
            .apply()
    }

    fun clearChatHistory() {
        prefs.edit().remove(KEY_CHAT_HISTORY).apply()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    private fun encrypt(plainText: String): String {
        if (plainText.isEmpty()) return ""
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = cipher.iv
            val cipherText = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
            val combined = ByteArray(iv.size + cipherText.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(cipherText, 0, combined, iv.size, cipherText.size)
            ENC_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
        }.getOrDefault("")
    }

    private fun decrypt(stored: String?): String {
        if (stored.isNullOrEmpty() || !stored.startsWith(ENC_PREFIX)) return ""
        return runCatching {
            val combined = Base64.decode(stored.removePrefix(ENC_PREFIX), Base64.NO_WRAP)
            if (combined.size <= GCM_IV_LENGTH) return ""
            val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
            val cipherText = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val spec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), spec)
            String(cipher.doFinal(cipherText), StandardCharsets.UTF_8)
        }.getOrDefault("")
    }

    companion object {
        private const val PREFS_NAME = "pocket_coder_secure_prefs"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "pocket_coder_secrets_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_LENGTH_BITS = 128
        private const val ENC_PREFIX = "enc_v1:"

        private const val KEY_PROVIDER = "provider"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_GEMINI_MODEL = "gemini_model"
        private const val KEY_GROQ_API_KEY = "groq_api_key"
        private const val KEY_GROQ_MODEL = "groq_model"
        private const val KEY_OPENROUTER_API_KEY = "openrouter_api_key"
        private const val KEY_OPENROUTER_MODEL = "openrouter_model"
        private const val KEY_CUSTOM_BASE_URL = "custom_base_url"
        private const val KEY_CUSTOM_API_KEY = "custom_api_key"
        private const val KEY_CUSTOM_MODEL = "custom_model"
        private const val KEY_AUTO_FALLBACK = "auto_fallback_providers"
        private const val KEY_SELF_REPO = "self_repo_full_name"
        private const val KEY_GITHUB_TOKEN = "github_token"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_AUTO_FETCH_READS = "auto_fetch_reads"
        private const val KEY_WORD_WRAP = "word_wrap"
        private const val KEY_SHOW_LINE_NUMBERS = "show_line_numbers"
        private const val KEY_FONT_SIZE = "editor_font_size"
        private const val KEY_LAST_REPO = "last_repo"
        private const val KEY_LAST_BRANCH = "last_branch"
        private const val KEY_CHAT_HISTORY = "chat_history"
    }
}
