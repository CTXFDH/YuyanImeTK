package com.yuyan.imemodule.keyboard

import com.yuyan.imemodule.application.CustomConstant
import com.yuyan.imemodule.prefs.AppPrefs
import com.yuyan.imemodule.prefs.behavior.Lx17SchemaMode

/**
 * 17 键键盘当前挂载的双拼方案：乱序17 或 格道17。
 *
 * 两套方案的键位格子完全一样，只是「键→声母/韵母」的映射不同，所以共用同一个
 * [com.yuyan.imemodule.manager.InputModeSwitcher.MASK_SKB_LAYOUT_LX17] 布局模式。
 * 键面文字、助记、键位表、全拼→键码换算都从这里取当前方案，避免各写一套分支。
 *
 * 方案由「输入设置 → 17键双拼方案」决定；切换该设置项时会同步重选 rime 方案。
 */
object Lx17Scheme {
    fun mode(): Lx17SchemaMode =
        runCatching { AppPrefs.getInstance().input.lx17SchemaMode.getValue() }
            .getOrDefault(Lx17SchemaMode.ls17)

    fun rimeId(): String = mode().rimeId

    /** 当前 17 键键盘是否为格道方案 */
    val isGedao: Boolean
        get() = mode() == Lx17SchemaMode.gedao

    /** 是否为 17 键系列（乱序17 / 格道17）的 rime 方案 */
    fun isLx17Schema(schema: String?): Boolean =
        schema == CustomConstant.SCHEMA_ZH_DOUBLE_LX17 || schema == CustomConstant.SCHEMA_ZH_DOUBLE_GEADAO
}
