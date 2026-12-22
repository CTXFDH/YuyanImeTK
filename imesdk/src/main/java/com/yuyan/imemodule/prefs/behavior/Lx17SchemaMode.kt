package com.yuyan.imemodule.prefs.behavior

import com.yuyan.imemodule.application.CustomConstant
import com.yuyan.imemodule.view.preference.ManagedPreference

/**
 * 17 键键盘上挂哪一套双拼方案。
 *
 * 两套方案共用同一套 17 键键盘（同一个 MASK_SKB_LAYOUT_LX17 布局），
 * 只有「键→声母/韵母」的映射不同，所以外观、左删、顶筛、侧栏都完全一样。
 */
enum class Lx17SchemaMode(val rimeId: String) {
    ls17(CustomConstant.SCHEMA_ZH_DOUBLE_LX17),
    gedao(CustomConstant.SCHEMA_ZH_DOUBLE_GEADAO);

    companion object : ManagedPreference.StringLikeCodec<Lx17SchemaMode> {
        // 旧配置里没有这个键时回落到乱序17，保证老用户行为不变
        override fun decode(raw: String) = runCatching { valueOf(raw) }.getOrDefault(ls17)
    }
}
