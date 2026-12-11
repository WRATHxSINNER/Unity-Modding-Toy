package com.example.engine

import android.content.Context
import androidx.documentfile.provider.DocumentFile
import com.example.model.ShaderTemplateKind
import com.example.model.TextureInspectionItem
import com.example.model.TexturePresetKind
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.Deflater

object TextureAssetEngine {

    fun isPowerOfTwo(n: Int): Boolean = n > 0 && (n and (n - 1)) == 0

    fun inspectTextureBytes(fileName: String, header: ByteArray): TextureInspectionItem {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return try {
            when {
                ext == "png" && header.size >= 26 &&
                    header[0] == 0x89.toByte() &&
                    header[1] == 'P'.code.toByte() &&
                    header[2] == 'N'.code.toByte() &&
                    header[3] == 'G'.code.toByte() -> {
                    val bb = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
                    val w = bb.getInt(16)
                    val h = bb.getInt(20)
                    val bitDepth = header[24].toInt() and 0xFF
                    val colorType = header[25].toInt() and 0xFF
                    val channelDesc = when (colorType) {
                        0 -> "Grayscale"
                        2 -> "RGB"
                        3 -> "Indexed"
                        4 -> "Gray+Alpha"
                        6 -> "RGBA"
                        else -> "Type-$colorType"
                    }
                    buildItem(fileName, "PNG $bitDepth-bit $channelDesc", w, h)
                }

                ext == "dds" && header.size >= 128 &&
                    header[0] == 'D'.code.toByte() &&
                    header[1] == 'D'.code.toByte() &&
                    header[2] == 'S'.code.toByte() &&
                    header[3] == ' '.code.toByte() -> {
                    val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
                    val h = bb.getInt(12)
                    val w = bb.getInt(16)
                    val fourCc = String(header, 84, 4, Charsets.US_ASCII)
                        .trim { it <= ' ' || it == '\u0000' }
                    val fmt = when {
                        fourCc == "DX10" && header.size >= 132 -> {
                            val dxgiFormat = bb.getInt(128)
                            when (dxgiFormat) {
                                98, 99 -> "DDS (BC7)"
                                71, 72 -> "DDS (DXT1/BC1)"
                                74, 75 -> "DDS (DXT3/BC2)"
                                77, 78 -> "DDS (DXT5/BC3)"
                                else -> "DDS (DX10 #$dxgiFormat)"
                            }
                        }
                        fourCc.isNotEmpty() -> "DDS ($fourCc)"
                        else -> {
                            val rgbBits = bb.getInt(88)
                            if (rgbBits > 0) "DDS (Uncompressed ${rgbBits}-bpp)" else "DDS"
                        }
                    }
                    buildItem(fileName, fmt, w, h)
                }

                ext == "tga" && header.size >= 18 -> {
                    val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
                    val w = bb.getShort(12).toInt() and 0xFFFF
                    val h = bb.getShort(14).toInt() and 0xFFFF
                    val bpp = header[16].toInt() and 0xFF
                    val imageType = header[2].toInt() and 0xFF
                    val rleNote = if (imageType >= 9) " RLE" else ""
                    buildItem(fileName, "TGA $bpp-bpp$rleNote", w, h)
                }

                else -> TextureInspectionItem(
                    fileName = fileName,
                    formatLabel = "Unsupported",
                    width = 0,
                    height = 0,
                    isPowerOfTwo = false,
                    compatibilityNote = "Unsupported or truncated header",
                    error = "Unsupported header",
                )
            }
        } catch (e: Exception) {
            TextureInspectionItem(
                fileName = fileName,
                formatLabel = "Error",
                width = 0,
                height = 0,
                isPowerOfTwo = false,
                compatibilityNote = e.message ?: "Parse failure",
                error = e.message,
            )
        }
    }

    private fun buildItem(fileName: String, formatLabel: String, w: Int, h: Int): TextureInspectionItem {
        val pot = isPowerOfTwo(w) && isPowerOfTwo(h)
        val note = if (pot) {
            "POT OK — Mipmap & DXT/BC7 compression safe"
        } else {
            "Non-POT — Mipmap / DXT / BC7 compression risk"
        }
        return TextureInspectionItem(
            fileName = fileName,
            formatLabel = formatLabel,
            width = w,
            height = h,
            isPowerOfTwo = pot,
            compatibilityNote = note,
        )
    }

