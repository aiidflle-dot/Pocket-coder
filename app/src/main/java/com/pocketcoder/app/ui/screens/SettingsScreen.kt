package com.pocketcoder.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketcoder.app.data.model.AiProvider
import com.pocketcoder.app.data.model.AppSettings
import com.pocketcoder.app.data.model.ThemeMode
import com.pocketcoder.app.ui.components.StatusBadge
import com.pocketcoder.app.ui.theme.LocalPocketColors
import com.pocketcoder.app.ui.viewmodel.MainUiState

private const val PREFILLED_PAT_URL =
    "https://github.com/settings/tokens/new?description=PocketCoder&scopes=repo,workflow"
private const val FINE_GRAINED_PAT_URL =
    "https://github.com/settings/personal-access-tokens/new"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: MainUiState,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onSetProvider: (AiProvider) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onTestAiConnection: () -> Unit,
    onRefreshModels: () -> Unit,
    onVerifyGitHub: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenSelfRepo: () -> Unit,
    onClearSecrets: () -> Unit,
    onClearChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings = state.settings
    val pocketColors = LocalPocketColors.current
    val clipboard = LocalClipboardManager.current
    var showAiKey by remember { mutableStateOf(false) }
    var showGitHubToken by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }

    val availableModels = when (settings.provider) {
        AiProvider.GEMINI -> state.geminiModels
        AiProvider.GROQ -> state.groqModels
        AiProvider.OPENROUTER -> state.openRouterModels
        AiProvider.CUSTOM -> state.customModels
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 1.dp) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Settings", style = MaterialTheme.typography.titleLarge)
                    StatusBadge(
                        text = "${settings.configuredProviderCount}/4 AI ready",
                        containerColor = if (settings.configuredProviderCount > 0) pocketColors.diffAddedBg else MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = if (settings.configuredProviderCount > 0) pocketColors.accentGreen else pocketColors.subtleText
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // AI Providers & Auto-Fallback
            SettingsCard(
                icon = Icons.Outlined.AutoAwesome,
                title = "AI Providers & Auto-Fallback",
                subtitle = "Stack multiple free keys or connect local Ollama for uninterrupted coding."
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AiProvider.entries.forEach { provider ->
                        val configured = settings.isProviderConfigured(provider)
                        FilterChip(
                            selected = settings.provider == provider,
                            onClick = { onSetProvider(provider) },
                            label = {
                                Text(
                                    text = if (configured) "${provider.shortName} ✓" else provider.shortName,
                                    fontSize = 12.sp
                                )
                            }
                        )
                    }
                }

                if (settings.provider == AiProvider.CUSTOM) {
                    OutlinedTextField(
                        value = settings.customBaseUrl,
                        onValueChange = { url -> onUpdateSettings { it.copy(customBaseUrl = url) } },
                        label = { Text("OpenAI-Compatible Base URL") },
                        placeholder = { Text("http://127.0.0.1:11434/v1") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                    )
                    Text(
                        text = "Supports local Ollama/llama.cpp on 127.0.0.1 (unlimited), Cerebras, NVIDIA NIM, Mistral, or DeepSeek HTTPS endpoints.",
                        style = MaterialTheme.typography.labelSmall,
                        color = pocketColors.subtleText
                    )
                } else {
                    OutlinedButton(
                        onClick = { onOpenUrl(settings.provider.keyUrl) },
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Outlined.OpenInBrowser, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Get Free ${settings.provider.shortName} API Key", fontSize = 12.sp)
                    }
                }

                OutlinedTextField(
                    value = settings.activeApiKey,
                    onValueChange = { key ->
                        onUpdateSettings { current ->
                            when (current.provider) {
                                AiProvider.GEMINI -> current.copy(geminiApiKey = key)
                                AiProvider.GROQ -> current.copy(groqApiKey = key)
                                AiProvider.OPENROUTER -> current.copy(openRouterApiKey = key)
                                AiProvider.CUSTOM -> current.copy(customApiKey = key)
                            }
                        }
                    },
                    label = { Text("${settings.provider.shortName} API Key") },
                    placeholder = { Text(settings.provider.keyPlaceholder) },
                    singleLine = true,
                    visualTransformation = if (showAiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        Row {
                            IconButton(onClick = {
                                val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                if (pasted.isNotEmpty()) {
                                    onUpdateSettings { current ->
                                        when (current.provider) {
                                            AiProvider.GEMINI -> current.copy(geminiApiKey = pasted)
                                            AiProvider.GROQ -> current.copy(groqApiKey = pasted)
                                            AiProvider.OPENROUTER -> current.copy(openRouterApiKey = pasted)
                                            AiProvider.CUSTOM -> current.copy(customApiKey = pasted)
                                        }
                                    }
                                }
                            }) {
                                Icon(Icons.Outlined.ContentPaste, contentDescription = "Paste API key")
                            }
                            IconButton(onClick = { showAiKey = !showAiKey }) {
                                Icon(
                                    if (showAiKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = "Toggle key visibility"
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                )

                OutlinedTextField(
                    value = settings.activeModel,
                    onValueChange = { model ->
                        onUpdateSettings { current ->
                            when (current.provider) {
                                AiProvider.GEMINI -> current.copy(geminiModel = model)
                                AiProvider.GROQ -> current.copy(groqModel = model)
                                AiProvider.OPENROUTER -> current.copy(openRouterModel = model)
                                AiProvider.CUSTOM -> current.copy(customModel = model)
                            }
                        }
                    },
                    label = { Text("Active Model ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                )

                Text(
                    text = "Quick Select (${availableModels.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = pocketColors.subtleText
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    availableModels.take(8).forEach { model ->
                        val selected = settings.activeModel == model.id
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateSettings { current ->
                                        when (current.provider) {
                                            AiProvider.GEMINI -> current.copy(geminiModel = model.id)
                                            AiProvider.GROQ -> current.copy(groqModel = model.id)
                                            AiProvider.OPENROUTER -> current.copy(openRouterModel = model.id)
                                            AiProvider.CUSTOM -> current.copy(customModel = model.id)
                                        }
                                    }
                                },
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = model.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = model.subtitle.ifBlank { model.id },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = pocketColors.subtleText
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        Icons.Outlined.CheckCircle,
                                        null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-fallback on rate limit (429)", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Automatically rotates across backup free models & other configured providers.",
                            style = MaterialTheme.typography.labelSmall,
                            color = pocketColors.subtleText
                        )
                    }
                    Switch(
                        checked = settings.autoFallbackProviders,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(autoFallbackProviders = enabled) }
                        }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onTestAiConnection,
                        enabled = !state.isTestingAi,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        if (state.isTestingAi) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text("Test Key", fontSize = 12.5.sp)
                    }
                    OutlinedButton(
                        onClick = onRefreshModels,
                        enabled = !state.isRefreshingModels,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        if (state.isRefreshingModels) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("Refresh Models", fontSize = 12.5.sp)
                    }
                }

                state.aiStatusText?.let { status ->
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.aiStatusIsError) pocketColors.diffRemovedText else pocketColors.accentGreen
                    )
                }

                Text(
                    text = "Free-tier note: Cloud providers may enforce RPM/RPD caps and review prompts. Add keys across multiple providers (or a local Ollama URL) for continuous coding.",
                    style = MaterialTheme.typography.labelSmall,
                    color = pocketColors.subtleText
                )
            }

            // Easy GitHub Linking
            SettingsCard(
                icon = Icons.Outlined.Key,
                title = "Easy GitHub Setup",
                subtitle = "Generate a pre-filled token in 1 tap, paste it below, and verify."
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onOpenUrl(PREFILLED_PAT_URL) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Outlined.OpenInBrowser, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("1-Tap Token (repo+workflow)", fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = { onOpenUrl(FINE_GRAINED_PAT_URL) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text("Fine-grained", fontSize = 11.sp)
                    }
                }

                OutlinedTextField(
                    value = settings.githubToken,
                    onValueChange = { token -> onUpdateSettings { it.copy(githubToken = token) } },
                    label = { Text("Personal Access Token (PAT)") },
                    placeholder = { Text("ghp_... or github_pat_...") },
                    singleLine = true,
                    visualTransformation = if (showGitHubToken) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        Row {
                            IconButton(onClick = {
                                val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                if (pasted.isNotEmpty()) {
                                    onUpdateSettings { it.copy(githubToken = pasted) }
                                    onVerifyGitHub()
                                }
                            }) {
                                Icon(Icons.Outlined.ContentPaste, contentDescription = "Paste and verify PAT")
                            }
                            IconButton(onClick = { showGitHubToken = !showGitHubToken }) {
                                Icon(
                                    if (showGitHubToken) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = "Toggle PAT visibility"
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                )

                Button(
                    onClick = onVerifyGitHub,
                    enabled = !state.isVerifyingGitHub,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (state.isVerifyingGitHub) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Verify Token & Load Repos")
                }

                state.githubStatusText?.let { status ->
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.githubStatusIsError) pocketColors.diffRemovedText else pocketColors.accentGreen
                    )
                }
            }

            // Self-Improvement Configuration
            SettingsCard(
                icon = Icons.Outlined.RocketLaunch,
                title = "Self-Improvement Repo",
                subtitle = "Let PocketCoder open, edit, fix CI, and rebuild its own APK."
            ) {
                OutlinedTextField(
                    value = settings.selfRepoFullName,
                    onValueChange = { repo -> onUpdateSettings { it.copy(selfRepoFullName = repo) } },
                    label = { Text("PocketCoder Repository (owner/repo)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                )
                OutlinedButton(
                    onClick = onOpenSelfRepo,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.RocketLaunch, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open PocketCoder Repo in Chat")
                }
            }

            // Appearance & Behavior
            SettingsCard(
                icon = Icons.Outlined.Security,
                title = "Appearance & Behavior",
                subtitle = "Tailor PocketCoder for your phone screen."
            ) {
                Text("Theme", style = MaterialTheme.typography.labelMedium, color = pocketColors.subtleText)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onSetThemeMode(mode) },
                            label = { Text(mode.label, fontSize = 12.sp) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-fetch AI file reads", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Automatically load files when the model emits <<<READ_FILE>>> (max 3 hops).",
                            style = MaterialTheme.typography.labelSmall,
                            color = pocketColors.subtleText
                        )
                    }
                    Switch(
                        checked = settings.autoFetchReadRequests,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(autoFetchReadRequests = enabled) }
                        }
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onClearChat,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Clear Chat", fontSize = 12.5.sp)
                    }
                    OutlinedButton(
                        onClick = { showClearDialog = true },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear Keys", fontSize = 12.5.sp)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear saved credentials?") },
            text = { Text("This deletes all saved AI API keys and your GitHub PAT from this device.") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDialog = false
                        onClearSecrets()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete Keys") }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SettingsCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            content()
        }
    }
}
