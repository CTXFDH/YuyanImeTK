package com.yuyan.imemodule.utils

import android.content.res.ColorStateList
import android.view.View
import android.widget.Switch
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import com.yuyan.imemodule.R

/**
 * 把设置页开关统一染成强调色：开启强调绿轨道 + 白色滑块居右，关闭浅灰轨道 + 白色滑块居左。
 * 不替换库自带的默认轨道/滑块 drawable（沿用原版窄滑轨、大滑块样式），仅通过 trackTint/thumbTint 染色。
 * 同时兼容系统原生 [Switch] 与 [SwitchCompat]。
 */
fun applySettingsSwitch(switch: View) {
    val ctx = switch.context
    val trackTint = ContextCompat.getColorStateList(ctx, R.color.settings_switch_track_tint)
    val thumbTint = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.settings_switch_thumb))
    when (switch) {
        is Switch -> {
            switch.trackTintList = trackTint
            switch.thumbTintList = thumbTint
        }
        is SwitchCompat -> {
            switch.trackTintList = trackTint
            switch.thumbTintList = thumbTint
        }
    }
}
