
package com.yuyan.imemodule.data.theme

import android.content.res.Configuration
import androidx.annotation.Keep
import com.yuyan.imemodule.prefs.AppPrefs
import com.yuyan.imemodule.utils.isDarkMode
import com.yuyan.imemodule.view.preference.ManagedPreference

object ThemeManager {

    fun interface OnThemeChangeListener {
        fun onThemeChange(theme: Theme)
    }

    /** 纯代码写的内置主题（黑金尊享、Pixel、Nord…） */
    private val codeBuiltinThemes: List<Theme> = listOf(
        ThemePreset.IceSkyBlue,
        ThemePreset.BlackGoldLuxury,
        ThemePreset.PixelLight,
        ThemePreset.PixelDark,
        ThemePreset.NordLight,
        ThemePreset.NordDark,
    )

    /**
     * 随 APK 发行的 .yus 内置主题（assets/theme_presets），解析后和代码内置主题并列，
     * 排在前面，方便用户挑。它们同样不可编辑、不可删除。
     */
    private val bundledThemeList: List<Theme> by lazy { BundledThemes.themes().toList() }

    val BuiltinThemes: List<Theme> get() = bundledThemeList + codeBuiltinThemes

    /** 是否是内置主题（含随包发行的那批） */
    fun isBuiltinTheme(name: String): Boolean = BuiltinThemes.any { it.name == name }

    /** 该主题是否存在用户自己的副本（内置主题被编辑过、或随包主题就是按自定义落地的） */
    fun hasCustomCopy(name: String): Boolean = customThemes.any { it.name == name }

    /**
     * 恢复默认：删掉用户的副本，内置/随包主题回到出厂样式。
     * 随包发行的可编辑主题会把 assets 里的原始 .yus 重新释放一份。
     */
    fun restoreDefaultTheme(name: String) {
        customThemes.find { it.name == name }?.let {
            runCatching { ThemeFilesManager.deleteThemeFiles(it) }
            customThemes.remove(it)
        }
        if (BundledThemes.isEditableAsset(name)) {
            runCatching { BundledThemes.restoreEditableTheme(name) }
        }
        refreshThemes()
    }

    val DefaultTheme = ThemePreset.IceSkyBlue

    private val customThemes: java.util.concurrent.CopyOnWriteArrayList<Theme.Custom> =
        java.util.concurrent.CopyOnWriteArrayList(ThemeFilesManager.listThemes())

    fun getTheme(name: String) =
        customThemes.find { it.name == name } ?: BuiltinThemes.find { it.name == name }

    fun getAllThemes(): List<Theme> {
        // 内置主题被用户改过之后会有一份同名自定义副本：只显示改过的那份，避免同一主题出现两次
        val customNames = customThemes.mapTo(HashSet()) { it.name }
        return customThemes + BuiltinThemes.filterNot { it.name in customNames }
    }

    fun refreshThemes() {
        customThemes.clear()
        customThemes.addAll(ThemeFilesManager.listThemes())
        activeTheme = evaluateActiveTheme()
    }

    fun isBlurAllowed(theme: Theme = activeTheme): Boolean {
        val isBdsSkin = com.yuyan.imemodule.data.theme.bds.BdsSkinRepository.hasSkin(theme.name)
        val hasWallpaper = theme.backgroundImage != null || theme.keyboardResources != 0
        return !isBdsSkin && !hasWallpaper
    }

    /**
     * [backing property](https://kotlinlang.org/docs/properties.html#backing-properties)
     * of [activeTheme]; holds the [Theme] object currently in use
     */
    private lateinit var _activeTheme: Theme

    var activeTheme: Theme
        get() = if (::_activeTheme.isInitialized) _activeTheme else evaluateActiveTheme()
        set(value) {
            _activeTheme = value
            try {
                if (!isBlurAllowed(value)) {
                    AppPrefs.getInstance().internal.keyboardBlurEnable.setValue(false)
                }
            } catch (_: Throwable) {}
            fireChange()
        }

    private var isDarkMode = false

    /** 当前被输入的宿主 App 包名（由 ImeService 在 onStartInputView 时告知） */
    private var hostPackageName: String? = null

    /** 宿主 App 指定的明暗：true 暗色、false 亮色、null 跟随系统 */
    private var hostAppDarkOverride: Boolean? = null

    private val onChangeListeners = java.util.concurrent.CopyOnWriteArraySet<OnThemeChangeListener>()

    fun addOnChangedListener(listener: OnThemeChangeListener) {
        onChangeListeners.add(listener)
    }

    fun removeOnChangedListener(listener: OnThemeChangeListener) {
        onChangeListeners.remove(listener)
    }

