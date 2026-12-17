package com.yuyan.imemodule.data.theme

import android.content.Context
import android.util.Log
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

/**
 * 随 APK 发行的内置主题。
 *
 * `.yus` 主题包放在 `assets/theme_presets/` 下，每次安装/升级后的首次启动会解包到
 * `files/theme/<主题名>/`（theme.json + logo.png / src.png），此后它们就和普通自定义主题
 * 一样可被选中、编辑——但不再依赖外部文件，装完就有。
 *
 * 每个安装版本只释放一次（用 APK 的 lastUpdateTime 做标记），用户手动删掉的主题
 * 不会在同版本内被强行塞回来。
 */
object BundledThemes {

    private const val TAG = "BundledThemes"
    private const val ASSET_DIR = "theme_presets"
    private const val PREFS_NAME = "bundled_themes"
    private const val KEY_MARKER = "installed_marker"

    fun installIfNeeded(context: Context) {
        runCatching {
            val marker = currentMarker(context)
            val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (sp.getString(KEY_MARKER, null) == marker) return

            val assets = context.assets.list(ASSET_DIR).orEmpty()
                .filter { it.endsWith(".yus", ignoreCase = true) }
            assets.forEach { asset ->
                runCatching { installOne(context, asset) }
                    .onFailure { Log.w(TAG, "释放内置主题 $asset 失败: ${it.message}") }
            }
            // 标记写入，同版本内不再重复释放
            sp.edit().putString(KEY_MARKER, marker).apply()
        }.onFailure { Log.w(TAG, "释放内置主题失败: ${it.message}") }
    }

    /** 安装版本变化（lastUpdateTime 不同）就当作一次新的释放时机 */
    @Suppress("DEPRECATION")
    private fun currentMarker(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime.toString()
    }.getOrDefault("0")

    private fun installOne(context: Context, assetName: String) {
        val tempDir = File(context.cacheDir, "bundled_theme_tmp").apply {
            deleteRecursively()
            mkdirs()
        }
        var theme: Theme.Custom? = null
        var logoFile: File? = null
        var srcFile: File? = null

        context.assets.open("$ASSET_DIR/$assetName").use { input ->
            ZipInputStream(BufferedInputStream(input)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val simple = entry.name.replace('\\', '/').substringAfterLast('/').lowercase()
                    when {
                        simple == "theme.json" -> {
                            val raw = zip.readBytes().toString(Charsets.UTF_8)
                            theme = CustomThemeSerializer.LenientJson.decodeFromString(
                                CustomThemeSerializer.WithMigrationStatus,
                                CustomThemeSerializer.stripJsonComments(raw)
                            ).first
                        }

                        simple.startsWith("logo.") -> {
                            val dest = File(tempDir, simple)
                            FileOutputStream(dest).use { zip.copyTo(it) }
                            logoFile = dest
                        }

                        simple.startsWith("src.") || simple.startsWith("background_src.") -> {
                            val dest = File(tempDir, simple)
                            FileOutputStream(dest).use { zip.copyTo(it) }
                            srcFile = dest
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }

        val base = theme ?: return
        val name = base.name.ifEmpty { assetName.substringBeforeLast('.') }
        val themeDir = ThemeFilesManager.getThemeDir(name)
        // 已经存在（用户改过或之前装过）就不覆盖
        if (File(themeDir, "theme.json").exists()) return

        val finalLogoPath = logoFile?.let { logo ->
            logo.copyTo(File(themeDir, "logo.${logo.extension}"), overwrite = true).absolutePath
        }
        val finalSrcPath = srcFile?.let { src ->
            src.copyTo(File(themeDir, "src.${src.extension}"), overwrite = true).absolutePath
        }

        val background = if (finalSrcPath != null) {
            base.backgroundImage?.let { bg ->
                Theme.Custom.CustomBackground(
                    srcFilePath = finalSrcPath,
                    brightness = bg.brightness,
                    cropRect = bg.cropRect,
                )
            }
        } else {
            base.backgroundImage
        }

        ThemeFilesManager.saveThemeFiles(
            base.copy(
                name = name,
                backgroundImage = background,
                customLogoFilePath = finalLogoPath ?: base.customLogoFilePath,
            )
        )
        tempDir.deleteRecursively()
    }
}
