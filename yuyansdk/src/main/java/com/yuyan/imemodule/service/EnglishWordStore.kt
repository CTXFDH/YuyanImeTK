package com.yuyan.imemodule.service

import com.yuyan.imemodule.application.Launcher
import com.yuyan.imemodule.manager.InputModeSwitcher
import java.io.File

/**
 * 用户的英文自造词（自动学习的）。
 *
 * 逻辑和中文自造词完全一致，用户不需要任何"管理词表"的操作：
 * 1. 在英文键盘上打出一个词并上屏（空格、回车、标点、换行都算结束），这个词就被记住；
 * 2. 下次在 9 键 / 乱序 17 键里打到这个词的前几个键位，候选栏直接出整词；
 * 3. 长按这条候选 → 弹「删除自造词」确认框，确认后彻底忘掉（和中文自造词长按删除同一套交互）。
 *
 * 词表就是 filesDir 下一行一个词，内置英文词表里已有的常见词不收（引擎词表本来就能出来）。
 */
object EnglishWordStore {

    private const val FILE_NAME = "user_english_words.txt"

    /** 自动学习的最短长度：一两个字母多半是手滑，不记 */
    private const val MIN_LENGTH = 3

    private const val MAX_LENGTH = 32

    /** 词表上限，超了丢最早的，避免长期使用后文件无限膨胀 */
    private const val MAX_WORDS = 500

    private val lock = Any()

    @Volatile
    private var cache: List<String> = emptyList()

    @Volatile
    private var loaded = false

    /** 词表版本号：每次增删都会变化，预测器据此判断要不要重建键位索引 */
    @Volatile
    var version: Int = 0
        private set

    private fun file(): File = File(Launcher.instance.context.filesDir, FILE_NAME)

    /** 只收纯英文字母的词；数字、空格、连字符会破坏键位编码，一律不接受 */
    fun isValidWord(word: String): Boolean {
        if (word.length < MIN_LENGTH || word.length > MAX_LENGTH) return false
        return word.all { it in 'a'..'z' || it in 'A'..'Z' }
    }

    /** 当前是英文全键（26 键）时才会学习：其它布局里敲下去的是拼音编码，不是英文词 */
    private fun isEnglishLayout(): Boolean =
        InputModeSwitcher.skbLayout == InputModeSwitcher.MASK_SKB_LAYOUT_QWERTY_ABC

    /**
     * 学一个刚上屏的英文词。
     *
     * @param word 编辑框里光标前的整词（调用方已经截好，只含字母）
     */
    fun learn(word: String) {
        val normalized = word.trim().lowercase()
        if (!isValidWord(normalized)) return
        // 内置词表里有的常见词不用记：它们本来就会作为英文候选出现，记下来只会挤占词表
        if (EnglishCandidatePredictor.isBuiltinWord(normalized)) {
            android.util.Log.d("EnglishWordStore", "skip builtin word: $normalized")
            return
        }
        val added = add(normalized)
        android.util.Log.d("EnglishWordStore", "learn $normalized added=$added")
    }

    /**
     * 英文键盘上打完一个词、按下分隔符（空格 / 回车 / 标点）时调用：把光标前那段字母当成一个词收下。
     *
     * 直接读编辑框（或正在组合的那串英文）而不是自己缓存按键，左滑撤回、长按连删之后也不会记错词。
     *
     * @return 这段文本里是否成功取到一个够长的英文词（调用方据此决定还要不要试下一个来源）
     */
    fun learnFromText(text: String): Boolean {
        if (text.isEmpty()) return false
        if (!isEnglishLayout()) {
            android.util.Log.d(
                "EnglishWordStore",
                "skip: layout=${InputModeSwitcher.skbLayout} is not english"
            )
            return false
        }
        val sb = StringBuilder(text.length)
        for (i in text.length - 1 downTo 0) {
            val ch = text[i]
            // 只认 ASCII 字母：中文也算 isLetter，不能混进来
            if (ch in 'a'..'z' || ch in 'A'..'Z') sb.append(ch) else break
        }
        if (sb.length < MIN_LENGTH) return false
        learn(sb.reverse().toString())
        return true
    }

    fun list(): List<String> {
        if (!loaded) reload()
        return cache
    }

    /** 这条候选项是不是本机用户自造词（长按能否删除全靠它判定） */
    fun contains(word: String): Boolean {
        if (word.isEmpty()) return false
        return list().any { it.equals(word, ignoreCase = true) }
    }

    /**
     * 英文键盘（26 键拼写模式）里按已经敲出的字母补全用户自造词：
     * 敲 kuan 就该先出 kuangru，和 9 键 / 乱序 17 键的补全完全一致。
     *
     * 全等排最前，其后按词长升序——越短越接近用户正在打的词。
     */
    fun prefixMatches(prefix: String): List<String> {
        val p = prefix.trim().lowercase()
        if (p.length < 2) return emptyList()
        return list()
            .filter { it.startsWith(p) }
            .sortedWith(compareBy({ it.length }, { it }))
    }

    fun reload() {
        synchronized(lock) {
            cache = runCatching {
                val f = file()
                if (!f.exists()) emptyList()
                else f.readLines()
                    .map { it.trim().lowercase() }
                    .filter { isValidWord(it) }
                    .distinct()
            }.getOrDefault(emptyList())
            loaded = true
            version++
        }
    }

    fun add(word: String): Boolean {
        val normalized = word.trim().lowercase()
        if (!isValidWord(normalized)) return false
        synchronized(lock) {
            if (!loaded) reload()
            val current = cache
            if (current.contains(normalized)) return true
            val next = if (current.size >= MAX_WORDS) {
                current.subList(current.size - MAX_WORDS + 1, current.size) + normalized
            } else {
                current + normalized
            }
            return writeAll(next)
        }
    }

    fun remove(word: String): Boolean {
        val normalized = word.trim().lowercase()
        synchronized(lock) {
            if (!loaded) reload()
            val next = cache.filterNot { it == normalized }
            if (next.size == cache.size) return false
            return writeAll(next)
        }
    }

    private fun writeAll(words: List<String>): Boolean = runCatching {
        file().writeText(words.joinToString("\n"))
        cache = words
        loaded = true
        version++
        true
    }.getOrDefault(false)
}
