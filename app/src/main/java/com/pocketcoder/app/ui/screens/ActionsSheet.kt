package com.pocketcoder.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketcoder.app.data.model.GitHubArtifact
import com.pocketcoder.app.data.model.GitHubWorkflowRun
import com.pocketcoder.app.ui.components.StatusBadge
import com.pocketcoder.app.ui.theme.LocalPocketColors
import com.pocketcoder.app.ui.viewmodel.MainUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionsSheet(
    state: MainUiState,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onTriggerBuild: (Long) -> Unit,
    onRerunFailed: (Long) -> Unit,
    onFixWithAi: (GitHubWorkflowRun) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val pocketColors = LocalPocketColors.current
    val repoName = state.activeRepo?.fullName.orEmpty()
    val firstWorkflowId = state.workflowRuns.firstOrNull()?.workflowId

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Builds & GitHub Actions", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "$repoName · branch ${state.activeBranch}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = pocketColors.subtleText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row {
                    if (firstWorkflowId != null && firstWorkflowId > 0L) {
                        IconButton(onClick = { onTriggerBuild(firstWorkflowId) }) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = "Trigger build", tint = pocketColors.accentGreen)
                        }
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh CI runs")
                    }
                }
            }

            if (state.isFetchingCiLog) {
                Row(
                    modifier = Modifier.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text("Fetching failure logs for AI...", style = MaterialTheme.typography.bodySmall)
                }
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(8.dp))

            when {
                state.isLoadingActions -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
                state.actionsError != null -> {
                    Text(
                        text = state.actionsError,
                        style = MaterialTheme.typography.bodySmall,
                        color = pocketColors.diffRemovedText,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                }
                state.workflowRuns.isEmpty() -> {
                    Text(
                        text = "No GitHub Actions runs yet. Add .github/workflows/build.yml or push a commit to trigger an APK build.",
                        style = MaterialTheme.typography.bodySmall,
                        color = pocketColors.subtleText,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(400.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(state.workflowRuns, key = { it.id }) { run ->
                            WorkflowRunCard(
                                run = run,
                                artifacts = state.runArtifacts[run.id].orEmpty(),
                                onRerun = { onRerunFailed(run.id) },
                                onFixWithAi = { onFixWithAi(run) },
                                onOpenUrl = onOpenUrl
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkflowRunCard(
    run: GitHubWorkflowRun,
    artifacts: List<GitHubArtifact>,
    onRerun: () -> Unit,
    onFixWithAi: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val pocketColors = LocalPocketColors.current
    val (badgeLabel, badgeBg, badgeFg) = when {
        run.status != "completed" -> Triple(run.status.uppercase(), pocketColors.diffHunkBg, pocketColors.diffHunkText)
        run.conclusion == "success" -> Triple("SUCCESS", pocketColors.diffAddedBg, pocketColors.accentGreen)
        run.conclusion == "failure" -> Triple("FAILED", pocketColors.diffRemovedBg, pocketColors.diffRemovedText)
        else -> Triple((run.conclusion ?: "DONE").uppercase(), MaterialTheme.colorScheme.surfaceContainerHigh, pocketColors.subtleText)
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = pocketColors.codeBackground,
        border = BorderStroke(1.dp, pocketColors.codeBorder)
    ) {
        Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = run.displayTitle.ifBlank { run.name },
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(8.dp))
                StatusBadge(text = badgeLabel, containerColor = badgeBg, contentColor = badgeFg)
            }

            Text(
                text = "${run.name} · ${run.headBranch} @ ${run.headSha}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = pocketColors.subtleText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            val apkArtifact = artifacts.firstOrNull { !it.expired && it.name.contains("apk", ignoreCase = true) }
            if (apkArtifact != null) {
                val mb = String.format("%.1f MB", apkArtifact.sizeBytes / (1024.0 * 1024.0))
                Text(
                    text = "Artifact ready: ${apkArtifact.name} ($mb)",
                    style = MaterialTheme.typography.labelSmall,
                    color = pocketColors.accentGreen
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (run.htmlUrl.isNotBlank()) {
                    if (apkArtifact != null) {
                        Button(
                            onClick = { onOpenUrl(run.htmlUrl) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Icon(Icons.Outlined.Download, null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Download APK", fontSize = 11.5.sp)
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onOpenUrl(run.htmlUrl) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Icon(Icons.Outlined.OpenInBrowser, null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Open Run", fontSize = 11.5.sp)
                        }
                    }
                }
                if (run.conclusion == "failure") {
                    Button(
                        onClick = onFixWithAi,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(Icons.Outlined.AutoFixHigh, null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Fix with AI", fontSize = 11.5.sp)
                    }
                    OutlinedButton(
                        onClick = onRerun,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(Icons.Outlined.Replay, null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Retry", fontSize = 11.5.sp)
                    }
                }
            }
        }
    }
}
