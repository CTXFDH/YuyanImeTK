package com.yuyan.inputmethod.util

/**
 * 14 键全拼（合并键）编解码。
 *
 * 键位（与 KeyboardData.layoutPinyin14Cn 的键码一一对应）：
 *   QW ER TY UI OP / AS DF GH JK L / ZX CV BN M
 * 每格管两个字母，按一次键只上报「这一格的代表字母」：
 *   QW→q ER→e TY→t UI→u OP→o AS→a DF→d GH→g JK→j L→l ZX→z CV→c BN→b M→m
 * 合并码与拼音等长（zhong 与 z g o b g 都是一串五个字母），
 * 所以「合并码 → 拼音」可以逐位展开，重码（ba / na、ni / bu、hao / gao …）交给主词库的词频来分。
 *
 * 本类只做纯计算：合并码 → 若干条可能的拼音串（读数）。
 * 引擎侧对每条读数各查一遍候选、按名次交叉合并，由词库决定谁排前面。
 */
object Pinyin14Codec {

    /** 字母 → 所在格的代表字母 */
    private val REP: Map<Char, Char> = mapOf(
        'q' to 'q', 'w' to 'q',
        'e' to 'e', 'r' to 'e',
        't' to 't', 'y' to 't',
        'u' to 'u', 'i' to 'u',
        'o' to 'o', 'p' to 'o',
        'a' to 'a', 's' to 'a',
        'd' to 'd', 'f' to 'd',
        'g' to 'g', 'h' to 'g',
        'j' to 'j', 'k' to 'j',
        'l' to 'l',
        'z' to 'z', 'x' to 'z',
        'c' to 'c', 'v' to 'c',
        'b' to 'b', 'n' to 'b',
        'm' to 'm'
    )

    /** 常用音节排前面，只影响「同一合并码有多种读法时」谁排先，不影响能不能打到 */
    private const val COMMON =
        "shi de yi bu you zai ren ta na ni shuo yao hui lai dao zhi wo ge guo he chu " +
            "shang xia da xiao duo shao hao mei jia xin dian xing ming tian nian yue ri"

    private val commonRank: Map<String, Int> by lazy {
        COMMON.split(' ').filter { it.isNotEmpty() }
            .withIndex().associate { it.value to it.index }
    }

    /** 全部汉语拼音音节（含 v 记法的 ü） */
    private const val SYLLABLE_TEXT =
        "a ai an ang ao " +
            "ba bai ban bang bao bei ben beng bi bian biao bie bin bing bo bu " +
            "ca cai can cang cao ce cen ceng cha chai chan chang chao che chen cheng chi chong chou chu chua chuai chuan chuang chui chun chuo ci cong cou cu cuan cui cun cuo " +
            "da dai dan dang dao de dei den deng di dia dian diao die ding diu dong dou du duan dui dun duo " +
            "e ei en eng er " +
            "fa fan fang fei fen feng fo fou fu " +
            "ga gai gan gang gao ge gei gen geng gong gou gu gua guai guan guang gui gun guo " +
            "ha hai han hang hao he hei hen heng hong hou hu hua huai huan huang hui hun huo " +
            "ji jia jian jiang jiao jie jin jing jiong jiu ju juan jue jun " +
            "ka kai kan kang kao ke kei ken keng kong kou ku kua kuai kuan kuang kui kun kuo " +
            "la lai lan lang lao le lei leng li lia lian liang liao lie lin ling liu lo long lou lu luan lue lun luo lv lve " +
            "ma mai man mang mao me mei men meng mi mian miao mie min ming miu mo mou mu " +
            "na nai nan nang nao ne nei nen neng ni nian niang niao nie nin ning niu nong nou nu nuan nve nuo nv " +
            "o ou " +
            "pa pai pan pang pao pei pen peng pi pian piao pie pin ping po pou pu " +
            "qi qia qian qiang qiao qie qin qing qiong qiu qu quan que qun " +
            "ran rang rao re ren reng ri rong rou ru rua ruan rui run ruo " +
            "sa sai san sang sao se sen seng sha shai shan shang shao she shei shen sheng shou shu shua shuai shuan shuang shui shun shuo si song sou su suan sui sun suo " +
            "ta tai tan tang tao te teng ti tian tiao tie ting tong tou tu tuan tui tun tuo " +
            "wa wai wan wang wei wen weng wo wu " +
            "xi xia xian xiang xiao xie xin xing xiong xiu xu xuan xue xun " +
            "ya yan yang yao ye yi yin ying yo yong you yu yuan yue yun " +
            "za zai zan zang zao ze zei zen zeng zha zhai zhan zhang zhao zhe zhen zheng zhi zhong zhou zhu zhua zhuai zhuan zhuang zhui zhun zhuo zi zong zou zu zuan zui zun zuo"

