package com.example.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.example.model.InspectionResult
import com.example.model.ScriptingBackend
import com.example.model.TargetType
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipInputStream

object UnityInspector {

    private val UNITY_VERSION_REGEX = Regex("""(\d{1,4}\.\d{1,2}\.\d{1,2}[abfp]\d{1,2})""")
    private const val MAX_SCAN_BYTES = 512 * 1024

    fun detectPeArchitecture(headerBytes: ByteArray): String {
        if (headerBytes.size < 0x40) return "Unknown"
        if (headerBytes[0] != 'M'.code.toByte() || headerBytes[1] != 'Z'.code.toByte()) {
            return "Unknown"
        }
        val peOffset = ByteBuffer.wrap(headerBytes, 0x3C, 4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .int
        if (peOffset < 0 || peOffset + 6 > headerBytes.size) {
            return "Unknown"
        }
        if (headerBytes[peOffset] != 'P'.code.toByte() ||
            headerBytes[peOffset + 1] != 'E'.code.toByte() ||
            headerBytes[peOffset + 2] != 0.toByte() ||
            headerBytes[peOffset + 3] != 0.toByte()
        ) {
            return "Unknown"
        }
        val machine = ByteBuffer.wrap(headerBytes, peOffset + 4, 2)
            .order(ByteOrder.LITTLE_ENDIAN)
            .short
            .toInt() and 0xFFFF
        return when (machine) {
            0x8664 -> "x64"
            0x014C -> "x86"
            0xAA64 -> "ARM64"
            else -> "0x%04X".format(machine)
        }
    }

    fun detectPeArchitecture(file: File): String = runCatching {
        file.inputStream().use { stream ->
            val buf = ByteArray(4096)
            val read = stream.read(buf)
            if (read <= 0) "Unknown" else detectPeArchitecture(buf.copyOf(read))
        }
    }.getOrDefault("Unknown")

    fun extractUnityVersionFromBytes(data: ByteArray): String {
        val sliceLen = minOf(data.size, MAX_SCAN_BYTES)
        val ascii = buildString(sliceLen) {
            for (i in 0 until sliceLen) {
                val b = data[i].toInt() and 0xFF
                append(if (b in 32..126) b.toChar() else ' ')
            }
        }
        return UNITY_VERSION_REGEX.find(ascii)?.groupValues?.getOrNull(1) ?: "Unknown"
    }

    fun inspectApkStream(
        inputStream: InputStream,
        displayName: String,
        pathOrUri: String,
    ): InspectionResult {
        val abis = sortedSetOf<String>()
        var hasIl2Cpp = false
        var hasMono = false
        var hasAssemblyCSharp = false
        var unityVersion = "Unknown"
        val versionCandidates = linkedMapOf<String, ByteArray>()
        val targetVersionNames = listOf(
            "assets/bin/Data/globalgamemanagers",
            "assets/bin/Data/data.unity3d",
            "assets/bin/Data/Resources/unity_builtin_extra",
        )
        val warnings = mutableListOf<String>()

        runCatching {
            ZipInputStream(inputStream.buffered()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (name.startsWith("lib/")) {
                        val parts = name.split("/")
                        if (parts.size >= 3 && parts[1].isNotBlank()) {
                            abis.add(parts[1])
                        }
                        if (name.endsWith("libil2cpp.so")) {
                            hasIl2Cpp = true
                        } else if (name.contains("libmono")) {
                            hasMono = true
                        }
                    }
                    if (name == "assets/bin/Data/Managed/Assembly-CSharp.dll") {
                        hasAssemblyCSharp = true
                    }
                    if (name in targetVersionNames) {
                        val buf = readUpTo(zis, MAX_SCAN_BYTES)
                        versionCandidates[name] = buf
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }.onFailure { err ->
            warnings.add("Failed to read APK archive: ${err.message ?: "Invalid ZIP"}")
        }

        for (candidate in targetVersionNames) {
            val bytes = versionCandidates[candidate] ?: continue
            val detected = extractUnityVersionFromBytes(bytes)
            if (detected != "Unknown") {
                unityVersion = detected
                break
            }
        }

        val backend = when {
            hasIl2Cpp -> ScriptingBackend.IL2CPP
            hasMono || hasAssemblyCSharp -> ScriptingBackend.MONO
            else -> ScriptingBackend.UNKNOWN
        }

        val recommendations = mutableListOf<String>()
        val plugins = mutableListOf<String>()
        val loader = when (backend) {
            ScriptingBackend.IL2CPP -> "LemonLoader (Android IL2CPP)"
            ScriptingBackend.MONO -> "LemonLoader (Android Mono) or Managed Patch"
            ScriptingBackend.UNKNOWN -> "Inspect APK Contents Manually"
        }

        recommendations.add(
            "Platform Note: Standard Windows BepInEx (winhttp.dll) and CombinedMeshDemosaic.dll do NOT run natively inside Android APKs."
        )
        when (backend) {
            ScriptingBackend.IL2CPP -> {
                recommendations.add(
                    "Android Mod Loader: Use LemonLoader (MelonLoader for Android) targeting IL2CPP."
                )
                recommendations.add(
                    "Code Analysis: Extract libil2cpp.so + assets/bin/Data/Managed/Metadata/global-metadata.dat and inspect with Il2CppDumper / Cpp2IL."
                )
                plugins.addAll(listOf("LemonLoader (IL2CPP)", "UnityExplorer (IL2CPP)", "Il2CppDumper / Cpp2IL"))
            }
            ScriptingBackend.MONO -> {
                recommendations.add(
                    "Android Mod Loader: Use LemonLoader (Mono) or patch assets/bin/Data/Managed/Assembly-CSharp.dll via dnSpyEx."
                )
                plugins.addAll(listOf("LemonLoader (Mono)", "UnityExplorer (Mono)", "dnSpyEx"))
            }
            ScriptingBackend.UNKNOWN -> {
                warnings.add("Could not identify Mono or IL2CPP binaries inside this APK.")
            }
        }
        recommendations.add(
            "Shaders/Textures/Materials: Unpack the APK with AssetRipper or UABEAvalonia to replace textures/shaders/materials, then rebuild & re-sign with APKTool + Uber APK Signer."
        )

        return InspectionResult(
            targetType = TargetType.ANDROID_APK,
            displayName = displayName,
            pathOrUri = pathOrUri,
            abis = abis.toList(),
            backend = backend,
            unityVersion = unityVersion,
            recommendedLoader = loader,
            recommendedPlugins = plugins,
            recommendations = recommendations,
            warnings = warnings,
        )
    }

    fun inspectPcUnityFolder(gameDir: File): InspectionResult {
        val children = gameDir.listFiles()?.toList().orEmpty()
        val dataDirs = children.filter { it.isDirectory && it.name.endsWith("_Data") }
        val exes = children.filter {
            it.isFile && it.extension.equals("exe", ignoreCase = true) &&
                !it.name.contains("UnityCrashHandler", ignoreCase = true)
        }

        val warnings = mutableListOf<String>()
        var exeName: String? = null
        var arch = "Unknown"

        if (dataDirs.isNotEmpty()) {
            val base = dataDirs.first().name.removeSuffix("_Data")
            val matchingExe = File(gameDir, "$base.exe")
            val targetExe = when {
                matchingExe.isFile -> matchingExe
                exes.isNotEmpty() -> exes.first()
                else -> null
            }
            if (targetExe != null) {
                exeName = targetExe.name
                arch = detectPeArchitecture(targetExe)
            }
        } else if (exes.isNotEmpty()) {
            exeName = exes.first().name
            arch = detectPeArchitecture(exes.first())
            warnings.add("No *_Data folder found; verify you picked the root Unity game folder.")
        } else {
            warnings.add("No Unity *_Data folder or game executable found.")
        }

        val dataDir = dataDirs.firstOrNull()
        val isIl2Cpp = File(gameDir, "GameAssembly.dll").isFile ||
            (dataDir != null && File(dataDir, "il2cpp_data").isDirectory)
        val isMono = File(gameDir, "MonoBleedingEdge").isDirectory ||
            File(gameDir, "Mono").isDirectory ||
            (dataDir != null && File(dataDir, "Managed/Assembly-CSharp.dll").isFile)

        val backend = when {
            isIl2Cpp -> ScriptingBackend.IL2CPP
            isMono -> ScriptingBackend.MONO
            else -> ScriptingBackend.UNKNOWN
        }

        val versionCandidates = buildList {
            if (dataDir != null) {
                add(File(dataDir, "globalgamemanagers"))
                add(File(dataDir, "data.unity3d"))
                add(File(dataDir, "mainData"))
            }
            add(File(gameDir, "UnityPlayer.dll"))
        }

        var unityVersion = "Unknown"
        for (candidate in versionCandidates) {
            if (candidate.isFile) {
                val bytes = runCatching {
                    candidate.inputStream().use { readUpTo(it, MAX_SCAN_BYTES) }
                }.getOrNull() ?: continue
                val detected = extractUnityVersionFromBytes(bytes)
                if (detected != "Unknown") {
                    unityVersion = detected
                    break
                }
            }
        }

        val bepInExInstalled = File(gameDir, "BepInEx").isDirectory
        return finalizePcInspection(
            displayName = gameDir.name,
            pathOrUri = gameDir.absolutePath,
            exeName = exeName,
            arch = arch,
            backend = backend,
            unityVersion = unityVersion,
            bepInExInstalled = bepInExInstalled,
            initialWarnings = warnings,
        )
    }

    fun inspectPcUnityDocumentTree(context: Context, treeDir: DocumentFile): InspectionResult {
        val children = treeDir.listFiles().toList()
        val dataDirs = children.filter { it.isDirectory && (it.name?.endsWith("_Data") == true) }
        val exes = children.filter {
            it.isFile &&
                it.name?.endsWith(".exe", ignoreCase = true) == true &&
                it.name?.contains("UnityCrashHandler", ignoreCase = true) == false
        }

        val warnings = mutableListOf<String>()
        var exeName: String? = null
        var arch = "Unknown"

        val targetExe = if (dataDirs.isNotEmpty()) {
            val base = dataDirs.first().name?.removeSuffix("_Data").orEmpty()
            exes.firstOrNull { it.name.equals("$base.exe", ignoreCase = true) } ?: exes.firstOrNull()
        } else {
            if (exes.isNotEmpty()) {
                warnings.add("No *_Data folder found; verify you picked the root Unity game folder.")
            } else {
                warnings.add("No Unity *_Data folder or game executable found.")
            }
            exes.firstOrNull()
        }

        if (targetExe != null) {
            exeName = targetExe.name
            val bytes = runCatching {
                context.contentResolver.openInputStream(targetExe.uri)?.use { readUpTo(it, 4096) }
            }.getOrNull()
            if (bytes != null) {
                arch = detectPeArchitecture(bytes)
            }
        }

        val dataDir = dataDirs.firstOrNull()
        val dataChildren = dataDir?.listFiles()?.toList().orEmpty()
        val hasGameAssembly = children.any { it.isFile && it.name.equals("GameAssembly.dll", ignoreCase = true) }
        val hasIl2CppData = dataChildren.any { it.isDirectory && it.name.equals("il2cpp_data", ignoreCase = true) }
        val hasMonoDir = children.any {
            it.isDirectory && (it.name.equals("MonoBleedingEdge", ignoreCase = true) ||
                it.name.equals("Mono", ignoreCase = true))
        }
        val managedDir = dataChildren.firstOrNull { it.isDirectory && it.name.equals("Managed", ignoreCase = true) }
        val hasAssemblyCSharp = managedDir?.listFiles()
            ?.any { it.isFile && it.name.equals("Assembly-CSharp.dll", ignoreCase = true) } == true

        val backend = when {
            hasGameAssembly || hasIl2CppData -> ScriptingBackend.IL2CPP
            hasMonoDir || hasAssemblyCSharp -> ScriptingBackend.MONO
            else -> ScriptingBackend.UNKNOWN
        }

        val versionFiles = buildList {
            listOf("globalgamemanagers", "data.unity3d", "mainData").forEach { targetName ->
                dataChildren.firstOrNull { it.isFile && it.name.equals(targetName, ignoreCase = true) }
                    ?.let(::add)
            }
            children.firstOrNull { it.isFile && it.name.equals("UnityPlayer.dll", ignoreCase = true) }
                ?.let(::add)
        }

        var unityVersion = "Unknown"
        for (doc in versionFiles) {
            val bytes = runCatching {
                context.contentResolver.openInputStream(doc.uri)?.use { readUpTo(it, MAX_SCAN_BYTES) }
            }.getOrNull() ?: continue
            val detected = extractUnityVersionFromBytes(bytes)
            if (detected != "Unknown") {
                unityVersion = detected
                break
            }
        }

        val bepInExInstalled = children.any { it.isDirectory && it.name.equals("BepInEx", ignoreCase = true) }
        return finalizePcInspection(
            displayName = treeDir.name ?: "Selected Folder",
            pathOrUri = treeDir.uri.toString(),
            exeName = exeName,
            arch = arch,
            backend = backend,
            unityVersion = unityVersion,
            bepInExInstalled = bepInExInstalled,
            initialWarnings = warnings,
        )
    }

    private fun finalizePcInspection(
        displayName: String,
        pathOrUri: String,
        exeName: String?,
        arch: String,
        backend: ScriptingBackend,
        unityVersion: String,
        bepInExInstalled: Boolean,
        initialWarnings: List<String>,
    ): InspectionResult {
        val archTag = if (arch == "x64" || arch == "x86") arch else "x64"
        val recommendations = mutableListOf<String>()
        val plugins = mutableListOf<String>()
        val warnings = initialWarnings.toMutableList()

        val loader = when (backend) {
            ScriptingBackend.MONO -> "BepInEx 5.4.x LTS (BepInEx_win_${archTag}_5.4.23.x)"
            ScriptingBackend.IL2CPP -> "BepInEx 6.x Bleeding Edge (BepInEx-Unity.IL2CPP-win-${archTag})"
            ScriptingBackend.UNKNOWN -> "Undetermined — Inspect Game Files"
        }

        when (backend) {
            ScriptingBackend.MONO -> {
                recommendations.add("Use BepInEx 5.4.x LTS (BepInEx_win_${archTag}_5.4.23.x).")
                recommendations.add("CombinedMeshDemosaic.dll (Universal Unity Demosaics) is compatible in BepInEx/plugins/.")
                recommendations.add("Pair with UnityExplorer.BepInEx5.Mono, BepInEx.ConfigurationManager, and dnSpyEx for runtime/IL editing.")
                plugins.addAll(
                    listOf(
                        "CombinedMeshDemosaic.dll",
                        "UnityExplorer.BepInEx5.Mono",
                        "BepInEx.ConfigurationManager",
                    )
                )
            }
            ScriptingBackend.IL2CPP -> {
                recommendations.add("Use BepInEx 6.x Bleeding Edge (BepInEx-Unity.IL2CPP-win-${archTag}).")
                recommendations.add("Standard Mono CombinedMeshDemosaic.dll will NOT load on IL2CPP unless ported to BepInEx 6 IL2CPP.")
                recommendations.add("Use UnityExplorer.BepInEx6.IL2CPP + Il2CppDumper / Cpp2IL for symbol recovery.")
                plugins.addAll(
                    listOf(
                        "UnityExplorer.BepInEx6.IL2CPP",
                        "BepInEx6 ConfigurationManager (IL2CPP)",
                        "Il2CppDumper / Cpp2IL",
                    )
                )
            }
            ScriptingBackend.UNKNOWN -> {
                warnings.add("Could not detect Mono vs IL2CPP.")
            }
        }

        return InspectionResult(
            targetType = TargetType.PC_UNITY_FOLDER,
            displayName = displayName,
            pathOrUri = pathOrUri,
            executableName = exeName,
            architecture = arch,
            backend = backend,
            unityVersion = unityVersion,
            bepInExInstalled = bepInExInstalled,
            recommendedLoader = loader,
            recommendedPlugins = plugins,
            recommendations = recommendations,
            warnings = warnings,
        )
    }

    fun inspectUri(context: Context, uri: Uri): InspectionResult? {
        val displayName = resolveDisplayName(context, uri)
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            inspectApkStream(
                inputStream = stream,
                displayName = displayName,
                pathOrUri = uri.toString(),
            )
        }
    }

    fun resolveDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) return cursor.getString(idx)
                    }
                }
        }
        return uri.lastPathSegment ?: "target.apk"
    }

    private fun readUpTo(stream: InputStream, maxBytes: Int): ByteArray {
        val buffer = ByteArray(maxBytes)
        var total = 0
        while (total < maxBytes) {
            val read = stream.read(buffer, total, maxBytes - total)
            if (read <= 0) break
            total += read
        }
        return if (total == maxBytes) buffer else buffer.copyOf(total)
    }
}
