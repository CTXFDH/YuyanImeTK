package com.yuyan.imemodule.prefs

/**
 * 按键音静音时段（勿扰）纯逻辑，便于单测与复用：
 * 1. 支持跨天时段，例如 22:00 → 次日 07:00；
 * 2. 结束分钟为开区间，07:00 整点即恢复按键音；
 * 3. 起止时间相同视为“全天静音”，避免旧实现里只覆盖 1 分钟导致的失效。
 */
object SoundQuietHours {

    /** 默认静音开始时间（22:00） */
    const val DEFAULT_START = "22:00"

    /** 默认静音结束时间（次日 07:00） */
    const val DEFAULT_END = "07:00"

    private val TIME_PATTERN = Regex("""^\s*(\d{1,2})\s*[:：]\s*(\d{1,2})\s*$""")

    /** 把 "HH:mm" 解析为一天中的分钟数（0..1439），非法输入回退到 fallback */
    @JvmStatic
    fun parseMinutes(raw: String?, fallback: Int): Int {
        val match = TIME_PATTERN.find(raw ?: return fallback) ?: return fallback
        val hour = match.groupValues[1].toIntOrNull() ?: return fallback
        val minute = match.groupValues[2].toIntOrNull() ?: return fallback
        if (hour !in 0..23 || minute !in 0..59) return fallback
        return hour * 60 + minute
    }

    /** minuteOfDay 是否落在 [startMinutes, endMinutes) 的静音窗口内，支持跨天 */
    @JvmStatic
    fun isQuiet(minuteOfDay: Int, startMinutes: Int, endMinutes: Int): Boolean {
        val minute = ((minuteOfDay % 1440) + 1440) % 1440
        return when {
            startMinutes == endMinutes -> true
            startMinutes < endMinutes -> minute >= startMinutes && minute < endMinutes
            else -> minute >= startMinutes || minute < endMinutes
        }
    }
}
