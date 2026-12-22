package com.yuyan.imemodule.data.theme

import com.yuyan.imemodule.application.Launcher
import java.io.File

object ThemeFilesManager {

    val dir = File(Launcher.instance.context.getExternalFilesDir(null), "theme").also { it.mkdirs() }

    private const val BDS_SHARED_DIR = ".bds_shared"
    private val BDS_POINTER_FILES = listOf("bds_skin_path.txt", "bds_skin_mode.txt")

    fun getThemeDir(themeName: String): File {
        return File(dir, themeName).apply { mkdirs() }
    }

    /**
     * 只读场景用的主题目录：不 mkdirs。
     * 内置主题并没有对应的外部目录，用 getThemeDir 去查皮肤会凭空建出一堆空文件夹。
     */
    fun peekThemeDir(themeName: String): File = File(dir, themeName)

    private fun themeFile(theme: Theme.Custom) = File(getThemeDir(theme.name), "theme.json")

    fun generateNextThemeName(): String {
        return generateUniqueThemeName("Theme 1")
    }

    fun generateUniqueThemeName(preferredName: String): String {
        val customThemes = listThemes()
        val existingNames = customThemes.map { it.name }.toSet()
        if (!existingNames.contains(preferredName)) {
            return preferredName
        }
        var index = 1
        while (existingNames.contains("$preferredName ($index)")) {
            index++
        }
        return "$preferredName ($index)"
    }

    fun newCustomBackgroundImages(): Pair<String, File> {
        val themeName = generateNextThemeName()
        val themeDir = getThemeDir(themeName)
        val srcImageFile = File(themeDir, "src.png")
        return Pair(themeName, srcImageFile)
    }

    fun saveThemeFiles(theme: Theme.Custom, oldName: String? = null) {
        if (!oldName.isNullOrEmpty() && oldName != theme.name) {
            // 改名时先把百度皮肤的资源指针搬到新目录：皮肤资源在 .bds_shared 里，
            // 只搬 theme.json 会让新名字的主题丢掉皮肤。
            migrateBdsSkinPointer(oldName, theme.name)
            themeFile(theme).writeText(CustomThemeSerializer.encodeToChineseAnnotatedHexJson(theme))
            // 新目录此时已指向同一份共享资源，删旧目录不会把资源带走。
            deleteThemeFileByName(oldName)
            return
        }
        themeFile(theme).writeText(CustomThemeSerializer.encodeToChineseAnnotatedHexJson(theme))
    }

    fun deleteThemeFiles(theme: Theme.Custom) = deleteThemeFileByName(theme.name)

    fun deleteThemeFileByName(name: String) {
        // 用 peekThemeDir：删一个不存在的主题时不该顺手建出空目录
        val themeDir = peekThemeDir(name)
        val sharedSkinRoot = bdsSkinRootOf(themeDir)
        themeDir.deleteRecursively()
        File(dir, "$name.json").delete()
        // 百度皮肤的浅色 / 深色是两个主题共用一份 .bds_shared 资源：
        // 只剩一个时保留资源，两个都删掉才回收。
        releaseBdsSharedIfUnused(sharedSkinRoot)
    }

    private fun bdsSkinRootOf(themeDir: File): File? {
        val pointer = File(themeDir, "bds_skin_path.txt")
        if (!pointer.isFile) return null
        return runCatching { File(pointer.readText().trim()) }.getOrNull()
    }

    private fun migrateBdsSkinPointer(oldName: String, newName: String) {
        val oldDir = peekThemeDir(oldName)
        if (!oldDir.isDirectory) return
        val newDir = getThemeDir(newName)
        BDS_POINTER_FILES.forEach { fileName ->
            val src = File(oldDir, fileName)
            if (!src.isFile) return@forEach
            runCatching { File(newDir, fileName).writeText(src.readText()) }
        }
    }

    private fun releaseBdsSharedIfUnused(root: File?) {
        if (root == null) return
        val sharedRootDir = File(dir, BDS_SHARED_DIR)
        val canonicalRoot = runCatching { root.canonicalFile }.getOrNull() ?: return
        // 只管 .bds_shared 下的共享目录，其它位置的资源一律不动
        if (canonicalRoot.parentFile?.canonicalFile != sharedRootDir.canonicalFile) return

        val stillUsed = dir.listFiles()?.any { sub ->
            sub.isDirectory && sub.name != BDS_SHARED_DIR &&
                runCatching {
                    bdsSkinRootOf(sub)?.canonicalFile == canonicalRoot
                }.getOrDefault(false)
        } == true
        if (stillUsed) return

        root.deleteRecursively()
        // 共享目录空了就一起收掉，不留一个空壳文件夹
        if (sharedRootDir.listFiles()?.isEmpty() == true) sharedRootDir.delete()
    }

    fun listThemes(): MutableList<Theme.Custom> {
        val themes = mutableListOf<Theme.Custom>()
        val seenNames = mutableSetOf<String>()

        // 1. 优先扫描专属文件夹格式 files/theme/<theme_name>/theme.json
        dir.listFiles()?.forEach { subFile ->
            if (subFile.isDirectory) {
                val jsonFile = File(subFile, "theme.json")
                if (jsonFile.exists()) {
                    runCatching {
                        val sanitizedJson = CustomThemeSerializer.stripJsonComments(jsonFile.readText())
                        val pair = CustomThemeSerializer.LenientJson.decodeFromString(CustomThemeSerializer.WithMigrationStatus, sanitizedJson)
                        val theme = pair.first
                        val migrated = pair.second
                        if (!seenNames.contains(theme.name)) {
                            // 文件夹名与内部主题名不一致（多为早期推送/改名残留的残目录）时，
                            // 若规范命名的目录已存在，则这个残目录视为脏数据直接清掉，
                            // 否则残目录会抢占同名主题（其 logo 等相对路径失效）。
                            if (subFile.name != theme.name) {
                                val canonicalDir = getThemeDir(theme.name)
                                if (File(canonicalDir, "theme.json").exists()) {
                                    subFile.deleteRecursively()
                                    return@runCatching
                                }
                            }
                            seenNames.add(theme.name)
                            if (migrated) saveThemeFiles(theme)
                            themes.add(theme)
                        } else {
                            if (subFile.name != theme.name) {
                                subFile.deleteRecursively()
                            }
                        }
                    }
                }
            } else if (subFile.isFile && subFile.extension == "json") {
                // 2. 自动无缝迁移旧版散落的 files/theme/<name>.json 文件到专属文件夹
                runCatching {
                    val sanitizedJson = CustomThemeSerializer.stripJsonComments(subFile.readText())
                    val pair = CustomThemeSerializer.LenientJson.decodeFromString(CustomThemeSerializer.WithMigrationStatus, sanitizedJson)
                    val theme = pair.first
                    saveThemeFiles(theme)
                    subFile.delete()
                    if (!seenNames.contains(theme.name)) {
                        seenNames.add(theme.name)
                        themes.add(theme)
                    }
                }
            }
        }
        return themes.sortedByDescending { getThemeDir(it.name).lastModified() }.toMutableList()
    }

}
