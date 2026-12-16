package com.yuyan.imemodule.manager

import android.content.Context
import com.yuyan.imemodule.application.Launcher
import com.yuyan.imemodule.data.theme.ThemeManager

/**
 * 按“被输入的 App”单独指定键盘用亮色还是暗色主题，优先级高于「跟随系统夜间模式」。
 *
 * 输入法能拿到的宿主信息只有 EditorInfo.packageName，所以这里按包名记录，
 * 一个包名只会在亮色名单或暗色名单其中一边。
 */
object AppThemeModeManager {

    private const val PREF_NAME = "app_theme_mode_pref"
    private const val KEY_LIGHT = "light_apps"
    private const val KEY_DARK = "dark_apps"

    private fun sp(context: Context) = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun lightApps(context: Context): Set<String> =
        sp(context).getStringSet(KEY_LIGHT, emptySet())?.toSet() ?: emptySet()

    fun darkApps(context: Context): Set<String> =
        sp(context).getStringSet(KEY_DARK, emptySet())?.toSet() ?: emptySet()

    /**
     * true = 该 App 固定用暗色主题，false = 固定用亮色，null = 没指定（跟随系统）。
     */
    fun modeOf(packageName: String?, context: Context? = null): Boolean? {
        if (packageName.isNullOrEmpty()) return null
        val ctx = context ?: runCatching { Launcher.instance.context }.getOrNull() ?: return null
        return when {
            darkApps(ctx).contains(packageName) -> true
            lightApps(ctx).contains(packageName) -> false
            else -> null
        }
    }

    /** [isDark] 为 null 表示把这个 App 从两个名单里都去掉 */
    fun setAppMode(context: Context, packageName: String, isDark: Boolean?) {
        if (packageName.isEmpty()) return
        val light = lightApps(context).toMutableSet()
        val dark = darkApps(context).toMutableSet()
        light.remove(packageName)
        dark.remove(packageName)
        when (isDark) {
            true -> dark.add(packageName)
            false -> light.add(packageName)
            null -> Unit
        }
        sp(context).edit()
            .putStringSet(KEY_LIGHT, light)
            .putStringSet(KEY_DARK, dark)
            .apply()
        notifyChanged()
    }

    fun clearAll(context: Context) {
        sp(context).edit().clear().apply()
        notifyChanged()
    }

    private fun notifyChanged() {
        runCatching { ThemeManager.onAppThemeAssignmentsChanged() }
    }
}