    fun scanLocalFolder(folder: File): List<TextureInspectionItem> {
        if (!folder.isDirectory) return emptyList()
        return folder.walkTopDown()
            .filter { it.isFile && it.extension.lowercase() in setOf("png", "dds", "tga") }
            .sortedBy { it.name.lowercase() }
            .map { file ->
                val header = runCatching {
                    file.inputStream().use { readHeader(it) }
                }.getOrDefault(ByteArray(0))
                inspectTextureBytes(file.name, header)
            }
            .toList()
    }

    fun scanDocumentTree(context: Context, root: DocumentFile, maxDepth: Int = 5): List<TextureInspectionItem> {
        val results = mutableListOf<TextureInspectionItem>()
        fun walk(dir: DocumentFile, depth: Int) {
            if (depth > maxDepth) return
            for (child in dir.listFiles()) {
                val name = child.name ?: continue
                if (child.isDirectory) {
                    walk(child, depth + 1)
                } else if (child.isFile) {
                    val ext = name.substringAfterLast('.', "").lowercase()
                    if (ext in setOf("png", "dds", "tga")) {
                        val header = runCatching {
                            context.contentResolver.openInputStream(child.uri)?.use { readHeader(it) }
                        }.getOrNull() ?: ByteArray(0)
                        results.add(inspectTextureBytes(name, header))
                    }
                }
            }
        }
        walk(root, 0)
        return results.sortedBy { it.fileName.lowercase() }
    }

    fun buildRgbaPng(
        width: Int,
        height: Int,
        pixelFn: (x: Int, y: Int) -> Int, // packed ARGB or RGBA helper below
    ): ByteArray {
        val raw = ByteArray(height * (1 + width * 4))
        var idx = 0
        for (y in 0 until height) {
            raw[idx++] = 0 // PNG filter type 0 (None)
            for (x in 0 until width) {
                val rgba = pixelFn(x, y)
                raw[idx++] = ((rgba ushr 24) and 0xFF).toByte() // R
                raw[idx++] = ((rgba ushr 16) and 0xFF).toByte() // G
                raw[idx++] = ((rgba ushr 8) and 0xFF).toByte()  // B
                raw[idx++] = (rgba and 0xFF).toByte()           // A
            }
        }

        val ihdr = ByteBuffer.allocate(13).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(width)
            putInt(height)
            put(8.toByte()) // bit depth
            put(6.toByte()) // color type: RGBA
            put(0.toByte()) // compression
            put(0.toByte()) // filter
            put(0.toByte()) // interlace
        }.array()

