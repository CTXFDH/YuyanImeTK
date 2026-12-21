package com.yuyan.imemodule.ui.fragment

import com.yuyan.imemodule.application.CustomConstant
import com.yuyan.imemodule.manager.InputModeSwitcher
import com.yuyan.imemodule.prefs.AppPrefs
import com.yuyan.imemodule.prefs.behavior.DoublePinyinSchemaMode
import com.yuyan.imemodule.prefs.behavior.Lx17SchemaMode
import com.yuyan.imemodule.service.InputDispatcher
import com.yuyan.imemodule.ui.fragment.base.ManagedPreferenceFragment
import com.yuyan.imemodule.view.preference.ManagedPreference

class InputSettingsFragment: ManagedPreferenceFragment(AppPrefs.getInstance().input){

    private val emojiInput = AppPrefs.getInstance().input.emojiInput
    private val cnEnInput = AppPrefs.getInstance().input.cnEnInput
    private val doublePYSchemaMode = AppPrefs.getInstance().input.doublePYSchemaMode
    private val lx17SchemaMode = AppPrefs.getInstance().input.lx17SchemaMode
    private val qwertyPinyinLowercase = AppPrefs.getInstance().input.qwertyPinyinLowercase

    private val switchKeyListener = ManagedPreference.OnChangeListener<Boolean> { _, _ ->
        InputDispatcher.nativeUpdateImeOption()
    }
    private val schemaModeListener = ManagedPreference.OnChangeListener<DoublePinyinSchemaMode> { _, doublePYSchemaMode ->
        InputModeSwitcher.switchModeForSetting(Pair(InputModeSwitcher.MASK_SKB_LAYOUT_QWERTY_PINYIN, CustomConstant.SCHEMA_ZH_DOUBLE_FLYPY + doublePYSchemaMode))
    }
    // 17 键换方案：布局还是同一个 17 键键盘，只把引擎方案换掉，键盘随后按新方案重建键面
    private val lx17SchemaListener = ManagedPreference.OnChangeListener<Lx17SchemaMode> { _, mode ->
        InputModeSwitcher.switchModeForSetting(Pair(InputModeSwitcher.MASK_SKB_LAYOUT_LX17, mode.rimeId))
    }
    private val keyboardRefreshListener = ManagedPreference.OnChangeListener<Boolean> { _, _ ->
        com.yuyan.imemodule.utils.KeyboardLoaderUtil.instance.clearKeyboardMap()
        com.yuyan.imemodule.keyboard.KeyboardManager.instance.clearKeyboard()
    }

    override fun onStart() {
        super.onStart()
        emojiInput.registerOnChangeListener(switchKeyListener)
        cnEnInput.registerOnChangeListener(switchKeyListener)
        doublePYSchemaMode.registerOnChangeListener(schemaModeListener)
        lx17SchemaMode.registerOnChangeListener(lx17SchemaListener)
        qwertyPinyinLowercase.registerOnChangeListener(keyboardRefreshListener)
    }

    override fun onStop() {
        super.onStop()
        emojiInput.unregisterOnChangeListener(switchKeyListener)
        cnEnInput.unregisterOnChangeListener(switchKeyListener)
        doublePYSchemaMode.unregisterOnChangeListener(schemaModeListener)
        lx17SchemaMode.unregisterOnChangeListener(lx17SchemaListener)
        qwertyPinyinLowercase.unregisterOnChangeListener(keyboardRefreshListener)
    }
}
