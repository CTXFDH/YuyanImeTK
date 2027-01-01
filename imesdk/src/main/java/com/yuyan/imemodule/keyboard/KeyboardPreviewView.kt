package com.yuyan.imemodule.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable
import androidx.core.graphics.scale
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.RelativeLayout
import android.widget.TextView
import com.yuyan.imemodule.R
import com.yuyan.imemodule.callback.CandidateViewListener
import com.yuyan.imemodule.data.theme.Theme
import com.yuyan.imemodule.data.theme.ThemeManager
import com.yuyan.imemodule.data.theme.bds.BdsSkinRepository
import com.yuyan.imemodule.data.theme.bds.BdsSkinRenderer
import com.yuyan.imemodule.entity.keyboard.SoftKey
import com.yuyan.imemodule.entity.keyboard.SoftKeyboard
import com.yuyan.imemodule.keyboard.container.SymbolContainer
import com.yuyan.imemodule.manager.InputModeSwitcher
import com.yuyan.imemodule.manager.SingleKeyColorManager
import com.yuyan.imemodule.prefs.AppPrefs
import com.yuyan.imemodule.adapter.PrefixAdapter
import com.yuyan.imemodule.database.DataBaseKT
import com.yuyan.imemodule.libs.recyclerview.SwipeRecyclerView
import com.yuyan.imemodule.prefs.behavior.Lx17PrefixMode
import com.yuyan.imemodule.prefs.behavior.SkbMenuMode
import com.yuyan.imemodule.service.DictDecoder
import com.yuyan.imemodule.service.ImeService
import com.yuyan.imemodule.singleton.EnvironmentSingleton.Companion.instance
import com.yuyan.imemodule.utils.DevicesUtils
import com.yuyan.imemodule.utils.KeyboardLoaderUtil
import com.yuyan.imemodule.view.CandidatesBar
import splitties.dimensions.dp
import kotlin.math.abs

/**
 * 遵循 LiquidGlass 架构的分层高斯模糊与互动预览组件 (底层模糊、字母图标保持 100% 锐利)
 */
@SuppressLint("ClickableViewAccessibility")
class KeyboardPreviewView(context: Context) : RelativeLayout(context) {

    enum class PreviewMode {
        MAIN_ZH,
        MAIN_EN,
        SYMBOL,
        NUMBER
    }

    var isInteractiveMode: Boolean = true // true: 预览互动打字模式, false: 编辑选框模式
    var selectSingleMode: Boolean = false // true: 仅选圈当前单个按键
        set(value) {
            field = value
            textKeyboard?.selectSingleMode = value
        }
    var onKeySelectedListener: ((SoftKey) -> Unit)? = null
    var onToolbarSelectedListener: (() -> Unit)? = null

    fun clearCandidatesBarSelection() {
        candidatesBarView?.selectedArea = CandidatesBar.SelectionArea.None
    }

    private var currentMode: PreviewMode = PreviewMode.MAIN_ZH
    private var customSkbLayoutMode: Int? = null
    private var textKeyboard: TextKeyboard? = null

    /** 竖屏几何快照：[宽, 高, 主字号, 小字号, 候选栏高]，非空表示当前是横屏、预览按竖屏尺寸画 */
    private var portraitMetrics: IntArray? = null
    private val previewSkbWidth: Int get() = portraitMetrics?.get(0) ?: instance.skbWidth
    private val previewSkbHeight: Int get() = portraitMetrics?.get(1) ?: instance.skbHeight
    private val previewCandidatesHeight: Int
        get() = portraitMetrics?.get(4) ?: instance.heightForCandidatesArea
    private var candidatesBarView: CandidatesBar? = null

    private var currentTheme: Theme? = null
    private var checkeredLayer: View? = null
    private var backgroundLayer: View? = null
    private var previewContainer: RelativeLayout? = null
    private var popupWindowView: FrameLayout? = null
    private var prefixRecyclerView: SwipeRecyclerView? = null

    private var composingPinyin = ""
    private var downX = 0f
    private var downY = 0f
    private var downSoftKey: SoftKey? = null
    private var lastColumnHeight = -1
    private val handler = Handler(Looper.getMainLooper())
    private var longPressRunnable: Runnable? = null

    init {
        initView()
    }

    private var dimOverlayView: View? = null