        val idat = zlibCompress(raw)
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        out.write(pngChunk("IHDR", ihdr))
        out.write(pngChunk("IDAT", idat))
        out.write(pngChunk("IEND", ByteArray(0)))
        return out.toByteArray()
    }

    fun buildPresetPngBytes(preset: TexturePresetKind, size: Int = 256): ByteArray {
        return when (preset) {
            TexturePresetKind.FLAT_NORMAL -> buildRgbaPng(size, size) { _, _ ->
                packRgba(128, 128, 255, 255)
            }
            TexturePresetKind.ALBEDO_WHITE -> buildRgbaPng(size, size) { _, _ ->
                packRgba(255, 255, 255, 255)
            }
            TexturePresetKind.UV_CHECKERBOARD -> {
                val cell = maxOf(8, size / 8)
                buildRgbaPng(size, size) { x, y ->
                    val even = ((x / cell) + (y / cell)) % 2 == 0
                    if (even) packRgba(224, 228, 236, 255) else packRgba(44, 52, 68, 255)
                }
            }
        }
    }

    fun packRgba(r: Int, g: Int, b: Int, a: Int): Int {
        return ((r and 0xFF) shl 24) or
            ((g and 0xFF) shl 16) or
            ((b and 0xFF) shl 8) or
            (a and 0xFF)
    }

    fun shaderCode(kind: ShaderTemplateKind): String = when (kind) {
        ShaderTemplateKind.BUILTIN_STANDARD_CUTOUT -> """
            Shader "Custom/ModStandardCutout"
            {
                Properties
                {
                    _Color ("Color", Color) = (1,1,1,1)
                    _MainTex ("Albedo (RGB)", 2D) = "white" {}
                    _BumpMap ("Normal Map", 2D) = "bump" {}
                    _Cutoff ("Alpha Cutoff", Range(0,1)) = 0.5
                }
                SubShader
                {
                    Tags { "Queue"="AlphaTest" "RenderType"="TransparentCutout" }
                    Cull Off
                    CGPROGRAM
                    #pragma surface surf Standard fullforwardshadows alphatest:_Cutoff
                    sampler2D _MainTex;
                    sampler2D _BumpMap;
                    fixed4 _Color;
                    struct Input { float2 uv_MainTex; float2 uv_BumpMap; };
                    void surf (Input IN, inout SurfaceOutputStandard o)
                    {
                        fixed4 c = tex2D(_MainTex, IN.uv_MainTex) * _Color;
                        o.Albedo = c.rgb;
                        o.Normal = UnpackNormal(tex2D(_BumpMap, IN.uv_BumpMap));
                        o.Alpha = c.a;
                    }
                    ENDCG
                }
            }
        """.trimIndent()

        ShaderTemplateKind.URP_LIT -> """
            Shader "Custom/ModURPLit"
            {
                Properties
                {
                    _BaseColor ("Base Color", Color) = (1,1,1,1)
                    _BaseMap ("Base Map", 2D) = "white" {}
                    _BumpMap ("Normal Map", 2D) = "bump" {}
                    _Metallic ("Metallic", Range(0,1)) = 0.0
                    _Smoothness ("Smoothness", Range(0,1)) = 0.5
                    _Cutoff ("Alpha Cutoff", Range(0,1)) = 0.5
                }
                SubShader
                {
                    Tags { "RenderPipeline"="UniversalPipeline" "RenderType"="Opaque" "Queue"="Geometry" }
                    Pass
                    {
                        Name "ForwardLit"
                        Tags { "LightMode"="UniversalForward" }
                        HLSLPROGRAM
                        #pragma vertex vert
                        #pragma fragment frag
                        #include "Packages/com.unity.render-pipelines.universal/ShaderLibrary/Core.hlsl"
                        struct Attributes { float4 positionOS : POSITION; float2 uv : TEXCOORD0; };
                        struct Varyings { float4 positionHCS : SV_POSITION; float2 uv : TEXCOORD0; };
                        TEXTURE2D(_BaseMap); SAMPLER(sampler_BaseMap);
                        CBUFFER_START(UnityPerMaterial)
                            float4 _BaseMap_ST;
                            half4 _BaseColor;
                            half _Metallic;
                            half _Smoothness;
                            half _Cutoff;
                        CBUFFER_END
                        Varyings vert(Attributes IN)
                        {
                            Varyings OUT;
                            OUT.positionHCS = TransformObjectToHClip(IN.positionOS.xyz);
                            OUT.uv = TRANSFORM_TEX(IN.uv, _BaseMap);
                            return OUT;
                        }
                        half4 frag(Varyings IN) : SV_Target
                        {
                            half4 tex = SAMPLE_TEXTURE2D(_BaseMap, sampler_BaseMap, IN.uv) * _BaseColor;
                            clip(tex.a - _Cutoff);
                            return tex;
                        }
                        ENDHLSL
                    }
                }
            }
        """.trimIndent()

        ShaderTemplateKind.UNLIT_TRANSPARENT_CUTOUT -> """
            Shader "Custom/ModUnlitTransparentCutout"
            {
                Properties
                {
                    _MainTex ("Texture", 2D) = "white" {}
                    _Color ("Tint", Color) = (1,1,1,1)
                    _Cutoff ("Alpha Cutoff", Range(0,1)) = 0.5
                }
                SubShader
                {
                    Tags { "Queue"="AlphaTest" "RenderType"="TransparentCutout" }
                    Cull Off
                    Pass
                    {
                        CGPROGRAM
                        #pragma vertex vert
                        #pragma fragment frag
                        #include "UnityCG.cginc"
                        struct appdata { float4 vertex : POSITION; float2 uv : TEXCOORD0; };
                        struct v2f { float2 uv : TEXCOORD0; float4 vertex : SV_POSITION; };
                        sampler2D _MainTex; float4 _MainTex_ST; fixed4 _Color; fixed _Cutoff;
                        v2f vert (appdata v)
                        {
                            v2f o;
                            o.vertex = UnityObjectToClipPos(v.vertex);
                            o.uv = TRANSFORM_TEX(v.uv, _MainTex);
                            return o;
                        }
                        fixed4 frag (v2f i) : SV_Target
                        {
                            fixed4 col = tex2D(_MainTex, i.uv) * _Color;
                            clip(col.a - _Cutoff);
                            return col;
                        }
                        ENDCG
                    }
                }
            }
        """.trimIndent()
    }

    fun materialYaml(kind: ShaderTemplateKind, detectedUnityVersion: String): String {
        val major = detectedUnityVersion.substringBefore('.').toIntOrNull()
        val serializedVersion = when {
            major == null -> 6
            major >= 2021 || major == 6000 -> 8
            else -> 6
        }
        val shaderFileId = when (kind) {
            ShaderTemplateKind.BUILTIN_STANDARD_CUTOUT -> 46
            ShaderTemplateKind.URP_LIT -> 48
            ShaderTemplateKind.UNLIT_TRANSPARENT_CUTOUT -> 10750
        }
        val colorProp = if (kind == ShaderTemplateKind.URP_LIT) "_BaseColor" else "_Color"
        val texProp = if (kind == ShaderTemplateKind.URP_LIT) "_BaseMap" else "_MainTex"

        return """
            %YAML 1.1
            %TAG !u! tag:unity3d.com,2011:
            --- !u!21 &2100000
            Material:
              serializedVersion: $serializedVersion
              m_ObjectHideFlags: 0
              m_Name: CustomModMaterial
              m_Shader: {fileID: $shaderFileId, guid: 0000000000000000f000000000000000, type: 0}
              m_ShaderKeywords: _ALPHATEST_ON
              m_SavedProperties:
                serializedVersion: 3
                m_TexEnvs:
                - $texProp:
                    m_Texture: {fileID: 0}
                    m_Scale: {x: 1, y: 1}
                    m_Offset: {x: 0, y: 0}
                - _BumpMap:
                    m_Texture: {fileID: 0}
                    m_Scale: {x: 1, y: 1}
                    m_Offset: {x: 0, y: 0}
                m_Floats:
                - _Cutoff: 0.5
                - _Metallic: 0.0
                - _Smoothness: 0.5
                m_Colors:
                - $colorProp: {r: 1, g: 1, b: 1, a: 1}
        """.trimIndent()
    }

    private fun readHeader(stream: InputStream): ByteArray {
        val buf = ByteArray(160)
        var total = 0
        while (total < buf.size) {
            val r = stream.read(buf, total, buf.size - total)
            if (r <= 0) break
            total += r
        }
        return if (total == buf.size) buf else buf.copyOf(total)
    }

    private fun zlibCompress(data: ByteArray): ByteArray {
        val deflater = Deflater(6)
        deflater.setInput(data)
        deflater.finish()
        val baos = ByteArrayOutputStream(data.size / 2 + 64)
        val buffer = ByteArray(4096)
        while (!deflater.finished()) {
            val count = deflater.deflate(buffer)
            baos.write(buffer, 0, count)
        }
        deflater.end()
        return baos.toByteArray()
    }

    private fun pngChunk(tag: String, data: ByteArray): ByteArray {
        val tagBytes = tag.toByteArray(Charsets.US_ASCII)
        val crc = CRC32().apply {
            update(tagBytes)
            update(data)
        }.value
        return ByteBuffer.allocate(12 + data.size).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(data.size)
            put(tagBytes)
            put(data)
            putInt(crc.toInt())
        }.array()
    }
}
