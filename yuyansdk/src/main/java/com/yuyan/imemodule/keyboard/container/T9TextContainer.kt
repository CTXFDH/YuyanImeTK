package com.yuyan.imemodule.keyboard.container

import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import com.yuyan.imemodule.R
import com.yuyan.imemodule.adapter.PrefixAdapter
import com.yuyan.imemodule.database.DataBaseKT
import com.yuyan.imemodule.database.entry.SideSymbol
import com.yuyan.imemodule.entity.keyboard.SoftKey
import com.yuyan.imemodule.manager.InputModeSwitcher
import com.yuyan.imemodule.service.DictDecoder
import com.yuyan.imemodule.singleton.EnvironmentSingleton
import com.yuyan.imemodule.prefs.AppPrefs
import com.yuyan.imemodule.prefs.behavior.Lx17PrefixMode
import com.yuyan.imemodule.utils.AppUtil
import com.yuyan.imemodule.utils.DevicesUtils
import com.yuyan.imemodule.utils.KeyboardLoaderUtil.Companion.instance
import splitties.views.dsl.constraintlayout.*
import splitties.views.dsl.core.*
import com.yuyan.imemodule.keyboard.InputView
import com.yuyan.imemodule.keyboard.TextKeyboard
import com.yuyan.imemodule.libs.recyclerview.SwipeRecyclerView

/**
 * 九宫格键盘容器
 *
 * 包含输入键盘键盘[TextKeyboard]及拼音选择界面两层。
 *
 * 其中：
 *  输入键盘占据全部空间，左上角由拼音选择栏占位按键[InputModeSwitcher.USER_KEYCODE_LEFT_SYMBOL]站位。
 *
 *  拼音选择栏（无拼音时显示中文符号）位于键盘左上角，拼音选择栏占位按键正上方。
 */
@SuppressLint("ViewConstructor")
open class T9TextContainer(context: Context?, inputView: InputView, skbValue: Int = 0) : InputBaseContainer(context, inputView) {
    private var mSkbValue: Int = 0
    private val mSideSymbolsPinyin: List<SideSymbol>
    // 键盘、候选词界面上符号(T9左侧、手写右侧)、候选拼音ListView
    private val mRVLeftPrefix: SwipeRecyclerView = inflate(getContext(), R.layout.sdk_view_rv_prefix, null) as SwipeRecyclerView

    init {
        mSkbValue = skbValue
        if (skbValue == InputModeSwitcher.MASK_SKB_LAYOUT_PINYIN14 && context != null) {
            // 14 键按首字读音锁候选，需要字→拼音表
            com.yuyan.imemodule.utils.PinyinDict.ensureLoaded(context)
        }
        mRVLeftPrefix.isHorizontalScrollBarEnabled = false
        mRVLeftPrefix.isVerticalScrollBarEnabled = false
        mRVLeftPrefix.overScrollMode = View.OVER_SCROLL_NEVER
        val rawSymbols = if (skbValue == InputModeSwitcher.MASK_SKB_LAYOUT_NUMBER) DataBaseKT.getSideSymbolsNumber()
        else DataBaseKT.getSideSymbolsPinyin()
        val defaultSymbols = if (skbValue == InputModeSwitcher.MASK_SKB_LAYOUT_NUMBER) {
            listOf("%", "/", "-", "+", "*", "#", "@").map { SideSymbol(it, it, "number") }
        } else {
            listOf("，", "。", "？", "！", "～", "：", "；", ".").map { SideSymbol(it, it) }
        }
        mSideSymbolsPinyin = rawSymbols.ifEmpty { defaultSymbols }
    }

    /**
     * 更新软键盘布局
     */
    override fun updateSkbLayout() {
        if (null == mMajorView) {
            mMajorView = TextKeyboard(context)
            val params = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            addView(mMajorView, params)
            mMajorView!!.setResponseKeyEvent(inputView)
        }
        val softKeyboard = loadSoftKeyboard()
        mMajorView!!.setSoftKeyboard(softKeyboard)
        updateKeyboardView()
        mMajorView!!.invalidate()
    }

