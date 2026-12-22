package com.yuyan.imemodule.service

import android.content.Context
import com.yuyan.imemodule.application.Launcher
import com.yuyan.imemodule.keyboard.Lx17Scheme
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

    /** 用户自造词的最低编码长度：两键即可出自己造的短词 */
    private const val MIN_USER_CODE_LENGTH = 2

    /** 单个单词最多展开多少种键位写法（同一个词里多个「多键字母」时防止组合爆炸） */
    private const val MAX_LX17_VARIANTS = 32

    @Volatile
    private var ready = false

    private val loading = AtomicBoolean(false)

    /**
     * 索引存储：排序后的键位串 + 区间偏移 + 词下标。
     *
     * 之前是 HashMap<String, ArrayList<String>>，1 万个词在 t9 / 乱序17 / 格道17 三套键位下
     * 会造出几万个 ArrayList 和 HashMap$Node（实测 Java 堆里光 Node + ArrayList + 词串就占了十几 MB）。
     * 改成「键位串数组 + int 区间」之后，同样的查询用二分完成，常驻内存降到 1~2MB。
     * 词表本身按词频排序，同一键位下的词仍保持词频顺序，候选顺序不变。
     */
    private var words: Array<String> = emptyArray()
    private var builtinSorted: Array<String> = emptyArray()

    private var t9Keys: Array<String> = emptyArray()
    private var t9Starts: IntArray = IntArray(0)
    private var t9Items: IntArray = IntArray(0)

    private var lx17Keys: Array<String> = emptyArray()
    private var lx17Starts: IntArray = IntArray(0)
    private var lx17Items: IntArray = IntArray(0)

    // 同一个编码连打几个键时会被反复查询，留一份上一次的结果避免重复分配
    @Volatile private var lastCode: String? = null
    @Volatile private var lastIsT9: Boolean = false
    @Volatile private var lastResult: List<String> = emptyList()

    /**
     * 根据引擎原始编码查英文单词，按词频从高到低返回。
     *
     * @param rawComposition 引擎原始 preedit（9 键/17 键是键位字母串，可能带 ' 分隔符）
     * @param isT9 true 走 9 键索引，false 走乱序 17 键索引
     */
    fun predict(rawComposition: String, isT9: Boolean): List<String> {
        val code = normalizeCode(rawComposition)
        // 17 键单键：这一键在长按弹窗里能弹出哪几个单字母，英文候选就直接给这几个字母，
        // 否则 CM、Ch 这类键上的 o/v/a 在中英混输里永远打不出单个字母。
        if (!isT9 && code.length == 1) {
            if (!ready && !ensureLoading()) return emptyList()
            if (!ready) return emptyList()
            return lx17SingleKeyLetters(code[0])
        }
        if (code.length < MIN_CODE_LENGTH) return emptyList()
        if (!ready && !ensureLoading()) return emptyList()
        if (!ready) return emptyList()
        if (code == lastCode && isT9 == lastIsT9) return lastResult
        val keys = if (isT9) t9Keys else lx17Keys
        val starts = if (isT9) t9Starts else lx17Starts
        val items = if (isT9) t9Items else lx17Items
        val result = lookup(keys, starts, items, code)
        lastCode = code
        lastIsT9 = isT9
        lastResult = result
        return result
    }

    /** 二分定位键位串所在的区间，再映射成词 */
    private fun lookup(keys: Array<String>, starts: IntArray, items: IntArray, code: String): List<String> {
        var lo = 0
        var hi = keys.size - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val cmp = keys[mid].compareTo(code)
            when {
                cmp < 0 -> lo = mid + 1
                cmp > 0 -> hi = mid - 1
                else -> {
                    val from = starts[mid]
                    val to = starts[mid + 1]
                    if (to <= from) return emptyList()
                    val out = ArrayList<String>(to - from)
                    for (i in from until to) out.add(words[items[i]])
                    return out
                }
            }
        }
        return emptyList()
    }

    /**
     * 用户自造英文词：精确命中的排前面，其次是前缀命中（长词打到一半就能先出）。
     *
     * 用户词不受 [MIN_CODE_LENGTH] 限制——两三键就能敲完的词（如 ad、ai）本来就该出；
     * 前缀命中仍要求编码够长，否则两个键会把用户词表里同前缀的词全炸出来。
     */
    fun predictUserWords(rawComposition: String, isT9: Boolean): List<String> {
        val code = normalizeCode(rawComposition)
        if (code.length < MIN_USER_CODE_LENGTH) return emptyList()
        val words = EnglishWordStore.list()
        if (words.isEmpty()) return emptyList()
        val exact = ArrayList<String>(2)
        val prefix = ArrayList<String>(2)
        for (word in words) {
            val codes = if (isT9) listOf(t9CodeOf(word)) else lx17CodesOf(word)
            if (codes.any { it == code }) {
                exact.add(word)
            } else if (code.length >= MIN_CODE_LENGTH && codes.any { it.startsWith(code) }) {
                prefix.add(word)
            }
        }
        if (exact.isEmpty() && prefix.isEmpty()) return emptyList()
        return (exact + prefix).distinct()
    }

    /** 设置页展示用：该词在 9 键上的键码 */
    fun t9CodeOfWord(word: String): String = t9CodeOf(word.trim().lowercase())

    /** 设置页展示用：该词在乱序 17 键上的首选键码 */
    fun lx17CodeOfWord(word: String): String =
        lx17CodesOf(word.trim().lowercase()).firstOrNull().orEmpty()

    /** 内置词表里是否已经有这个词：有就不用记成自造词 */
    fun isBuiltinWord(word: String): Boolean {
        if (!ready) return false
        val w = word.trim().lowercase()
        return java.util.Arrays.binarySearch(builtinSorted, w) >= 0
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
        val list = ArrayList<String>(12000)
        context.assets.open(WORDS_ASSET_PATH).use { input ->
            BufferedReader(InputStreamReader(input), 16 * 1024).use { reader ->
                while (true) {
                    val word = reader.readLine()?.trim()?.lowercase() ?: break
                    if (word.isEmpty() || !word.all { it in 'a'..'z' }) continue
                    list.add(word)
                }
            }
        }
        words = list.toTypedArray()
        builtinSorted = words.copyOf().also { java.util.Arrays.sort(it) }

        val t9 = buildIndex(words) { w -> listOf(t9CodeOf(w)) }
        t9Keys = t9[0] as Array<String>
        t9Starts = t9[1] as IntArray
        t9Items = t9[2] as IntArray

        val lx = buildIndex(words) { w -> lx17CodesOf(w) }
        lx17Keys = lx[0] as Array<String>
        lx17Starts = lx[1] as IntArray
        lx17Items = lx[2] as IntArray
    }

    /**
     * 把「词 -> 若干键位串」展开成按键位串升序排列的紧凑索引。
     * 排序是稳定的（sortedBy），所以同一键位串下的词仍是词表里的词频顺序。
     */
    private fun buildIndex(words: Array<String>, codesOf: (String) -> List<String>): Array<Any> {
        val codes = ArrayList<String>(words.size * 2)
        val owners = ArrayList<Int>(words.size * 2)
        for (i in words.indices) {
            for (c in codesOf(words[i])) {
                codes.add(c)
                owners.add(i)
            }
        }
        val order = codes.indices.sortedBy { codes[it] }
        val keys = ArrayList<String>(order.size)
        val starts = ArrayList<Int>(order.size + 1)
        val items = IntArray(order.size)
        var last: String? = null
        var n = 0
        for (pos in order) {
            val c = codes[pos]
            if (c != last) {
                keys.add(c)
                starts.add(n)
                last = c
            }
            items[n++] = owners[pos]
        }
        starts.add(n)
        return arrayOf(keys.toTypedArray(), starts.toIntArray(), items)
    }

    /** 17 键单个键位字母 → 该键能打出的全部单字母（乱序17 与格道17 两套键面合并，与长按弹窗一致） */
    private fun lx17SingleKeyLetters(key: Char): List<String> {
        // 当前挂载哪套方案，就先按哪套的键面排，切方案后候选顺序跟着变
        val gedao = Lx17Scheme.isGedao
        val tables = if (gedao) arrayOf(lx17GedaoLetterKeys, lx17LetterKeys)
                     else arrayOf(lx17LetterKeys, lx17GedaoLetterKeys)
        val set = LinkedHashSet<String>()
        for (table in tables) {
            for ((letter, keys) in table) {
                if (keys.indexOf(key) >= 0) set.add(letter.toString())
            }
        }
        return set.toList()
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

    /**
     * 乱序 17 键的「键面字母」表：一个键能打出的字母，键面上都印着
     * （HP = h/p、SH = s/h、ZH = z/h、CH = c/h、WZ = w/z、JK = j/k、NR = n/r、CF = c/f、oXv = o/x/v、MS = m/s），
     * 所以同一个字母可能落在好几个键上。英文编码必须把这些键位都算进去，
     * 用户按 HP 还是 SH 打的 h，都要能出同一个单词。
     */
    private val lx17LetterKeys: Map<Char, String> = buildMap {
        fun add(letter: Char, vararg keys: Char) {
            val merged = StringBuilder(get(letter).orEmpty())
            for (k in keys) if (merged.indexOf(k.toString()) < 0) merged.append(k)
            put(letter, merged.toString())
        }
        add('h', 'H', 'S', 'Z', 'C')   // HP / SH / ZH / CH
        add('p', 'H')                  // HP
        add('s', 'S', 'M')             // SH / MS
        add('z', 'Z', 'W')             // ZH / WZ
        add('c', 'C', 'F')             // CH / CF
        add('f', 'F')
        add('b', 'B')
        add('o', 'X')                  // oXv
        add('x', 'X')
        add('v', 'X')
        add('m', 'M')
        add('l', 'L')
        add('d', 'D')
        add('y', 'Y')
        add('w', 'W')
        add('j', 'J')
        add('k', 'J')
        add('n', 'N')
        add('r', 'N')
        add('q', 'Q')
        add('g', 'G')
        add('t', 'T')
        // 键面上没印、但拼音韵母会落到的字母，沿用引擎的固定映射
        add('a', 'H')
        add('e', 'W')
        add('i', 'J')
        add('u', 'D')
    }

    /**
     * 17 键：一个单词可能有好几种按法，全部入索引。
     * hello → HWLLX（HP）/ SWLLX（SH）/ ZWLLX（ZH）/ CWLLX（CH）
     *
     * 17 键上挂了乱序17 与格道17 两套方案，两套的键面字母不同，所以这里把两套键位串
     * 一起入索引（乱序排在前面，设置页展示首选键码时仍显示乱序），这样切换方案后英文候选照旧出词。
     */
    private fun lx17CodesOf(word: String): List<String> {
        val lx17 = lx17CodesWith(lx17LetterKeys, word)
        val gedao = lx17CodesWith(lx17GedaoLetterKeys, word)
        return (lx17 + gedao).distinct()
    }

    /** 用指定键面字母表展开一个单词的全部可能键位串 */
    private fun lx17CodesWith(letterKeys: Map<Char, String>, word: String): List<String> {
        var codes = mutableListOf("")
        for (ch in word) {
            val keys = letterKeys[ch] ?: ch.uppercaseChar().toString()
            if (codes.size * keys.length > MAX_LX17_VARIANTS) {
                // 变体过多（同一个词里堆了好几个 h/s 这类多键字母）时只保留首选键，避免索引膨胀
                codes = codes.mapTo(ArrayList(codes.size)) { it + keys[0] }
            } else {
                val next = ArrayList<String>(codes.size * keys.length)
                for (prefix in codes) for (k in keys) next.add(prefix + k)
                codes = next
            }
        }
        return codes
    }

    /**
     * 格道17 键的「键面字母」表：物理格子与乱序17 相同，字母换了位置。
     * zh→Z(sh 含 h) / sh→S / ch→C / z,f→F / s,w→W / c,m→M / h,n→N / r,t→T / k,p→P，
     * 其余字母落在自己那一格；韵母首字母按格道韵母表落位（a→C、o/ü→M、e→N、i→J、u→D）。
     */
    private val lx17GedaoLetterKeys: Map<Char, String> = buildMap {
        fun add(letter: Char, vararg keys: Char) {
            val merged = StringBuilder(get(letter).orEmpty())
            for (k in keys) if (merged.indexOf(k.toString()) < 0) merged.append(k)
            put(letter, merged.toString())
        }
        add('z', 'Z', 'F')             // ZH / FZ
        add('h', 'Z', 'S', 'C', 'N')   // ZH / SH / CH / HN
        add('c', 'C', 'M')             // CH / CM
        add('s', 'S', 'W')             // SH / SW
        add('f', 'F')
        add('w', 'W')
        add('m', 'M')
        add('n', 'N')
        add('r', 'T')
        add('t', 'T')
        add('k', 'P')
        add('p', 'P')
        add('b', 'B')
        add('d', 'D')
        add('l', 'L')
        add('y', 'Y')
        add('j', 'J')
        add('q', 'Q')
        add('x', 'X')
        add('g', 'G')
        // 键面没印、但格道韵母会落到的字母
        add('a', 'C')
        add('o', 'M')
        add('e', 'N')
        add('i', 'J')
        add('u', 'D')
        add('v', 'M')
    }
}