    private val syllables: List<String> by lazy {
        SYLLABLE_TEXT.split(' ').filter { it.isNotEmpty() }
    }

    /** 合并码 → 该码对应的全部音节（一个码本来就有多种读法，比如 ba 就是 ba 与 na） */
    private val codeToSyllables: Map<String, List<String>> by lazy {
        val map = HashMap<String, MutableList<String>>()
        for (s in syllables) {
            map.getOrPut(merged(s)) { ArrayList() }.add(s)
        }
        map
    }

    /** 音节 → 合并码 */
    fun merged(pinyin: String): String {
        val sb = StringBuilder(pinyin.length)
        for (c in pinyin) sb.append(REP[c] ?: c)
        return sb.toString()
    }

    /** 合并码 → 排第一的那条读数（分词 ' 原样保留） */
    fun reading(code: String): String = readings(code, 1).firstOrNull() ?: ""

    /**
     * 合并码 → 若干条可能的拼音串，越常用的排越前。
     * 例："ba" → [ba, na]；"bugao" → [bu'gao, bu'hao, ni'gao, ni'hao …]；
     * 末位只打了半个音节时按已打长度截断（"b" → [b, n]）。
     */
    fun readings(code: String, max: Int = 6): List<String> {
        if (code.isEmpty()) return listOf("")
        var acc: List<Path>? = null
        for (seg in code.split('\'')) {
            val opts = segmentOptions(seg, max * 3)
            val prev = acc
            acc = if (prev == null) {
                // 只有一段：segmentOptions 已经排好（单音节按键盘字母优先，多音节按常用度）
                opts
            } else {
                prev.flatMap { a ->
                    opts.map { o ->
                        val sep = if (a.text.isEmpty() || o.text.isEmpty()) "" else "'"
                        Path(a.text + sep + o.text, a.score + o.score, a.foreign + o.foreign)
                    }
                }.sortedBy { it.score }
            }
            if (acc.size > max) acc = acc.take(max)
        }
        return acc?.map { it.text }?.ifEmpty { listOf("") } ?: listOf("")
    }

    private class Path(val text: String, val score: Int, val foreign: Int)

    /** 一个分词段的所有可能读数（DP，最多保留 [max] 条；音节之间补 ' 避免引擎切错） */
    private fun segmentOptions(seg: String, max: Int): List<Path> {
        if (seg.isEmpty()) return listOf(Path("", 0, 0))
        val n = seg.length
        val best = Array(n + 1) { ArrayList<Path>() }
        best[0].add(Path("", 0, 0))
        for (i in 0 until n) {
            if (best[i].isEmpty()) continue
            val limit = minOf(6, n - i)
            for (len in 1..limit) {
                val code = seg.substring(i, i + len)
                val full = codeToSyllables[code]
                if (full != null) {
                    for (s in full) {
                        for (p in best[i]) {
                            best[i + len].add(
                                Path(
                                    if (p.text.isEmpty()) s else p.text + "'" + s,
                                    p.score + rank(s),
                                    p.foreign + if (s == code) 0 else 1
                                )
                            )
                        }
                    }
                } else if (i + len == n) {
                    // 末位半个音节：按已打长度截断，字母本身就是代表码，不算外来读音
                    val partial = syllables.asSequence()
                        .filter { merged(it).startsWith(code) }
                        .minByOrNull { rank(it) }
                    if (partial != null) {
                        for (p in best[i]) {
                            best[i + len].add(
                                Path(
                                    if (p.text.isEmpty()) code else p.text + "'" + code,
                                    p.score + rank(partial),
                                    p.foreign
                                )
                            )
                        }
                    }
                }
            }
            best[i + 1].sortWith(compareBy({ it.foreign }, { it.score }))
            if (best[i + 1].size > max) {
                val trimmed = ArrayList(best[i + 1].subList(0, max))
                best[i + 1].clear()
                best[i + 1].addAll(trimmed)
            }
        }
        val out = best[n]
        if (out.isEmpty()) return listOf(Path(seg, rank(seg), 0))
        // 单音节（整个段就是一次按键的展开）优先取键盘上写着的那两个字母；
        // 多音节则纯按常用度排，让词库词频主导（你好 / 不好 这类交给候选合并去分）。
        val single = out.all { it.text.length == seg.length }
        return out.sortedWith(
            if (single) compareBy({ it.foreign }, { it.score }) else compareBy { it.score }
        ).take(max)
    }

    /** 末段合并码的所有可能读音（含首选），最多 [max] 个 */
    fun tailVariants(tailCode: String, max: Int = 4): List<String> = readings(tailCode, max)

    private fun rank(syllable: String): Int = commonRank[syllable] ?: 1000 + syllable.length
}
