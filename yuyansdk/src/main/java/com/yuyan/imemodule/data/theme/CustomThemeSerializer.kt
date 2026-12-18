package com.yuyan.imemodule.data.theme

import com.yuyan.imemodule.utils.NostalgicSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonTransformingSerializer
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object CustomThemeSerializer : JsonTransformingSerializer<Theme.Custom>(Theme.Custom.serializer()) {

    val LenientJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    val WithMigrationStatus = NostalgicSerializer(this) {
        it.jsonObject[VERSION]?.jsonPrimitive?.content != CURRENT_VERSION
    }

    override fun transformSerialize(element: JsonElement): JsonElement =
        element.jsonObject.addVersion()

    override fun transformDeserialize(element: JsonElement): JsonElement {
        val jsonObj = element.jsonObject.removeVersion()
        val mutableMap = jsonObj.toMutableMap()
        mutableMap.remove("windowCornerRadiusDp")

        // 智能向下兼容：将旧主题中废弃的 atKey 参数自动迁移映射为 langKey 参数
        val atBg = mutableMap.remove("atKeyBackgroundColor")
        val atText = mutableMap.remove("atKeyTextColor")
        val atPress = mutableMap.remove("atKeyPressColor")

        if (!mutableMap.containsKey("langKeyBackgroundColor") && atBg != null) {
            mutableMap["langKeyBackgroundColor"] = atBg
        }
        if (!mutableMap.containsKey("langKeyTextColor") && atText != null) {
            mutableMap["langKeyTextColor"] = atText
        }
        if (!mutableMap.containsKey("langKeyPressColor") && atPress != null) {
            mutableMap["langKeyPressColor"] = atPress
        }

        for ((key, value) in jsonObj) {
            if ((value is JsonPrimitive) && value.isString) {
                val str = value.content.trim()
                if (str.startsWith("#") || str.startsWith("0x") || str.startsWith("0X")) {
                    val colorInt = parseThemeColorHex(str)
                    colorInt?.let {
                        mutableMap[key] = JsonPrimitive(it)
                    }
                }
            }
        }
        // 只留当前主题结构认识的字段：旧版本写进 theme.json 的已废弃字段
        // （例如 arrowButtonBackgroundColor、keyboardAlpha）会让严格模式的解析直接失败，
        // 法规化后统一丢弃，再回写就是干净的新格式。
        mutableMap.keys.retainAll(knownFieldNames)
        return JsonObject(mutableMap)
    }

    fun stripJsonComments(jsonText: String): String {
        val noBomText = jsonText.removePrefix("\uFEFF").replace("\uFEFF", "").trim()
        return noBomText.lineSequence().filterNot { line ->
            val trimmed = line.trim()
            trimmed.startsWith("#") || trimmed.startsWith("//")
        }.joinToString("\n").trim()
    }

    private fun Int.toHexString(): String {
        return String.format("#%08X", this)
    }

    private fun String.escapeJson(): String {
        return this.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r")
    }

    fun encodeToChineseAnnotatedHexJson(theme: Theme.Custom): String {
        val sb = StringBuilder()
        sb.append("{\n")
        sb.append("  # 主题名称\n")
        sb.append("  \"name\": \"${theme.name.escapeJson()}\",\n\n")

        sb.append("  # 是否为深色/夜间主题模式\n")
        sb.append("  \"isDark\": ${theme.isDark},\n\n")

        sb.append("  # 背景壁纸图片配置 (包含壁纸原图路径、亮度与选定裁剪坐标范围)\n")
        val bg = theme.backgroundImage
        if (bg != null) {
            val cropRectStr = if (bg.cropRect != null) {
                "{\"left\":${bg.cropRect.left},\"top\":${bg.cropRect.top},\"right\":${bg.cropRect.right},\"bottom\":${bg.cropRect.bottom}}"
            } else "null"
            sb.append("  \"backgroundImage\": {\"srcFilePath\":\"${bg.srcFilePath.escapeJson()}\",\"brightness\":${bg.brightness},\"cropRect\":$cropRectStr},\n\n")
        } else {
            sb.append("  \"backgroundImage\": null,\n\n")
        }

        sb.append("  # 左上角自定义 Logo 图片路径\n")
        val logo = theme.customLogoFilePath
        if (logo != null) {
            sb.append("  \"customLogoFilePath\": \"${logo.escapeJson()}\",\n")
        } else {
            sb.append("  \"customLogoFilePath\": null,\n")
        }

        sb.append("  # 左上角自定义 Logo 在原图中的选定裁剪范围\n")
        val logoRect = theme.customLogoCropRect
        if (logoRect != null) {
            sb.append("  \"customLogoCropRect\": {\"left\":${logoRect.left},\"top\":${logoRect.top},\"right\":${logoRect.right},\"bottom\":${logoRect.bottom}},\n\n")
        } else {
            sb.append("  \"customLogoCropRect\": null,\n\n")
        }

        sb.append("  # 系统内置键盘背景资源 ID\n")
        sb.append("  \"keyboardResources\": ${theme.keyboardResources},\n\n")

        sb.append("  # 候选词/工具栏区域背景颜色\n")
        sb.append("  \"barColor\": \"${theme.barColor.toHexString()}\",\n\n")

        sb.append("  # 键盘按键主区域背景颜色\n")
        sb.append("  \"keyboardColor\": \"${theme.keyboardColor.toHexString()}\",\n\n")

        sb.append("  # 普通字母按键背景颜色\n")
        sb.append("  \"keyBackgroundColor\": \"${theme.keyBackgroundColor.toHexString()}\",\n\n")

        sb.append("  # 普通按键主字母文字颜色\n")
        sb.append("  \"keyTextColor\": \"${theme.keyTextColor.toHexString()}\",\n\n")

        sb.append("  # 普通按键上端角标数字与标点符号颜色\n")
        sb.append("  \"keySmallSymbolColor\": \"${theme.keySmallSymbolColor.toHexString()}\",\n\n")

        sb.append("  # 双拼提示（韵母）文字颜色\n")
        sb.append("  \"keyMnemonicColor\": \"${theme.keyMnemonicColor.toHexString()}\",\n\n")

        sb.append("  # 回车/发送键 (主高亮按键) 背景颜色\n")
        sb.append("  \"accentKeyBackgroundColor\": \"${theme.accentKeyBackgroundColor.toHexString()}\",\n\n")

        sb.append("  # 回车/发送键文字与图标颜色\n")
        sb.append("  \"accentKeyTextColor\": \"${theme.accentKeyTextColor.toHexString()}\",\n\n")

        sb.append("  # 普通按键按下时的触摸高亮遮罩颜色\n")
        sb.append("  \"keyPressHighlightColor\": \"${theme.keyPressHighlightColor.toHexString()}\",\n\n")

        sb.append("  # 长按按键弹出放大气泡的背景颜色\n")
        sb.append("  \"popupBackgroundColor\": \"${theme.popupBackgroundColor.toHexString()}\",\n\n")

        sb.append("  # 长按弹窗气泡选中高亮色\n")
        sb.append("  \"popupHighlightColor\": \"${theme.popupHighlightColor.toHexString()}\",\n\n")

        sb.append("  # 功能按键 (如 Tab, Ctrl, 快捷键) 背景颜色\n")
        sb.append("  \"functionKeyBackgroundColor\": \"${theme.functionKeyBackgroundColor.toHexString()}\",\n\n")

        sb.append("  # 功能按键按下时的触摸高亮色\n")
        sb.append("  \"functionKeyPressHighlightColor\": \"${theme.functionKeyPressHighlightColor.toHexString()}\",\n\n")

        sb.append("  # 删除键 (⌫) 背景颜色\n")
        sb.append("  \"deleteKeyBackgroundColor\": \"${theme.deleteKeyBackgroundColor.toHexString()}\",\n\n")

        sb.append("  # 删除键文字与图标颜色\n")
        sb.append("  \"deleteKeyTextColor\": \"${theme.deleteKeyTextColor.toHexString()}\",\n\n")

        sb.append("  # 删除键按下高亮色\n")
        sb.append("  \"deleteKeyPressColor\": \"${theme.deleteKeyPressColor.toHexString()}\",\n\n")

        sb.append("  # 删除键长按「上滑清空」提示背景颜色\n")
        sb.append("  \"deleteSwipeHintBackgroundColor\": \"${theme.deleteSwipeHintBackgroundColor.toHexString()}\",\n\n")

        sb.append("  # 删除键长按「上滑清空」提示文字颜色\n")
        sb.append("  \"deleteSwipeHintTextColor\": \"${theme.deleteSwipeHintTextColor.toHexString()}\",\n\n")

        sb.append("  # 清空/重输键背景颜色\n")
        sb.append("  \"clearKeyBackgroundColor\": \"${theme.clearKeyBackgroundColor.toHexString()}\",\n\n")

        sb.append("  # 重输键文字与图标颜色\n")
        sb.append("  \"clearKeyTextColor\": \"${theme.clearKeyTextColor.toHexString()}\",\n\n")

        sb.append("  # 重输键按下高亮色\n")
        sb.append("  \"clearKeyPressColor\": \"${theme.clearKeyPressColor.toHexString()}\",\n\n")

        sb.append("  # 返回/退格控制键背景颜色\n")
        sb.append("  \"returnKeyBackgroundColor\": \"${theme.returnKeyBackgroundColor.toHexString()}\",\n\n")

        sb.append("  # 返回键文字与图标颜色\n")
        sb.append("  \"returnKeyTextColor\": \"${theme.returnKeyTextColor.toHexString()}\",\n\n")

        sb.append("  # 返回键按下高亮色\n")
        sb.append("  \"returnKeyPressColor\": \"${theme.returnKeyPressColor.toHexString()}\",\n\n")

        sb.append("  # Shift 键 (上档键) 小写状态背景颜色\n")
        sb.append("  \"shiftKeyBackgroundColor\": \"${theme.shiftKeyBackgroundColor.toHexString()}\",\n\n")

        sb.append("  # Shift 键 (上档键) 首字母大写状态背景颜色\n")
        sb.append("  \"shiftKeyActiveBackgroundColor\": \"${theme.shiftKeyActiveBackgroundColor.toHexString()}\",\n\n")

        sb.append("  # Shift 键 (上档键) 大写锁定状态背景颜色\n")
        sb.append("  \"shiftKeyLockBackgroundColor\": \"${theme.shiftKeyLockBackgroundColor.toHexString()}\",\n\n")

        sb.append("  # 上档键文字与图标颜色\n")
        sb.append("  \"shiftKeyTextColor\": \"${theme.shiftKeyTextColor.toHexString()}\",\n\n")

        sb.append("  # 上档键按下高亮色\n")
        sb.append("  \"shiftKeyPressColor\": \"${theme.shiftKeyPressColor.toHexString()}\",\n\n")

        sb.append("  # 中英切换键专属背景颜色\n")
        sb.append("  \"langKeyBackgroundColor\": \"${theme.langKeyBackgroundColor.toHexString()}\",\n\n")

        sb.append("  # 中英切换键文字与图标颜色\n")
        sb.append("  \"langKeyTextColor\": \"${theme.langKeyTextColor.toHexString()}\",\n\n")

        sb.append("  # 中英切换键按下高亮色\n")
        sb.append("  \"langKeyPressColor\": \"${theme.langKeyPressColor.toHexString()}\",\n\n")

        sb.append("  # 常用标点符号按键背景颜色\n")
        sb.append("  \"symbolKeyBackgroundColor\": \"${theme.symbolKeyBackgroundColor.toHexString()}\",\n\n")

        sb.append("  # 符号键文字与图标颜色\n")
        sb.append("  \"symbolKeyTextColor\": \"${theme.symbolKeyTextColor.toHexString()}\",\n\n")

        sb.append("  # 符号键按下高亮色\n")
        sb.append("  \"symbolKeyPressColor\": \"${theme.symbolKeyPressColor.toHexString()}\",\n\n")

        sb.append("  # 123 数字切换键背景颜色\n")
        sb.append("  \"numberKeyBackgroundColor\": \"${theme.numberKeyBackgroundColor.toHexString()}\",\n\n")

        sb.append("  # 123键文字与图标颜色\n")
        sb.append("  \"numberKeyTextColor\": \"${theme.numberKeyTextColor.toHexString()}\",\n\n")

        sb.append("  # 123键按下高亮色\n")
        sb.append("  \"numberKeyPressColor\": \"${theme.numberKeyPressColor.toHexString()}\",\n\n")

        sb.append("  # .句点键背景颜色\n")
        sb.append("  \"periodKeyBackgroundColor\": \"${theme.periodKeyBackgroundColor.toHexString()}\",\n\n")

        sb.append("  # .句点键文字与图标颜色\n")
        sb.append("  \"periodKeyTextColor\": \"${theme.periodKeyTextColor.toHexString()}\",\n\n")

        sb.append("  # .句点键按下高亮色\n")
        sb.append("  \"periodKeyPressColor\": \"${theme.periodKeyPressColor.toHexString()}\",\n\n")

        sb.append("  # 空格键背景颜色（留空则跟随功能键）\n")
        sb.append("  \"spaceKeyBackgroundColor\": \"${theme.spaceKeyBackgroundColor.toHexString()}\",\n\n")

        sb.append("  # 空格键文字与图标颜色\n")
        sb.append("  \"spaceKeyTextColor\": \"${theme.spaceKeyTextColor.toHexString()}\",\n\n")

        sb.append("  # 发送键按下高亮色\n")
        sb.append("  \"accentKeyPressColor\": \"${theme.accentKeyPressColor.toHexString()}\",\n\n")

        sb.append("  # 九宫格侧边高频符号栏背景颜色\n")
        sb.append("  \"sideSymbolKeyBackgroundColor\": \"${theme.sideSymbolKeyBackgroundColor.toHexString()}\",\n\n")

        sb.append("  # 九宫格侧边高频符号栏文字颜色\n")
        sb.append("  \"sideSymbolKeyTextColor\": \"${theme.sideSymbolKeyTextColor.toHexString()}\",\n\n")

        sb.append("  # 九宫格侧边高频符号栏按下高亮颜色\n")
        sb.append("  \"sideSymbolKeyPressColor\": \"${theme.sideSymbolKeyPressColor.toHexString()}\",\n\n")

        sb.append("  # 折叠箭头颜色\n")
        sb.append("  \"arrowButtonTextColor\": \"${theme.arrowButtonTextColor.toHexString()}\",\n\n")

        sb.append("  # 工具栏图标文字颜色\n")
        sb.append("  \"toolbarTextColor\": \"${theme.toolbarTextColor.toHexString()}\",\n\n")

        sb.append("  # 工具栏图标高亮/选中状态颜色\n")
        sb.append("  \"toolbarActiveIconColor\": \"${theme.toolbarActiveIconColor.toHexString()}\",\n\n")

        sb.append("  # 左上角默认 Logo 颜色（未选择自定义 Logo 图片时生效）\n")
        sb.append("  \"logoColor\": \"${theme.logoColor.toHexString()}\",\n\n")

        sb.append("  # 候选词列表文字颜色\n")
        sb.append("  \"candidateTextColor\": \"${theme.candidateTextColor.toHexString()}\",\n\n")

        sb.append("  # 候选词第一项（选中项）背景颜色\n")
        sb.append("  \"candidateActiveBackgroundColor\": \"${theme.candidateActiveBackgroundColor.toHexString()}\",\n\n")

        sb.append("  # 悬浮编码（拼音胶囊）文字颜色\n")
        sb.append("  \"composingTagTextColor\": \"${theme.composingTagTextColor.toHexString()}\",\n\n")

        sb.append("  # 悬浮编码（拼音胶囊）背景颜色\n")
        sb.append("  \"composingTagBackgroundColor\": \"${theme.composingTagBackgroundColor.toHexString()}\",\n\n")

        sb.append("  # 选定壁纸的高斯模糊度 (0-100)\n")
        sb.append("  \"backgroundBlurRadius\": ${theme.backgroundBlurRadius},\n\n")

        sb.append("  # 顶筛 5 个符号/首笔胶囊的背景颜色，从左到右逐个指定（第 1 个到第 5 个）\n")
        if (theme.sideSymbolColors.isNotEmpty()) {
            val items = theme.sideSymbolColors.joinToString(", ") { "\"${it.escapeJson()}\"" }
            sb.append("  \"sideSymbolColors\": [$items],\n\n")
        } else {
            sb.append("  \"sideSymbolColors\": [],\n\n")
        }

        sb.append("  # 数字行每个数字键 (1~0) 的背景颜色，键为数字本身\n")
        if (theme.numberRowColors.isNotEmpty()) {
            sb.append("  \"numberRowColors\": {\n")
            theme.numberRowColors.entries.forEachIndexed { idx, (digit, color) ->
                sb.append("    \"${digit.escapeJson()}\": \"${color.escapeJson()}\"")
                if (idx < theme.numberRowColors.size - 1) sb.append(",")
                sb.append("\n")
            }
            sb.append("  },\n\n")
        } else {
            sb.append("  \"numberRowColors\": {},\n\n")
        }

        sb.append("  # 其它单个按键的背景颜色，键为按键客制化 id (字母键=keycode)\n")
        if (theme.keyColors.isNotEmpty()) {
            sb.append("  \"keyColors\": {\n")
            theme.keyColors.entries.forEachIndexed { idx, (id, color) ->
                sb.append("    \"${id.escapeJson()}\": \"${color.escapeJson()}\"")
                if (idx < theme.keyColors.size - 1) sb.append(",")
                sb.append("\n")
            }
            sb.append("  },\n\n")
        } else {
            sb.append("  \"keyColors\": {},\n\n")
        }

        sb.append("  # 单独某个按键的自定义颜色覆盖规则 (键名/标签 -> 自定义背景色、字母色、角标符号色)\n")
        if (theme.keyCustomOverrides.isNotEmpty()) {
            sb.append("  \"keyCustomOverrides\": {\n")
            theme.keyCustomOverrides.entries.forEachIndexed { idx, (k, v) ->
                sb.append("    \"${k.escapeJson()}\": {")
                val parts = mutableListOf<String>()
                if (v.backgroundColor != null) parts.add("\"backgroundColor\": \"${v.backgroundColor}\"")
                if (v.textColor != null) parts.add("\"textColor\": \"${v.textColor}\"")
                if (v.smallSymbolColor != null) parts.add("\"smallSymbolColor\": \"${v.smallSymbolColor}\"")
                sb.append(parts.joinToString(", "))
                sb.append("}")
                if (idx < theme.keyCustomOverrides.size - 1) sb.append(",")
                sb.append("\n")
            }
            sb.append("  },\n\n")
        } else {
            sb.append("  \"keyCustomOverrides\": {},\n\n")
        }

        sb.append("  # 主题配置文件格式版本号\n")
        sb.append("  \"version\": \"2.0\"\n")

        sb.append("}")
        return sb.toString()
    }

    private fun JsonObject.addVersion() =
        JsonObject(this + (VERSION to JsonPrimitive(CURRENT_VERSION)))

    private fun JsonObject.removeVersion() =
        JsonObject(this - VERSION)

    private const val VERSION = "version"
    private const val CURRENT_VERSION = "2.0"

    /** 当前 [Theme.Custom] 序列化结构里真实存在的字段名 */
    private val knownFieldNames: Set<String> by lazy {
        val descriptor = Theme.Custom.serializer().descriptor
        (0 until descriptor.elementsCount)
            .mapTo(HashSet()) { descriptor.getElementName(it) }
    }
}
