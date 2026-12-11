package com.example

import com.example.engine.BepInExScaffolder
import com.example.engine.TextureAssetEngine
import com.example.engine.UnityInspector
import com.example.model.ScaffoldOptions
import com.example.model.ScriptingBackend
import com.example.model.ShaderTemplateKind
import com.example.model.TargetType
import com.example.model.TexturePresetKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ModAdvisorEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `detectPeArchitecture identifies x64 and x86`() {
        val x64 = buildMockPeHeader(machine = 0x8664)
        val x86 = buildMockPeHeader(machine = 0x014C)
        assertEquals("x64", UnityInspector.detectPeArchitecture(x64))
        assertEquals("x86", UnityInspector.detectPeArchitecture(x86))
        assertEquals("Unknown", UnityInspector.detectPeArchitecture(byteArrayOf(0x00, 0x01)))
    }

    @Test
    fun `extractUnityVersionFromBytes parses standard unity version strings`() {
        val bytes = "\u0000\u0001header\u00002022.3.41f1\u0000trailer".toByteArray(Charsets.US_ASCII)
        assertEquals("2022.3.41f1", UnityInspector.extractUnityVersionFromBytes(bytes))
    }

    @Test
    fun `inspectApkStream detects IL2CPP ABIs and Unity version`() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("lib/arm64-v8a/libil2cpp.so"))
            zos.write(byteArrayOf(1, 2, 3))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("assets/bin/Data/globalgamemanagers"))
            zos.write("\u00002022.3.19f1\u0000".toByteArray())
            zos.closeEntry()
        }

        val result = UnityInspector.inspectApkStream(
            inputStream = ByteArrayInputStream(baos.toByteArray()),
            displayName = "sample.apk",
            pathOrUri = "content://sample.apk",
        )

        assertEquals(TargetType.ANDROID_APK, result.targetType)
        assertEquals(ScriptingBackend.IL2CPP, result.backend)
        assertEquals(listOf("arm64-v8a"), result.abis)
        assertEquals("2022.3.19f1", result.unityVersion)
        assertTrue(result.recommendedLoader.contains("LemonLoader"))
    }

    @Test
    fun `inspectPcUnityFolder detects Mono x64 and recommends BepInEx 5 LTS`() {
        val gameDir = tempFolder.newFolder("MyUnityGame")
        File(gameDir, "MyUnityGame.exe").writeBytes(buildMockPeHeader(0x8664))
        val dataDir = File(gameDir, "MyUnityGame_Data").apply { mkdirs() }
        File(dataDir, "globalgamemanagers").writeBytes("\u00002021.3.30f1\u0000".toByteArray())
        File(dataDir, "Managed").apply { mkdirs() }
            .let { File(it, "Assembly-CSharp.dll").writeBytes(byteArrayOf(0)) }

        val result = UnityInspector.inspectPcUnityFolder(gameDir)
        assertEquals(TargetType.PC_UNITY_FOLDER, result.targetType)
        assertEquals("x64", result.architecture)
        assertEquals(ScriptingBackend.MONO, result.backend)
        assertEquals("2021.3.30f1", result.unityVersion)
        assertTrue(result.recommendedLoader.contains("5.4"))
        assertTrue(result.recommendedPlugins.contains("CombinedMeshDemosaic.dll"))
    }

    @Test
    fun `buildPresetPngBytes creates valid POT RGBA PNGs readable by inspectTextureBytes`() {
        val pngBytes = TextureAssetEngine.buildPresetPngBytes(TexturePresetKind.FLAT_NORMAL, 256)
        val report = TextureAssetEngine.inspectTextureBytes("Mod_FlatNormal_256.png", pngBytes)
        assertEquals("PNG 8-bit RGBA", report.formatLabel)
        assertEquals(256, report.width)
        assertEquals(256, report.height)
        assertTrue(report.isPowerOfTwo)
    }

    @Test
    fun `inspectTextureBytes parses DDS DX10 BC7 and flags Non-POT TGA`() {
        val dds = ByteArray(132).apply {
            this[0] = 'D'.code.toByte()
            this[1] = 'D'.code.toByte()
            this[2] = 'S'.code.toByte()
            this[3] = ' '.code.toByte()
            ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN).apply {
                putInt(12, 512)
                putInt(16, 1024)
                putInt(128, 98) // DXGI_FORMAT_BC7_UNORM
            }
            "DX10".toByteArray().copyInto(this, 84)
        }
        val ddsReport = TextureAssetEngine.inspectTextureBytes("diffuse.dds", dds)
        assertEquals("DDS (BC7)", ddsReport.formatLabel)
        assertEquals(1024, ddsReport.width)
        assertEquals(512, ddsReport.height)
        assertTrue(ddsReport.isPowerOfTwo)

        val tga = ByteArray(18).apply {
            this[2] = 2
            ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN).apply {
                putShort(12, 300)
                putShort(14, 200)
            }
            this[16] = 32
        }
        val tgaReport = TextureAssetEngine.inspectTextureBytes("ui_bg.tga", tga)
        assertEquals("TGA 32-bpp", tgaReport.formatLabel)
        assertFalse(tgaReport.isPowerOfTwo)
    }

    @Test
    fun `scaffoldToLocalDir creates BepInEx structure cfg and manifest`() {
        val root = tempFolder.newFolder("ScaffoldTarget")
        val outcome = BepInExScaffolder.scaffoldToLocalDir(
            rootDir = root,
            options = ScaffoldOptions(
                enableConsoleLogging = true,
                enableDiskLogging = true,
                hideManagerGameObject = true,
                includeManifestReport = true,
            ),
            lastInfo = null,
        )
        assertTrue(File(root, "BepInEx/core").isDirectory)
        assertTrue(File(root, "BepInEx/plugins").isDirectory)
        assertTrue(File(root, "BepInEx/patchers").isDirectory)
        assertTrue(File(root, "BepInEx/config/BepInEx.cfg").isFile)
        assertTrue(File(root, "BepInEx/mod_environment_report.json").isFile)
        assertTrue(outcome.generatedConfigPreview.contains("HideManagerGameObject = true"))
        assertTrue(TextureAssetEngine.materialYaml(ShaderTemplateKind.URP_LIT, "2022.3.41f1").contains("serializedVersion: 8"))
    }

    private fun buildMockPeHeader(machine: Int): ByteArray {
        val bytes = ByteArray(128)
        bytes[0] = 'M'.code.toByte()
        bytes[1] = 'Z'.code.toByte()
        val peOffset = 0x40
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(0x3C, peOffset)
            put(peOffset, 'P'.code.toByte())
            put(peOffset + 1, 'E'.code.toByte())
            putShort(peOffset + 4, machine.toShort())
        }
        return bytes
    }
}
