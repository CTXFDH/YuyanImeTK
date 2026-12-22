package com.yuyan.imemodule.utils

/**
 * 14 键全拼的拼音切分。
 *
 * 键盘每一格上报该格的代表字母（QW→q、AS→a、BN→b、M→m …），
 * 所以引擎拿到的输入是一串「每个字母代表 1~2 个真实字母」的码：
 *
 *   b → b / n   u → u / i   g → g / h   a → a / s   o → o / p ……
 *
 * 合并键方案（table/prism 派生）在引擎里没有音节边界，preedit 是一整串，
 * 因此这里用标准普通话音节表做一次动态规划切分，挑音节数最少、且每段都是合法音节的方案。
 * 例：bugap（ni hao）→ [ni, hao]，而不是一整段 bugap。
 */
object Pinyin14Splitter {

    /** 每个键位上可能出现的真实字母 */
    private val KEY_LETTERS: Map<Char, String> = mapOf(
        'q' to "qw", 'e' to "er", 't' to "ty", 'u' to "ui", 'o' to "op",
        'a' to "as", 'd' to "df", 'g' to "gh", 'j' to "jk", 'l' to "l",
        'z' to "zx", 'c' to "cv", 'b' to "bn", 'm' to "m",
    )

    /** 普通话音节表（412 个，取自随包 8105 字表的注音，无调） */
    private val SYLLABLES: Set<String> = (
        "a ai an ang ao ba bai ban bang bao bei ben beng bi bian biao bie bin bing bo bu " +
            "ca cai can cang cao ce cen ceng cha chai chan chang chao che chen cheng chi chong chou chu chua " +
            "chuai chuan chuang chui chun chuo ci cong cou cu cuan cui cun cuo da dai dan dang dao de dei den " +
            "deng di dia dian diao die ding diu dong dou du duan dui dun duo e ei en eng er fa fan fang fei fen " +
            "feng fiao fo fou fu ga gai gan gang gao ge gei gen geng gong gou gu gua guai guan guang gui gun guo " +
            "ha hai han hang hao he hei hen heng hong hou hu hua huai huan huang hui hun huo ji jia jian jiang " +
            "jiao jie jin jing jiong jiu ju juan jue jun ka kai kan kang kao ke kei ken keng kong kou ku kua kuai " +
            "kuan kuang kui kun kuo la lai lan lang lao le lei leng li lia lian liang liao lie lin ling liu lo " +
            "long lou lu luan lun luo lv lve ma mai man mang mao me mei men meng mi mian miao mie min ming miu mo " +
            "mou mu na nai nan nang nao ne nei nen neng ni nian niang niao nie nin ning niu nong nou nu nuan nuo " +
            "nv nve o ou pa pai pan pang pao pei pen peng pi pian piao pie pin ping po pou pu qi qia qian qiang " +
            "qiao qie qin qing qiong qiu qu quan que qun ran rang rao re ren reng ri rong rou ru rua ruan rui run " +
            "ruo sa sai san sang sao se sen seng sha shai shan shang shao she shei shen sheng shi shou shu shua " +
            "shuai shuan shuang shui shun shuo si song sou su suan sui sun suo ta tai tan tang tao te tei teng ti " +
            "tian tiao tie ting tong tou tu tuan tui tun tuo wa wai wan wang wei wen weng wo wu xi xia xian xiang " +
            "xiao xie xin xing xiong xiu xu xuan xue xun ya yan yang yao ye yi yin ying yo yong you yu yuan yue " +
            "yun za zai zan zang zao ze zei zen zeng zha zhai zhan zhang zhao zhe zhei zhen zheng zhi zhong zhou " +
            "zhu zhua zhuai zhuan zhuang zhui zhun zhuo zi zong zou zu zuan zui zun zuo"
        ).split(' ').filter { it.isNotEmpty() }.toHashSet()

    /** 单个音节最多 6 个字母（zhuang / chuang / shuang） */
    private const val MAX_SYLLABLE_KEYS = 6

