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

    /**
     * 顶筛胶囊的固定顺序。它只用来定义「有几格、第几格」，
     * 真正的颜色绑定的是格子位置，不是这里的文字——
     * 用户改掉某一格的符号、或者这一格换成笔画显示，颜色都跟着格子走。
     */
    val SIDE_SYMBOL_ORDER = arrayOf("，", "。", "？", "！", "～", "：", "；", ".", "、", ",")

    /**
     * 按胶囊在顶筛那一排里的「格子位置」取客制化 id。
     * 颜色必须跟着格子走，不能跟着符号文字走：用户把第 1 格的「，」改成「/」之后，
     * 按文字查不到对应 id，颜色就会掉回主题默认色（表现为「改符号后胶囊颜色也变了」）。
     */
    fun sideSymbolCustomIdBySlot(slot: Int): Int {
        return if (slot in SIDE_SYMBOL_ORDER.indices) SIDE_SYMBOL_CUSTOM_ID_BASE + slot else -1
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

    /** 按格子位置取符号胶囊的自定义颜色，没设过返回 null */
    fun getSideSymbolColorBySlot(context: Context, layoutKey: String, slot: Int): Int? {
        val id = sideSymbolCustomIdBySlot(slot)
        return if (id < 0) null else getCustomColor(context, layoutKey, id)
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
