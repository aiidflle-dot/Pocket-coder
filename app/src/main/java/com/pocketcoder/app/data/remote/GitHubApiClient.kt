package com.pocketcoder.app.data.remote

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

data class GitHubRelease(
    val tagName: String,
    val name: String,
    val body: String,
    val apkUrl: String?
)

class GitHubApiClient(private val okHttpClient: OkHttpClient = OkHttpClient()) {

    suspend fun getLatestRelease(owner: String, repo: String): GitHubRelease? = withContext(Dispatchers.IO) {
        try {
            val url = "https://api.github.com/repos/$owner/$repo/releases/latest"
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github.v3+json")
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val bodyStr = response.body?.string() ?: return@withContext null
                val json = JSONObject(bodyStr)
                val tagName = json.optString("tagName", json.optString("tag_name", ""))
                val name = json.optString("name", tagName)
                val body = json.optString("body", "")

                val assets = json.optJSONArray("assets") ?: JSONArray()
                var apkUrl: String? = null
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val nameAsset = asset.optString("name", "")
                    if (nameAsset.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url")
                        break
                    }
                }
                GitHubRelease(tagName, name, body, apkUrl)
            }
        } catch (e: Exception) {
            Log.e("GitHubApiClient", "Failed to check update", e)
            null
        }
    }
}