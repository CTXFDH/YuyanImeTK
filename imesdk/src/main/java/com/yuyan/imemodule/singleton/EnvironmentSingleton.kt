package com.yuyan.imemodule.singleton

import android.content.Context
import android.content.res.Configuration
import com.yuyan.imemodule.application.Launcher
import com.yuyan.imemodule.data.theme.ThemeManager.prefs
import com.yuyan.imemodule.prefs.AppPrefs
import com.yuyan.imemodule.utils.DevicesUtils
import kotlin.math.max
import kotlin.math.min

/**
 * Global environment configurations for showing soft keyboard and candidate
 * view. All original dimension values are defined in float, and the real size
 * is calculated from the float values of and screen size. In this way, this
 * input method can work even when screen size is changed.
 * 该类保存布局的一些尺寸。比如：屏幕的宽度、屏幕的高度
 * 、按键的高度、候选词区域的高度、按键气泡宽度比按键宽度大的差值、按键气泡高度比按键高度大的差值、正常按键中文本的大小
 * 、功能按键中文本的大小、正常按键气泡中文本的大小、功能按键气泡中文本的大小。
 */
class EnvironmentSingleton private constructor() {
    var systemNavbarWindowsBottom = 0 // 导航栏高度
    var mScreenWidth = 0 // 屏幕的宽度
    var mScreenHeight = 0 // 屏幕的高度
    var inputAreaHeight = 0 // 键盘区域高度
    var inputAreaWidth = 0 // 键盘区域宽度
    var skbWidth = 0 // 键盘按键区域、候选词区域宽度
        private set
    var skbHeight = 0 // 键盘按键区高度
        private set

    /**
     * 临时把按键区高度改成别的值再还原。
     */
    fun withSkbHeight(tempHeight: Int, block: () -> Unit) {
        val real = skbHeight
        skbHeight = tempHeight
        try {
            block()
        } finally {
            skbHeight = real
        }
    }
    var holderWidth = 0 // 单手模式下键盘占位区域宽度
        private set
    var heightForCandidatesArea = 0 // 候选词区域的高度
    var heightForComposing = 0 // 候选词拼音区域的高度
    var heightForCandidates = 0 // 候选词区域的高度
    var heightForFullDisplayBar = 0 // 智能导航栏高度
    var heightForKeyboardMove = 0 // 悬浮键盘移动条高度
    var keyTextSize = 0 // 正常按键中文本的大小
    var keyTextSmallSize = 0 // 正常按键中文本的大小,小值
    var candidateTextSize = 0f // 候选词字体大小
    var composingTextSize = 0f // 候选词字体大小
    var isLandscape = false //键盘是否横屏
    var keyXMargin = 0 //键盘按键水平间距
    var keyYMargin = 0 //键盘按键垂直间距
    // 按键 + 候选词+拼音总高度，值是相对于竖屏宽度，横屏高度。
    private var keyboardHeightRatio = 0f
    // 键盘宽度比例（非悬浮、非单手时生效），值是相对于可用屏宽。
    private var keyboardWidthRatio = 1f
    // 非悬浮键盘水平偏移比例：-1 贴左、0 居中、1 贴右。
    private var keyboardOffsetXRatio = 0f
    // 键盘相对居中位置的水平偏移（px），由偏移比例换算。
    var keyboardOffsetX = 0
        private set

    init {
        initData()
    }