    /**
     * 取当前布局的键盘。14 键全拼顶部要压一条 30dp 的筛选胶囊条，
     * 键位几何必须按「skbHeight - 胶囊条高度」重新生成，否则最后一行功能键会被容器裁掉半截。
     */
    private fun loadSoftKeyboard(): com.yuyan.imemodule.entity.keyboard.SoftKeyboard {
        if (mSkbValue != InputModeSwitcher.MASK_SKB_LAYOUT_PINYIN14) return instance.getSoftKeyboard(mSkbValue)
        val env = EnvironmentSingleton.instance
        val topBar = DevicesUtils.dip2px(TOP_BAR_DP)
        val bodyHeight = (env.skbHeight - topBar).coerceAtLeast(env.skbHeight / 2)
        var keyboard: com.yuyan.imemodule.entity.keyboard.SoftKeyboard? = null
        env.withSkbHeight(bodyHeight) {
            keyboard = instance.getSoftKeyboard(mSkbValue)
        }
        return keyboard ?: instance.getSoftKeyboard(mSkbValue)
    }

    override fun updateCandidatesOverlayState() {
        super.updateCandidatesOverlayState()
        updateKeyboardView()
    }

    // 更新键盘上侧边符号列表
    private fun updateKeyboardView() {
        val softKeyboard = mMajorView!!.getSoftKeyboard()
        val isLx17 = mSkbValue == InputModeSwitcher.MASK_SKB_LAYOUT_LX17
        val isStroke = mSkbValue == InputModeSwitcher.MASK_SKB_LAYOUT_STROKE
        // 14 键全拼没有侧栏符号位：字母格横向排满整行，键区直接用满宽
        val isPinyin14 = mSkbValue == InputModeSwitcher.MASK_SKB_LAYOUT_PINYIN14
        val prefixMode = AppPrefs.getInstance().keyboardSetting.lx17PrefixMode.getValue()

        if ((isStroke && mIsExpanded) || (isLx17 && prefixMode == Lx17PrefixMode.None)) {
            if (mRVLeftPrefix.parent != null) {
                (mRVLeftPrefix.parent as ViewGroup).removeView(mRVLeftPrefix)
            }
            mRVLeftPrefix.visibility = GONE
            mMajorView?.layoutParams = lParams(matchParent, matchParent).apply {
                topOfParent(0)
                bottomOfParent(0)
                leftOfParent(0)
                rightOfParent(0)
            }
            return
        }
        mRVLeftPrefix.visibility = VISIBLE

        // 14 键全拼与 17 键顶栏模式一样，把筛选胶囊条压在键盘顶上（5 个胶囊：拼音前缀 或 首笔画）
        val topSymbol = isPinyin14 || (isLx17 && prefixMode == Lx17PrefixMode.Top)
        val centerSymbol = isLx17 && !mIsExpanded && prefixMode == Lx17PrefixMode.Center
        val skbWidth = EnvironmentSingleton.instance.skbWidth
        val skbHeight = EnvironmentSingleton.instance.skbHeight
        val softKeySymbolHolder = softKeyboard.getKeyByCode(InputModeSwitcher.USER_KEYCODE_LEFT_SYMBOL)

        val topBarHeight = DevicesUtils.dip2px(TOP_BAR_DP)
        // 顶筛 + 数字行：胶囊条压在最上面那条 30dp，数字行紧跟其下、再是字母区
        val numberLineOn = AppPrefs.getInstance().keyboardSetting.abcNumberLine.getValue()
        // 14 键全拼没有独立数字行，胶囊条必须实打实占掉顶部 30dp，键盘本体按剩余高度摆放
        val topWithNumberRow = isLx17 && topSymbol && numberLineOn
        val capsuleTop = 0

        if (isPinyin14) {
            val bodyHeight = (skbHeight - topBarHeight).coerceAtLeast(skbHeight / 2)
            mMajorView?.heightOverride = bodyHeight
            mMajorView?.layoutParams = lParams(matchParent, bodyHeight).apply {
                topToBottomOf(mRVLeftPrefix)
                leftOfParent(0)
                rightOfParent(0)
            }
        } else if (topSymbol) {
            mMajorView?.heightOverride = 0
            mMajorView?.layoutParams = lParams(matchParent, 0).apply {
                if (topWithNumberRow) {
                    topOfParent(0)
                } else {
                    topToBottomOf(mRVLeftPrefix)
                }
                bottomOfParent(0)
                leftOfParent(0)
                rightOfParent(0)
            }
        } else {
            mMajorView?.heightOverride = 0
            mMajorView?.layoutParams = lParams(matchParent, matchParent).apply {
                topOfParent(0)
                bottomOfParent(0)
                leftOfParent(0)
                rightOfParent(0)
            }
        }

        val prefixLayoutParams = if (topSymbol) {
            lParams(matchParent, topBarHeight).apply {
                topOfParent(capsuleTop)
                leftOfParent(0)
                rightOfParent(0)
            }
        } else if (centerSymbol) {
            val bottomMargin = if (softKeySymbolHolder != null) {
                skbHeight - softKeySymbolHolder.mBottom + softKeyboard.keyYMargin
            } else {
                softKeyboard.keyYMargin
            }
            val topMargin = (softKeySymbolHolder?.mTop ?: 0) + softKeyboard.keyYMargin
            val colWidth = (skbWidth / 7.0f).toInt()
            val leftX = (skbWidth * (3.0f / 7.0f)).toInt()
            LayoutParams(colWidth, 0).apply {
                leftOfParent(leftX)
                topOfParent(topMargin)
                bottomOfParent(bottomMargin)
            }
        } else {
            val bottomMargin = if (softKeySymbolHolder != null) {
                skbHeight - softKeySymbolHolder.mBottom + softKeyboard.keyYMargin
            } else {
                softKeyboard.keyYMargin
            }
            val colWidth = softKeySymbolHolder?.mRight ?: (skbWidth * 0.18).toInt()
            val topMargin = (softKeySymbolHolder?.mTop ?: 0) + softKeyboard.keyYMargin
            LayoutParams(colWidth, 0).apply {
                leftOfParent(0)
                topOfParent(topMargin)
                bottomOfParent(bottomMargin)
            }
        }
        val prefixLayoutManager = if (topSymbol) {
            LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
        } else {
            LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false)
        }
        mRVLeftPrefix.layoutManager = prefixLayoutManager
        if (topSymbol) {
            val keyXMargin = softKeyboard.keyXMargin
            val horizontalPadding = keyXMargin
            val verticalPadding = DevicesUtils.dip2px(2f)
            mRVLeftPrefix.setPadding(horizontalPadding, verticalPadding, horizontalPadding, verticalPadding)
            mRVLeftPrefix.clipToPadding = true
            mRVLeftPrefix.clipChildren = true
        } else {
            mRVLeftPrefix.setPadding(0, 0, 0, 0)
            mRVLeftPrefix.clipToPadding = true
            mRVLeftPrefix.clipChildren = true
        }
        if (mRVLeftPrefix.parent == null) {
            addView(mRVLeftPrefix, prefixLayoutParams)
        } else if (mRVLeftPrefix.parent !== this) {
            (mRVLeftPrefix.parent as ViewGroup).removeView(mRVLeftPrefix)
            addView(mRVLeftPrefix, prefixLayoutParams)
        } else {
            mRVLeftPrefix.layoutParams = prefixLayoutParams
        }
        mRVLeftPrefix.bringToFront()
        updateSymbolListView()
    }

    //更新符号/笔画显示,九宫格左侧与顶栏符号/笔画栏
    override fun updateSymbolListView() {
        // 数字键盘用来打数字与算式（如 1+1 联想出 =2），不需要笔画筛选，左侧栏固定显示符号
        val isNumberLayout = mSkbValue == InputModeSwitcher.MASK_SKB_LAYOUT_NUMBER
        val isStrokeFilterEnabled = !isNumberLayout && AppPrefs.getInstance().keyboardSetting.filterMode.getValue() == com.yuyan.imemodule.prefs.behavior.FilterMode.STROKE
        val hasRimePrefixs = if (isNumberLayout) false else if (isStrokeFilterEnabled) (!DictDecoder.isCandidatesEmpty || DictDecoder.activeStrokeFilter != 0) else DictDecoder.prefixs.isNotEmpty()
        val isLx17 = mSkbValue == InputModeSwitcher.MASK_SKB_LAYOUT_LX17
        val isPinyin14 = mSkbValue == InputModeSwitcher.MASK_SKB_LAYOUT_PINYIN14
        // 14 键是否正在打字（引擎里还有未上屏的码）
        val hasP14Input = isPinyin14 && pinyin14RawCode().isNotEmpty()
        val prefixMode = AppPrefs.getInstance().keyboardSetting.lx17PrefixMode.getValue()
        val isTopMode = isPinyin14 || (isLx17 && prefixMode == Lx17PrefixMode.Top)

        // 14 键全拼打字时顶栏是 5 个胶囊（拼音筛选 or 首笔画筛选），空闲时回到中文符号
        val showP14Capsules = isPinyin14 && (isStrokeFilterEnabled || hasP14Input)
        val isPrefixs = showP14Capsules || (!isNumberLayout && (hasRimePrefixs || DictDecoder.activeStrokeFilter != 0))

        val horizontalCount = 5

        val prefixs: Array<String>
        val selectedIdx: Int

        if (isPinyin14 && isStrokeFilterEnabled) {
            // 首笔画筛选：5 个笔画胶囊常驻，点一下按首笔筛候选
            prefixs = com.yuyan.imemodule.service.CharFirstStrokeMap.STROKE_LABELS
            selectedIdx = if (DictDecoder.activeStrokeFilter > 0) DictDecoder.activeStrokeFilter - 1 else -1
        } else if (isPinyin14 && !hasP14Input) {
            // 没打字时顶栏回到 5 个中文符号，和九键空闲态一致
            val symbolKeys = mSideSymbolsPinyin.map { it.symbolKey }.toTypedArray()
            prefixs = Array(5) { i -> symbolKeys.getOrElse(i) { "" } }
            selectedIdx = -1
        } else if (isPinyin14) {
            // 拼音筛选：一次只给「当前这一拍」的可选念法，和九键一样，点一个才轮到下一拍
            val (options, _) = pinyin14NextState()
            // 顶栏只放「当前这一拍」的念法；已经点选的音节浮在候选区上方（composingStrForDisplay），不再塞进胶囊
            val texts = options.take(5).map { it.syllable }
            prefixs = Array(5) { i -> texts.getOrElse(i) { "" } }
            selectedIdx = -1
        } else if (hasRimePrefixs && isStrokeFilterEnabled) {
            prefixs = com.yuyan.imemodule.service.CharFirstStrokeMap.STROKE_LABELS
            selectedIdx = if (DictDecoder.activeStrokeFilter > 0) DictDecoder.activeStrokeFilter - 1 else -1
        } else if (hasRimePrefixs) {
            val rimePrefixs = DictDecoder.prefixs
            prefixs = if (isTopMode) {
                val padded = Array(5) { "" }
                for (i in rimePrefixs.indices) {
                    if (i < 5) padded[i] = rimePrefixs[i]
                }
                padded
            } else {
                rimePrefixs
            }
            selectedIdx = -1
        } else {
            val symbolKeys = mSideSymbolsPinyin.map { it.symbolKey }.toTypedArray()
            prefixs = if (isTopMode) {
                val padded = Array(5) { "" }
                for (i in symbolKeys.indices) {
                    if (i < 5) padded[i] = symbolKeys[i]
                }
                padded
            } else {
                symbolKeys
            }
            selectedIdx = -1
        }

        mRVLeftPrefix.setOnItemClickListener { _: View?, position: Int ->
            if (isPinyin14 && isStrokeFilterEnabled) {
                // 首笔画：必须已有候选才谈得上按首笔筛
                if (hasRimePrefixs && position in com.yuyan.imemodule.service.CharFirstStrokeMap.STROKE_CODES.indices) {
                    DevicesUtils.tryPlayKeyDown()
                    DevicesUtils.tryVibrate(this)
                    val strokeCode = com.yuyan.imemodule.service.CharFirstStrokeMap.STROKE_CODES[position]
                    DictDecoder.appendStrokeFilter(strokeCode)
                    updateSymbolListView()
                }
            } else if (isPinyin14 && hasP14Input) {
                // 拼音筛选：点中的是「这一拍」的某个念法，锁定它，然后自动轮到下一拍
                val options = pinyin14Options()
                if (position in options.indices) {
                    val option = options[position]
                    DevicesUtils.tryPlayKeyDown()
                    DevicesUtils.tryVibrate(this)
                    val locked = DictDecoder.pinyin14LockLetters + option.syllable
                    DictDecoder.appendPinyin14LockSyllable(option.syllable, option.keys)
                    updateSymbolListView()
                    inputView.updateCandidate()
                }
            } else if (isPinyin14) {
                // 空闲态顶栏是中文符号，点了直接上屏
                if (position in mSideSymbolsPinyin.indices) {
                    DevicesUtils.tryPlayKeyDown()
                    DevicesUtils.tryVibrate(this)
                    inputView.responseKeyEvent(SoftKey(label = mSideSymbolsPinyin[position].symbolValue))
                }
            } else if (hasRimePrefixs && isStrokeFilterEnabled) {
                if (position in com.yuyan.imemodule.service.CharFirstStrokeMap.STROKE_CODES.indices) {
                    DevicesUtils.tryPlayKeyDown()
                    DevicesUtils.tryVibrate(this)
                    val strokeCode = com.yuyan.imemodule.service.CharFirstStrokeMap.STROKE_CODES[position]
                    DictDecoder.appendStrokeFilter(strokeCode)
                    updateSymbolListView()
                }
            } else if (hasRimePrefixs) {
                if (position in prefixs.indices) {
                    inputView.selectPrefix(position)
                }
            } else {
                if (position in mSideSymbolsPinyin.indices) {
                    val symbol = mSideSymbolsPinyin[position].symbolValue
                    val softKey = SoftKey(label = symbol)
                    // 播放按键声音和震动
                    DevicesUtils.tryPlayKeyDown()
                    DevicesUtils.tryVibrate(this)
                    inputView.responseKeyEvent(softKey)
                }
            }
        }

        val existingAdapter = mRVLeftPrefix.originAdapter as? PrefixAdapter
        if (existingAdapter != null) {
            existingAdapter.updateData(prefixs, isPrefixs, selectedIdx, horizontalCount)
        } else {
            val adapter = PrefixAdapter(context, prefixs, isPrefixs) {
                val arguments = Bundle()
                arguments.putInt("type", if (mSkbValue == InputModeSwitcher.MASK_SKB_LAYOUT_NUMBER) 1 else 0)
                AppUtil.launchSettingsToPrefix(context, arguments)
            }
            adapter.selectedIndex = selectedIdx
            adapter.horizontalVisibleCount = horizontalCount
            mRVLeftPrefix.setAdapter(adapter)
        }
    }

    /** 14 键当前未上屏的原始码（每格一个代表字母） */
    private fun pinyin14RawCode(): String =
        com.yuyan.inputmethod.RimeEngine.rawComposition
            .lowercase()
            .filter { it in 'a'..'z' }

    /**
     * 14 键全拼的「下一拍可选项」。
     * 和九键一致：只给当前这一段的候选念法，不是把整串音节一次性铺开；
     * 已经点选过的音节（DictDecoder.pinyin14LockLetters）会先校验是否仍然成立，失效就复位。
     */
    private fun pinyin14NextState(): Pair<List<com.yuyan.imemodule.utils.Pinyin14Splitter.Option>, Int> {
        val code = pinyin14RawCode()
        val locked = DictDecoder.pinyin14LockLetters
        val startKey = if (locked.isEmpty()) 0 else {
            val consumed = com.yuyan.imemodule.utils.Pinyin14Splitter.canProduce(code, 0, locked)
            if (consumed == 0) {
                DictDecoder.clearPinyin14LockSyllables()
                0
            } else {
                consumed
            }
        }
        return com.yuyan.imemodule.utils.Pinyin14Splitter.options(code, startKey) to startKey
    }

    private fun pinyin14Options(): List<com.yuyan.imemodule.utils.Pinyin14Splitter.Option> =
        pinyin14NextState().first

    companion object {
        /** 14 键全拼顶部筛选胶囊条的高度（dp） */
        private const val TOP_BAR_DP = 30f
    }
}
