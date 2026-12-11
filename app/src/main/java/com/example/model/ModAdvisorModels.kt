package com.example.model

enum class TargetType(val label: String) {
    ANDROID_APK("Android APK"),
    PC_UNITY_FOLDER("PC Unity Folder"),
}

enum class ScriptingBackend(val label: String) {
    MONO("Mono"),
    IL2CPP("IL2CPP"),
    UNKNOWN("Unknown"),
}

enum class ShaderTemplateKind(
    val displayName: String,
    val fileName: String,
    val pipelineTag: String,
) {
    BUILTIN_STANDARD_CUTOUT(
        displayName = "Built-in Standard Cutout",
        fileName = "CustomModStandardCutout.shader",
        pipelineTag = "Built-in RP",
    ),
    URP_LIT(
        displayName = "URP Lit (PBR)",
        fileName = "CustomModURPLit.shader",
        pipelineTag = "Universal RP",
    ),
    UNLIT_TRANSPARENT_CUTOUT(
        displayName = "Unlit Transparent Cutout",
        fileName = "CustomModUnlitCutout.shader",
        pipelineTag = "Mobile / Unlit",
    ),
}

enum class TexturePresetKind(
    val displayName: String,
    val fileNamePrefix: String,
    val subtitle: String,
) {
    FLAT_NORMAL(
        displayName = "Flat Normal Map",
        fileNamePrefix = "Mod_FlatNormal",
        subtitle = "#8080FF tangent-space neutral normal",
    ),
    ALBEDO_WHITE(
        displayName = "Albedo White",
        fileNamePrefix = "Mod_WhiteAlbedo",
        subtitle = "#FFFFFF neutral diffuse base",
    ),
    UV_CHECKERBOARD(
        displayName = "UV Checkerboard",
        fileNamePrefix = "Mod_Checker",
        subtitle = "High-contrast 8x8 UV alignment grid",
    ),
}

data class InspectionResult(
    val targetType: TargetType,
    val displayName: String,
    val pathOrUri: String,
    val executableName: String? = null,
    val architecture: String = "Unknown",
    val abis: List<String> = emptyList(),
    val backend: ScriptingBackend = ScriptingBackend.UNKNOWN,
    val unityVersion: String = "Unknown",
    val bepInExInstalled: Boolean = false,
    val recommendedLoader: String = "",
    val recommendedPlugins: List<String> = emptyList(),
    val recommendations: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
)

data class ScaffoldOptions(
    val enableConsoleLogging: Boolean = true,
    val enableDiskLogging: Boolean = true,
    val hideManagerGameObject: Boolean = false,
    val includeManifestReport: Boolean = true,
)

data class ScaffoldOutcome(
    val rootLabel: String,
    val createdEntries: List<String>,
    val generatedConfigPreview: String,
    val generatedManifestPreview: String,
)

data class TextureInspectionItem(
    val fileName: String,
    val formatLabel: String,
    val width: Int,
    val height: Int,
    val isPowerOfTwo: Boolean,
    val compatibilityNote: String,
    val error: String? = null,
)

enum class ToolCategory(val label: String) {
    ALL("All"),
    LOADER("Loaders"),
    ASSETS("Assets & Shaders"),
    CODE("Code & Dumping"),
    ANDROID("Android"),
}

data class ModdingToolEntry(
    val name: String,
    val category: ToolCategory,
    val targetPlatforms: String,
    val supportedBackends: String,
    val summary: String,
    val bestFor: String,
)
