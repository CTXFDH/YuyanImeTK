package com.yuyan.inputmethod

import android.view.KeyEvent
import com.yuyan.imemodule.application.CustomConstant
import com.yuyan.imemodule.application.Launcher
import com.yuyan.imemodule.prefs.AppPrefs
import com.yuyan.imemodule.utils.getEffectiveUnicodeChar
import com.yuyan.inputmethod.core.CandidateListItem
import com.yuyan.inputmethod.core.Rime
import com.yuyan.inputmethod.data.InputKey
import com.yuyan.inputmethod.data.KeyRecordStack
import com.yuyan.inputmethod.util.DoublePinYinUtils
import com.yuyan.inputmethod.util.Pinyin14Codec
import com.yuyan.inputmethod.util.Pinyin14Rank
import com.yuyan.inputmethod.util.QwertyPinYinUtils
import com.yuyan.inputmethod.util.T9PinYinUtils
import java.util.Locale

object RimeEngine {
    private val keyRecordStack = KeyRecordStack()
    var showCandidates: List<CandidateListItem> = emptyList() // 所有待展示的候选词
    var showComposition: String = "" // 候选词上方展示的拼音
    /** 引擎原始编码（9 键 / 乱序 17 键是键位字母串，拼音全键是拼音字母），用于中英混输的英文解码 */
    val rawComposition: String
        get() = Rime.compositionText
    var preCommitText: String = "" // 待提交的文字
    /** 导入词库候选在候选栏中的起始下标；-1 表示当前候选没有导入词。导入词统一排在引擎候选之后，避免抢位。 */
    var importedStart: Int = -1
    const val MASK_CASE_LOWER = 0
    /** 算式扫描的初始窗口与最大窗口 */
    const val EXPRESSION_INITIAL_WINDOW = 64
    const val EXPRESSION_MAX_WINDOW = 4096
    /** 导入词库候选最多补几条，避免整屏被第三方词占满 */
    private const val MAX_IMPORTED_CANDIDATES = 4
    /**
     * 14 键：一次按键最多向引擎试几条读音（每条都要把整串拼音重打一遍进引擎，是主要开销）。
     *
     * 一个合并码每个音节往往有 2~3 种读法（ti / tu / yi 都是 tu），只试 3 条时，
     * 「ti'yu → 体育」这种既不含最高频音节的组合永远轮不到，所以放到 9 条把两音节的组合铺满；
     * 每条读数的取证页同步收窄，总候选拷贝量和原来基本持平。
     */
    private const val MAX_P14_READINGS = 16
    /** 14 键：试读音时一页候选条数（只用来取前几条做合并，越小越快；按读数条数摊薄） */
    private const val P14_PROBE_PAGE = 12
    /** 14 键：所有读音合计取多少条候选来合并，摊到每条读数上 */
    private const val P14_PROBE_BUDGET = 36
    /** 14 键：候选栏正式用的页大小（与原版一致，保证翻页够用） */
    private const val P14_UI_PAGE = 100
    private var charCase = 0x0000

    // ── 14 键全拼（合并键）状态 ───────────────────────────────────────────
    // 用户按下的是一格两字母里的代表码，引擎只认拼音；
    // 所以这里保存合并码，每次按键都把它翻成「当前最优读音」再整串送进引擎，
    // 同时对末音节的所有可能读音各查一遍候选、按名次交叉合并——
    // 这样按键不用分左右半区，两条读音的候选（b+a 的 把/吧 与 拿/那）会一起出现在候选栏里。
    /** 合并码，' 为分词 */
    private val p14Code = StringBuilder()
    /** 合并候选：(文本, 变体下标, 该变体内的引擎候选下标) */
    private var p14Merged: List<Triple<String, Int, Int>> = emptyList()
    /** 各变体实际送进引擎的拼音串 */
    private var p14Inputs: List<String> = emptyList()

    /** 当前是否走 14 键合并键通路 */
    private fun isP14Mode(): Boolean =
        !com.yuyan.imemodule.manager.InputModeSwitcher.isEnglish &&
            com.yuyan.imemodule.manager.InputModeSwitcher.skbLayout ==
            com.yuyan.imemodule.manager.InputModeSwitcher.MASK_SKB_LAYOUT_PINYIN14

    private fun clearP14() {
        p14Code.setLength(0)
        p14Merged = emptyList()
        p14Inputs = emptyList()
    }

