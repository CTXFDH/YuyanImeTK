package com.yuyan.imemodule.speech

import android.content.Context
import com.yuyan.imemodule.speech.models.AsrModelProfile
import com.yuyan.imemodule.speech.models.AsrModelRegistry
import com.yuyan.imemodule.utils.queryFileName
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

class AsrModelManager(private val context: Context) {

    companion object {
        private const val PREFS_NAME = "asr_model"
        private const val KEY_SELECTED_MODEL = "selected_model"
        private const val TOKENS_FILE = "tokens.txt"

        private fun AsrModelProfile.toAsrModelInfo(): AsrModelInfo = AsrModelInfo(
            id = id,
            name = name,
            description = description,
            language = language,
            size = size,
            downloadUrl = downloadUrl,
            modelType = if (modelFile.isNotBlank()) "ctc" else "transducer",
            files = listOfNotNull(
                encoderFile.takeIf { it.isNotBlank() },
                decoderFile.takeIf { it.isNotBlank() },
                joinerFile.takeIf { it.isNotBlank() },
                modelFile.takeIf { it.isNotBlank() },
                tokensFile
            ),
            encoderFile = encoderFile,
            decoderFile = decoderFile,
            joinerFile = joinerFile,
            modelFile = modelFile,
            role = role
        )
    }

    data class AsrModelInfo(
        val id: String,
        val name: String,
        val description: String = "",
        val language: String,
        val size: String,
        val downloadUrl: String,
        val modelType: String = "transducer",
        val files: List<String>,
        val encoderFile: String = "",
        val decoderFile: String = "",
        val joinerFile: String = "",
        val modelFile: String = "",
        val role: String = AsrModelProfile.ROLE_STREAMING,
        val needsAutoPunctuation: Boolean = true
    )

    fun getAsrModels(): List<AsrModelInfo> {
        return AsrModelRegistry.streamingProfiles.map { it.toAsrModelInfo() }
    }

    fun isModelReady(): Boolean {
        return getSelectedModelInfo() != null
    }

    /** 第一遍或定稿模型任一已安装即视为可用。 */
    fun isAnyModelInstalled(): Boolean = isModelReady() || isRefinerInstalled()

    fun ensureAssetsModelInstalled(modelId: String = "zipformer-zh-int8") {
        // 已解除内置模型自动安装，由用户手动导入模型包
    }

    fun getModelInfo(modelId: String): AsrModelInfo =
        getAsrModels().find { it.id == modelId }
            ?: AsrModelRegistry.profileOrDefault(modelId).toAsrModelInfo()

    fun findEncoderFile(dir: File): File? = findFileMatching(dir) { it.name.contains("encoder", ignoreCase = true) && it.name.endsWith(".onnx", ignoreCase = true) }
    fun findDecoderFile(dir: File): File? = findFileMatching(dir) { it.name.contains("decoder", ignoreCase = true) && it.name.endsWith(".onnx", ignoreCase = true) }
    fun findJoinerFile(dir: File): File? = findFileMatching(dir) { it.name.contains("joiner", ignoreCase = true) && it.name.endsWith(".onnx", ignoreCase = true) }
    fun findTokensFile(dir: File): File? = findFileMatching(dir) { it.name.contains("tokens", ignoreCase = true) && it.name.endsWith(".txt", ignoreCase = true) }

    /** 单 onnx CTC 模型（SenseVoice）：优先 int8，其次 fp32。排除 transducer 三件套。 */
    fun findModelFile(dir: File): File? {
        val onnx = findFileMatching(dir) {
            it.name.endsWith(".onnx", ignoreCase = true) &&
                !it.name.contains("encoder", true) &&
                !it.name.contains("decoder", true) &&
                !it.name.contains("joiner", true)
        } ?: return null
        val int8 = findFileMatching(dir) {
            it.name.endsWith(".onnx", ignoreCase = true) && it.name.contains("int8", true) &&
                !it.name.contains("encoder", true) && !it.name.contains("decoder", true) &&
                !it.name.contains("joiner", true)
        }
        return int8 ?: onnx
    }

    fun findFileMatching(dir: File, predicate: (File) -> Boolean): File? {
        dir.listFiles()?.forEach { child ->
            if (child.isFile && predicate(child) && child.length() > 0) return child
            if (child.isDirectory) {
                val found = findFileMatching(child, predicate)
                if (found != null) return found
            }
        }
        return null
    }