    /** 把一段码切成若干音节，切不出来时返回整段 */
    fun segment(code: String): List<String> {
        val keys = code.lowercase().filter { KEY_LETTERS.containsKey(it) }
        if (keys.isEmpty()) return emptyList()
        val best = bestFrom(keys, 0, HashMap())
        if (best != null) return best
        // 兜底：贪心取最长合法音节
        val result = ArrayList<String>()
        var i = 0
        while (i < keys.length) {
            var taken = ""
            var len = 0
            for (l in minOf(MAX_SYLLABLE_KEYS, keys.length - i) downTo 1) {
                for (candidate in expansions(keys, i, l)) {
                    if (SYLLABLES.contains(candidate)) {
                        taken = candidate
                        len = l
                        break
                    }
                }
                if (len > 0) break
            }
            if (len == 0) {
                result.add(keys.substring(i, i + 1))
                i += 1
            } else {
                result.add(taken)
                i += len
            }
        }
        return result
    }

    /** 一个音节候选：念法 + 吃掉了几个键 */
    data class Option(val syllable: String, val keys: Int)

    /**
     * 顶栏胶囊要显示的「下一段可选项」。
     *
     * 和九键一致：一次只给出当前这一拍的所有可能念法，
     * 点选其中一个后从 consumedKeys 之后继续给下一拍，而不是把整串音节一次性铺开。
     *
     * 排序：先看这个念法之后整串还能不能完整切分（能切完的排前面），
     * 再让音节长的排前面，最后按字典序稳定排列。
     */
    fun options(code: String, startKey: Int = 0): List<Option> {
        val keys = code.lowercase().filter { KEY_LETTERS.containsKey(it) }
        if (keys.isEmpty() || startKey >= keys.length) return emptyList()
        val memo = HashMap<Int, List<String>?>()
        val result = ArrayList<Option>()
        val seen = HashSet<String>()
        for (len in minOf(MAX_SYLLABLE_KEYS, keys.length - startKey) downTo 1) {
            for (syllable in expansions(keys, startKey, len)) {
                if (!SYLLABLES.contains(syllable) || !seen.add(syllable)) continue
                if (bestFrom(keys, startKey + len, memo) == null) continue
                result.add(Option(syllable, len))
            }
        }
        return result
    }

    /** 校验一组字母能否由 code 里 startKey 起的若干键敲出来（锁定状态失效时用来复位） */
    fun canProduce(code: String, startKey: Int, letters: String): Int {
        val keys = code.lowercase().filter { KEY_LETTERS.containsKey(it) }
        if (letters.isEmpty()) return 0
        if (startKey + letters.length > keys.length) return 0
        for (i in letters.indices) {
            val allowed = KEY_LETTERS[keys[startKey + i]] ?: return 0
            if (!allowed.contains(letters[i])) return 0
        }
        return letters.length
    }

    /** 从 start 开始的最优切分：音节数最少者优先，其次音节较长的方案优先 */
    private fun bestFrom(keys: String, start: Int, memo: HashMap<Int, List<String>?>): List<String>? {
        if (start >= keys.length) return emptyList()
        if (memo.containsKey(start)) return memo[start]
        var bestResult: List<String>? = null
        for (len in minOf(MAX_SYLLABLE_KEYS, keys.length - start) downTo 1) {
            for (syllable in expansions(keys, start, len)) {
                if (!SYLLABLES.contains(syllable)) continue
                val rest = bestFrom(keys, start + len, memo) ?: continue
                val candidate = ArrayList<String>(rest.size + 1)
                candidate.add(syllable)
                candidate.addAll(rest)
                val current = bestResult
                if (current == null || candidate.size < current.size) bestResult = candidate
            }
        }
        memo[start] = bestResult
        return bestResult
    }

    /** 把 start 起的 len 个键展开成所有可能的字母串 */
    private fun expansions(keys: String, start: Int, len: Int): List<String> {
        var acc = listOf("")
        for (i in start until start + len) {
            val letters = KEY_LETTERS[keys[i]] ?: return emptyList()
            val next = ArrayList<String>(acc.size * letters.length)
            for (prefix in acc) for (ch in letters) next.add(prefix + ch)
            acc = next
        }
        return acc
    }
}

