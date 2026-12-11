package com.example.engine

import com.example.model.ModdingToolEntry
import com.example.model.ToolCategory

object ToolsMatrixRepository {

    val allTools: List<ModdingToolEntry> = listOf(
        ModdingToolEntry(
            name = "BepInEx 5.4.x LTS",
            category = ToolCategory.LOADER,
            targetPlatforms = "Windows / Wine / Winlator (x86 & x64)",
            supportedBackends = "Mono",
            summary = "Stable plugin & HarmonyX patching framework for Unity Mono games via winhttp.dll proxy.",
            bestFor = "Classic Mono games, CombinedMeshDemosaic.dll, ConfigurationManager",
        ),
        ModdingToolEntry(
            name = "BepInEx 6.x Bleeding Edge",
            category = ToolCategory.LOADER,
            targetPlatforms = "Windows / Wine / Winlator (x86 & x64)",
            supportedBackends = "IL2CPP & Mono",
            summary = "Modern Il2CppInterop loader generating managed proxy assemblies at startup for IL2CPP titles.",
            bestFor = "Modern Unity 2021–6000 IL2CPP PC games",
        ),
        ModdingToolEntry(
            name = "LemonLoader",
            category = ToolCategory.ANDROID,
            targetPlatforms = "Android (.apk)",
            supportedBackends = "Mono & IL2CPP",
            summary = "MelonLoader port engineered for Android Unity APKs with native patch injection.",
            bestFor = "Running mods directly inside Android Unity APKs without PC emulation",
        ),
        ModdingToolEntry(
            name = "MelonLoader",
            category = ToolCategory.LOADER,
            targetPlatforms = "Windows / Linux (x86 & x64)",
            supportedBackends = "Mono & IL2CPP",
            summary = "Universal Unity mod loader supporting both Mono and IL2CPP with a unified C# plugin API.",
            bestFor = "Cross-backend PC mods & games where MelonLoader ecosystem plugins exist",
        ),
        ModdingToolEntry(
            name = "CombinedMeshDemosaic.dll",
            category = ToolCategory.LOADER,
            targetPlatforms = "PC Unity / Winlator (BepInEx 5)",
            supportedBackends = "Mono (Port required for IL2CPP)",
            summary = "Universal Unity Demosaic plugin targeting combined meshes and mosaic shader materials.",
            bestFor = "Runtime mesh/shader material overrides in BepInEx 5 Mono games",
        ),
        ModdingToolEntry(
            name = "UnityExplorer",
            category = ToolCategory.CODE,
            targetPlatforms = "PC & Android (BepInEx / MelonLoader / LemonLoader)",
            supportedBackends = "Mono & IL2CPP",
            summary = "In-game hierarchy browser, live Material/Shader property inspector, and C# REPL console.",
            bestFor = "Inspecting live shaders, material property names, and scene objects at runtime",
        ),
        ModdingToolEntry(
            name = "AssetRipper",
            category = ToolCategory.ASSETS,
            targetPlatforms = "Desktop (Win / Linux / macOS)",
            supportedBackends = "Mono & IL2CPP",
            summary = "Full Unity asset extractor that reconstructs shaders, materials, textures, and prefabs into a Unity project.",
            bestFor = "Recovering shader properties, UV layouts, and material YAML references",
        ),
        ModdingToolEntry(
            name = "UABEAvalonia",
            category = ToolCategory.ASSETS,
            targetPlatforms = "Desktop (Win / Linux / macOS)",
            supportedBackends = "Mono & IL2CPP",
            summary = "Cross-platform AssetBundle & .assets binary editor for direct texture, mesh, and shader replacement.",
            bestFor = "Swapping PNG/DDS/TGA textures and patching .mat/.shader inside AssetBundles",
        ),
        ModdingToolEntry(
            name = "dnSpyEx",
            category = ToolCategory.CODE,
            targetPlatforms = "Windows",
            supportedBackends = "Mono",
            summary = ".NET decompiler, IL editor, and debugger for Unity Managed assemblies.",
            bestFor = "Decompiling and patching Assembly-CSharp.dll directly",
        ),
        ModdingToolEntry(
            name = "Il2CppDumper",
            category = ToolCategory.CODE,
            targetPlatforms = "Desktop (Win / Linux / macOS)",
            supportedBackends = "IL2CPP",
            summary = "Extracts class layouts, method offsets, and dummy DLLs from GameAssembly.dll / libil2cpp.so + global-metadata.dat.",
            bestFor = "Reverse-engineering IL2CPP binaries and locating hook offsets",
        ),
        ModdingToolEntry(
            name = "APKTool + Uber APK Signer",
            category = ToolCategory.ANDROID,
            targetPlatforms = "Android (.apk)",
            supportedBackends = "Mono & IL2CPP",
            summary = "Decompiles APK resources/manifests, repacks modified assets, and re-signs with v1/v2/v3 APK signatures.",
            bestFor = "Rebuilding modified Android Unity APKs after asset or library edits",
        ),
    )
}
