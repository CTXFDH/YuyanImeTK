package com.yuyan.imemodule.ui.activity

import androidx.navigation.NavController

/**
 * 横屏双栏时的跳转中枢：
 * 左栏（设置列表）点某一项时，不切换自己，而是让右栏的子页导航控制器打开对应页面。
 */
object SettingsNavigator {

    var detailController: NavController? = null
        internal set

    /** 打开右栏子页；返回 true 表示已经由右栏处理 */
    fun navigateToDetail(destinationId: Int): Boolean {
        val controller = detailController ?: return false
        val startId = controller.graph.startDestinationId
        if (destinationId == startId) return true
        return runCatching {
            if (controller.currentDestination?.id != destinationId) {
                // 先回到占位页，避免在右栏里越堆越深
                controller.popBackStack(startId, false)
                controller.navigate(destinationId)
            }
            true
        }.getOrDefault(false)
    }
}
