package com.yuyan.imemodule.prefs.behavior

import com.yuyan.imemodule.view.preference.ManagedPreference

/**
 * 中英切换方式。
 * GESTURE：保持原有手势/空格键标签方式切换；
 * KEY：在乱序17与英文键盘底栏插入独立的中英切换按键。
 */
enum class SwitchLanguageMode {
    GESTURE,
    KEY;

    companion object : ManagedPreference.StringLikeCodec<SwitchLanguageMode> {
        override fun decode(raw: String) = valueOf(raw)
    }
}