    /** 把整串拼音重新灌进引擎（先清空组合，避免残留编码） */
    private fun setEngineInput(input: String) {
        // 逐键灌拼音时不要每键都抓一次上下文：那会把整页候选从 native 拷成对象，
        // 14 键一次按键要试几条读音，逐键抓就是成百上千个临时对象，打字必然掉帧。
        Rime.clearCompositionQuiet()
        rawTyped.setLength(0)
        for (ch in input) {
            Rime.processKeyQuiet(ch.code, 0)
            rawTyped.append(ch)
        }
        Rime.refreshContext()
    }

    /** 取某个拼音串的引擎候选 */
    private fun queryCandidates(input: String): List<CandidateListItem> {
        setEngineInput(input)
        return Rime.cachedContext?.candidates?.asList() ?: emptyList()
    }

    /**
     * 合并码 → 引擎状态 + 合并候选。
     * 前缀段按贪心整段定死，只有末段做多读音展开（这正是 14 键歧义所在）。
     */
    private fun syncP14() {
        val code = p14Code.toString()
        if (code.isEmpty()) {
            clearP14()
            Rime.clearComposition()
            return
        }        // 整串都参与多读音展开：每条读数各查一遍候选，再按名次交叉合并，
        // 于是同一个合并码的几种读法（把/吧 与 拿/那）会一起出现在候选栏里，由词频决定谁靠前。
        var inputs = Pinyin14Codec.readings(code, MAX_P14_READINGS)
        // 三音节以上的码，8 条读数铺不满组合（jin'tian'tian'qi 这种就被挤掉），
        // 只在「已经切到三音节」时才多花一倍查询，两音节的高频打字不受影响。
        if (inputs.size >= MAX_P14_READINGS && inputs.last().count { it == '\'' } >= 2) {
            inputs = Pinyin14Codec.readings(code, MAX_P14_READINGS * 2)
        }
        // 三音节以上的码，光按音节频次排会把「今天天气」排到「近缘远期」后面；
        // 用「相邻两字节是某个高频二字词的首选拼写」加分，把真正的词顶上来。
        if (inputs.size > 1) {
            if (!Pinyin14Rank.isReady) runCatching { Pinyin14Rank.ensureLoaded(Launcher.instance.context) }
            inputs = inputs.sortedByDescending { Pinyin14Rank.pairBonus(it) }
        }
        val lists = arrayOfNulls<List<CandidateListItem>>(inputs.size)
        // 试读音时按条数摊薄每页候选：抓一次上下文就从 native 拷 100 条候选变成几条，
        // 9 种读音 × 每条 4 条候选，总拷贝量和 3 种读音 × 12 条基本持平，不会退回卡顿。
        Rime.setPageSize((P14_PROBE_BUDGET / inputs.size.coerceAtLeast(1)).coerceIn(4, P14_PROBE_PAGE))
        // 先查其它读音，首选读音留到最后灌：引擎自然停在首选读音上，
        // 省掉「查完再灌一次首选」的额外一次上下文抓取。
        for (v in inputs.indices.reversed()) {
            lists[v] = queryCandidates(inputs[v])
        }
        Rime.setPageSize(P14_UI_PAGE)
        val merged = ArrayList<Triple<String, Int, Int>>()
        val maxRank = lists.maxOfOrNull { it?.size ?: 0 } ?: 0
        for (rank in 0 until maxRank) {
            for (v in lists.indices) {
                val item = lists[v]?.getOrNull(rank) ?: continue
                if (!isP14Candidate(item.text)) continue
                if (merged.any { it.first == item.text }) continue
                merged.add(Triple(item.text, v, rank))
            }
        }
        p14Inputs = inputs
        // 重码消歧：同一合并码下十几种读法的候选按名次交叉合并后，顺序其实由「读音次序」决定，
        // 语燕主词库的词频只有引擎看得见、Kotlin 层拿不到。这里用离线导出的
        // 「合并码 → 词库高频词」表把该码下的高频词拉到最前面，等价于 CyIME 的「重码交给词库」。
        if (!Pinyin14Rank.isReady) runCatching { Pinyin14Rank.ensureLoaded(Launcher.instance.context) }
        val prefer = Pinyin14Rank.words(code)
        if (!prefer.isNullOrEmpty() && merged.size > 1) {
            val index = HashMap<String, Int>(merged.size * 2)
            merged.forEachIndexed { i, t -> index.putIfAbsent(t.first, i) }
            val ordered = ArrayList<Triple<String, Int, Int>>(merged.size)
            val taken = BooleanArray(merged.size)
            for (w in prefer) {
                val i = index[w] ?: continue
                if (taken[i]) continue
                taken[i] = true
                ordered.add(merged[i])
            }
            for (i in merged.indices) if (!taken[i]) ordered.add(merged[i])
            merged.clear()
            merged.addAll(ordered)
        }
        p14Merged = merged
    }

