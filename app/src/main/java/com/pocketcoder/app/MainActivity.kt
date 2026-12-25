package com.pocketcoder.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pocketcoder.app.ui.PocketCoderRoot
import com.pocketcoder.app.ui.theme.PocketCoderTheme
import com.pocketcoder.app.ui.viewmodel.MainViewModel
import com.pocketcoder.app.ui.viewmodel.MainViewModelFactory

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        val app = application as PocketCoderApp
        MainViewModelFactory(
            settingsStore = app.settingsStore,
            localFiles = app.localFileRepository,
            aiClient = app.aiApiClient,
            gitHubClient = app.gitHubApiClient
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            PocketCoderTheme(themeMode = state.settings.themeMode) {
                PocketCoderRoot(viewModel = viewModel)
            }
        }
    }
}
