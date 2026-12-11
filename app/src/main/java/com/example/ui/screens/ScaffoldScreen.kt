package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.engine.BepInExScaffolder
import com.example.model.ScaffoldOptions
import com.example.ui.components.MonospaceCodePanel
import com.example.ui.components.SectionHeader
import com.example.ui.components.TargetFolderBanner
import com.example.viewmodel.ModAdvisorUiState

@Composable
fun ScaffoldScreen(
    state: ModAdvisorUiState,
    onPickFolder: () -> Unit,
    onUseAppWorkspace: () -> Unit,
    onUpdateOptions: ((ScaffoldOptions) -> ScaffoldOptions) -> Unit,
    onGenerateScaffold: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showManifestTab by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            SectionHeader(
                title = "BepInEx Folder & Config Scaffolder",
                subtitle = "Create core, plugins, patchers, config directories plus pre-configured BepInEx.cfg & manifest",
            )
        }

        item {
            TargetFolderBanner(
                targetFolder = state.targetFolder,
                onPickFolder = onPickFolder,
                onUseAppWorkspace = onUseAppWorkspace,
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "CONFIGURATION OPTIONS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )

                    ScaffoldToggleRow(
                        title = "Enable Debug Console",
                        subtitle = "[Logging.Console] Enabled = true",
                        checked = state.scaffoldOptions.enableConsoleLogging,
                        tag = "toggle_console_logging",
                        onCheckedChange = { checked ->
                            onUpdateOptions { it.copy(enableConsoleLogging = checked) }
                        },
                    )
                    ScaffoldToggleRow(
                        title = "Enable Disk Logging",
                        subtitle = "LogLevels = Fatal, Error, Warning, Message, Info, Debug",
                        checked = state.scaffoldOptions.enableDiskLogging,
                        tag = "toggle_disk_logging",
                        onCheckedChange = { checked ->
                            onUpdateOptions { it.copy(enableDiskLogging = checked) }
                        },
                    )
                    ScaffoldToggleRow(
                        title = "HideManagerGameObject",
                        subtitle = "Prevents Unity scene cleanup from destroying BepInEx chainloader",
                        checked = state.scaffoldOptions.hideManagerGameObject,
                        tag = "toggle_hide_manager",
                        onCheckedChange = { checked ->
                            onUpdateOptions { it.copy(hideManagerGameObject = checked) }
                        },
                    )
                    ScaffoldToggleRow(
                        title = "Export Compatibility Manifest",
                        subtitle = "Writes BepInEx/mod_environment_report.json",
                        checked = state.scaffoldOptions.includeManifestReport,
                        tag = "toggle_manifest_report",
                        onCheckedChange = { checked ->
                            onUpdateOptions { it.copy(includeManifestReport = checked) }
                        },
                    )
                }
            }
        }

        item {
            Button(
                onClick = onGenerateScaffold,
                enabled = !state.isScaffolding,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("generate_scaffold_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CreateNewFolder,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Generate BepInEx Structure + BepInEx.cfg")
            }

            if (state.isScaffolding) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                )
            }
        }

        if (!state.scaffoldError.isNullOrBlank()) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = "Error",
                            tint = MaterialTheme.colorScheme.error,
                        )
                        Text(state.scaffoldError, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        state.scaffoldOutcome?.let { outcome ->
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.12f),
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = "Success",
                                tint = MaterialTheme.colorScheme.tertiary,
                            )
                            Text(
                                text = "Scaffold Created in ${outcome.rootLabel}",
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        outcome.createdEntries.forEach { entry ->
                            Text(
                                text = "+ $entry",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !showManifestTab,
                    onClick = { showManifestTab = false },
                    label = { Text("BepInEx.cfg") },
                    modifier = Modifier.testTag("preview_cfg_chip"),
                )
                FilterChip(
                    selected = showManifestTab,
                    onClick = { showManifestTab = true },
                    label = { Text("mod_environment_report.json") },
                    modifier = Modifier.testTag("preview_manifest_chip"),
                )
            }
        }

        item {
            val title = if (showManifestTab) "BepInEx/mod_environment_report.json" else "BepInEx/config/BepInEx.cfg"
            val preview = if (showManifestTab) {
                BepInExScaffolder.buildCompatibilityManifest(state.lastInspection)
            } else {
                BepInExScaffolder.buildBepInExCfg(state.scaffoldOptions)
            }
            MonospaceCodePanel(
                title = title,
                code = preview,
                onCopied = { onShowMessage("Copied $title") },
            )
        }
    }
}

@Composable
private fun ScaffoldToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag),
        )
    }
}