    /** 14 键下过滤掉引擎对「未成音节编码」的英文/符号回显（B、N、🅱️、8️⃣ 这种），只留真候选 */
    private fun isP14Candidate(text: String): Boolean =
        text.any { it in '\u4e00'..'\u9fff' }

    /** 引擎算式扫描结果 */
    sealed interface ExpressionResponse {
        data object None : ExpressionResponse
        data object NeedMore : ExpressionResponse
        class Candidates(val values: List<String>) : ExpressionResponse
    }
    fun init() {
        Rime.getInstance(false)
        syncPrivacyMode()
        // 14 键的合并码表是懒建的，几十毫秒；放后台先建好，别让第一下按键承担
        Thread { runCatching { Pinyin14Codec.prewarm() } }.apply { isDaemon = true }.start()
        // 14 键重码词频表（约 1MB）也放后台解析，避免首键卡顿
        Thread { runCatching { Pinyin14Rank.prewarm(Launcher.instance.context) } }.apply { isDaemon = true }.start()
    }

    fun selectSchema(mod: String): Boolean {
        keyRecordStack.clear()
        charCase = MASK_CASE_LOWER
        Rime.startup(Launcher.instance.context, true)
        syncPrivacyMode()
        return Rime.selectSchema(mod)
    }

    fun getCurrentRimeSchema(): String {
        return Rime.getCurrentRimeSchema()
    }

    /**
     * 当前是不是双拼方案。
     *
     * 双拼的显示串是「一两个键位展开成完整拼音」（ni'hao），字母数本来就和键入的键位串不同，
     * 不能按键入顺序去重排，否则完整拼音会被还原成键位串。
     */
    val isDoublePinYinSchema: Boolean
        get() = runCatching {
            getCurrentRimeSchema().startsWith(CustomConstant.SCHEMA_ZH_DOUBLE_FLYPY)
        }.getOrDefault(false)

    /**
     * 是否输入完毕
     * 注意：必须同时看引擎里的组合串。拼音筛选点选过音节后，引擎把那段音节锁成「已确定的段」，
     * BackSpace 一次能退掉好几个按键记录，会出现「按键栈已空、引擎里还留着 ni 的编码」的状态。
     * 只按按键栈判断的话，后续删除会走到 deleteSurroundingText 分支，永远删不掉那段编码。
     */
    fun isFinish(): Boolean {
        return p14Code.isEmpty() && keyRecordStack.isEmpty() && Rime.compositionText.isBlank()
    }

    /** 本次组合真正发给引擎的按键串（T9 是数字、17 键/26 键是键位字母），删除锁死时靠它整串重打 */
    private val rawTyped = StringBuilder()

    fun onNormalKey(event: KeyEvent) {
        // 14 键：按键只上代表码，真正送进引擎的是合并码翻出来的拼音
        if (isP14Mode()) {
            val c = event.getEffectiveUnicodeChar()
            if (event.keyCode == KeyEvent.KEYCODE_APOSTROPHE) {
                if (p14Code.isNotEmpty() && p14Code.last() != '\'') p14Code.append('\'')
                syncP14()
                updateCandidatesOrCommitText()
                return
            }
            if (c in 'a'.code..'z'.code || c in 'A'.code..'Z'.code) {
                // 一律折成所在格的代表字母：物理键盘/外接键盘直接给 n、i 这类字母时，
                // 也要并成 BN、UI 两格，后面的读音展开才不会错位。
                p14Code.append(Pinyin14Codec.merged(Character.toLowerCase(c.toChar()).toString()))
                syncP14()
                updateCandidatesOrCommitText()
                return
            }
        }
        val keyCode = event.keyCode
        val keyChar = if(keyCode == KeyEvent.KEYCODE_APOSTROPHE) if(isFinish()) '/'.code else '\''.code
            else event.getEffectiveUnicodeChar()
        val mask = if (event.isShiftPressed || (event.metaState and KeyEvent.META_SHIFT_ON != 0)) KeyEvent.META_SHIFT_ON else 0
        if (keyRecordStack.pushKey(event)) {
            Rime.processKey(keyChar, mask)
            if (keyChar > 0) rawTyped.append(keyChar.toChar())
        }
        updateCandidatesOrCommitText()
    }