    private fun initView() {
        removeAllViews()

        // 1. 底层独立 LiquidGlass 模糊背景层
        backgroundLayer = View(context).apply {
            id = View.generateViewId()
        }
        addView(backgroundLayer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        // 1.5. 亮度调节变暗黑遮罩层 (100% 亮度，无遮罩)
        dimOverlayView = View(context).apply {
            id = View.generateViewId()
            setBackgroundColor(android.graphics.Color.BLACK)
            alpha = 0.0f // 默认 100% 亮度
        }
        addView(dimOverlayView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        // 2. 上层清晰内容层 (包含 CandidatesBar 与 TextKeyboard)
        val mSkbRoot = LayoutInflater.from(context).inflate(R.layout.sdk_skb_preview, this, false)
        previewContainer = mSkbRoot.findViewById(R.id.skb_input_keyboard_view)
        addView(mSkbRoot)

        refreshPreviewLayout()
    }

    fun setBrightness(brightness: Int) {
        val dimAlpha = ((100 - brightness).coerceIn(0, 100)) / 100f
        dimOverlayView?.alpha = dimAlpha
        dimOverlayView?.invalidate()
        invalidate()
    }

    fun reloadKeyboardLayout(theme: Theme? = currentTheme) {
        if (theme != null) {
            currentTheme = theme
        }
        refreshPreviewLayout()
    }

    fun setTheme(theme: Theme, backgroundDrawable: Drawable) {
        currentTheme = theme
        backgroundLayer?.background = backgroundDrawable
        val customBg = theme.backgroundImage as? Theme.Custom.CustomBackground
        val brightness = customBg?.brightness ?: 100
        setBrightness(brightness)
        reloadKeyboardLayout(theme)
    }

    fun updateBackgroundOnly(theme: Theme, backgroundDrawable: Drawable) {
        currentTheme = theme
        val hasWallpaper = (theme.backgroundImage != null) || (theme.keyboardResources != 0)
        if (hasWallpaper) {
            backgroundLayer?.background = getScaledBackgroundDrawable(theme)
        } else {
            backgroundLayer?.background = backgroundDrawable
        }
        val customBg = theme.backgroundImage as? Theme.Custom.CustomBackground
        val brightness = customBg?.brightness ?: 100
        setBrightness(brightness)
        applyWindowTopCornerRadius()
        invalidate()
    }

    fun setTheme(theme: Theme) {
        currentTheme = theme
        val customBg = theme.backgroundImage as? Theme.Custom.CustomBackground
        val brightness = customBg?.brightness ?: 100
        setBrightness(brightness)
        reloadKeyboardLayout(theme)
        val extraBottom = dp(12)
        layoutParams?.width = previewSkbWidth
        layoutParams?.height = previewSkbHeight + previewCandidatesHeight + extraBottom
    }

    fun applyWindowTopCornerRadius(radiusDp: Int = AppPrefs.getInstance().internal.windowCornerRadiusDp.getValue()) {
        val theme = currentTheme ?: ThemeManager.activeTheme
        val radiusPx = dp(radiusDp).toFloat()
        val extraBottom = dp(12)
        val totalH = previewSkbHeight + previewCandidatesHeight + extraBottom

        this.elevation = 0f
        this.clipToOutline = true
        this.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) {
                val w = if (view.width > 0) view.width else previewSkbWidth
                val h = if (view.height > 0) view.height else totalH
                outline.setRoundRect(0, 0, w, h, radiusPx)
            }
        }

        dimOverlayView?.let { dimView ->
            dimView.clipToOutline = true
            dimView.outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    val w = if (view.width > 0) view.width else previewSkbWidth
                    val h = if (view.height > 0) view.height else totalH
                    outline.setRoundRect(0, 0, w, h, radiusPx)
                }
            }
        }

        checkeredLayer?.let { chkView ->
            chkView.clipToOutline = true
            chkView.outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    val w = if (view.width > 0) view.width else previewSkbWidth
                    val h = if (view.height > 0) view.height else totalH
                    outline.setRoundRect(0, 0, w, h, radiusPx)
                }
            }
        }

        backgroundLayer?.let { bgView ->
            val isBdsSkin = BdsSkinRepository.hasSkin(theme.name)
            val hasWallpaper = (theme.backgroundImage != null) || (theme.keyboardResources != 0) || isBdsSkin
            if (isBdsSkin) {
                val isLandscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                val variant = BdsSkinRepository.find(theme.name)?.variant(isLandscape)
                val top = variant?.let { BdsSkinRenderer.panelColorAt(it, theme, 0.78f) }
                    ?: theme.keyboardColor
                val bottom = variant?.let { BdsSkinRenderer.panelColorAt(it, theme, 0.97f) }
                    ?: theme.keyboardColor
                val fallback = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top, bottom)
                ).apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = radiusPx
                }
                val panel = variant?.let { BdsSkinRenderer.panelBitmap(it) }
                val panelDrawable = if (panel != null) {
                    BitmapDrawable(resources, panel).apply {
                        gravity = Gravity.FILL
                        isFilterBitmap = true
                    }
                } else null

                bgView.background = if (panelDrawable != null) {
                    android.graphics.drawable.LayerDrawable(arrayOf(fallback, panelDrawable))
                } else {
                    fallback
                }
            } else if (!hasWallpaper) {
                val bg = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    setColor(theme.keyboardColor)
                    cornerRadius = radiusPx
                }
                bgView.background = bg
            } else {
                bgView.background = getScaledBackgroundDrawable(theme)
            }
            bgView.clipToOutline = true
            bgView.outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    val w = if (view.width > 0) view.width else previewSkbWidth
                    val h = if (view.height > 0) view.height else totalH
                    outline.setRoundRect(0, 0, w, h, radiusPx)
                }
            }
        }
        post { invalidateOutline() }
        invalidate()
    }

    private fun getScaledBackgroundDrawable(theme: Theme): Drawable {
        val targetWidth = if (width > 0) width else instance.skbWidth
        val extraBottom = dp(12)
        val targetHeight = if (height > 0) height else (instance.skbHeight + instance.heightForCandidatesArea + extraBottom)
        val customTheme = theme as? Theme.Custom
        val rawDrawable = customTheme?.backgroundImage?.toDrawable(theme.backgroundBlurRadius, reqWidth = targetWidth, reqHeight = targetHeight)
            ?: theme.backgroundDrawable()
        if (targetWidth <= 0 || targetHeight <= 0) return rawDrawable

        if (rawDrawable is BitmapDrawable) {
            val scaledBmp = rawDrawable.bitmap.scale(targetWidth, targetHeight, true)
            return scaledBmp.toDrawable(resources).apply {
                colorFilter = rawDrawable.colorFilter
            }
        }

        val bitmap = createBitmap(targetWidth, targetHeight)
        val canvas = android.graphics.Canvas(bitmap)
        rawDrawable.setBounds(0, 0, targetWidth, targetHeight)
        rawDrawable.draw(canvas)
        return bitmap.toDrawable(resources)
    }

    /**
     * 预览里的侧边栏符号，直接取用户在「侧边栏」页配的那一份（拼音/数字各一套），
     * 取不到再退回出厂默认，保证预览和真实键盘显示一致。
     */
    private fun sideSymbolLabels(number: Boolean): Array<String> {
        val fromDb = runCatching {
            val list = if (number) DataBaseKT.getSideSymbolsNumber() else DataBaseKT.getSideSymbolsPinyin()
            list.map { it.symbolKey }.filter { it.isNotBlank() }
        }.getOrNull().orEmpty()
        if (fromDb.isNotEmpty()) return fromDb.toTypedArray()
        return if (number) arrayOf("%", "/", "-", "+", "*", "#", "@")
        else arrayOf("，", "。", "？", "！", "～", "：", "；", ".")
    }

    fun setSkbLayout(layoutMode: Int) {        customSkbLayoutMode = layoutMode
        if (currentMode != PreviewMode.SYMBOL && currentMode != PreviewMode.NUMBER) {
            currentMode = PreviewMode.MAIN_ZH
        }
        refreshPreviewLayout()
    }

    fun setPreviewState(mode: PreviewMode) {
        currentMode = mode
        refreshPreviewLayout()
    }

    fun setCustomKeyColor(keyLabelOrCode: String, color: Int) {
        textKeyboard?.customKeyColorMap?.put(keyLabelOrCode, color)
        textKeyboard?.invalidate()
    }

    /**
     * 预览图固定用竖屏几何构建。
     * 横屏时先把环境临时切到竖屏算一遍，记下宽高/字号/候选栏高度，构建完再还原，
     * 这样设置页横屏时预览不会跟着变成横屏。
     */
    private fun refreshPreviewLayout() {
        beginPreviewMetrics()
        KeyboardLoaderUtil.instance.clearKeyboardMap()
        buildPreviewLayout()
        applyPreviewMetricsToKeyboard()
        endPreviewMetrics()
        // 还原后清一次缓存，让真实键盘按当前方向重新构建
        KeyboardLoaderUtil.instance.clearKeyboardMap()
    }

    private fun beginPreviewMetrics() {
        val conf = resources.configuration
        if (conf.orientation != Configuration.ORIENTATION_LANDSCAPE) {
            portraitMetrics = null
            instance.initData(context)
            return
        }
        val portrait = Configuration(conf).apply { orientation = Configuration.ORIENTATION_PORTRAIT }
        instance.initData(context, portrait)
        portraitMetrics = intArrayOf(
            instance.skbWidth,
            instance.skbHeight,
            instance.keyTextSize,
            instance.keyTextSmallSize,
            instance.heightForCandidatesArea,
        )
    }

    private fun endPreviewMetrics() {
        if (portraitMetrics != null) {
            instance.initData(context)
        }
    }

    private fun applyPreviewMetricsToKeyboard() {
        val metrics = portraitMetrics ?: return
        textKeyboard?.let { tk ->
            tk.previewWidthOverride = metrics[0]
            tk.previewHeightOverride = metrics[1]
            tk.previewKeyTextSizeOverride = metrics[2]
            tk.previewKeyTextSmallSizeOverride = metrics[3]
            tk.requestLayout()
        }
    }

    private fun buildPreviewLayout() {
        val container = previewContainer ?: return
        val prevSelectedKey = textKeyboard?.selectedKey
        val prevSelectedArea = candidatesBarView?.selectedArea

        container.removeAllViews()
        popupWindowView = null

        val theme = currentTheme ?: ThemeManager.activeTheme
        applyWindowTopCornerRadius(AppPrefs.getInstance().internal.windowCornerRadiusDp.getValue())

        // 1. 构建顶部 1:1 还原候选词/工具栏 (含 Logo 与候选词)
        candidatesBarView = CandidatesBar(context, null).apply {
            initialize(object : CandidateViewListener {
                override fun onClickChoice(choiceId: Int) {
                    clearComposing()
                }

                override fun onClickMore(level: Int) {}
                override fun onClickClearCandidate() {
                    clearComposing()
                }

                override fun onClickMenu(skbMenuMode: SkbMenuMode) {}
                override fun onClickClearClipBoard() {}
            })
            setTheme(theme)
            updateTheme(theme.keyTextColor)
            // 预览必须和真实键盘的常态一致：Logo + 自定义工具栏按钮 + 右侧折叠箭头。
            // 以前这里跟着“选区域模式”把 CandidatesBar 设成编辑态，导致 showCandidates() 提前 return：
            // 工具栏中间一个按钮都没有，还会露出只属于输入态的左侧箭头。选区域由 selectedArea + 触摸回调处理，不需要借用编辑态。
            isEditMode = false
            if (prevSelectedArea != null) {
                selectedArea = prevSelectedArea
            }
        }

        val candidatesLayoutParams = LayoutParams(LayoutParams.MATCH_PARENT, instance.heightForCandidatesArea)
        candidatesBarView!!.id = View.generateViewId()
        container.addView(candidatesBarView, candidatesLayoutParams)

        // 选区域模式下，工具栏上盖一层透明触摸层：工具栏里的按钮是真实控件会吃掉点击，
        // 盖一层后才能稳定圈选「工具栏区域」。
        if (!isInteractiveMode) {
            val touchOverlay = View(context).apply {
                isClickable = true
                setOnTouchListener { view, event ->
                    if (event.action == MotionEvent.ACTION_UP && !selectSingleMode) {
                        this@KeyboardPreviewView.selectToolbarArea()
                        onToolbarSelectedListener?.invoke()
                        DevicesUtils.tryPlayKeyDown()
                        DevicesUtils.tryVibrate(view)
                    }
                    true
                }
            }
            container.addView(touchOverlay, LayoutParams(LayoutParams.MATCH_PARENT, instance.heightForCandidatesArea))
        }

        // 2. 构建下半部分 1:1 软键盘区域
        val skbContainerLayoutParams = LayoutParams(LayoutParams.MATCH_PARENT, instance.skbHeight).apply {
            addRule(BELOW, candidatesBarView!!.id)
        }

        when (currentMode) {
            PreviewMode.MAIN_ZH, PreviewMode.MAIN_EN -> {
                var layoutMode = if (currentMode == PreviewMode.MAIN_EN) {
                    InputModeSwitcher.MASK_SKB_LAYOUT_QWERTY_ABC
                } else {
                    customSkbLayoutMode ?: (AppPrefs.getInstance().internal.inputDefaultMode.getValue() and InputModeSwitcher.MASK_SKB_LAYOUT)
                }
                if (layoutMode == InputModeSwitcher.MASK_SKB_LAYOUT_VOICE || layoutMode == InputModeSwitcher.MASK_SKB_LAYOUT_TEXTEDIT || layoutMode <= 0) {
                    layoutMode = InputModeSwitcher.MASK_SKB_LAYOUT_T9_PINYIN
                }

                val softKeyboard = KeyboardLoaderUtil.instance.getPreviewSoftKeyboard(layoutMode, theme.name)

                val isLx17 = layoutMode == InputModeSwitcher.MASK_SKB_LAYOUT_LX17
                val isT9 = layoutMode == InputModeSwitcher.MASK_SKB_LAYOUT_T9_PINYIN
                val isStroke = layoutMode == InputModeSwitcher.MASK_SKB_LAYOUT_STROKE
                val isQwertyPinyin = layoutMode == InputModeSwitcher.MASK_SKB_LAYOUT_QWERTY_PINYIN
                val prefixMode = AppPrefs.getInstance().keyboardSetting.lx17PrefixMode.getValue()
                val isStrokeFilterEnabled = AppPrefs.getInstance().keyboardSetting.filterMode.getValue() == com.yuyan.imemodule.prefs.behavior.FilterMode.STROKE

                val showPrefix = (isLx17 && prefixMode != Lx17PrefixMode.None) || isT9 || isStroke || (isQwertyPinyin && isStrokeFilterEnabled)
                val topSymbol = (isLx17 && prefixMode == Lx17PrefixMode.Top) || (isQwertyPinyin && isStrokeFilterEnabled)
                val centerSymbol = isLx17 && prefixMode == Lx17PrefixMode.Center

                val topBarHeight = dp(30)
                // 顶筛 + 数字行：胶囊条压在最上面那条 30dp，数字行紧跟其下
                val numberLineOn = AppPrefs.getInstance().keyboardSetting.abcNumberLine.getValue()
                val topWithNumberRow = topSymbol && isLx17 && numberLineOn
                val capsuleTop = 0

                val tkLp = if (topSymbol && !topWithNumberRow) {
                    LayoutParams(LayoutParams.MATCH_PARENT, instance.skbHeight - topBarHeight).apply {
                        addRule(BELOW, candidatesBarView!!.id)
                    }
                } else {
                    skbContainerLayoutParams
                }

                val tk = TextKeyboard(context).apply {
                    setTheme(theme)
                    selectSingleMode = this@KeyboardPreviewView.selectSingleMode
                    this.skbLayoutMode = layoutMode
                    setSoftKeyboard(softKeyboard)
                    setupTouchInteraction(this, softKeyboard)
                    selectedKey = prevSelectedKey
                }
                textKeyboard = tk

                if (topSymbol) {
                    val mRVLeftPrefix = (LayoutInflater.from(context).inflate(R.layout.sdk_view_rv_prefix, container, false) as SwipeRecyclerView).apply {
                        id = View.generateViewId()
                        isHorizontalScrollBarEnabled = false
                        isVerticalScrollBarEnabled = false
                        overScrollMode = View.OVER_SCROLL_NEVER
                    }
                    prefixRecyclerView = mRVLeftPrefix

                    val prefixLp = LayoutParams(LayoutParams.MATCH_PARENT, topBarHeight).apply {
                        addRule(BELOW, candidatesBarView!!.id)
                        topMargin = capsuleTop
                    }
                    if (!topWithNumberRow) {
                        tkLp.removeRule(BELOW)
                        tkLp.addRule(BELOW, mRVLeftPrefix.id)
                    }

                    val keyXMargin = softKeyboard.keyXMargin
                    mRVLeftPrefix.setPadding(keyXMargin, dp(2), keyXMargin, dp(2))
                    mRVLeftPrefix.clipToPadding = true
                    mRVLeftPrefix.clipChildren = true

                    mRVLeftPrefix.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(context, androidx.recyclerview.widget.LinearLayoutManager.HORIZONTAL, false)
                    // 客制化里按真实键盘的“空闲态”展示：这一排就是侧边栏配的 5 个标点。
                    // 打字后同一格会变成笔画（一丨丿丶乙），两者共用一份颜色，所以这里不必区分。
                    val symbolKeys = sideSymbolLabels(false).take(5).toTypedArray()
                    val prefixAdapter = PrefixAdapter(context, symbolKeys, isPrefixs = true, themeProvider = { currentTheme ?: ThemeManager.activeTheme }, ).apply { layoutModeProvider = { layoutMode } }
                    mRVLeftPrefix.adapter = prefixAdapter

                    setupPrefixTouchInteraction(mRVLeftPrefix)

                    container.addView(mRVLeftPrefix, prefixLp)
                    container.addView(tk, tkLp)
                    if (topWithNumberRow) mRVLeftPrefix.bringToFront()
                } else if (showPrefix) {
                    val mRVLeftPrefix = (LayoutInflater.from(context).inflate(R.layout.sdk_view_rv_prefix, container, false) as SwipeRecyclerView).apply {
                        id = View.generateViewId()
                        isHorizontalScrollBarEnabled = false
                        isVerticalScrollBarEnabled = false
                        overScrollMode = View.OVER_SCROLL_NEVER
                    }
                    prefixRecyclerView = mRVLeftPrefix

                    val softKeySymbolHolder = softKeyboard.getKeyByCode(InputModeSwitcher.USER_KEYCODE_LEFT_SYMBOL)
                    // 侧边符号栏的上下边界统一按「当前这套布局的按键网格」算：
                    // 顶部取最高一行按键的上沿、底部取最低一行按键的下沿，
                    // 不再只看 LEFT_SYMBOL 占位键——那个占位键在 9 键 / 乱序17 / 全键里矩形差别很大，
                    // 拿一套布局的矩形去摆另一套的符号栏，符号就会跑到行与行之间、或者被裁掉半截。
                    val gridKeys = softKeyboard.mKeyRows.flatten().filter { it.mRight > 0 && it.mBottom > 0 }
                    val gridTop = gridKeys.minOfOrNull { it.mTop } ?: 0
                    // 底部基准优先取 LEFT_SYMBOL 占位键的下沿：它只覆盖上三行，底行「符号」键另占一格；
                    // 若按整网最低行（含底行）下沿算，5 格符号会被压到底行区域，第 5 个被底行按键挡住。
                    val gridBottom = softKeySymbolHolder?.mBottom?.takeIf { it > 0 }
                        ?: gridKeys.maxOfOrNull { it.mBottom } ?: instance.skbHeight
                    val topRowRight = gridKeys.filter { it.mTop == gridTop }.minOfOrNull { it.mRight } ?: 0
                    val colTopMargin = gridTop + softKeyboard.keyYMargin
                    val colBottomMargin = (instance.skbHeight - gridBottom + softKeyboard.keyYMargin).coerceAtLeast(0)
                    val prefixLp = if (centerSymbol) {
                        val colWidth = (instance.skbWidth / 7.0f).toInt()
                        val leftX = (instance.skbWidth * (3.0f / 7.0f)).toInt()
                        LayoutParams(colWidth, instance.skbHeight - colTopMargin - colBottomMargin).apply {
                            addRule(BELOW, candidatesBarView!!.id)
                            leftMargin = leftX
                            topMargin = colTopMargin
                        }
                    } else {
                        val colWidth = (topRowRight.takeIf { it > 0 }
                            ?: softKeySymbolHolder?.mRight
                            ?: (instance.skbWidth * 0.18).toInt())
                        LayoutParams(colWidth, instance.skbHeight - colTopMargin - colBottomMargin).apply {
                            addRule(BELOW, candidatesBarView!!.id)
                            leftMargin = 0
                            topMargin = colTopMargin
                        }
                    }

                    val prefixLayoutManager = androidx.recyclerview.widget.LinearLayoutManager(context, androidx.recyclerview.widget.LinearLayoutManager.VERTICAL, false)
                    mRVLeftPrefix.layoutManager = prefixLayoutManager

                    // 竖排符号栏一屏固定 5 格（和真实键盘一致）；配了 6~8 个符号时只画前 5 个，
                    // 否则多出来的会挤进后续格子、被栏底裁掉，看起来就像「符号位置全乱了」
                    val symbolKeys = sideSymbolLabels(false).take(5).toTypedArray()
                    val prefixAdapter = PrefixAdapter(context, symbolKeys, isPrefixs = false, themeProvider = { currentTheme ?: ThemeManager.activeTheme }, ).apply { layoutModeProvider = { layoutMode } }
                    mRVLeftPrefix.adapter = prefixAdapter

                    setupPrefixTouchInteraction(mRVLeftPrefix)

                    container.addView(tk, tkLp)
                    container.addView(mRVLeftPrefix, prefixLp)
                    mRVLeftPrefix.bringToFront()
                } else {
                    container.addView(tk, tkLp)
                }
            }

            PreviewMode.MAIN_EN -> {
                val tk = TextKeyboard(context).apply {
                    setTheme(theme)
                    selectSingleMode = this@KeyboardPreviewView.selectSingleMode
                    val softKeyboard = KeyboardLoaderUtil.instance.getPreviewSoftKeyboard(InputModeSwitcher.MASK_SKB_LAYOUT_QWERTY_ABC, theme.name)
                    setSoftKeyboard(softKeyboard)
                    setupTouchInteraction(this, softKeyboard)
                    selectedKey = prevSelectedKey
                }
                textKeyboard = tk
                container.addView(tk, skbContainerLayoutParams)
            }

            PreviewMode.SYMBOL -> {
                val symbolContainerView = SymbolContainer(context, InputView(context, ImeService())).apply {
                    setSymbolsView()
                }
                container.addView(symbolContainerView, skbContainerLayoutParams)
            }

            PreviewMode.NUMBER -> {
                val softKeyboard = KeyboardLoaderUtil.instance.getPreviewSoftKeyboard(InputModeSwitcher.MASK_SKB_LAYOUT_NUMBER, theme.name)
                val tk = TextKeyboard(context).apply {
                    setTheme(theme)
                    selectSingleMode = this@KeyboardPreviewView.selectSingleMode
                    setSoftKeyboard(softKeyboard)
                    setupTouchInteraction(this, softKeyboard)
                    selectedKey = prevSelectedKey
                }
                textKeyboard = tk
                container.addView(tk, skbContainerLayoutParams)

                // 数字键盘左侧那一列符号（侧边栏里配的 % / - + ...）也要画出来，
                // 否则预览里只剩一条空白底色，看着像「右边什么也没显示」
                val softKeySymbolHolder = softKeyboard.getKeyByCode(InputModeSwitcher.USER_KEYCODE_LEFT_SYMBOL)
                if (softKeySymbolHolder != null) {
                    val mRVLeftPrefix = (LayoutInflater.from(context).inflate(R.layout.sdk_view_rv_prefix, container, false) as SwipeRecyclerView).apply {
                        id = View.generateViewId()
                        isHorizontalScrollBarEnabled = false
                        isVerticalScrollBarEnabled = false
                        overScrollMode = View.OVER_SCROLL_NEVER
                    }
                    prefixRecyclerView = mRVLeftPrefix

                    val colWidth = softKeySymbolHolder.mRight
                    val bottomMargin = instance.skbHeight - softKeySymbolHolder.mBottom + softKeyboard.keyYMargin
                    val prefixLp = LayoutParams(colWidth, instance.skbHeight - softKeySymbolHolder.mTop - softKeyboard.keyYMargin - bottomMargin).apply {
                        addRule(BELOW, candidatesBarView!!.id)
                        leftMargin = 0
                        topMargin = softKeySymbolHolder.mTop + softKeyboard.keyYMargin
                    }
                    mRVLeftPrefix.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(context, androidx.recyclerview.widget.LinearLayoutManager.VERTICAL, false)
                    mRVLeftPrefix.adapter = PrefixAdapter(
                        context,
                        sideSymbolLabels(true),
                        isPrefixs = false,
                        themeProvider = { currentTheme ?: ThemeManager.activeTheme },
                    ).apply { layoutModeProvider = { InputModeSwitcher.MASK_SKB_LAYOUT_NUMBER } }
                    setupPrefixTouchInteraction(mRVLeftPrefix)
                    container.addView(mRVLeftPrefix, prefixLp)
                    mRVLeftPrefix.bringToFront()
                }
            }
        }

        updateComposingViewDisplay()
        container.requestLayout()
    }

    fun setSelectedKey(key: SoftKey?) {
        candidatesBarView?.selectedArea = CandidatesBar.SelectionArea.None
        candidatesBarView?.invalidate()
        textKeyboard?.selectSingleMode = selectSingleMode
        textKeyboard?.selectedKey = key
        textKeyboard?.invalidate()
        invalidate()
    }

    override fun dispatchDraw(canvas: android.graphics.Canvas) {
        super.dispatchDraw(canvas)
        val key = textKeyboard?.selectedKey
        if (key != null && (key.isSideSymbolItem || isSideSymbolKey(key))) {
            val rv = prefixRecyclerView
            if (rv != null && rv.visibility == View.VISIBLE && rv.childCount > 0) {
                drawPrefixMarqueeBox(canvas, rv)
            }
        }
    }

    /** 客制化选框模式下，点顶部 5 个胶囊中的任意一格就选中那一格 */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (!isInteractiveMode && ev.actionMasked == MotionEvent.ACTION_UP) {
            if (selectSideSymbolFromKeyboard(this, ev.x, ev.y)) {
                return true
            }
            // 竖排侧栏 RecyclerView 覆盖了底行符号键，DOWN 被 rv 截留，UP 到不了键盘监听；
            // 这里直接按键盘视图坐标命中并选中，避免被侧栏盖住的按键点不动、改不了色。
            val tk = textKeyboard
            if (tk != null) {
                handleTapKey((ev.x - tk.left).toInt(), (ev.y - tk.top).toInt())
                return true
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun isSideSymbolKey(key: SoftKey): Boolean {
        val label = key.label
        val isSideLabel = label in SingleKeyColorManager.SIDE_SYMBOL_ORDER
        // 底栏「，」/「.」键是独立按键，标签与胶囊相同但不算侧边符号区
        val isBottomPunctuationKey = key.code == InputModeSwitcher.USER_KEYCODE_LEFT_COMMA ||
                key.code == InputModeSwitcher.USER_KEYCODE_LEFT_PERIOD ||
                key.code == android.view.KeyEvent.KEYCODE_PERIOD
        return (key.heightF > 0.5f || isSideLabel || key.code == InputModeSwitcher.USER_KEYCODE_LEFT_SYMBOL) &&
                !isBottomPunctuationKey &&
                key.code != android.view.KeyEvent.KEYCODE_DEL &&
                key.code != android.view.KeyEvent.KEYCODE_SPACE &&
                key.code != android.view.KeyEvent.KEYCODE_ENTER &&
                key.code != android.view.KeyEvent.KEYCODE_SHIFT_LEFT &&
                key.code != android.view.KeyEvent.KEYCODE_SHIFT_RIGHT &&
                key.code != android.view.KeyEvent.KEYCODE_AT
    }

    private fun drawPrefixMarqueeBox(canvas: android.graphics.Canvas, rv: androidx.recyclerview.widget.RecyclerView) {
        val strokeHalfWidth = dp(1.5f)
        // 主题编辑模式下 5 个胶囊共用一个颜色，一律圈整栏；只有按键客制化（单键模式）才圈具体那一格
        val selectedSide = textKeyboard?.selectedKey?.takeIf { selectSingleMode && it.isSideSymbolItem }
        val slot = selectedSide?.sideSymbolSlot ?: -1
        val child = if (slot >= 0) {
            findPrefixChildBySlot(rv, slot)
        } else {
            selectedSide?.label?.takeIf { it.isNotEmpty() }?.let { findPrefixChild(rv, it) }
        }
        val rect = if (child != null) {
            android.graphics.Rect(0, 0, child.width, child.height).also {
                offsetDescendantRectToMyCoords(child, it)
            }
        } else {
            android.graphics.Rect(0, 0, rv.width, rv.height).also {
                try {
                    offsetDescendantRectToMyCoords(rv, it)
                } catch (_: Throwable) {
                    it.set(rv.left, rv.top, rv.right, rv.bottom)
                }
            }
        }

        val r = dp(8f)
        val rectF = android.graphics.RectF(
            rect.left.toFloat() + strokeHalfWidth,
            rect.top.toFloat() + strokeHalfWidth,
            rect.right.toFloat() - strokeHalfWidth,
            rect.bottom.toFloat() - strokeHalfWidth
        )

        val marqueePath = android.graphics.Path().apply {
            addRoundRect(rectF, r, r, android.graphics.Path.Direction.CW)
        }

        val dashWidth = dp(5f)
        val dashGap = dp(5f)

        val blackPaint = android.graphics.Paint().apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = dp(2.5f)
            color = android.graphics.Color.BLACK
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(dashWidth, dashGap), 0f)
            isAntiAlias = true
        }

        val whitePaint = android.graphics.Paint().apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = dp(2.5f)
            color = android.graphics.Color.WHITE
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(dashWidth, dashGap), dashWidth)
            isAntiAlias = true
        }

        canvas.drawPath(marqueePath, blackPaint)
        canvas.drawPath(marqueePath, whitePaint)
    }

    /** 找到第 slot 格胶囊 View（同一个符号可能出现在多个格子里，必须按格子找） */
    private fun findPrefixChildBySlot(rv: androidx.recyclerview.widget.RecyclerView, slot: Int): View? {
        for (i in 0 until rv.childCount) {
            val child = rv.getChildAt(i) ?: continue
            if (rv.getChildAdapterPosition(child) == slot) return child
        }
        return null
    }

    /** 找到显示某个符号的那个胶囊 View */
    private fun findPrefixChild(rv: androidx.recyclerview.widget.RecyclerView, label: String): View? {
        val adapter = prefixAdapterOf(rv) ?: return null
        for (i in 0 until rv.childCount) {
            val child = rv.getChildAt(i) ?: continue
            val position = rv.getChildAdapterPosition(child)
            if (position != androidx.recyclerview.widget.RecyclerView.NO_POSITION &&
                adapter.labelAt(position) == label
            ) {
                return child
            }
        }
        return null
    }

    fun selectToolbarArea() {
        candidatesBarView?.selectedArea = CandidatesBar.SelectionArea.Toolbar
        textKeyboard?.selectedKey = null
        textKeyboard?.invalidate()
        invalidate()
    }

    private fun handleKeyTyping(key: SoftKey) {
        if (key.code == android.view.KeyEvent.KEYCODE_DEL) {
            if (composingPinyin.isNotEmpty()) {
                composingPinyin = composingPinyin.substring(0, composingPinyin.length - 1)
            }
        } else if (key.label.length <= 3 && key.code > 0) {
            val labelText = key.label.lowercase()
            if (labelText.all { it.isLetter() }) {
                composingPinyin += labelText
            }
        }
        updateComposingViewDisplay()
    }

    private fun clearComposing() {
        composingPinyin = ""
        updateComposingViewDisplay()
    }

    private fun updateComposingViewDisplay() {
        val bar = candidatesBarView ?: return
        if (composingPinyin.isEmpty()) {
            DictDecoder.reset()
            bar.showCandidates()
        } else {
            DictDecoder.activeCandidateBar = 0
            bar.showCandidates()
        }
    }

    private fun isInputKeyForSlideUpSymbol(key: SoftKey): Boolean {
        if (key.code == android.view.KeyEvent.KEYCODE_DEL ||
            key.code == android.view.KeyEvent.KEYCODE_SPACE ||
            key.code == android.view.KeyEvent.KEYCODE_ENTER ||
            key.code == android.view.KeyEvent.KEYCODE_SHIFT_LEFT ||
            key.code == android.view.KeyEvent.KEYCODE_SHIFT_RIGHT ||
            key.code == android.view.KeyEvent.KEYCODE_CLEAR ||
            key.code == InputModeSwitcher.USER_KEYCODE_SYMBOL ||
            key.code == InputModeSwitcher.USER_KEYCODE_NUMBER ||
            key.code == InputModeSwitcher.USER_KEYCODE_LEFT_SYMBOL ||
            key.code == InputModeSwitcher.USER_KEYCODE_LX17_SPLIT_NUM_SYM ||
            key.code == InputModeSwitcher.USER_KEYCODE_CURSOR_DIRECTION ||
            key.code == InputModeSwitcher.USER_KEYCODE_RETURN
        ) {
            return false
        }
        val label = key.label.trim()
        val keyLabel = key.keyLabel.trim()
        if (label == "符号" || keyLabel == "Sym" ||
            label.contains("123") ||
            label == "空格" || label == "En" || label == "cn" || key.labelSmall == "En" || key.labelSmall == "cn" ||
            label == "回车" || label == "发送" || label == "Enter" || keyLabel == "Send" || label == "Go" || label == "Search" || label == "Done" ||
            label == "重输" || label == "返回" || label == "Clear" || label == "Back" ||
            label == "⌫" || label == "删除" ||
            label.lowercase().contains("shift") || label.lowercase().contains("caps") || label == "⇧" || label == "⇪"
        ) {
            return false
        }
        return true
    }

    /**
     * 单选模式下点选普通按键：按相对键盘视图的坐标 mapToKey，命中后选中并回调。
     * 抽出复用：键盘自己的 OnTouchListener 命中，以及容器层 dispatchTouchEvent 截胡（竖排
     * 侧栏 RecyclerView 覆盖了底行符号键、DOWN 被 rv 截留，UP 到不了键盘监听）都走这里。
     */
    private fun handleTapKey(relX: Int, relY: Int) {
        val keyboardView = textKeyboard ?: return
        val softKeyboard = keyboardView.getSoftKeyboard()
        val clickedKey = softKeyboard.mapToKey(relX, relY)
        val selectableColorOnlyKey = clickedKey?.isColorOnlyFunctionKey == true
        if (clickedKey != null && (!selectSingleMode || selectableColorOnlyKey || isInputKeyForSlideUpSymbol(clickedKey))) {
            keyboardView.selectedKey = clickedKey
            keyboardView.invalidate()
            candidatesBarView?.selectedArea = CandidatesBar.SelectionArea.None
            candidatesBarView?.invalidate()
            onKeySelectedListener?.invoke(clickedKey)
            DevicesUtils.tryPlayKeyDown()
            DevicesUtils.tryVibrate(keyboardView)
        }
    }

    private fun setupTouchInteraction(keyboardView: TextKeyboard, softKeyboard: SoftKeyboard) {
        keyboardView.setOnTouchListener { view, event ->
            val x = event.x.toInt()
            val y = event.y.toInt()

            if (!isInteractiveMode) {
                if (event.action == MotionEvent.ACTION_UP) {
                    // 顶部 5 个胶囊（顶筛符号/笔画行）在预览里是盖在键盘上的一层 RecyclerView，
                    // 但触摸实际被键盘接收，键盘自己的 mapToKey 会把这一行算成数字行，
                    // 所以先判断点是不是落在胶囊行上，是就直接选中那一格。
                    if (selectSideSymbolFromKeyboard(view, event.x, event.y)) {
                        return@setOnTouchListener true
                    }
                    handleTapKey(x, y)
                }
                return@setOnTouchListener true
            }

            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    downSoftKey = softKeyboard.mapToKey(x, y)
                    DevicesUtils.tryPlayKeyDown()
                    DevicesUtils.tryVibrate(keyboardView)

                    downSoftKey?.let { key ->
                        longPressRunnable = Runnable {
                            showPopupPreview(key, theme = currentTheme ?: ThemeManager.activeTheme)
                        }
                        handler.postDelayed(longPressRunnable!!, 300)
                    }
                }

                MotionEvent.ACTION_MOVE -> {
                    val dy = event.y - downY
                    val dx = event.x - downX
                    if (abs(dy) > dp(15) || abs(dx) > dp(15)) {
                        longPressRunnable?.let { handler.removeCallbacks(it) }
                    }
                }

                MotionEvent.ACTION_UP -> {
                    longPressRunnable?.let { handler.removeCallbacks(it) }
                    hidePopupPreview()
                    view.performClick()

                    val dy = event.y - downY
                    val key = downSoftKey

                    if (key != null) {
                        handleKeyTyping(key)

                        if (key.code == InputModeSwitcher.USER_KEYCODE_SYMBOL || key.label == "符号") {
                            currentMode = PreviewMode.SYMBOL
                            post { refreshPreviewLayout() }
                        } else if (key.code == InputModeSwitcher.USER_KEYCODE_NUMBER || key.label == "123") {
                            currentMode = if (currentMode == PreviewMode.NUMBER) PreviewMode.MAIN_ZH else PreviewMode.NUMBER
                            post { refreshPreviewLayout() }
                        } else if (key.label == "返回" || key.label == "ABC") {
                            currentMode = PreviewMode.MAIN_ZH
                            post { refreshPreviewLayout() }
                        } else if (key.code == android.view.KeyEvent.KEYCODE_SPACE && dy < -dp(15)) {
                            currentMode = if (currentMode == PreviewMode.MAIN_EN) PreviewMode.MAIN_ZH else PreviewMode.MAIN_EN
                            post { refreshPreviewLayout() }
                        }
                    }
                }

                MotionEvent.ACTION_CANCEL -> {
                    longPressRunnable?.let { handler.removeCallbacks(it) }
                    hidePopupPreview()
                }
            }
            true
        }
    }

    /**
     * 预览页的符号/笔画栏接管点击：
     * 位置 → 具体符号 → 只选中那一个胶囊（客制化里它就只开放颜色）。
     * 不能用 itemView 的点击监听：真实键盘那套是 SwipeRecyclerView 在
     * onCreateViewHolder 里挂 itemView 点击，这里一去碰就会把它顶掉，导致符号点不出来。
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun setupPrefixTouchInteraction(rv: View) {
        val recycler = rv as? androidx.recyclerview.widget.RecyclerView ?: return
        val adapter = prefixAdapterOf(recycler) ?: return
        // 每一格自己的点击（兜底）；主路径在 dispatchTouchEvent 里按坐标命中，
        // 因为真实键盘那套 SwipeRecyclerView 的点击不属于这里，不能去顶。
        adapter.onPreviewItemClick = { position, label ->
            if (!isInteractiveMode) selectSideSymbol(position, label)
        }
    }

    /**
     * SwipeRecyclerView 会把我们的 adapter 包一层 AdapterWrapper（包内可见），取回真正的 PrefixAdapter。
     * 必须走 [SwipeRecyclerView.getOriginAdapter] 这个公开方法：以前用反射按方法名找，
     * release 包 R8 会把方法名改成 a/b，反射取不到就返回 null，顶部胶囊就点不动了。
     */
    private fun prefixAdapterOf(rv: androidx.recyclerview.widget.RecyclerView?): PrefixAdapter? {
        val adapter = rv?.adapter ?: return null
        if (adapter is PrefixAdapter) return adapter
        val origin = (rv as? SwipeRecyclerView)?.originAdapter ?: return null
        return origin as? PrefixAdapter
    }

    /**
     * 键盘里的触摸点 → 换算成顶部胶囊那一行的坐标 → 取最近的一格 → 选中它。
     * 键盘和胶囊行是同一个容器里的兄弟节点，用 getLocationInWindow 对齐最可靠，
     * 不依赖键盘自己的 mapToKey（它会把胶囊行当成数字行）。
     */
    private fun selectSideSymbolFromKeyboard(
        keyboardView: View,
        touchX: Float,
        touchY: Float,
    ): Boolean {
        val rv = prefixRecyclerView ?: return false
        if (!rv.isShown || rv.width == 0 || rv.height == 0) return false
        val kbLoc = IntArray(2)
        val rvLoc = IntArray(2)
        keyboardView.getLocationInWindow(kbLoc)
        rv.getLocationInWindow(rvLoc)
        val x = touchX + kbLoc[0] - rvLoc[0]
        val y = touchY + kbLoc[1] - rvLoc[1]
        if (x < 0 || x > rv.width || y < 0 || y > rv.height) return false
        val adapter = prefixAdapterOf(rv) ?: return false
        // 必须真正落在某一格的矩形内才算命中侧栏符号；竖排侧栏下方/两侧的空白区域
        // （底行「符号」键就在侧栏覆盖区下方）要穿透回键盘自己的 mapToKey，
        // 不能按就近距离把空白处误判成选中了某一格符号。
        var hitPosition = -1
        for (i in 0 until rv.childCount) {
            val child = rv.getChildAt(i) ?: continue
            if (child.width <= 0 || child.height <= 0) continue
            if (x >= child.left && x <= child.right && y >= child.top && y <= child.bottom) {
                hitPosition = rv.getChildAdapterPosition(child)
                break
            }
        }
        if (hitPosition < 0) return false
        val label = adapter.labelAt(hitPosition) ?: return false
        return selectSideSymbol(hitPosition, label)
    }

    /** 选中某一格胶囊；只有顶筛那 5 格能单独上色，底筛/竖排返回 false 交给原来的整栏逻辑 */
    private fun selectSideSymbol(slot: Int, label: String): Boolean {
        if (isInteractiveMode) return false
        if (slot < 0 || slot >= SingleKeyColorManager.SIDE_SYMBOL_SLOTS) return false
        candidatesBarView?.selectedArea = CandidatesBar.SelectionArea.None
        candidatesBarView?.invalidate()
        textKeyboard?.selectSingleMode = selectSingleMode
        val sideSymbolKey = SoftKey(
            code = InputModeSwitcher.USER_KEYCODE_LEFT_SYMBOL,
            label = label
        ).apply {
            isSideSymbolItem = true
            sideSymbolSlot = slot
            customIdOverride = com.yuyan.imemodule.manager.SingleKeyColorManager
                .sideSymbolCustomIdBySlot(slot)
        }
        textKeyboard?.selectedKey = sideSymbolKey
        textKeyboard?.invalidate()
        onKeySelectedListener?.invoke(sideSymbolKey)
        DevicesUtils.tryPlayKeyDown()
        prefixRecyclerView?.let { DevicesUtils.tryVibrate(it) }
        invalidate()
        return true
    }

    private fun showPopupPreview(key: SoftKey, theme: Theme) {
        val container = previewContainer ?: return
        hidePopupPreview()

        val popupWidth = dp(50)
        val popupHeight = dp(52)

        popupWindowView = FrameLayout(context).apply {
            val bg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(8f)
                setColor(theme.popupBackgroundColor)
                setStroke(dp(1), theme.keyPressHighlightColor)
            }
            background = bg

            val tv = TextView(context).apply {
                text = key.label
                textSize = 18f
                setTextColor(theme.keyTextColor)
                gravity = Gravity.CENTER
            }
            addView(tv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }

        val lp = LayoutParams(popupWidth, popupHeight).apply {
            leftMargin = (key.mLeft + (key.width() - popupWidth) / 2).coerceAtLeast(0)
            topMargin = (key.mTop - popupHeight - dp(6) + instance.heightForCandidatesArea).coerceAtLeast(0)
        }

        container.addView(popupWindowView, lp)
    }

    private fun hidePopupPreview() {
        popupWindowView?.let {
            previewContainer?.removeView(it)
            popupWindowView = null
        }
    }

    private val prefChangeListener = com.yuyan.imemodule.view.preference.ManagedPreference.OnChangeListener<Any> { _, _ ->
        post {
            reloadKeyboardLayout()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ThemeManager.prefs.managedPreferences.forEach { entry ->
            entry.value.registerOnChangeListener(prefChangeListener)
        }
        AppPrefs.getInstance().keyboardSetting.abcNumberLine.registerOnChangeListener(prefChangeListener)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        ThemeManager.prefs.managedPreferences.forEach { entry ->
            entry.value.unregisterOnChangeListener(prefChangeListener)
        }
        AppPrefs.getInstance().keyboardSetting.abcNumberLine.unregisterOnChangeListener(prefChangeListener)
    }
}