    fun initData(context: Context = Launcher.instance.context, config: Configuration? = null) {
        val resources = context.resources
        val dm = resources.displayMetrics
        var w = dm.widthPixels
        var h = dm.heightPixels
        if (config != null && config.orientation != Configuration.ORIENTATION_UNDEFINED) {
            val maxDim = max(dm.widthPixels, dm.heightPixels)
            val minDim = min(dm.widthPixels, dm.heightPixels)
            if (config.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                w = maxDim
                h = minDim
            } else if (config.orientation == Configuration.ORIENTATION_PORTRAIT) {
                w = minDim
                h = maxDim
            }
        }
        mScreenWidth = w
        mScreenHeight = h
        isLandscape = mScreenHeight <= mScreenWidth
        var screenWidthVertical = mScreenWidth
        var screenHeightVertical = mScreenHeight
        if(keyboardModeFloat){
            screenWidthVertical = (min(dm.widthPixels, dm.heightPixels) * 3f / 4).toInt()
            screenHeightVertical = (max(dm.widthPixels, dm.heightPixels) * 3f / 4).toInt()
        }
        val oneHandedMod = AppPrefs.getInstance().keyboardSetting.oneHandedModSwitch.getValue()
        val widthRatio = AppPrefs.getInstance().internal.let {
            if (isLandscape) it.keyboardWidthRatioLandscape.getValue() else it.keyboardWidthRatio.getValue()
        }
        keyboardWidthRatio = widthRatio
        val offsetRatio = AppPrefs.getInstance().internal.let {
            if (isLandscape) it.keyboardOffsetXRatioLandscape.getValue() else it.keyboardOffsetXRatio.getValue()
        }.coerceIn(-1f, 1f)
        keyboardOffsetXRatio = offsetRatio
        // 键盘占位宽度（用于单手模式），值是相对于竖屏宽度，横屏高度。
        holderWidth = if (oneHandedMod) (screenWidthVertical * 0.2f).toInt() else 0
        skbWidth = screenWidthVertical - holderWidth
        inputAreaWidth = skbWidth
        var candidatesHeightRatio = AppPrefs.getInstance().internal.candidatesHeightRatio.getValue()
        // 按键 + 后续高度，值是相对于竖屏宽度，横屏高度。
        if(isLandscape && !keyboardModeFloat){
            inputAreaWidth = mScreenWidth
            skbWidth = (mScreenWidth * widthRatio).toInt()
            keyboardHeightRatio = AppPrefs.getInstance().internal.keyboardHeightRatioLandscape.getValue()
            candidatesHeightRatio = AppPrefs.getInstance().internal.candidatesHeightRatioLandscape.getValue()
        } else {
            keyboardHeightRatio = AppPrefs.getInstance().internal.keyboardHeightRatio.getValue()
            // 非单手、非悬浮时按宽度比例收窄；单手/悬浮沿用既有占位与边距逻辑，不叠加速度。
            if (!oneHandedMod && !keyboardModeFloat) {
                skbWidth = (screenWidthVertical * widthRatio).toInt()
                inputAreaWidth = skbWidth
            }
        }
        val maxOffset = ((mScreenWidth - skbWidth) / 2f).coerceAtLeast(0f)
        keyboardOffsetX = if (oneHandedMod || keyboardModeFloat) 0 else (offsetRatio * maxOffset).toInt()
        skbHeight = (screenHeightVertical * keyboardHeightRatio).toInt()
        heightForCandidatesArea = (screenHeightVertical * candidatesHeightRatio * 1.3f).toInt().coerceAtLeast(DevicesUtils.dip2px(42f))
        heightForComposing = (heightForCandidatesArea * 0.35f).toInt()
        heightForCandidates = (heightForCandidatesArea * 0.65f).toInt()
        composingTextSize = DevicesUtils.px2sp((heightForComposing * 0.85f).toInt())

        val candidateSizePercent = prefs.candidateTextSize.getValue()
        val baseCandidateSp = DevicesUtils.px2sp((heightForCandidatesArea.toFloat() * 0.52f).toInt())
        candidateTextSize = baseCandidateSp * (candidateSizePercent / 100f)
        // 优化条高度按设置的比例计算（默认 0.16，与原版固定值一致），并保证不小于 44dp
        val barRatio = AppPrefs.getInstance().internal.fullDisplayBarHeightRatio.getValue()
        heightForFullDisplayBar = (skbHeight * barRatio).toInt().coerceAtLeast(DevicesUtils.dip2px(44f))
        heightForKeyboardMove = (heightForCandidatesArea * 0.2f).toInt()

        val keyboardFontSizeRatio = prefs.keyboardFontSize.getValue()/100f
        keyTextSize = (skbHeight * 0.06f * keyboardFontSizeRatio).toInt()
        keyTextSmallSize = (skbHeight * 0.04f * keyboardFontSizeRatio).toInt()
        keyXMargin = (prefs.keyXMargin.getValue() / 1000f * skbWidth).toInt()
        keyYMargin = (prefs.keyYMargin.getValue() / 1000f * skbHeight).toInt()
        inputAreaHeight = skbHeight + heightForCandidatesArea
    }

    /**
     * 键盘调节面板点「重置」：把高度/宽度/水平偏移/边距/悬浮平移全部恢复默认，再重算布局。
     * 对齐上游原版 resetGeometry，避免只还原比例而保留上推距离、平移或边距导致回不到默认形态。
     */
    fun resetGeometry() {
        val internal = AppPrefs.getInstance().internal
        // 高度比例：竖屏 0.286、横屏 0.45（出厂默认，见 AppPrefs 常量）
        if (isLandscape) internal.keyboardHeightRatioLandscape.setValue(AppPrefs.DEFAULT_KEYBOARD_HEIGHT_RATIO_LANDSCAPE)
        else internal.keyboardHeightRatio.setValue(AppPrefs.DEFAULT_KEYBOARD_HEIGHT_RATIO)
        // 宽度比例：恢复通栏 1f
        if (isLandscape) internal.keyboardWidthRatioLandscape.setValue(1f)
        else internal.keyboardWidthRatio.setValue(1f)
        // 水平偏移：恢复居中
        if (isLandscape) internal.keyboardOffsetXRatioLandscape.setValue(0f)
        else internal.keyboardOffsetXRatio.setValue(0f)
        // 普通模式底边距恢复出厂默认（约 19dp），右边距恢复 0
        internal.keyboardBottomPadding.setValue(DevicesUtils.dip2px(AppPrefs.DEFAULT_KEYBOARD_BOTTOM_PADDING_DP))
        internal.keyboardRightPadding.setValue(0)
        // 悬浮模式边距恢复出厂默认
        internal.keyboardBottomPaddingFloat.setValue(DevicesUtils.dip2px(100))
        internal.keyboardBottomPaddingLandscapeFloat.setValue(DevicesUtils.dip2px(50))
        internal.keyboardRightPaddingFloat.setValue(DevicesUtils.dip2px(20))
        internal.keyboardRightPaddingLandscapeFloat.setValue(DevicesUtils.dip2px(20))
        // 悬浮整体平移归位
        internal.floatTranslationXPort.setValue(0f)
        internal.floatTranslationYPort.setValue(0f)
        internal.floatTranslationXLand.setValue(0f)
        internal.floatTranslationYLand.setValue(0f)
        initData()
    }