    private val mainHandler by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }

    /**
     * 通知所有监听者主题已变化。
     * 保存主题是在 IO 线程做的，而监听者（键盘、预览图、RecyclerView 适配器）都要改 View，
     * 所以统一切回主线程再分发，避免 CalledFromWrongThreadException 打断后续监听者。
     */
    private fun fireChange() {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            dispatchChange()
        } else {
            mainHandler.post { dispatchChange() }
        }
    }

    private fun dispatchChange() {
        val current = activeTheme
        onChangeListeners.forEach {
            // 单个监听者出错不能影响其他监听者（比如主题预览刷新）
            try {
                it.onThemeChange(current)
            } catch (e: Throwable) {
                android.util.Log.e("ThemeManager", "theme change listener error", e)
            }
        }
    }

    /** 主题颜色被保存后主动通知键盘重绘，避免已打开的键盘继续用旧配色。 */
    fun notifyThemeChanged() {
        fireChange()
    }

    val prefs = AppPrefs.getInstance().registerProvider(::ThemePrefs)

    fun saveTheme(theme: Theme.Custom, oldName: String? = null) {
        if (!oldName.isNullOrEmpty() && oldName != theme.name) {
            customThemes.removeAll { it.name == oldName }
        }
        ThemeFilesManager.saveThemeFiles(theme, oldName)
        customThemes.indexOfFirst { it.name == theme.name }.also {
            if (it >= 0) customThemes[it] = theme else customThemes.add(0, theme)
        }
        if (activeTheme.name == oldName || activeTheme.name == theme.name) {
            activeTheme = theme
        }
    }

    fun deleteTheme(name: String) {
        customThemes.find { it.name == name }?.also {
            ThemeFilesManager.deleteThemeFiles(it)
            customThemes.remove(it)
            com.yuyan.imemodule.data.theme.bds.BdsSkinRepository.invalidate(name)
        }
        if (activeTheme.name == name) {
            activeTheme = evaluateActiveTheme()
        }
    }

    fun setNormalModeTheme(theme: Theme) {
        _activeTheme = theme
        prefs.normalModeTheme.setValue(theme)
    }

    fun setDayNightModeTheme(theme: Theme, isDark: Boolean = isDarkMode) {
        if (isDark) {
            prefs.darkModeTheme.setValue(theme)
        } else {
            prefs.lightModeTheme.setValue(theme)
        }
        activeTheme = evaluateActiveTheme()
    }

    private fun evaluateActiveTheme(): Theme {
        // 宿主 App 单独指定的明暗优先，没指定才看系统
        val dark = hostAppDarkOverride ?: isDarkMode
        val theme = if (prefs.followSystemDayNightTheme.getValue()) {
            if (dark) prefs.darkModeTheme else prefs.lightModeTheme
        } else {
            prefs.normalModeTheme
        }.getValue()

        try {
            if (!isBlurAllowed(theme)) {
                AppPrefs.getInstance().internal.keyboardBlurEnable.setValue(false)
            }
        } catch (_: Throwable) {}
        return theme
    }

    @Keep
    private val onThemePrefsChange = ManagedPreference.OnChangeListener<Any> { key, _ ->
        if (prefs.dayNightModePrefNames.contains(key)) {
            activeTheme = evaluateActiveTheme()
        } else {
            fireChange()
        }
    }

    fun init(configuration: Configuration) {
        isDarkMode = configuration.isDarkMode()
        // fire all `OnThemeChangedListener`s on theme preferences change
        prefs.managedPreferences.values.forEach {
            it.registerOnChangeListener(onThemePrefsChange)
        }
        _activeTheme = evaluateActiveTheme()
    }

    fun onSystemDarkModeChange(isDark: Boolean) {
        if (isDarkMode != isDark) {
            isDarkMode = isDark
            activeTheme = evaluateActiveTheme()
        }
    }

    /**
     * 宿主 App 变了（ImeService.onStartInputView 调用）。
     * 如果这个 App 在「亮色主题应用 / 暗色主题应用」里被单独指定过，就用指定值覆盖系统判断。
     */
    fun onHostAppChanged(packageName: String?) {
        hostPackageName = packageName
        syncHostAppOverride()
    }

    /** 设置页里改了「亮色/暗色主题应用」名单后调用，立刻生效 */
    fun onAppThemeAssignmentsChanged() {
        syncHostAppOverride()
    }

    private fun syncHostAppOverride() {
        val override = hostPackageName?.let {
            runCatching { com.yuyan.imemodule.manager.AppThemeModeManager.modeOf(it) }.getOrNull()
        }
        if (override != hostAppDarkOverride) {
            hostAppDarkOverride = override
            activeTheme = evaluateActiveTheme()
        }
    }

    fun isThemeDark(theme: Theme = activeTheme): Boolean {
        if (theme.isDark) return true
        val color = theme.keyboardColor
        if (color != 0 && (color and 0xFF000000.toInt()) != 0) {
            val alpha = (color ushr 24) and 0xFF
            if (alpha > 30) {
                return androidx.core.graphics.ColorUtils.calculateLuminance(color) < 0.5
            }
        }
        return theme.isDark
    }

}