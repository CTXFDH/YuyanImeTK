package com.yuyan.imemodule.data.theme

import android.content.Context
import android.util.Log
import com.yuyan.imemodule.application.Launcher
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

/**
 * 随 APK 发行的主题包（assets/theme_presets 下的 .yus），分两类发行：
 *
 * 1. 内置主题（大多数）：启动时直接解析成 Theme 对象交给 [ThemeManager.BuiltinThemes]，
 *    和黑金尊享、Pixel、Nord 这些代码内置主题平级——装完就有、不可编辑不可删除。
 *    主题包内自带的图片释放到应用内部目录 `files/bundled_themes/<主题名>/`。
 * 2. 可编辑主题（见 [EDITABLE_ASSETS]，绝大多数浅色/深色自制主题与两个月虹渐变）：装完/升级后
 *    释放到常规主题目录当普通自定义主题，归入「我的主题」，用户可以继续编辑、导出、删除。
 */
object BundledThemes {

    private const val TAG = "BundledThemes"
    private const val ASSET_DIR = "theme_presets"
    private const val INTERNAL_DIR = "bundled_themes"
    private const val PREFS_NAME = "bundled_themes"
    private const val KEY_MARKER = "installed_marker"

    /** 这几个主题包按「自定义主题」发行：释放到主题目录，允许用户编辑 */
    private val EDITABLE_ASSETS = setOf(
        "复刻-微信.yus",
        "复刻-微信暗.yus",
        "珊瑚晴白.yus",
        // 浅色系
        "青瓷月白.yus",
        "焦糖拿铁.yus",
        "薄荷汽水.yus",
        "雾霭青蓝.yus",
        "蜜桃奶霜.yus",
        // 深色系
        "夜空墨蓝.yus",
        "松林夜雨.yus",
        "樱灰夜.yus",
        "琥珀暗金.yus",
        "冰川深青.yus",
        // 渐变系列按「我的主题」发行
        "月虹渐变17.yus",
        "月虹渐变26.yus",
    )

    @Volatile
    private var cached: List<Theme.Custom>? = null

    /** 是否是随包发行的可编辑主题（assets 里还留着原始 .yus，可以「恢复默认」） */
    fun isEditableAsset(name: String): Boolean =
        EDITABLE_ASSETS.any { it.substringBeforeLast('.') == name }

    /** 把随包主题还原成出厂样式：删掉用户目录后重新解压原始 .yus */
    @Synchronized
    fun restoreEditableTheme(name: String) {
        val asset = EDITABLE_ASSETS.firstOrNull { it.substringBeforeLast('.') == name } ?: return
        val ctx = runCatching { Launcher.instance.context }.getOrNull() ?: return
        ThemeFilesManager.getThemeDir(name).takeIf { it.exists() }?.deleteRecursively()
        releaseOne(ctx, asset)
    }

    /** 提前加载：Launcher 里调用，必须早于 ThemeManager.init() 读取主题偏好 */
    fun prepare(context: Context) {
        themes(context)
    }

    /** 内置主题列表；进程内只解析一次 */
    fun themes(context: Context? = null): List<Theme.Custom> {
        cached?.let { return it }
        val ctx = context ?: runCatching { Launcher.instance.context }.getOrNull() ?: return emptyList()
        return load(ctx)
    }

    @Synchronized
    private fun load(context: Context): List<Theme.Custom> {
        cached?.let { return it }
        val result = ArrayList<Theme.Custom>()
        val assets = runCatching {
            context.assets.list(ASSET_DIR)
                ?.filter { it.endsWith(".yus", ignoreCase = true) }
                ?.sorted()
        }.getOrNull().orEmpty()

        assets.forEach { asset ->
            if (EDITABLE_ASSETS.contains(asset)) {
                // 可编辑主题：释放到主题目录后就交给 ThemeManager 当普通自定义主题
            } else {
                runCatching { parse(context, asset) }
                    .onSuccess { parsed -> if (parsed != null) result.add(parsed) }
                    .onFailure { Log.w(TAG, "解析内置主题 $asset 失败: ${it.message}") }
            }
        }
        cached = result

        // 可编辑主题：每个安装版本释放一次；用户删掉后同版本内不再塞回来
        runCatching { releaseEditableThemes(context, assets) }
            .onFailure { Log.w(TAG, "释放可编辑主题失败: ${it.message}") }

        // 上一版是把 .yus 解到外部主题目录当「自定义主题」用的；这里把和 APK 里完全一致的
        // 旧副本清掉，避免同一个主题在两处各出现一份。用户自己改过颜色的副本不动。
        result.forEach { cleanupLegacyCopy(it) }
        return result
    }

