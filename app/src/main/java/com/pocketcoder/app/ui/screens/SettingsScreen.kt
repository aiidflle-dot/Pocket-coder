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
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Refresh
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketcoder.app.data.model.AiProvider
import com.pocketcoder.app.data.model.AppSettings
import com.pocketcoder.app.data.model.ThemeMode
import com.pocketcoder.app.ui.theme.LocalPocketColors
import com.pocketcoder.app.ui.viewmodel.MainUiState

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
    onClearSecrets: () -> Unit,
    onClearChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings = state.settings
    val pocketColors = LocalPocketColors.current
    var showAiKey by remember { mutableStateOf(false) }
    var showGitHubToken by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }

    val availableModels = when (settings.provider) {
        AiProvider.GEMINI -> state.geminiModels
        AiProvider.OPENROUTER -> state.openRouterModels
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
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Settings", style = MaterialTheme.typography.titleLarge)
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
            // AI Backend Section
            SettingsCard(
                icon = Icons.Outlined.AutoAwesome,
                title = "Free AI Backend",
                subtitle = "Keys stay encrypted in Android Keystore and connect straight to the provider."
            ) {
                Text("Provider", style = MaterialTheme.typography.labelMedium, color = pocketColors.subtleText)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AiProvider.entries.forEach { provider ->
                        FilterChip(
                            selected = settings.provider == provider,
                            onClick = { onSetProvider(provider) },
                            label = {
                                Text(
                                    text = if (provider == AiProvider.GEMINI) "Gemini Free" else "OpenRouter Free",
                                    fontSize = 12.sp
                                )
                            }
                        )
                    }
                }

                Text(
                    text = "Get a free key at ${settings.provider.keyUrl} (no credit card required).",
                    style = MaterialTheme.typography.bodySmall,
                    color = pocketColors.accentBlue
                )

                OutlinedTextField(
                    value = settings.activeApiKey,
                    onValueChange = { key ->
                        onUpdateSettings { current ->
                            when (current.provider) {
                                AiProvider.GEMINI -> current.copy(geminiApiKey = key)
                                AiProvider.OPENROUTER -> current.copy(openRouterApiKey = key)
                            }
                        }
                    },
                    label = {
                        Text(
                            if (settings.provider == AiProvider.GEMINI) "Gemini API Key"
                            else "OpenRouter API Key"
                        )
                    },
                    placeholder = {
                        Text(
                            if (settings.provider == AiProvider.GEMINI) "AIza..."
                            else "sk-or-v1-..."
                        )
                    },
                    singleLine = true,
                    visualTransformation = if (showAiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showAiKey = !showAiKey }) {
                            Icon(
                                if (showAiKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = "Toggle key visibility"
                            )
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
                                AiProvider.OPENROUTER -> current.copy(openRouterModel = model)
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
                                            AiProvider.OPENROUTER -> current.copy(openRouterModel = model.id)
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
                    text = "Free-tier note: Providers may review prompts sent on free tiers to improve models. Avoid sending production secrets.",
                    style = MaterialTheme.typography.labelSmall,
                    color = pocketColors.subtleText
                )
            }

            // GitHub PAT Section
            SettingsCard(
                icon = Icons.Outlined.Key,
                title = "GitHub Integration",
                subtitle = "Create a fine-grained PAT with Contents: Read & Write (and Metadata: Read)."
            ) {
                OutlinedTextField(
                    value = settings.githubToken,
                    onValueChange = { token -> onUpdateSettings { it.copy(githubToken = token) } },
                    label = { Text("Personal Access Token (PAT)") },
                    placeholder = { Text("github_pat_... or ghp_...") },
                    singleLine = true,
                    visualTransformation = if (showGitHubToken) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showGitHubToken = !showGitHubToken }) {
                            Icon(
                                if (showGitHubToken) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = "Toggle PAT visibility"
                            )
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

            // Preferences Section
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
            text = { Text("This deletes your Gemini API key, OpenRouter API key, and GitHub PAT from this device.") },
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
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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