    var keyBoardHeightRatio: Float
        /**
         * 获取键盘高度比例：相对于屏幕宽度
         */
        get() = keyboardHeightRatio
        /**
         * 设置键盘高度比例：相对于屏幕宽度
         */
        set(keyBoardHeightRatio) {
            keyboardHeightRatio = keyBoardHeightRatio
            if(isLandscape) AppPrefs.getInstance().internal.keyboardHeightRatioLandscape.setValue(keyBoardHeightRatio)
            else AppPrefs.getInstance().internal.keyboardHeightRatio.setValue(keyBoardHeightRatio)
        }

    var keyBoardWidthRatio: Float
        /**
         * 获取键盘宽度比例：相对于可用屏宽（非悬浮、非单手生效）
         */
        get() = keyboardWidthRatio
        /**
         * 设置键盘宽度比例：相对于可用屏宽，并按方向持久化
         */
        set(value) {
            keyboardWidthRatio = value
            if (isLandscape) AppPrefs.getInstance().internal.keyboardWidthRatioLandscape.setValue(value)
            else AppPrefs.getInstance().internal.keyboardWidthRatio.setValue(value)
        }

    var keyBoardOffsetRatio: Float
        /**
         * 获取键盘水平偏移比例：-1 贴左、0 居中、1 贴右（非悬浮、非单手生效）
         */
        get() = keyboardOffsetXRatio
        /**
         * 设置键盘水平偏移比例，并按方向持久化
         */
        set(value) {
            keyboardOffsetXRatio = value.coerceIn(-1f, 1f)
            if (isLandscape) AppPrefs.getInstance().internal.keyboardOffsetXRatioLandscape.setValue(keyboardOffsetXRatio)
            else AppPrefs.getInstance().internal.keyboardOffsetXRatio.setValue(keyboardOffsetXRatio)
        }

    /** 宽度拖动可用的基准屏宽（非悬浮）。 */
    val keyboardAvailableWidth: Int
        get() = mScreenWidth

    /** 居中状态下键盘可左右平移的最大幅度（px）。 */
    val maxHorizontalOffset: Int
        get() = ((mScreenWidth - skbWidth) / 2f).coerceAtLeast(0f).toInt()

    /** 宽度比例下限：竖屏 0.6、横屏 0.5。 */
    val keyboardMinWidthRatio: Float
        get() = if (isLandscape) 0.5f else 0.6f

    var keyboardModeFloat:Boolean  // 悬浮键盘模式
        get() = if (isLandscape) AppPrefs.getInstance().internal.keyboardModeFloatLandscape.getValue() else AppPrefs.getInstance().internal.keyboardModeFloat.getValue()
        set(isFloatMode) {
            if (isFloatMode) {
                AppPrefs.getInstance().keyboardSetting.oneHandedModSwitch.setValue(false)
            }
            if(isLandscape) AppPrefs.getInstance().internal.keyboardModeFloatLandscape.setValue(isFloatMode)
            else AppPrefs.getInstance().internal.keyboardModeFloat.setValue(isFloatMode)
        }

    val skbAreaHeight:Int
        get() = instance.inputAreaHeight + if(!instance.keyboardModeFloat) {
            AppPrefs.getInstance().internal.keyboardBottomPadding.getValue() + instance.systemNavbarWindowsBottom +
            if(AppPrefs.getInstance().internal.fullDisplayKeyboardEnable.getValue()) instance.heightForFullDisplayBar else 0
        } else instance.heightForKeyboardMove

    val leftMarginWidth:Int
        get() = when {
            instance.keyboardModeFloat -> 0
            AppPrefs.getInstance().keyboardSetting.oneHandedModSwitch.getValue() -> 0
            else -> instance.maxHorizontalOffset + instance.keyboardOffsetX
        }

    companion object {
        @JvmStatic
        val instance: EnvironmentSingleton by lazy(mode = LazyThreadSafetyMode.SYNCHRONIZED) {
            EnvironmentSingleton()
        }
    }
}
