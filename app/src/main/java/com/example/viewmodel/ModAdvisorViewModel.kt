package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.engine.BepInExScaffolder
import com.example.engine.TextureAssetEngine
import com.example.engine.ToolsMatrixRepository
import com.example.engine.UnityInspector
import com.example.model.InspectionResult
import com.example.model.ModdingToolEntry
import com.example.model.ScaffoldOptions
import com.example.model.ScaffoldOutcome
import com.example.model.ShaderTemplateKind
import com.example.model.TextureInspectionItem
import com.example.model.TexturePresetKind
import com.example.model.ToolCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class AdvisorTab(val label: String) {
    INSPECT("Inspect"),
    SCAFFOLD("Folders"),
    ASSETS("Shaders/Tex"),
    TOOLS("Tools"),
}

sealed interface TargetFolderLocation {
    val displayLabel: String

    data class AppWorkspace(val directory: File) : TargetFolderLocation {
        override val displayLabel: String = "App Lab (${directory.name})"
    }

    data class SafTree(val uri: Uri, val label: String) : TargetFolderLocation {
        override val displayLabel: String = label
    }
}

data class ModAdvisorUiState(
    val activeTab: AdvisorTab = AdvisorTab.INSPECT,
    val targetFolder: TargetFolderLocation? = null,
    val isInspecting: Boolean = false,
    val lastInspection: InspectionResult? = null,
    val inspectionError: String? = null,
    val scaffoldOptions: ScaffoldOptions = ScaffoldOptions(),
    val isScaffolding: Boolean = false,
    val scaffoldOutcome: ScaffoldOutcome? = null,
    val scaffoldError: String? = null,
    val isScanningTextures: Boolean = false,
    val textureItems: List<TextureInspectionItem> = emptyList(),
    val textureStatusMessage: String? = null,
    val selectedShader: ShaderTemplateKind = ShaderTemplateKind.BUILTIN_STANDARD_CUTOUT,
    val selectedPngSize: Int = 256,
    val showMaterialYamlPreview: Boolean = false,
    val assetExportMessage: String? = null,
    val presetPngPreviews: Map<TexturePresetKind, ByteArray> = emptyMap(),
    val selectedToolCategory: ToolCategory = ToolCategory.ALL,
    val toolSearchQuery: String = "",
    val allTools: List<ModdingToolEntry> = ToolsMatrixRepository.allTools,
)

class ModAdvisorViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(ModAdvisorUiState())
    val uiState: StateFlow<ModAdvisorUiState> = _uiState.asStateFlow()

    init {
        val workspace = resolveAppWorkspaceDir()
        _uiState.update { it.copy(targetFolder = TargetFolderLocation.AppWorkspace(workspace)) }
        refreshPresetPreviews(256)
    }

    private fun resolveAppWorkspaceDir(): File {
        val app = getApplication<Application>()
        val base = app.getExternalFilesDir("UnityModLab") ?: File(app.filesDir, "UnityModLab")
        if (!base.exists()) base.mkdirs()
        return base
    }

    fun selectTab(tab: AdvisorTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun useAppWorkspaceFolder() {
        val workspace = resolveAppWorkspaceDir()
        _uiState.update {
            it.copy(
                targetFolder = TargetFolderLocation.AppWorkspace(workspace),
                assetExportMessage = null,
                scaffoldError = null,
            )
        }
    }

    fun setTargetTreeUri(uri: Uri, alsoInspect: Boolean = false) {
        val app = getApplication<Application>()
        runCatching {
            app.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        val doc = DocumentFile.fromTreeUri(app, uri)
        val label = doc?.name ?: uri.lastPathSegment ?: "Selected Folder"
        _uiState.update {
            it.copy(
                targetFolder = TargetFolderLocation.SafTree(uri, label),
                inspectionError = null,
                scaffoldError = null,
                assetExportMessage = null,
            )
        }
        if (alsoInspect && doc != null) {
            inspectUnityTree(uri)
        }
    }

    fun inspectApkUri(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            _uiState.update { it.copy(isInspecting = true, inspectionError = null) }
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    UnityInspector.inspectUri(app, uri)
                        ?: error("Unable to open the selected .apk file.")
                }
            }
            outcome.onSuccess { result ->
                _uiState.update {
                    it.copy(isInspecting = false, lastInspection = result, inspectionError = null)
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isInspecting = false,
                        inspectionError = err.message ?: "Failed to analyze APK.",
                    )
                }
            }
        }
    }

    fun inspectUnityTree(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            _uiState.update { it.copy(isInspecting = true, inspectionError = null) }
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val doc = DocumentFile.fromTreeUri(app, uri)
                        ?: error("Unable to read the selected folder.")
                    UnityInspector.inspectPcUnityDocumentTree(app, doc)
                }
            }
            outcome.onSuccess { result ->
                _uiState.update {
                    it.copy(isInspecting = false, lastInspection = result, inspectionError = null)
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isInspecting = false,
                        inspectionError = err.message ?: "Failed to analyze folder.",
                    )
                }
            }
        }
    }

    fun inspectLocalWorkspaceFolder() {
        val workspace = resolveAppWorkspaceDir()
        viewModelScope.launch {
            _uiState.update { it.copy(isInspecting = true, inspectionError = null) }
            val result = withContext(Dispatchers.IO) {
                UnityInspector.inspectPcUnityFolder(workspace)
            }
            _uiState.update {
                it.copy(isInspecting = false, lastInspection = result, inspectionError = null)
            }
        }
    }

    fun updateScaffoldOptions(transform: (ScaffoldOptions) -> ScaffoldOptions) {
        _uiState.update { it.copy(scaffoldOptions = transform(it.scaffoldOptions)) }
    }

    fun generateBepInExScaffold() {
        val state = _uiState.value
        val target = state.targetFolder ?: TargetFolderLocation.AppWorkspace(resolveAppWorkspaceDir())
        val app = getApplication<Application>()

        viewModelScope.launch {
            _uiState.update { it.copy(isScaffolding = true, scaffoldError = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    when (target) {
                        is TargetFolderLocation.AppWorkspace -> BepInExScaffolder.scaffoldToLocalDir(
                            rootDir = target.directory,
                            options = state.scaffoldOptions,
                            lastInfo = state.lastInspection,
                        )
                        is TargetFolderLocation.SafTree -> {
                            val doc = DocumentFile.fromTreeUri(app, target.uri)
                                ?: error("Folder permission expired. Please re-select folder.")
                            BepInExScaffolder.scaffoldToDocumentTree(
                                context = app,
                                rootTree = doc,
                                options = state.scaffoldOptions,
                                lastInfo = state.lastInspection,
                            )
                        }
                    }
                }
            }
            result.onSuccess { outcome ->
                _uiState.update {
                    it.copy(isScaffolding = false, scaffoldOutcome = outcome, scaffoldError = null)
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isScaffolding = false,
                        scaffoldError = err.message ?: "Failed to create BepInEx scaffold.",
                    )
                }
            }
        }
    }

    fun scanTargetTextures() {
        val target = _uiState.value.targetFolder ?: TargetFolderLocation.AppWorkspace(resolveAppWorkspaceDir())
        val app = getApplication<Application>()

        viewModelScope.launch {
            _uiState.update { it.copy(isScanningTextures = true, textureStatusMessage = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    when (target) {
                        is TargetFolderLocation.AppWorkspace -> TextureAssetEngine.scanLocalFolder(target.directory)
                        is TargetFolderLocation.SafTree -> {
                            val doc = DocumentFile.fromTreeUri(app, target.uri)
                                ?: error("Unable to open selected folder.")
                            TextureAssetEngine.scanDocumentTree(app, doc)
                        }
                    }
                }
            }
            result.onSuccess { items ->
                val msg = if (items.isEmpty()) {
                    "No .png, .dds, or .tga files found in ${target.displayLabel}."
                } else {
                    "Scanned ${items.size} texture(s) in ${target.displayLabel}."
                }
                _uiState.update {
                    it.copy(
                        isScanningTextures = false,
                        textureItems = items,
                        textureStatusMessage = msg,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isScanningTextures = false,
                        textureStatusMessage = "Scan error: ${err.message}",
                    )
                }
            }
        }
    }

    fun inspectSingleTextureUri(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            _uiState.update { it.copy(isScanningTextures = true, textureStatusMessage = null) }
            val item = withContext(Dispatchers.IO) {
                val name = UnityInspector.resolveDisplayName(app, uri)
                val header = runCatching {
                    app.contentResolver.openInputStream(uri)?.use { stream ->
                        val buf = ByteArray(160)
                        var total = 0
                        while (total < buf.size) {
                            val r = stream.read(buf, total, buf.size - total)
                            if (r <= 0) break
                            total += r
                        }
                        if (total == buf.size) buf else buf.copyOf(total)
                    }
                }.getOrNull() ?: ByteArray(0)
                TextureAssetEngine.inspectTextureBytes(name, header)
            }
            _uiState.update { state ->
                val updated = listOf(item) + state.textureItems.filterNot { it.fileName == item.fileName }
                state.copy(
                    isScanningTextures = false,
                    textureItems = updated,
                    textureStatusMessage = "Inspected ${item.fileName}.",
                )
            }
        }
    }

    fun selectShaderTemplate(kind: ShaderTemplateKind) {
        _uiState.update { it.copy(selectedShader = kind) }
    }

    fun toggleMaterialPreview(showMat: Boolean) {
        _uiState.update { it.copy(showMaterialYamlPreview = showMat) }
    }

    fun selectPngSize(size: Int) {
        _uiState.update { it.copy(selectedPngSize = size) }
        refreshPresetPreviews(size)
    }

    private fun refreshPresetPreviews(size: Int) {
        viewModelScope.launch {
            val previewSize = minOf(size, 128)
            val map = withContext(Dispatchers.Default) {
                TexturePresetKind.entries.associateWith { preset ->
                    TextureAssetEngine.buildPresetPngBytes(preset, previewSize)
                }
            }
            _uiState.update { it.copy(presetPngPreviews = map) }
        }
    }

    fun exportReplacementPngs() {
        val state = _uiState.value
        val target = state.targetFolder ?: TargetFolderLocation.AppWorkspace(resolveAppWorkspaceDir())
        val size = state.selectedPngSize
        val app = getApplication<Application>()

        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val files = TexturePresetKind.entries.map { preset ->
                        "${preset.fileNamePrefix}_${size}.png" to
                            TextureAssetEngine.buildPresetPngBytes(preset, size)
                    }
                    when (target) {
                        is TargetFolderLocation.AppWorkspace -> {
                            target.directory.mkdirs()
                            files.forEach { (name, bytes) ->
                                File(target.directory, name).writeBytes(bytes)
                            }
                        }
                        is TargetFolderLocation.SafTree -> {
                            val doc = DocumentFile.fromTreeUri(app, target.uri)
                                ?: error("Unable to open selected folder.")
                            files.forEach { (name, bytes) ->
                                BepInExScaffolder.writeBytesDocument(app, doc, name, "image/png", bytes)
                            }
                        }
                    }
                    files.map { it.first }
                }
            }
            res.onSuccess { names ->
                _uiState.update {
                    it.copy(
                        assetExportMessage = "Saved ${names.joinToString(", ")} (${size}x${size}) to ${target.displayLabel}.",
                    )
                }
                scanTargetTextures()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(assetExportMessage = "Export failed: ${err.message}")
                }
            }
        }
    }

    fun exportShaderAndMaterial() {
        val state = _uiState.value
        val target = state.targetFolder ?: TargetFolderLocation.AppWorkspace(resolveAppWorkspaceDir())
        val unityVer = state.lastInspection?.unityVersion ?: "Unknown"
        val shaderKind = state.selectedShader
        val shaderText = TextureAssetEngine.shaderCode(shaderKind)
        val matText = TextureAssetEngine.materialYaml(shaderKind, unityVer)
        val app = getApplication<Application>()

        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val shaderName = shaderKind.fileName
                    val matName = "CustomModMaterial.mat"
                    when (target) {
                        is TargetFolderLocation.AppWorkspace -> {
                            target.directory.mkdirs()
                            File(target.directory, shaderName).writeText(shaderText, Charsets.UTF_8)
                            File(target.directory, matName).writeText(matText, Charsets.UTF_8)
                        }
                        is TargetFolderLocation.SafTree -> {
                            val doc = DocumentFile.fromTreeUri(app, target.uri)
                                ?: error("Unable to open selected folder.")
                            BepInExScaffolder.writeTextDocument(app, doc, shaderName, "text/plain", shaderText)
                            BepInExScaffolder.writeTextDocument(app, doc, matName, "text/plain", matText)
                        }
                    }
                    listOf(shaderName, matName)
                }
            }
            res.onSuccess { names ->
                _uiState.update {
                    it.copy(
                        assetExportMessage = "Exported ${names.joinToString(" & ")} to ${target.displayLabel}.",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(assetExportMessage = "Export failed: ${err.message}")
                }
            }
        }
    }

    fun selectToolCategory(category: ToolCategory) {
        _uiState.update { it.copy(selectedToolCategory = category) }
    }

    fun updateToolSearch(query: String) {
        _uiState.update { it.copy(toolSearchQuery = query) }
    }
}
