package com.yuyan.imemodule.utils

import android.content.Context

/**
 * 单字 → 拼音（无调，取第一读音）的轻量查询表。
 *
 * 数据来自随包的 8105 规范字表注音（assets/pinyin_char.tsv），
 * 用于 14 键全拼「锁定了某个音节后，只留首字读音相符的候选」。
 */
object PinyinDict {

    private var map: HashMap<Char, String>? = null

    /** 只在第一次真正需要时读资源，之后常驻内存 */
    fun ensureLoaded(context: Context) {
        if (map != null) return
        val loaded = HashMap<Char, String>(9000)
        try {
            context.assets.open("pinyin_char.tsv").bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    val tab = line.indexOf('\t')
                    if (tab == 1 && line.length > tab + 1) {
                        loaded[line[0]] = line.substring(tab + 1).trim()
                    }
                }
            }
        } catch (_: Exception) {
            // 资源缺失时退化为「不过滤」
        }
        map = loaded
    }

    fun pinyinOf(ch: Char): String? = map?.get(ch)

    /** 整词的注音串（各字首读音直接拼接），遇到不认识的字符返回 null */
    fun pinyinOfText(text: String): String? {
        val m = map ?: return null
        val sb = StringBuilder(text.length * 3)
        for (ch in text) {
            val py = m[ch] ?: return null
            sb.append(py)
        }
        return sb.toString()
    }
}