    fun flattenModelDirectory(targetDir: File) {
        if (!targetDir.isDirectory) return

        fun promoteFiles(dir: File) {
            dir.listFiles()?.forEach { child ->
                if (child.isDirectory) {
                    promoteFiles(child)
                    child.delete()
                } else if (child.isFile) {
                    if (child.parentFile != targetDir) {
                        val dest = File(targetDir, child.name)
                        child.renameTo(dest)
                    }
                }
            }
        }
        promoteFiles(targetDir)
        val hasInt8 = targetDir.listFiles()?.any {
            it.isFile && it.name.lowercase().contains("int8") && it.name.endsWith(".onnx")
        } == true
        targetDir.listFiles()?.forEach { file ->
            if (file.isFile) {
                val name = file.name.lowercase()
                when {
                    name.contains("encoder") && name.endsWith(".onnx") && file.name != "encoder.int8.onnx" && file.name != "encoder.onnx" -> {
                        val targetName = if (name.contains("int8")) "encoder.int8.onnx" else "encoder.onnx"
                        file.renameTo(File(targetDir, targetName))
                    }
                    name.contains("decoder") && name.endsWith(".onnx") && file.name != "decoder.onnx" -> {
                        file.renameTo(File(targetDir, "decoder.onnx"))
                    }
                    name.contains("joiner") && name.endsWith(".onnx") && file.name != "joiner.int8.onnx" && file.name != "joiner.onnx" -> {
                        val targetName = if (name.contains("int8")) "joiner.int8.onnx" else "joiner.onnx"
                        file.renameTo(File(targetDir, targetName))
                    }
                    name.contains("tokens") && name.endsWith(".txt") && file.name != "tokens.txt" -> {
                        file.renameTo(File(targetDir, "tokens.txt"))
                    }
                    name.endsWith(".onnx") && !name.contains("encoder") && !name.contains("decoder") && !name.contains("joiner") -> {
                        // SenseVoice 单模型：优先保留 int8；fp32 副本在有 int8 时直接丢弃。
                        if (name.contains("int8")) {
                            if (file.name != "model.int8.onnx") file.renameTo(File(targetDir, "model.int8.onnx"))
                        } else if (hasInt8) {
                            file.delete()
                        } else if (file.name != "model.onnx") {
                            file.renameTo(File(targetDir, "model.onnx"))
                        }
                    }
                }
            }
        }
    }

    fun isModelInstalled(modelId: String): Boolean {
        val dir = getModelDir(modelId)
        if (!dir.isDirectory) {
            android.util.Log.d("AsrModelManager", "isModelInstalled: $modelId dir does not exist (${dir.absolutePath})")
            return false
        }
        val prof = AsrModelRegistry.findById(modelId)
        val tok = findTokensFile(dir)
        val installed = if (prof?.modelFile?.isNotBlank() == true) {
            findModelFile(dir) != null && tok != null
        } else {
            findEncoderFile(dir) != null && findDecoderFile(dir) != null &&
                findJoinerFile(dir) != null && tok != null
        }
        android.util.Log.d("AsrModelManager", "isModelInstalled: $modelId -> installed=$installed")
        return installed
    }

    fun getModelDir(modelId: String): File {
        return File(context.filesDir, "models/$modelId")
    }

    fun getSelectedModelDir(): File? {
        val info = getSelectedModelInfo() ?: return null
        val dir = getModelDir(info.id)
        if (dir.isDirectory && isModelInstalled(info.id)) return dir
        val modelsRoot = File(context.filesDir, "models")
        if (modelsRoot.isDirectory) {
            modelsRoot.listFiles()?.forEach { sub ->
                if (sub.isDirectory && isModelInstalled(sub.name)) {
                    return sub
                }
            }
        }
        return dir
    }

    fun getSelectedModelId(): String? {
        val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return sharedPrefs.getString(KEY_SELECTED_MODEL, null)?.takeIf { it.isNotBlank() }
    }

