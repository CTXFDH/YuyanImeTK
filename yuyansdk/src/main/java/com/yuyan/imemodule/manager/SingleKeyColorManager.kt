package com.yuyan.imemodule.manager

import android.content.Context
import com.yuyan.imemodule.application.Launcher
import com.yuyan.imemodule.data.theme.toThemeColorHex
import com.yuyan.imemodule.keyboard.KeyboardManager
import com.yuyan.imemodule.utils.KeyboardLoaderUtil

object SingleKeyColorManager {

    private const val PREF_NAME = "single_key_colors_pref"

    /**
     * 顶筛/侧筛的“符号胶囊”不是 SoftKey（它们由 PrefixAdapter 画，整行共用一个
     * USER_KEYCODE_LEFT_SYMBOL），客制化时得给每个符号一个固定 id 才能分别存颜色。
     */
    private const val SIDE_SYMBOL_CUSTOM_ID_BASE = 910000

    /** 数字行按键客制化 id 起始值（数字行的键 customId = 本值 + 数字本身） */
    const val NUMBER_LINE_CUSTOM_ID_BASE = 900000

    /** 顶筛胶囊的个数（主题里 sideSymbolColors 的长度） */
    const val SIDE_SYMBOL_SLOTS = 5

    /** 符号胶囊的固定顺序，决定各自的客制化 id，改动会导致已存颜色错位 */
    val SIDE_SYMBOL_ORDER = arrayOf("，", "。", "？", "！", "～", "：", "；", ".", "、", ",")

    /**
     * 顶筛那一排同一格会换脸：空闲是标点（，。？！～），有候选字时切成笔画（一丨丿丶乙）。
     * 用户眼里这就是同一个键，所以笔画直接沿用同一格标点的颜色 id。
     */
    private val SIDE_STROKE_ALIAS = mapOf(
        "一" to "，",
        "丨" to "。",
        "丿" to "？",
        "丶" to "！",
        "乙" to "～",
        "乛" to "～",
        // 顶筛实际用的折笔字形是注音「ㄥ」(U+3025)，不是汉字「乙」；漏掉它会让第 5 个胶囊
        // 在有候选时取不到主题色，回落到侧栏符号底色（表现为输入状态颜色突变）
        "ㄥ" to "～",
        "ㄣ" to "～",
    )

    /** 符号胶囊的客制化 id；不在固定表里（不会出现在顶筛那 5 格）返回 -1 */
    fun sideSymbolCustomId(label: String): Int {
        val index = sideSymbolIndex(label)
        return if (index >= 0) SIDE_SYMBOL_CUSTOM_ID_BASE + index else -1
    }

    private fun getPrefKey(layoutKey: String, code: Int): String = "${layoutKey}_$code"

    fun getCustomColor(context: Context, layoutKey: String, code: Int): Int? {
        val sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val key = getPrefKey(layoutKey, code)
        return if (sp.contains(key)) sp.getInt(key, 0) else null
    }

    fun setCustomColor(context: Context, layoutKey: String, code: Int, color: Int) {
        val sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        sp.edit().putInt(getPrefKey(layoutKey, code), color).apply()
        notifyKeyboardChanged()
    }

    fun removeCustomColor(context: Context, layoutKey: String, code: Int) {
        val sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        sp.edit().remove(getPrefKey(layoutKey, code)).apply()
        notifyKeyboardChanged()
    }

    fun restoreDefaults(context: Context, layoutKey: String? = null) {
        val sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        if (layoutKey == null) {
            sp.edit().clear().apply()
        } else {
            val editor = sp.edit()
            val prefix = "${layoutKey}_"
            for (key in sp.all.keys) {
                if (key.startsWith(prefix)) {
                    editor.remove(key)
                }
            }
            editor.apply()
        }
        notifyKeyboardChanged()
    }

    fun getEffectiveCustomColor(skbLayoutMode: Int, code: Int): Int? {
        val context = Launcher.instance.context
        val layoutKey = SlideUpSymbolManager.getLayoutKey(skbLayoutMode)
        return getCustomColor(context, layoutKey, code)
    }

    /** 取某个符号胶囊（顶筛/侧筛那一排）的自定义颜色，没设过返回 null */
    fun getSideSymbolColor(context: Context, layoutKey: String, label: String): Int? {
        val id = sideSymbolCustomId(label)
        return if (id < 0) null else getCustomColor(context, layoutKey, id)
    }

    /** 符号胶囊在顶筛那一排里的位置（0 起），笔画按别名对齐到对应符号；不在表内返回 -1 */
    fun sideSymbolIndex(label: String): Int {
        val idx = SIDE_SYMBOL_ORDER.indexOf(SIDE_STROKE_ALIAS[label] ?: label)
        if (idx >= 0) return idx
        // 兜底：任何首笔字形（横竖撇点折）按笔画顺序落到同一格的标点上，
        // 将来再换折笔写法也不会掉色
        val strokeIdx = com.yuyan.imemodule.service.CharFirstStrokeMap.STROKE_LABELS.indexOf(label)
        return if (strokeIdx in 0 until SIDE_SYMBOL_SLOTS) strokeIdx else -1
    }

    /**
     * 把当前布局下用户设过的所有单键颜色整理成主题能用的三份参数：
     * 顶筛 5 个胶囊、数字行 1~0、其它单键。
     */
    fun collectColorsForTheme(context: Context, layoutKey: String): ThemeKeyColors {
        val sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val prefix = "${layoutKey}_"
        val sideColors = MutableList(SIDE_SYMBOL_SLOTS) { "" }
        val numberColors = LinkedHashMap<String, String>()
        val keyColors = LinkedHashMap<String, String>()
        for ((prefKey, value) in sp.all) {
            if (!prefKey.startsWith(prefix)) continue
            val id = prefKey.removePrefix(prefix).toIntOrNull() ?: continue
            val color = (value as? Int) ?: continue
            val hex = color.toThemeColorHex()
            when {
                id >= SIDE_SYMBOL_CUSTOM_ID_BASE && id < SIDE_SYMBOL_CUSTOM_ID_BASE + SIDE_SYMBOL_SLOTS ->
                    sideColors[id - SIDE_SYMBOL_CUSTOM_ID_BASE] = hex
                id >= NUMBER_LINE_CUSTOM_ID_BASE && id < NUMBER_LINE_CUSTOM_ID_BASE + 10 ->
                    numberColors[(id - NUMBER_LINE_CUSTOM_ID_BASE).toString()] = hex
                else -> keyColors[id.toString()] = hex
            }
        }
        return ThemeKeyColors(sideColors, numberColors, keyColors)
    }

    data class ThemeKeyColors(
        val sideSymbolColors: List<String>,
        val numberRowColors: Map<String, String>,
        val keyColors: Map<String, String>,
    )

    private fun notifyKeyboardChanged() {
        KeyboardLoaderUtil.instance.clearKeyboardMap()
        KeyboardManager.instance.clearKeyboard()
    }
}
