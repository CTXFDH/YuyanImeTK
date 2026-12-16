package com.yuyan.imemodule.utils

import android.content.Context
import android.content.res.Configuration
import com.yuyan.imemodule.singleton.EnvironmentSingleton.Companion.instance

/**
 * 主题/按键客制化页的预览图固定按竖屏几何显示。
 * 横屏时先把环境临时切到竖屏算一遍，拿到尺寸后立刻还原，避免预览跟着变成横屏。
 */
object PortraitMetrics {

    /** @return [键盘宽, 键盘高, 候选栏高] */
    fun of(context: Context): IntArray {
        val conf = context.resources.configuration
        if (conf.orientation != Configuration.ORIENTATION_LANDSCAPE) {
            return intArrayOf(instance.skbWidth, instance.skbHeight, instance.heightForCandidatesArea)
        }
        val portrait = Configuration(conf).apply { orientation = Configuration.ORIENTATION_PORTRAIT }
        instance.initData(context, portrait)
        val metrics = intArrayOf(instance.skbWidth, instance.skbHeight, instance.heightForCandidatesArea)
        instance.initData(context)
        KeyboardLoaderUtil.instance.clearKeyboardMap()
        return metrics
    }
}