    fun getSelectedModelInfo(): AsrModelInfo? {
        val selectedId = getSelectedModelId()
        if (selectedId != null) {
            val prof = AsrModelRegistry.findById(selectedId)
            if (prof != null && prof.role != AsrModelProfile.ROLE_REFINER &&
                isModelInstalled(selectedId)
            ) {
                return prof.toAsrModelInfo()
            }
        }

        val found = AsrModelRegistry.streamingProfiles.firstOrNull {
            isModelInstalled(it.id)
        }
        if (found != null) return found.toAsrModelInfo()

        val modelsRoot = File(context.filesDir, "models")
        if (modelsRoot.isDirectory) {
            modelsRoot.listFiles()?.forEach { dir ->
                if (dir.isDirectory && isModelInstalled(dir.name)) {
                    val prof = AsrModelRegistry.findById(dir.name)
                    if (prof == null || prof.role != AsrModelProfile.ROLE_REFINER) {
                        return getModelInfo(dir.name)
                    }
                }
            }
        }
        return null
    }

    /** 已安装的整句定稿（第二遍）模型目录，未安装返回 null。 */
    fun getRefinerModelDir(): File? {
        val prof = AsrModelRegistry.refinerProfile ?: return null
        val dir = getModelDir(prof.id)
        return if (dir.isDirectory && isModelInstalled(prof.id)) dir else null
    }

    fun isRefinerInstalled(): Boolean = getRefinerModelDir() != null

    fun setModel(modelId: String) {
        val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        sharedPrefs.edit().putString(KEY_SELECTED_MODEL, modelId).apply()
    }

    /** 多选导入结果：成功 / 失败的包个数。 */
    data class ImportResult(val ok: Int, val failed: Int)

    fun importArchives(uris: List<android.net.Uri>): ImportResult {
        var ok = 0
        var failed = 0
        for (uri in uris) {
            if (importSingle(uri)) ok++ else failed++
        }
        return ImportResult(ok, failed)
    }

    private fun importSingle(uri: android.net.Uri): Boolean {
        val tempDir = File(context.filesDir, "models/_import_tmp_${System.currentTimeMillis()}")
        return try {
            if (tempDir.exists()) tempDir.deleteRecursively()
            tempDir.mkdirs()

            val cr = context.contentResolver
            val rawStream = cr.openInputStream(uri) ?: return false
            val success = BufferedInputStream(rawStream, 128 * 1024).use { bufferedStream ->
                bufferedStream.mark(4)
                val header = ByteArray(4)
                bufferedStream.read(header)
                bufferedStream.reset()

                val fileName = cr.queryFileName(uri)?.lowercase() ?: ""

                when {
                    fileName.endsWith(".onnx") || fileName.endsWith(".txt") ->
                        copyRaw(bufferedStream, fileName, tempDir)
                    (header[0] == 'B'.code.toByte() && header[1] == 'Z'.code.toByte()) || fileName.contains(".bz2") ->
                        extractTarBz2(bufferedStream, tempDir)
                    (header[0] == 0x1F.toByte() && header[1] == 0x8B.toByte()) || fileName.contains(".gz") ->
                        extractTarGz(bufferedStream, tempDir)
                    (header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()) || fileName.endsWith(".zip") ->
                        extractZip(bufferedStream, tempDir)
                    else ->
                        extractTarBz2(bufferedStream, tempDir) || extractZip(bufferedStream, tempDir)
                }
            }
            if (!success) return false

            val profileId = detectRoleId(tempDir)
            val targetDir = getModelDir(profileId)
            // 散件模型（如 SenseVoice 的 model.onnx + tokens.txt）可能分多次导入，
            // 这里做合并而不是清空目录，避免后一次导入把前一次的模型文件删掉。
            if (!targetDir.exists()) targetDir.mkdirs()
            moveFiles(tempDir, targetDir)
            flattenModelDirectory(targetDir)

            if (isModelInstalled(profileId)) {
                if (AsrModelRegistry.findById(profileId)?.role != AsrModelProfile.ROLE_REFINER) {
                    setModel(profileId)
                }
                android.util.Log.i("AsrModelManager", "importSingle: $uri -> $profileId OK")
                true
            } else {
                android.util.Log.e("AsrModelManager", "importSingle: incomplete model in $uri")
                false
            }
        } catch (e: Exception) {
            android.util.Log.e("AsrModelManager", "importSingle failed", e)
            false
        } finally {
            tempDir.deleteRecursively()
        }
    }

