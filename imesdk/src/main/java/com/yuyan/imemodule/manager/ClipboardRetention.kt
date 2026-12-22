package com.yuyan.imemodule.manager

import com.yuyan.imemodule.database.DataBaseKT
import com.yuyan.imemodule.prefs.AppPrefs
import kotlin.math.max

/**
 * 剪切板保留策略：
 * 1. 数量上限（100 / 300 / 1000 / 5000 / 不限），超出时删最早的，置顶（isKeep = 1）的不算；
 * 2. 保留时间（1 / 7 / 30 / 90 天 / 不过期），到期自动删除，置顶的保留。
 *
 * 只在后台线程调用（写入新记录后、打开剪切板面板时）。
 */
object ClipboardRetention {

    private const val DAY_MS = 24L * 60L * 60L * 1000L

    fun trim() {
        try {
            val prefs = AppPrefs.getInstance().clipboard
            val dao = DataBaseKT.instance.clipboardDao()

            // 超期删除
            val keepDays = prefs.clipboardKeepDays.getValue()
            if (keepDays > 0) {
                dao.deleteExpired(System.currentTimeMillis() - keepDays * DAY_MS)
            }

            // 数量上限（0 = 不限）
            val limit = prefs.clipboardHistoryLimit.getValue()
            if (limit > 0) {
                val overflow = max(dao.getUnpinnedCount() - limit, 0)
                if (overflow > 0) dao.deleteOldest(overflow)
            }
        } catch (e: Exception) {
            android.util.Log.e("ClipboardRetention", "trim failed: ${e.message}")
        }
    }
}
