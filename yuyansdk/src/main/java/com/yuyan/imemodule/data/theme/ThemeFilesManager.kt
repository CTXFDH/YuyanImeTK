package com.yuyan.imemodule.data.theme

import com.yuyan.imemodule.application.Launcher
import java.io.File

object ThemeFilesManager {

    val dir = File(Launcher.instance.context.getExternalFilesDir(null), "theme").also { it.mkdirs() }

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
            deleteThemeFileByName(oldName)
        }
        themeFile(theme).writeText(CustomThemeSerializer.encodeToChineseAnnotatedHexJson(theme))
    }

    fun deleteThemeFiles(theme: Theme.Custom) {
        getThemeDir(theme.name).deleteRecursively()
        File(dir, "${theme.name}.json").delete()
    }

    fun deleteThemeFileByName(name: String) {
        getThemeDir(name).deleteRecursively()
        File(dir, "$name.json").delete()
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