    private fun parse(context: Context, assetName: String): Theme.Custom? {
        var base: Theme.Custom? = null
        var logoEntry: Pair<String, ByteArray>? = null
        var srcEntry: Pair<String, ByteArray>? = null

        context.assets.open("$ASSET_DIR/$assetName").use { input ->
            ZipInputStream(BufferedInputStream(input)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val simple = entry.name.replace('\\', '/').substringAfterLast('/').lowercase()
                    when {
                        simple == "theme.json" -> {
                            val raw = zip.readBytes().toString(Charsets.UTF_8)
                            base = CustomThemeSerializer.LenientJson.decodeFromString(
                                CustomThemeSerializer.WithMigrationStatus,
                                CustomThemeSerializer.stripJsonComments(raw)
                            ).first
                        }

                        simple.startsWith("logo.") -> logoEntry = simple to zip.readBytes()
                        simple.startsWith("src.") || simple.startsWith("background_src.") ->
                            srcEntry = simple to zip.readBytes()
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }

        val theme = base ?: return null
        val name = theme.name.ifEmpty { assetName.substringBeforeLast('.') }
        val mediaDir = File(File(context.filesDir, INTERNAL_DIR), name)

        val logoPath = logoEntry?.let { (fileName, bytes) ->
            writeIfChanged(File(mediaDir, fileName), bytes)?.absolutePath
        }
        val srcPath = srcEntry?.let { (fileName, bytes) ->
            writeIfChanged(File(mediaDir, fileName), bytes)?.absolutePath
        }
        val background = if (srcPath != null) {
            Theme.Custom.CustomBackground(
                srcFilePath = srcPath,
                brightness = theme.backgroundImage?.brightness ?: 100,
                cropRect = theme.backgroundImage?.cropRect,
            )
        } else {
            theme.backgroundImage
        }

        return theme.copy(
            name = name,
            backgroundImage = background,
            customLogoFilePath = logoPath ?: theme.customLogoFilePath,
        )
    }

    private fun writeIfChanged(dest: File, bytes: ByteArray): File? = runCatching {
        if (!dest.exists() || dest.length() != bytes.size.toLong()) {
            dest.parentFile?.mkdirs()
            FileOutputStream(dest).use { it.write(bytes) }
        }
        dest
    }.getOrNull()

    /**
     * 把 [EDITABLE_ASSETS] 里的主题包释放到常规主题目录，当普通自定义主题用。
     * 标记 = APK lastUpdateTime + 可编辑主题清单哈希：安装版本变化、或随包主题增减时会重新走一遍。
     * 覆盖安装（有旧标记）时，随包主题一律用新包内容替换掉用户目录里的旧版本，
     * 避免老格式 theme.json 残留导致主题不显示；同版本内不再覆盖，手动删掉的也不会复活。
     */
    private fun releaseEditableThemes(context: Context, assets: List<String>) {
        val editable = assets.filter { EDITABLE_ASSETS.contains(it) }
        if (editable.isEmpty()) return
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val marker = currentMarker(context) + "#" + editable.sorted().joinToString("|").hashCode()
        if (sp.getString(KEY_MARKER, null) == marker) return
        // 已经跑过一轮说明是升级安装：这次要清掉用户目录里的旧版本主题
        val replacingOldThemes = sp.contains(KEY_MARKER)

        var failed = 0
        editable.forEach { asset ->
            runCatching { releaseOne(context, asset, replaceExisting = replacingOldThemes) }
                .onFailure {
                    failed++
                    Log.w(TAG, "释放主题 $asset 失败: ${it.message}")
                }
        }
        // 有任何一个没放出来就不写标记：下次启动会整批重试，
        // 避免一次偶发失败（外部存储没挂载、目录被占用）导致某个随包主题永久缺失。
        if (failed == 0) {
            sp.edit().putString(KEY_MARKER, marker).apply()
        } else {
            Log.w(TAG, "有 $failed 个随包主题释放失败，下次启动重试")
        }
    }

    /** 安装版本变化（lastUpdateTime 不同）就当作一次新的释放时机 */
    @Suppress("DEPRECATION")
    private fun currentMarker(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime.toString()
    }.getOrDefault("0")

    private fun releaseOne(context: Context, assetName: String, replaceExisting: Boolean = false) {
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
        // 升级安装：先删掉用户目录里的旧版本副本，再用新包重新铺一遍，
        // 否则老格式的 theme.json 会一直占着同名目录、新主题反而加载不出来。
        if (replaceExisting) ThemeFilesManager.deleteThemeFileByName(name)
        val themeDir = ThemeFilesManager.getThemeDir(name)
        // 同版本内已经存在就不覆盖（用户改过的不动，删掉的也不复活）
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

    /** 清掉上一版遗留的外部副本：只有内容和 APK 里那份一致（没被用户改过）才删 */
    private fun cleanupLegacyCopy(bundled: Theme.Custom) {
        runCatching {
            val dir = File(ThemeFilesManager.dir, bundled.name)
            val json = File(dir, "theme.json")
            if (!json.exists()) return
            val legacy = CustomThemeSerializer.LenientJson.decodeFromString(
                CustomThemeSerializer.WithMigrationStatus,
                CustomThemeSerializer.stripJsonComments(json.readText())
            ).first
            val identical = legacy.copy(customLogoFilePath = null) == bundled.copy(customLogoFilePath = null)
            if (identical) dir.deleteRecursively()
        }.onFailure { Log.w(TAG, "清理内置主题旧副本 ${bundled.name} 失败: ${it.message}") }
    }
}
