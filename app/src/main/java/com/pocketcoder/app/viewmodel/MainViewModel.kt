package com.pocketcoder.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pocketcoder.app.domain.AiResponseParser
import com.pocketcoder.app.repository.AiRepository
import com.pocketcoder.app.repository.GitHubRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

sealed class UiState {
    data object Loading : UiState()
    data class Success(val data: Any) : UiState()
    data class Error(val message: String) : UiState()
}

class MainViewModel(
    private val aiRepository: AiRepository,
    private val githubRepository: GitHubRepository,
    private val aiResponseParser: AiResponseParser
) : ViewModel() {

    private val _uiState = MutableStateFlow<UiState>(UiState.Loading)
    val uiState: StateFlow<UiState> = _uiState

    fun sendMessage(message: String) {
        _uiState.value = UiState.Loading
        viewModelScope.launch {
            val rawResponse = aiRepository.getResponse(message)
            val parsed = aiResponseParser.parse(rawResponse)
            _uiState.value = UiState.Success(parsed)
        }
    }

    fun fetchRepo(owner: String, repoName: String) {
        viewModelScope.launch {
            _uiState.value = UiState.Loading
            val repo = githubRepository.getRepo(owner, repoName)
            _uiState.value = UiState.Success(repo)
        }
    }
}
