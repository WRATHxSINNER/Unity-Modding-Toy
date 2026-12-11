package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Texture
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.engine.TextureAssetEngine
import com.example.model.ShaderTemplateKind
import com.example.model.TextureInspectionItem
import com.example.model.TexturePresetKind
import com.example.ui.components.MonospaceCodePanel
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TargetFolderBanner
import com.example.viewmodel.ModAdvisorUiState

@Composable
fun AssetsLabScreen(
    state: ModAdvisorUiState,
    onPickFolder: () -> Unit,
    onUseAppWorkspace: () -> Unit,
    onScanFolderTextures: () -> Unit,
    onPickSingleTexture: () -> Unit,
    onSelectPngSize: (Int) -> Unit,
    onExportPngs: () -> Unit,
    onSelectShader: (ShaderTemplateKind) -> Unit,
    onToggleMaterialPreview: (Boolean) -> Unit,
    onExportShaderAndMat: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val unityVersion = state.lastInspection?.unityVersion ?: "Unknown"

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            SectionHeader(
                title = "Shader, Material & Texture Lab",
                subtitle = "Inspect PNG/DDS/TGA headers, verify POT mipmap safety, and fabricate compatible replacement assets",
            )
        }

        item {
            TargetFolderBanner(
                targetFolder = state.targetFolder,
                onPickFolder = onPickFolder,
                onUseAppWorkspace = onUseAppWorkspace,
            )
        }

        if (!state.assetExportMessage.isNullOrBlank()) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = state.assetExportMessage,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }

        // ---- Texture Inspector ----
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ImageSearch,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Texture Inspector (.png, .dds, .tga)",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onScanFolderTextures,
                            enabled = !state.isScanningTextures,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("scan_textures_button"),
                        ) {
                            Text("Scan Folder")
                        }
                        OutlinedButton(
                            onClick = onPickSingleTexture,
                            enabled = !state.isScanningTextures,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pick_single_texture_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FileOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Pick File")
                        }
                    }

                    if (state.isScanningTextures) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    if (!state.textureStatusMessage.isNullOrBlank()) {
                        Text(
                            text = state.textureStatusMessage,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (state.textureItems.isNotEmpty()) {
                        val potCount = state.textureItems.count { it.error == null && it.isPowerOfTwo }
                        val nonPotCount = state.textureItems.count { it.error == null && !it.isPowerOfTwo }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusPill(
                                text = "$potCount POT OK",
                                containerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f),
                                contentColor = MaterialTheme.colorScheme.tertiary,
                            )
                            if (nonPotCount > 0) {
                                StatusPill(
                                    text = "$nonPotCount Non-POT Risk",
                                    containerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f),
                                    contentColor = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        }
                    }
                }
            }
        }

        items(state.textureItems, key = { "${it.fileName}_${it.width}_${it.height}_${it.formatLabel}" }) { item ->
            TextureReportCard(item = item)
        }

        // ---- PNG Replacement Generator ----
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Texture,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                        Text(
                            text = "Replacement PNG Fabricator",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    Text(
                        text = "Generates pure RGBA PNG textures locally without external graphics tools.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(128, 256, 512).forEach { size ->
                            FilterChip(
                                selected = state.selectedPngSize == size,
                                onClick = { onSelectPngSize(size) },
                                label = { Text("${size}x${size}") },
                                modifier = Modifier.testTag("png_size_${size}_chip"),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TexturePresetKind.entries.forEach { preset ->
                            val bytes = state.presetPngPreviews[preset]
                            val bitmap = remember(bytes) {
                                bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
                            }
                            Card(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                ),
                            ) {
                                Column(
                                    modifier = Modifier.padding(8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (bitmap != null) {
                                        Image(
                                            bitmap = bitmap,
                                            contentDescription = preset.displayName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f)
                                                .clip(RoundedCornerShape(8.dp)),
                                        )
                                    }
                                    Text(
                                        text = preset.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 2,
                                    )
                                }
                            }
                        }
                    }

                    FilledTonalButton(
                        onClick = onExportPngs,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("export_pngs_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SaveAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Export 3 Replacement PNGs (${state.selectedPngSize}px)")
                    }
                }
            }
        }

        // ---- Shader & Material Fabricator ----
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Layers,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "Shader & .mat Fabricator",
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        StatusPill(
                            text = if (unityVersion == "Unknown") "Default YAML" else "Unity $unityVersion",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ShaderTemplateKind.entries.forEach { kind ->
                            FilterChip(
                                selected = state.selectedShader == kind,
                                onClick = { onSelectShader(kind) },
                                label = { Text(kind.displayName) },
                                modifier = Modifier.testTag("shader_chip_${kind.name}"),
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !state.showMaterialYamlPreview,
                            onClick = { onToggleMaterialPreview(false) },
                            label = { Text(".shader Code") },
                            modifier = Modifier.testTag("preview_shader_tab"),
                        )
                        FilterChip(
                            selected = state.showMaterialYamlPreview,
                            onClick = { onToggleMaterialPreview(true) },
                            label = { Text(".mat YAML") },
                            modifier = Modifier.testTag("preview_material_tab"),
                        )
                    }

                    Button(
                        onClick = onExportShaderAndMat,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("export_shader_mat_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SaveAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Export ${state.selectedShader.fileName} & CustomModMaterial.mat")
                    }
                }
            }
        }

        item {
            val codeTitle = if (state.showMaterialYamlPreview) {
                "CustomModMaterial.mat (Unity $unityVersion)"
            } else {
                state.selectedShader.fileName
            }
            val codeBody = if (state.showMaterialYamlPreview) {
                TextureAssetEngine.materialYaml(state.selectedShader, unityVersion)
            } else {
                TextureAssetEngine.shaderCode(state.selectedShader)
            }
            MonospaceCodePanel(
                title = codeTitle,
                code = codeBody,
                onCopied = { onShowMessage("Copied $codeTitle") },
            )
        }
    }
}

@Composable
private fun TextureReportCard(item: TextureInspectionItem) {
    val isError = item.error != null
    val statusColor = when {
        isError -> MaterialTheme.colorScheme.error
        item.isPowerOfTwo -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.secondary
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = when {
                    isError -> Icons.Outlined.BrokenImage
                    item.isPowerOfTwo -> Icons.Outlined.CheckCircle
                    else -> Icons.Outlined.WarningAmber
                },
                contentDescription = item.compatibilityNote,
                tint = statusColor,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = item.fileName,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = if (isError) item.compatibilityNote else "${item.formatLabel} • ${item.width} × ${item.height}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!isError) {
                    Text(
                        text = item.compatibilityNote,
                        style = MaterialTheme.typography.bodyMedium,
                        color = statusColor,
                    )
                }
            }
        }
    }
}
