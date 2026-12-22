package com.yuyan.inputmethod.util

import android.content.Context

/**
 * 14 键重码词频表。
 *
 * 14 键把两个字母并成一格，一个合并码天然对应十几种拼音读法（tutu = 意义 / 一一 / 易于 / 体育 / 意图 / 一体 …）。
 * 语燕主词库是编译后的 pinyin.table.bin，纯 Kotlin 层拿不到词条权重，只能靠这张表补上「词频」这半边信息：
 * 词库权重（万象基础词库的词频）离线导出成「合并码 → 该码下高频词降序」，
 * 运行时把引擎合并出来的候选按它重排，效果等同 CyIME / Xime 那套「重码交给词库消歧」。
 *
 * 表按合并码升序排列，运行时只做一次二分 + 一次 substring，不建 HashMap，常驻内存约 1MB 字符。
 */
object Pinyin14Rank {

    private const val ASSET = "pinyin14_rank.txt"

    @Volatile
    private var text: String = ""

    @Volatile
    private var lineStart: IntArray = IntArray(0)

    @Volatile
    private var loading = false

    val isReady: Boolean get() = lineStart.isNotEmpty()

    /** 后台预载，别让第一下按键承担解析 */
    fun prewarm(context: Context) {
        if (isReady || loading) return
        loading = true
        runCatching { ensureLoaded(context) }
        loading = false
    }

    fun ensureLoaded(context: Context) {
        if (isReady) return
        synchronized(this) {
            if (isReady) return
            val raw = runCatching {
                context.assets.open(ASSET).bufferedReader().use { it.readText() }
            }.getOrNull() ?: return
            val starts = ArrayList<Int>(8192)
            var i = 0
            val n = raw.length
            while (i < n) {
                starts.add(i)
                val next = raw.indexOf('\n', i)
                if (next < 0) break
                i = next + 1
            }
            text = raw
            lineStart = starts.toIntArray()
        }
    }

    /** 取该合并码下的高频词（词库权重降序，最多 6 个），没有则返回 null */
    fun words(code: String): List<String>? {
        val starts = lineStart
        if (starts.isEmpty() || code.isEmpty()) return null
        val s = text
        var lo = 0
        var hi = starts.size - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val start = starts[mid]
            val tab = s.indexOf('\t', start)
            if (tab < 0) return null
            val cmp = compareCode(s, start, tab, code)
            when {
                cmp < 0 -> lo = mid + 1
                cmp > 0 -> hi = mid - 1
                else -> {
                    val end = if (mid + 1 < starts.size) starts[mid + 1] - 1 else s.length
                    return s.substring(tab + 1, minOf(end, s.length)).trim()
                        .split(' ').filter { it.isNotEmpty() }
                }
            }
        }
        return null
    }

    /** String.compareTo 的内联版：只比较 [start, end) 与 code */
    private fun compareCode(s: String, start: Int, end: Int, code: String): Int {
        val len = minOf(end - start, code.length)
        for (i in 0 until len) {
            val a = s[start + i]
            val b = code[i]
            if (a != b) return if (a < b) -1 else 1
        }
        return (end - start) - code.length
    }
}
