package com.yuyan.imemodule.service

import com.yuyan.imemodule.application.Launcher
import java.io.File

/**
 * 用户自造英文词。
 *
 * 内置词表（assets/pinyindb/english_words.txt）收的是通用英文单词，用户自己常用的
 * 专业词、人名、缩写、项目代号永远不会有，打出来只能是一个个字硬拼。
 * 这里给用户自己维护一份英文词表：一行一个词，配合 [EnglishCandidatePredictor]
 * 让这些词在 9 键 / 乱序 17 键的中英混输里直接出候选，且排在英文候选最前面。
 */
object EnglishWordStore {

    private const val FILE_NAME = "user_english_words.txt"

    private const val MIN_LENGTH = 2

    private const val MAX_LENGTH = 32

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

    fun list(): List<String> {
        if (!loaded) reload()
        return cache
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
            val next = current + normalized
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
