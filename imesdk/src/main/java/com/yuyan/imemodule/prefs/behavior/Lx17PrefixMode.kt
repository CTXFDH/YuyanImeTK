package com.yuyan.imemodule.prefs.behavior

import com.yuyan.imemodule.view.preference.ManagedPreference

enum class Lx17PrefixMode {
    None,
    Top,
    Left,
    Center;

    companion object : ManagedPreference.StringLikeCodec<Lx17PrefixMode> {
        // 底筛（Bottom）已删除，旧配置里残留的值统一回落到顶筛
        override fun decode(raw: String) = runCatching { valueOf(raw) }.getOrDefault(Top)
    }
}