    fun onDeleteKey() {
        // 14 键：一个按键记录 = 一个合并字母，退格就退一位合并码
        if (isP14Mode() && p14Code.isNotEmpty()) {
            p14Code.deleteCharAt(p14Code.length - 1)
            syncP14()
            updateCandidatesOrCommitText()
            return
        }
        val before = stripCode(Rime.compositionText)
        if (before.isEmpty()) {
            // 引擎里已经没有组合串了，把残留状态清干净，交给上层去删已上屏的文字
            keyRecordStack.clear()
            rawTyped.setLength(0)
            return
        }
        if (!keyRecordStack.isEmpty()) {
            keyRecordStack.processDelAction()
        } else {
            // 按键栈已经被引擎吃空，但引擎里还留着编码：直接补一次退格
            Rime.processKey(keyRecordStack.getRimeKeycodeByName("BackSpace"), 0)
        }
        var after = stripCode(Rime.compositionText)
        // 拼音筛选：点选过音节后，引擎把那段拼音固定成「已确定的段」，
        // BackSpace 退到它前面就再也退不动了（nihao 里 ni 永远删不掉）。
        // 这里检测「退了等于没退」，用剩下的编码整串重打一遍、少打最后一位。
        if (before == after) {
            val shortened = before.dropLast(1)
            Rime.clearComposition()
            rawTyped.setLength(0)
            if (shortened.isEmpty()) {
                keyRecordStack.clear()
            } else {
                shortened.forEach { ch ->
                    Rime.processKey(ch.code, 0)
                    rawTyped.append(ch)
                }
                keyRecordStack.refillFromCode(shortened)
            }
            after = stripCode(Rime.compositionText)
        } else if (rawTyped.isNotEmpty()) {
            rawTyped.deleteCharAt(rawTyped.length - 1)
        }
        // 让按键栈长度跟引擎里的编码对齐，避免再次出现「引擎还有码、栈已空」
        if (after.isEmpty()) {
            keyRecordStack.clear()
            rawTyped.setLength(0)
        }
        updateCandidatesOrCommitText()
    }

    // 去掉编码里的分隔符/提示符，只留真正的编码字符。
    // 笔画方案的编码是「康熙部首」区字符（⼀⼁⼃⼂⼄，U+2F00..U+2FDF）与「笔画」区字符（U+31C0..U+31EF），
    // 它们既不是字母也不是数字，必须一起保留，否则笔画组合串会被过滤成空串、删除键直接失效。
    private fun stripCode(code: String): String = code.filter {
        it.isLetterOrDigit() || it in '\u2F00'..'\u2FDF' || it in '\u31C0'..'\u31EF'
    }

    fun selectCandidate(index: Int): String? {
        // 14 键：合成候选要按它所属的读音回到引擎上屏
        if (isP14Mode() && p14Merged.isNotEmpty()) {
            val entry = p14Merged.getOrNull(index) ?: return null
            val variant = entry.second
            val engineIndex = entry.third
            p14Inputs.getOrNull(variant)?.let { setEngineInput(it) }
            Rime.selectCandidate(engineIndex)
            clearP14()
            return updateCandidatesOrCommitText()
        }
        // 导入词库候选排在引擎候选之后，选中时直接上屏，不走引擎
        if (importedStart >= 0 && index >= importedStart && index < showCandidates.size) {
            val selectedText = showCandidates.getOrNull(index)?.text ?: ""
            keyRecordStack.clear()
            rawTyped.setLength(0)
            Rime.clearComposition()
            preCommitText = selectedText
            showComposition = ""
            showCandidates = emptyList()
            importedStart = -1
            return preCommitText
        }

        Rime.selectCandidate(index)
        keyRecordStack.pushCandidateSelectAction()
        return updateCandidatesOrCommitText()
    }