    /** 递归遍历临时目录，按 onnx 文件名特征判断属于第一遍还是第二遍模型。 */
    private fun detectRoleId(dir: File): String {
        var hasSenseVoice = false
        var hasThreePiece = false
        val all = ArrayList<File>()
        collectFiles(dir, all)
        for (f in all) {
            val n = f.name.lowercase()
            if (n.contains("sensevoice")) hasSenseVoice = true
            if (n.contains("encoder") || n.contains("decoder") || n.contains("joiner")) hasThreePiece = true
        }
        val refiner = AsrModelRegistry.refinerProfile
        val streaming = AsrModelRegistry.streamingProfiles.firstOrNull {
            it.id == "x-asr-480ms-zh-en-punct-int8"
        } ?: AsrModelRegistry.streamingProfiles.firstOrNull()

        // SenseVoice 单模型：文件名带 sensevoice，或目录里没有 transducer 三件套。
        if ((hasSenseVoice || !hasThreePiece) && refiner != null) return refiner.id
        return streaming?.id ?: AsrModelRegistry.default.id
    }

    private fun collectFiles(dir: File, out: MutableList<File>) {
        dir.listFiles()?.forEach { child ->
            if (child.isDirectory) collectFiles(child, out) else out.add(child)
        }
    }

    private fun moveFiles(from: File, to: File) {
        val all = ArrayList<File>()
        collectFiles(from, all)
        all.forEach { f ->
            val dest = File(to, f.name)
            f.copyTo(dest, overwrite = true)
        }
    }


    private fun copyRaw(inputStream: InputStream, rawName: String, targetDir: File): Boolean {
        return try {
            val name = File(rawName).name.ifBlank { "model.onnx" }
            val destFile = File(targetDir, name)
            BufferedOutputStream(destFile.outputStream(), 64 * 1024).use { out ->
                val buffer = ByteArray(64 * 1024)
                var len: Int
                while (inputStream.read(buffer).also { len = it } != -1) {
                    out.write(buffer, 0, len)
                }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun extractZip(inputStream: InputStream, targetDir: File): Boolean {
        return try {
            val zipIn = ZipInputStream(inputStream)
            var entry = zipIn.nextEntry
            var count = 0
            val buffer = ByteArray(64 * 1024)
            while (entry != null) {
                val fName = File(entry.name).name
                if (!entry.isDirectory && fName.isNotBlank()) {
                    val destFile = File(targetDir, fName)
                    BufferedOutputStream(destFile.outputStream(), 64 * 1024).use { out ->
                        var len: Int
                        while (zipIn.read(buffer).also { len = it } != -1) {
                            out.write(buffer, 0, len)
                        }
                    }
                    count++
                }
                zipIn.closeEntry()
                entry = zipIn.nextEntry
            }
            zipIn.close()
            count > 0
        } catch (_: Exception) {
            false
        }
    }

    private fun extractTarBz2(inputStream: InputStream, targetDir: File): Boolean {
        return try {
            val bz2In = BZip2CompressorInputStream(inputStream, true)
            val tarIn = TarArchiveInputStream(bz2In)
            extractTarStream(tarIn, targetDir)
        } catch (_: Exception) {
            false
        }
    }

    private fun extractTarGz(inputStream: InputStream, targetDir: File): Boolean {
        return try {
            val gzIn = GzipCompressorInputStream(inputStream, true)
            val tarIn = TarArchiveInputStream(gzIn)
            extractTarStream(tarIn, targetDir)
        } catch (_: Exception) {
            false
        }
    }

    private fun extractTarStream(tarIn: TarArchiveInputStream, targetDir: File): Boolean {
        return try {
            var entry = tarIn.nextTarEntry
            var count = 0
            val buffer = ByteArray(64 * 1024)
            val maxFileSize = 500 * 1024 * 1024L
            while (entry != null) {
                val fName = File(entry.name).name
                if (!entry.isDirectory && fName.isNotBlank() && entry.size < maxFileSize) {
                    val destFile = File(targetDir, fName)
                    BufferedOutputStream(destFile.outputStream(), 64 * 1024).use { out ->
                        var len: Int
                        while (tarIn.read(buffer).also { len = it } != -1) {
                            out.write(buffer, 0, len)
                        }
                    }
                    count++
                }
                entry = tarIn.nextTarEntry
            }
            tarIn.close()
            count > 0
        } catch (_: Exception) {
            false
        }
    }
}
