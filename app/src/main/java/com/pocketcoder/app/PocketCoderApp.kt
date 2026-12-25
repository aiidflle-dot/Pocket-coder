package com.pocketcoder.app

import android.app.Application
import com.pocketcoder.app.data.remote.AiApiClient
import com.pocketcoder.app.data.remote.GitHubApiClient
import com.pocketcoder.app.data.storage.LocalFileRepository
import com.pocketcoder.app.data.storage.SecureSettingsStore

class PocketCoderApp : Application() {
    lateinit var settingsStore: SecureSettingsStore
        private set
    lateinit var localFileRepository: LocalFileRepository
        private set
    lateinit var aiApiClient: AiApiClient
        private set
    lateinit var gitHubApiClient: GitHubApiClient
        private set

    override fun onCreate() {
        super.onCreate()
        settingsStore = SecureSettingsStore(this)
        localFileRepository = LocalFileRepository(this)
        aiApiClient = AiApiClient()
        gitHubApiClient = GitHubApiClient()
    }
}