    fun getNextPageCandidates(): Array<CandidateListItem> {
        importedStart = -1
        return if (Rime.hasRight()) {
            Rime.processKey(keyRecordStack.getRimeKeycodeByName("Page_Down"), 0)
           val candidates = Rime.getRimeContext()!!.candidates
            when (charCase) {
                KeyEvent.META_SHIFT_ON -> {
                    for (item in candidates) {
                        item.text = item.text.lowercase(Locale.ENGLISH).replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ENGLISH) else it.toString() }
                    }
                }
                KeyEvent.META_CAPS_LOCK_ON -> {
                    for (item in candidates) {
                        item.text = item.text.uppercase(Locale.ENGLISH)
                    }
                }
                else -> {
                    for (item in candidates) {
                        item.text = item.text.lowercase(Locale.ENGLISH)
                    }
                }
            }
            candidates
        } else emptyArray()
    }

    fun selectPinyin(index: Int) {
        if (index !in 0 until pinyinsCount()) return
        // 交给引擎自己按音节选择，不再用 replaceKey 重打一遍
        Rime.selectPinyin(index)
        updateCandidatesOrCommitText()
    }

    fun predictAssociationWords(text: String) {
        val assocMode = AppPrefs.getInstance().input.chinesePredictionMode.getValue()
        if (assocMode == com.yuyan.imemodule.prefs.behavior.ChineseAssociationMode.DISABLED) {
            showCandidates = emptyList()
            showComposition = ""
            return
        }

        // 若输入以空格结束或为空，绝对不强行弹逗号句号或联想词
        if (text.endsWith(" ") || text.endsWith("\t") || text.isBlank()) {
            showCandidates = emptyList()
            showComposition = ""
            return
        }

        val trimmed = text.trim()
        if (trimmed.isNotEmpty()) {
            val lastChar = trimmed.last()
            val isSentenceEnd = lastChar in "。！？.!?"
            if (isSentenceEnd) {
                showCandidates = emptyList()
                showComposition = ""
                return
            }

            val isPunctuation = lastChar in "。！？；：，、,.!?;:\"'()[]《》（）【】"
            val words = Rime.getAssociateList(text).filterNotNull()
            val filteredRimeWords = if (isPunctuation) {
                words.filter { word -> word.none { it in "。！？；：，、,.!?;:\"'()[]《》（）【】" } }
            } else {
                words
            }

            // 联想词全部来自引擎（原版行为），不再自行插入标点/日期建议
            showCandidates = filteredRimeWords.map { CandidateListItem("", it) }.distinctBy { it.text }
            showComposition = ""
        } else {
            showCandidates = emptyList()
            showComposition = ""
        }
    }

    fun selectAssociation(index: Int) {
        val assocMode = AppPrefs.getInstance().input.chinesePredictionMode.getValue()
        Rime.chooseAssociate(index)
        updateCandidatesOrCommitText()
        preCommitText = showCandidates.getOrNull(index)?.text ?: ""

        // 如果是【单次联想】模式：在选中1次联想词上屏后，自动停止第二轮连续联想！
        if (assocMode == com.yuyan.imemodule.prefs.behavior.ChineseAssociationMode.SINGLE_WORD) {
            com.yuyan.imemodule.service.DictDecoder.isAssociate = false
            showCandidates = emptyList()
        }
    }

    /**
     * 原版逻辑：判断候选栏里某个位置的词是否来自 Rime 用户词典（自造词 / 自动学习词）。
     * 排在引擎候选之后的几条是导入词库词，不属于 Rime 用户词典。
     */
    fun isRimeUserDictCandidate(position: Int): Boolean {
        val rimeIndex = rimeCandidateIndex(position) ?: return false
        // 万一某台机器上装的是没带这两个接口的旧 native 库，也只当"不可删"，绝不让输入法崩
        return runCatching { Rime.isUserDictCandidate(rimeIndex) }.getOrDefault(false)
    }

    /**
     * 原版逻辑：精确删除这一条用户词典词。
     * 只删引擎里这一条学习记录，不碰系统词库、不动其它学习词，删完立刻刷新候选。
     */
    fun deleteRimeUserDictCandidate(position: Int): Boolean {
        val rimeIndex = rimeCandidateIndex(position) ?: return false
        val deleted = runCatching { Rime.deleteCandidate(rimeIndex) }.getOrDefault(false)
        updateCandidatesOrCommitText()
        return deleted
    }

    /** 候选栏位置 → Rime 引擎候选下标；落在导入词库候选区间时返回 null */
    private fun rimeCandidateIndex(position: Int): Int? {
        if (position !in showCandidates.indices) return null
        if (importedStart >= 0 && position >= importedStart) return null
        return position
    }

    fun reset() {
        showCandidates = emptyList()
        importedStart = -1
        showComposition = ""
        preCommitText = ""
        clearP14()
        keyRecordStack.clear()
        rawTyped.setLength(0)
        Rime.clearComposition()
        if(charCase == KeyEvent.META_SHIFT_ON) charCase = MASK_CASE_LOWER
    }

    fun destroy() = Rime.destroy()

    private fun updateCandidatesOrCommitText(): String? {
        if (isP14Mode() && p14Code.isNotEmpty()) {
            val commit14 = Rime.getRimeCommit()
            if (commit14 != null) {
                clearP14()
                preCommitText = commit14.commitText
                showComposition = ""
                showCandidates = emptyList()
                return preCommitText
            }
            showCandidates = p14Merged.map { CandidateListItem("", it.first) }
            showComposition = Rime.compositionText.ifBlank { Pinyin14Codec.reading(p14Code.toString()) }
            preCommitText = ""
            return null
        }
        val rimeCommit = Rime.getRimeCommit()
        val currentComposition = Rime.compositionText

        if (rimeCommit != null && currentComposition.isBlank()) {
            keyRecordStack.clear()
            rawTyped.setLength(0)
            preCommitText = rimeCommit.commitText
            preCommitText = if (charCase == KeyEvent.META_SHIFT_ON) {
                preCommitText.lowercase(Locale.ENGLISH).replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ENGLISH) else it.toString() }
            } else if (charCase == KeyEvent.META_CAPS_LOCK_ON) {
                preCommitText.uppercase(Locale.ENGLISH)
            } else {
                preCommitText.lowercase(Locale.ENGLISH)
            }
            showComposition = ""
            showCandidates = emptyList()
            return preCommitText
        } else if (rimeCommit != null) {
            preCommitText = rimeCommit.commitText
            preCommitText = if (charCase == KeyEvent.META_SHIFT_ON) {
                preCommitText.lowercase(Locale.ENGLISH).replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ENGLISH) else it.toString() }
            } else if (charCase == KeyEvent.META_CAPS_LOCK_ON) {
                preCommitText.uppercase(Locale.ENGLISH)
            } else {
                preCommitText.lowercase(Locale.ENGLISH)
            }
        }


        val candidates = Rime.getRimeContext()?.candidates?.asList() ?: emptyList()
        importedStart = -1
        val compositionText = Rime.compositionText
        showCandidates = when {
            compositionText.isNotBlank() -> {
                // 只有"导入词库"这一层还由我们自己注入，自造词/常用语/日期都由引擎直接给候选。
                // 注入位置放在引擎候选之后，并且去掉引擎已有的词、最多补 4 条，
                // 否则整屏都会被第三方词库（比如太极拳词库）占满，正常打字被顶掉。
                val engineTexts = candidates.mapTo(HashSet()) { it.text }
                val imported = CustomEngine.processImportedWords(compositionText)
                    .filterNot { content -> content in engineTexts }
                    .take(MAX_IMPORTED_CANDIDATES)
                if (imported.isEmpty()) {
                    candidates
                } else {
                    importedStart = candidates.size
                    candidates + imported.map { content -> CandidateListItem("词库", content) }
                }
            }
            else -> candidates
        }
        var count = Rime.compositionText.count { it in 'A'..'Z' }
        if (count > 0) {
            keyRecordStack.forEachReversed { inputKey ->
                if (inputKey is InputKey.T9Key) inputKey.consumed = count-- <= 0
            }
        }
        var composition = getCurrentComposition(candidates)
        when (charCase) {
            KeyEvent.META_SHIFT_ON -> {
                for (item in showCandidates) item.text = item.text.lowercase(Locale.ENGLISH).replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ENGLISH) else it.toString() }
                composition = composition.lowercase(Locale.ENGLISH).replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ENGLISH) else it.toString() }
            }
            KeyEvent.META_CAPS_LOCK_ON -> {
                for (item in showCandidates) item.text = item.text.uppercase(Locale.ENGLISH)
                composition = composition.uppercase(Locale.ENGLISH)
            }
            else -> {
                // 候选一页 100 条，逐条 lowercase 每键要新建上百个字符串（大量临时对象、GC 抖动）。
                // 拼音候选本来就没有大写，先整体看一眼，没有大写就整段跳过。
                if (showCandidates.any { c -> c.text.any { it.isUpperCase() } }) {
                    for (item in showCandidates) item.text = item.text.lowercase(Locale.ENGLISH)
                }
                if (composition.any { it.isUpperCase() }) composition = composition.lowercase(Locale.ENGLISH)
            }
        }
        showComposition = composition
        preCommitText = ""
        return null
    }

    /** 上一轮拼音分段的缓存：编码没变就不必再跨 JNI 取一遍（左侧符号/拼音栏每键都会问） */
    private var cachedPrefixKey: String? = null
    private var cachedPrefixs: Array<String> = emptyArray()

    /**
     * 拿到候选词拼音组合（拼音分段由引擎给出）
     */
    fun getPrefixs(): Array<String> {
        val key = Rime.compositionText
        if (key == cachedPrefixKey) return cachedPrefixs
        val value = runCatching { Rime.pinyins() }.getOrDefault(emptyArray())
        cachedPrefixKey = key
        cachedPrefixs = value
        return value
    }

    private fun pinyinsCount(): Int = getPrefixs().size

    val uncommittedComposition: String
        get() {
            if (isFinish()) return ""
            val comp = Rime.composition ?: return ""
            val preedit = comp.preedit ?: return ""
            if (preedit.isEmpty()) return ""
            val selStart = comp.selStart.coerceIn(0, preedit.length)
            val remaining = preedit.substring(selStart)
            val idx = remaining.indexOfFirst { it in 'a'..'z' || it in 'A'..'Z' || it == '\'' || it == ';' || it in '0'..'9' }
            return if (idx >= 0) remaining.substring(idx) else ""
        }

    private fun getCurrentComposition(candidates: List<CandidateListItem>): String {
        val composition = Rime.compositionText
        val rimeSchema = Rime.getCurrentRimeSchema()
        if(rimeSchema == CustomConstant.SCHEMA_EN) return composition
        if(composition.isEmpty()) return ""
        if(candidates.isEmpty()) return composition
        val comment = candidates.firstOrNull()?.comment ?: ""
        val result =  when {
            comment.isNotBlank() && comment.startsWith("~") -> composition
            rimeSchema == CustomConstant.SCHEMA_ZH_T9 -> {
                T9PinYinUtils.getT9Composition(composition, comment)
            }
            rimeSchema.startsWith(CustomConstant.SCHEMA_ZH_DOUBLE_FLYPY) -> {
                if(!AppPrefs.getInstance().keyboardSetting.keyboardDoubleInputKey.getValue()) composition
                else DoublePinYinUtils.getDoublePinYinComposition(rimeSchema, composition, comment)
            }
            else -> {
                QwertyPinYinUtils.getQwertyComposition(composition, comment)
            }
        }
        return if (!composition.endsWith("'") && result.endsWith("'")) result.dropLast(1) else result
    }

    /**
     * 设置输入法搜索参数
     */
    fun setImeOption(option: String, value: Boolean) {
        Rime.setOption(option, value)
    }

    fun setCharCase(charCase: Int) {
        this.charCase = charCase
    }

    /**
     * 扫描 [text] 尾部算式并求值，[window] 为调用方取到的文本窗口大小。
     */
    fun getExpressionCandidates(text: String, window: Int): ExpressionResponse {
        val raw = runCatching { Rime.getExpressionCandidates(text, window) }.getOrDefault("1")
        return when {
            raw.startsWith("1\n") -> ExpressionResponse.Candidates(
                raw.substring(2).lineSequence().filter { it.isNotEmpty() }.toList()
            )
            raw == "2" -> ExpressionResponse.NeedMore
            else -> ExpressionResponse.None
        }
    }

    /** 窗口按 4 倍扩大，超过上限返回 null */
    fun nextExpressionWindow(window: Int): Int? =
        if (window >= EXPRESSION_MAX_WINDOW) null
        else (window * 4).coerceAtMost(EXPRESSION_MAX_WINDOW)

    /**
     * 将当前隐私档位下发给引擎，控制用户词库学习是否开启。
     */
    private fun syncPrivacyMode() {
        val privacy = AppPrefs.getInstance().other.privacyMode.getValue().recordsUserDict
        Rime.setYuyanPrivacyMode(privacy)
    }

}
