package com.yuyan.imemodule.service

import android.content.Context
import com.yuyan.imemodule.application.Launcher
import com.yuyan.inputmethod.util.LX17PinYinUtils
import com.yuyan.inputmethod.util.T9PinYinUtils
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 应用层「中英混输」：中文 9 键 / 乱序 17 键上的英文候选。
 *
 * 原理与百度九宫格一致：这两套布局送给引擎的输入串本身就是键位字母串——
 * 9 键只有 A D G J M P T W 八组，乱序 17 键是 H S Z B X M L D Y W J N C Q G F T 十七个键，
 * 而英文字母逐个映射过去落在同一套字母上（hello → 9 键 GDJJM、17 键 HWLLX），
 * 于是同一个编码串天然有两种解：拼音音节的解，和英文本词表里某个单词的解。
 * 引擎闭源、方案内置，塞不进英文 translator，所以英文这一侧放到应用层解码再注入候选栏。
 */
object EnglishCandidatePredictor {

    private const val WORDS_ASSET_PATH = "pinyindb/english_words.txt"

    /** 编码太短时英文命中会非常杂（两三个键能对上成百个词），只在有一定长度时给英文候选 */
    private const val MIN_CODE_LENGTH = 3

    @Volatile
    private var ready = false

    private val loading = AtomicBoolean(false)

    /** 9 键键位串 → 单词（词表按词频排序，桶内顺序即词频顺序） */
    private val t9Index = HashMap<String, ArrayList<String>>(12000)

    /** 乱序 17 键键位串 → 单词 */
    private val lx17Index = HashMap<String, ArrayList<String>>(12000)

    /**
     * 根据引擎原始编码查英文单词，按词频从高到低返回。
     *
     * @param rawComposition 引擎原始 preedit（9 键/17 键是键位字母串，可能带 ' 分隔符）
     * @param isT9 true 走 9 键索引，false 走乱序 17 键索引
     */
    fun predict(rawComposition: String, isT9: Boolean): List<String> {
        val code = normalizeCode(rawComposition)
        if (code.length < MIN_CODE_LENGTH) return emptyList()
        if (!ready && !ensureLoading()) return emptyList()
        if (!ready) return emptyList()
        val bucket = (if (isT9) t9Index[code] else lx17Index[code]) ?: return emptyList()
        return bucket
    }

    /** 键盘切到 9 键/17 键时提前把索引建好，避免第一次按键时才解码卡顿 */
    fun preload() {
        ensureLoading()
    }

    private fun ensureLoading(): Boolean {
        if (ready) return true
        if (!loading.compareAndSet(false, true)) return false
        Thread({
            try {
                loadIndex()
                ready = true
            } catch (e: Throwable) {
                e.printStackTrace()
            } finally {
                loading.set(false)
            }
        }, "english-candidate-index").apply { isDaemon = true }.start()
        return false
    }

    private fun loadIndex() {
        val context: Context = Launcher.instance.context
        context.assets.open(WORDS_ASSET_PATH).use { input ->
            BufferedReader(InputStreamReader(input), 16 * 1024).use { reader ->
                while (true) {
                    val word = reader.readLine()?.trim()?.lowercase() ?: break
                    if (word.isEmpty() || !word.all { it in 'a'..'z' }) continue
                    t9Index.getOrPut(t9CodeOf(word)) { ArrayList(2) }.add(word)
                    lx17Index.getOrPut(lx17CodeOf(word)) { ArrayList(2) }.add(word)
                }
            }
        }
    }

    /** 只保留字母并转大写，去掉 ' 等分隔符 */
    private fun normalizeCode(rawComposition: String): String {
        val sb = StringBuilder(rawComposition.length)
        for (ch in rawComposition) {
            if (ch in 'a'..'z') sb.append(ch.uppercaseChar())
            else if (ch in 'A'..'Z') sb.append(ch)
        }
        return sb.toString()
    }

    /** hello → GDJJM（8 组字母，和 9 键按键完全一致） */
    private fun t9CodeOf(word: String): String {
        val sb = StringBuilder(word.length)
        for (ch in word) sb.append(T9PinYinUtils.pinyin2T9Key(ch))
        return sb.toString()
    }

    /** hello → HWLLX（17 键键位字母，和乱序 17 按键完全一致） */
    private fun lx17CodeOf(word: String): String {
        val sb = StringBuilder(word.length)
        for (ch in word) sb.append(LX17PinYinUtils.pinyin2Lx17Key(ch))
        return sb.toString()
    }
}
