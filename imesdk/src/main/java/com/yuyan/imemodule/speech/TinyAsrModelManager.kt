package com.yuyan.imemodule.speech

import android.content.Context
import android.util.Log
import java.io.BufferedOutputStream
import java.io.File

/**
 * TinyASR 独立模型目录与就绪判定，与现有 onnx [AsrModelManager] 互不影响。
 *
 * 模型已随 APK 内置在 `assets/tinyasr/`（本体文件），首装/首次使用时由
 * [ensureAssetsInstalled] 拷贝释放到 `filesDir/models/tinyasr/`，无需用户手动导入。
 *
 * 目录：`filesDir/models/tinyasr/`
 * - `<lang>.tzf`   识别模型（未压缩，TZF 格式）
 * - `silero_vad.onnx`  VAD
 * - `tinypar.tpar`  长文分段模型（可选）
 */
class TinyAsrModelManager(private val context: Context) {

    private companion object {
        const val TAG = "TinyAsrModelManager"
        const val ASSET_DIR = "tinyasr"
        val BUNDLED_EXTS = listOf("tzf", "onnx", "tpar", "bin")
    }

    val modelDir: File
        get() = File(context.filesDir, "models/tinyasr")

    /** 识别模型 .tzf（排除 .tpar）。 */
    fun asrFile(): File? = findFile { it.name.endsWith(".tzf", ignoreCase = true) }

    fun vadFile(): File? = findFile { it.name.endsWith(".onnx", ignoreCase = true) }

    fun paraFile(): File? = findFile { it.name.endsWith(".tpar", ignoreCase = true) }

    /** 识别模型与 VAD 齐备即视为可用；分段模型缺失不阻断。 */
    fun isReady(): Boolean = asrFile() != null && vadFile() != null

    /**
     * 内置 assets 中是否已带识别模型（.tzf）与 VAD（.onnx）。
     * 模型随 APK 内置，首装尚未解压到 filesDir 时即可据此判定就绪，避免入口
     * 在解压前就把语音识别拦成"未导入模型"。
     */
    fun hasBundledAssets(): Boolean {
        val names = try {
            context.assets.list(ASSET_DIR) ?: return false
        } catch (e: Exception) {
            Log.w(TAG, "list assets $ASSET_DIR failed: ${e.message}")
            return false
        }
        return names.any { it.substringAfterLast('.', "").lowercase() == "tzf" } &&
            names.any { it.substringAfterLast('.', "").lowercase() == "onnx" }
    }

    /**
     * 把 APK 内置的模型本体拷贝到模型目录。幂等：已存在且非空的文件跳过，
     * 重复调用不会重复拷贝。须在后台线程调用（含 IO）。
     */
    fun ensureAssetsInstalled() {
        val dir = modelDir
        if (!dir.exists()) dir.mkdirs()
        val names = try {
            context.assets.list(ASSET_DIR) ?: emptyArray()
        } catch (e: Exception) {
            Log.w(TAG, "list assets $ASSET_DIR failed: ${e.message}")
            emptyArray()
        }
        names.forEach { name ->
            val ext = name.substringAfterLast('.', "").lowercase()
            if (ext !in BUNDLED_EXTS) return@forEach
            val outFile = File(dir, name)
            if (outFile.exists() && outFile.length() > 0) return@forEach
            try {
                context.assets.open("$ASSET_DIR/$name").use { input ->
                    BufferedOutputStream(outFile.outputStream(), 64 * 1024).use { out ->
                        val buffer = ByteArray(64 * 1024)
                        var len: Int
                        while (input.read(buffer).also { len = it } != -1) {
                            out.write(buffer, 0, len)
                        }
                    }
                }
                Log.i(TAG, "released bundled model: $name")
            } catch (e: Exception) {
                Log.e(TAG, "release bundled model failed: $name", e)
                outFile.delete()
            }
        }
    }

    private fun findFile(predicate: (File) -> Boolean): File? {
        val dir = modelDir
        if (!dir.isDirectory) return null
        dir.listFiles()?.forEach { child ->
            if (child.isFile && child.length() > 0 && predicate(child)) return child
        }
        return null
    }
}
