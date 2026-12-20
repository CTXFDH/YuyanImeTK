package com.yuyan.imemodule.keyboard.container

import com.yuyan.imemodule.prefs.AppPrefs
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.setMargins
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.yuyan.imemodule.R
import com.yuyan.imemodule.adapter.SymbolPagerAdapter
import com.yuyan.imemodule.data.emojicon.EmojiconData
import com.yuyan.imemodule.data.theme.ThemeManager
import com.yuyan.imemodule.data.theme.ThemeManager.activeTheme
import com.yuyan.imemodule.database.DataBaseKT
import com.yuyan.imemodule.database.entry.UsedSymbol
import com.yuyan.imemodule.entity.keyboard.SoftKey
import com.yuyan.imemodule.keyboard.InputView
import com.yuyan.imemodule.keyboard.KeyboardManager
import com.yuyan.imemodule.manager.InputModeSwitcher
import com.yuyan.imemodule.prefs.behavior.SymbolMode
import com.yuyan.imemodule.singleton.EnvironmentSingleton
import com.yuyan.imemodule.utils.DevicesUtils
import splitties.dimensions.dp
import kotlin.math.max

/**
 * 表情与符号键盘容器 (顶部仅保留 Emoji 与 颜文字 两大选项卡，去除微信分类)
 */
@Suppress("DEPRECATION", "SetTextI18n", "RedundantSuppression", "UnusedImport", "MemberVisibilityCanBePrivate", "UnnecessaryVariable")
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class SymbolContainer(context: Context, inputView: InputView) : BaseContainer(context, inputView) {
    private var mShowType: SymbolMode = SymbolMode.Symbol
    private var mExprSubTab: Int = 0 // 0: Emoji, 1: 颜文字
    private var mVPSymbolsView: ViewPager2
    private var mRVLeftSideTabs: RecyclerView
    private var mRVBottomCategoryBar: CategoryBarLayout
    private var mRVSymbolCategoryBar: CategoryBarLayout
    private var symbolHeader: LinearLayout
    private var mSideTabAdapter: SideTabAdapter? = null
    private var mBottomTabAdapter: BottomTabAdapter? = null
    private var mSymbolTabAdapter: BottomTabAdapter? = null

    // 符号页面左侧分类栏容器
    private var leftSideContainer: LinearLayout
    private var topExprHeader: ExprHeaderLayout
    private var tabEmoji: TextView
    private var tabKaomoji: TextView
    private lateinit var ivExprLock: ImageView
    private lateinit var ivExprSend: ImageView
    private lateinit var ivExprDelete: ImageView
    private lateinit var ivSymbolReturn: ImageView
    private lateinit var ivSymbolLock: ImageView
    private lateinit var ivSymbolDelete: ImageView
    private lateinit var bottomRightSymbolContainer: LinearLayout

    var isLockSymbol: Boolean
        get() = AppPrefs.getInstance().internal.lockSymbolEnable.getValue()
        set(value) { AppPrefs.getInstance().internal.lockSymbolEnable.setValue(value) }

    var isLockExpression: Boolean
        get() = AppPrefs.getInstance().internal.lockExpressionEnable.getValue()
        set(value) { AppPrefs.getInstance().internal.lockExpressionEnable.setValue(value) }
    private var mHandler: Handler? = null

    // 符号顶部横排分类（最近使用与中文、英文等分类并排显示）
    private val symbolCategoryNames = listOf(
        "最近", "中文", "英文", "数学", "括号", "序号", "箭头", "图形", "希俄", "拼音", "注音", "平假", "片假", "俄文", "单位"
    )

    // Emoji 底部分类列表 (完全对齐 CyIME 10 个分类结构)
    private val emojiCategories = listOf(
        "最近", "笑脸", "手势", "动物", "食物", "出行", "活动", "物品", "符号", "旗帜"
    )

    // 颜文字 底部分类列表 (完全对齐 CyIME 分类结构)
    private val kaomojiCategories = listOf(
        "最近", "经典", "微笑", "爱你", "拥抱", "展示肌肉", "动物", "惊讶", "跳舞", "摊手耸肩", "掀桌子", "反对", "哭泣", "紧张", "方向", "打招呼", "感谢", "加油", "害羞", "生气", "为难", "困了", "玩耍"
    )

    companion object {
        private const val MSG_REPEAT = 3
        private const val REPEAT_INTERVAL = 50L
        private const val REPEAT_START_DELAY = 400L
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (mHandler == null) {
            mHandler = object : Handler(Looper.getMainLooper()) {
                override fun handleMessage(msg: Message) {
                    if (repeatKey()) {
                        val repeat = Message.obtain(this, MSG_REPEAT)
                        sendMessageDelayed(repeat, REPEAT_INTERVAL)
                    }
                }
            }
        }
    }

    private fun repeatKey(): Boolean {
        DevicesUtils.tryPlayKeyDown(KeyEvent.KEYCODE_DEL)
        DevicesUtils.tryVibrate(this)
        inputView?.responseKeyEvent(SoftKey(KeyEvent.KEYCODE_DEL))
        return true
    }

    init {
        val rootRelativeLayout = RelativeLayout(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }

        val rootLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = RelativeLayout.LayoutParams(RelativeLayout.LayoutParams.MATCH_PARENT, RelativeLayout.LayoutParams.MATCH_PARENT)
        }

        // 1. 表情页面顶部标题栏：Emoji | 颜文字 + 右侧小锁图标
        //    选中态不再铺白底，改由标题栏自己画「贯通底线 + 选中标签上拱的小包」（与剪切板标签同一套线条）
        topExprHeader = ExprHeaderLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(dp(12), dp(0), dp(12), dp(2))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(30))
        }

        tabEmoji = TextView(context).apply {
            text = "Emoji"
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(2), dp(12), dp(4))
            setOnClickListener { setEmojisView(SymbolMode.Emojicon, 0) }
        }

        tabKaomoji = TextView(context).apply {
            text = "颜文字"
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(2), dp(12), dp(4))
            setOnClickListener { setEmojisView(SymbolMode.Emoticon, 1) }
        }

        val tabsContainer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        tabsContainer.addView(tabEmoji)
        tabsContainer.addView(tabKaomoji)

        ivExprSend = ImageView(context).apply {
            setImageResource(R.drawable.ic_emoji_send)
            drawable?.setTint(activeTheme.keyTextColor)
            scaleType = ImageView.ScaleType.FIT_CENTER
            val sz = dp(24)
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                setMargins(0, 0, dp(8), 0)
            }
            visibility = if (isLockExpression) View.VISIBLE else View.GONE
            setOnClickListener {
                DevicesUtils.tryPlayKeyDown()
                DevicesUtils.tryVibrate(this)
                inputView?.responseKeyEvent(SoftKey(KeyEvent.KEYCODE_ENTER))
            }
        }

        ivExprLock = ImageView(context).apply {
            setImageResource(if (isLockExpression) R.drawable.icon_symbol_lock_pretty else R.drawable.icon_symbol_unlock_pretty)
            drawable?.setTint(activeTheme.keyTextColor)
            scaleType = ImageView.ScaleType.FIT_CENTER
            val sz = dp(24)
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                setMargins(0, 0, if (isLockExpression) dp(8) else dp(4), 0)
            }
            setOnClickListener {
                DevicesUtils.tryPlayKeyDown()
                DevicesUtils.tryVibrate(this)
                isLockExpression = !isLockExpression
                setImageResource(if (isLockExpression) R.drawable.icon_symbol_lock_pretty else R.drawable.icon_symbol_unlock_pretty)
                drawable?.setTint(activeTheme.keyTextColor)
                ivExprSend.visibility = if (isLockExpression) View.VISIBLE else View.GONE
                ivExprDelete.visibility = if (isLockExpression) View.VISIBLE else View.GONE
                (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, 0, if (isLockExpression) dp(8) else dp(4), 0)
                requestLayout()
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        ivExprDelete = ImageView(context).apply {
            setImageResource(R.drawable.icon_symbol_delete_line)
            drawable?.setTint(activeTheme.keyTextColor)
            scaleType = ImageView.ScaleType.FIT_CENTER
            val sz = dp(24)
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                setMargins(0, 0, dp(4), 0)
            }
            visibility = if (isLockExpression) View.VISIBLE else View.GONE
            setOnTouchListener { v, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        DevicesUtils.tryPlayKeyDown(KeyEvent.KEYCODE_DEL)
                        DevicesUtils.tryVibrate(v)
                        inputView?.responseKeyEvent(SoftKey(KeyEvent.KEYCODE_DEL))
                        mHandler?.removeMessages(MSG_REPEAT)
                        val repeat = Message.obtain(mHandler, MSG_REPEAT)
                        mHandler?.sendMessageDelayed(repeat, REPEAT_START_DELAY)
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        mHandler?.removeMessages(MSG_REPEAT)
                        v.performClick()
                        true
                    }
                    else -> false
                }
            }
        }

        topExprHeader.addView(tabsContainer)
        topExprHeader.addView(ivExprLock)
        topExprHeader.addView(ivExprSend)
        topExprHeader.addView(ivExprDelete)

        // 2. 中间主要内容区域：左侧分类列表容器 + 右侧符号 ViewPager2
        val topContentLayout = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }

        leftSideContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(dp(56), LayoutParams.MATCH_PARENT)
        }

        mRVLeftSideTabs = RecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context, RecyclerView.VERTICAL, false)
            layoutParams = LinearLayout.LayoutParams(dp(56), 0, 1f)
            overScrollMode = OVER_SCROLL_NEVER
        }

        // 符号模式左下角返回主键盘图标（位于分类列表正下方）
        ivSymbolReturn = ImageView(context).apply {
            setImageResource(R.drawable.ic_arrow_back_24)
            drawable?.setTint(activeTheme.keyTextColor)
            scaleType = ImageView.ScaleType.FIT_CENTER
            val sz = dp(24)
            val lp = LinearLayout.LayoutParams(sz, sz).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                setMargins(0, dp(4), 0, dp(8))
            }
            layoutParams = lp
            setOnClickListener {
                DevicesUtils.tryPlayKeyDown()
                DevicesUtils.tryVibrate(this)
                KeyboardManager.instance.switchKeyboard()
            }
        }

        leftSideContainer.addView(mRVLeftSideTabs)
        leftSideContainer.addView(ivSymbolReturn)

        mVPSymbolsView = ViewPager2(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
        }

        mVPSymbolsView.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                // 符号分类在顶部横排，表情分类在底部横排
                if (mShowType == SymbolMode.Symbol) {
                    mSymbolTabAdapter?.setSelected(position)
                    mRVSymbolCategoryBar.smoothScrollToPosition(position)
                } else {
                    mBottomTabAdapter?.setSelected(position)
                    mRVBottomCategoryBar.smoothScrollToPosition(position)
                }
            }
        })

        topContentLayout.addView(leftSideContainer)
        topContentLayout.addView(mVPSymbolsView)

        // 3. 表情模式的底部横向分类栏（底线在栏顶、选中处下凹由 CategoryBarLayout 自己画）
        mRVBottomCategoryBar = CategoryBarLayout(context, true).apply {
            layoutManager = LinearLayoutManager(context, RecyclerView.HORIZONTAL, false)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(40))
            visibility = View.GONE
            overScrollMode = OVER_SCROLL_NEVER
        }

        // 3.1 符号模式的顶部横向分类栏（底线在栏底、选中处上拱）
        mRVSymbolCategoryBar = CategoryBarLayout(context, false).apply {
            layoutManager = LinearLayoutManager(context, RecyclerView.HORIZONTAL, false)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            overScrollMode = OVER_SCROLL_NEVER
        }

        // 4. 符号模式右上角容器（锁定图标和连续输入时的删除图标），并入顶部横排最右侧
        bottomRightSymbolContainer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(12), 0)
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT)
            layoutParams = lp
        }

        ivSymbolLock = ImageView(context).apply {
            setImageResource(if (isLockSymbol) R.drawable.icon_symbol_lock_pretty else R.drawable.icon_symbol_unlock_pretty)
            drawable?.setTint(activeTheme.keyTextColor)
            scaleType = ImageView.ScaleType.FIT_CENTER
            val sz = dp(28)
            val lp = LinearLayout.LayoutParams(sz, sz).apply {
                setMargins(0, 0, if (isLockSymbol) dp(10) else dp(0), 0)
            }
            layoutParams = lp
            setOnClickListener {
                DevicesUtils.tryPlayKeyDown()
                DevicesUtils.tryVibrate(this)
                isLockSymbol = !isLockSymbol
                setImageResource(if (isLockSymbol) R.drawable.icon_symbol_lock_pretty else R.drawable.icon_symbol_unlock_pretty)
                drawable?.setTint(activeTheme.keyTextColor)
                ivSymbolDelete.visibility = if (isLockSymbol) View.VISIBLE else View.GONE
                (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, 0, if (isLockSymbol) dp(10) else dp(0), 0)
                requestLayout()
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        ivSymbolDelete = ImageView(context).apply {
            setImageResource(R.drawable.icon_symbol_delete_line)
            drawable?.setTint(activeTheme.keyTextColor)
            scaleType = ImageView.ScaleType.FIT_CENTER
            val sz = dp(28)
            val lp = LinearLayout.LayoutParams(sz, sz)
            layoutParams = lp
            visibility = if (isLockSymbol) View.VISIBLE else View.GONE
            setOnTouchListener { v, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        DevicesUtils.tryPlayKeyDown(KeyEvent.KEYCODE_DEL)
                        DevicesUtils.tryVibrate(v)
                        inputView?.responseKeyEvent(SoftKey(KeyEvent.KEYCODE_DEL))
                        mHandler?.removeMessages(MSG_REPEAT)
                        val repeat = Message.obtain(mHandler, MSG_REPEAT)
                        mHandler?.sendMessageDelayed(repeat, REPEAT_START_DELAY)
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        mHandler?.removeMessages(MSG_REPEAT)
                        v.performClick()
                        true
                    }
                    else -> false
                }
            }
        }

        bottomRightSymbolContainer.addView(ivSymbolLock)
        bottomRightSymbolContainer.addView(ivSymbolDelete)

        // 符号模式顶部横排：分类条 + 右侧锁定/删除
        symbolHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(40))
        }
        symbolHeader.addView(mRVSymbolCategoryBar)
        symbolHeader.addView(bottomRightSymbolContainer)

        rootLayout.addView(symbolHeader)
        rootLayout.addView(topExprHeader)
        rootLayout.addView(topContentLayout)
        rootLayout.addView(mRVBottomCategoryBar)

        rootRelativeLayout.addView(rootLayout)

        val containerLp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply {
            topToTop = LayoutParams.PARENT_ID
            bottomToBottom = LayoutParams.PARENT_ID
            startToStart = LayoutParams.PARENT_ID
            endToEnd = LayoutParams.PARENT_ID
        }
        addView(rootRelativeLayout, containerLp)
    }

    private fun onItemClickOperate(value: String) {
        val result = value.replace("[ \\r]".toRegex(), "")
        val softKey = SoftKey(label = result)
        DevicesUtils.tryPlayKeyDown()
        DevicesUtils.tryVibrate(this)
        if (mShowType == SymbolMode.Symbol) {  // 符号键盘
            DataBaseKT.instance.usedSymbolDao().insert(UsedSymbol(symbol = result, type = "symbol"))
            val num = max(DataBaseKT.instance.usedSymbolDao().getCount("symbol") - 50, 0)
            DataBaseKT.instance.usedSymbolDao().deleteOldest("symbol", num)
            if(!isLockSymbol) KeyboardManager.instance.switchKeyboard()
            inputView?.responseKeyEvent(softKey)
        } else {  // 表情、颜文字
            val typeStr = if (mShowType == SymbolMode.Emoticon) "emoticon" else "emoji"
            DataBaseKT.instance.usedSymbolDao().insert(UsedSymbol(symbol = result, type = typeStr))
            val num = max(DataBaseKT.instance.usedSymbolDao().getCount(typeStr) - 50, 0)
            DataBaseKT.instance.usedSymbolDao().deleteOldest(typeStr, num)
            if (!isLockExpression) {
                KeyboardManager.instance.switchKeyboardToMain()
            }
            inputView?.responseKeyEvent(softKey)
        }
    }

    /**
     * 切换显示界面 (符号模式)
     */
    fun setSymbolsView() {
        mShowType = SymbolMode.Symbol
        topExprHeader.visibility = View.GONE
        // 分类改为顶部横排，不再占左侧一列
        symbolHeader.visibility = View.VISIBLE
        mRVBottomCategoryBar.visibility = View.GONE
        leftSideContainer.visibility = View.GONE
        bottomRightSymbolContainer.visibility = View.VISIBLE
        ivSymbolDelete.visibility = if (isLockSymbol) View.VISIBLE else View.GONE
        (ivSymbolLock.layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, 0, if (isLockSymbol) dp(10) else dp(0), 0)

        // 「最近」和中文、英文等分类一起并排在顶部横排里
        mVPSymbolsView.adapter = SymbolPagerAdapter(context, EmojiconData.symbolData, mShowType, { symbol, _ ->
            onItemClickOperate(symbol)
        }, {
            // 空白处点一下（没有符号的地方）直接回主键盘
            if (mShowType == SymbolMode.Symbol) {
                KeyboardManager.instance.switchKeyboardToMain()
            }
        })
        mSymbolTabAdapter = BottomTabAdapter(symbolCategoryNames) { pos ->
            mVPSymbolsView.currentItem = pos
        }
        mRVSymbolCategoryBar.adapter = mSymbolTabAdapter
        mRVSymbolCategoryBar.refreshColor()
        mVPSymbolsView.currentItem = 0
    }

    /**
     * 切换显示界面 (表情/颜文字模式)
     */
    fun setEmojisView(showType: SymbolMode, subTab: Int = 0) {
        mShowType = showType
        mExprSubTab = subTab
        topExprHeader.visibility = View.VISIBLE
        symbolHeader.visibility = View.GONE
        mRVBottomCategoryBar.visibility = View.VISIBLE
        leftSideContainer.visibility = View.GONE
        bottomRightSymbolContainer.visibility = View.GONE
        ivExprSend.visibility = if (isLockExpression) View.VISIBLE else View.GONE
        ivExprSend.visibility = if (isLockExpression) View.VISIBLE else View.GONE
        ivExprDelete.visibility = if (isLockExpression) View.VISIBLE else View.GONE
        (ivExprLock.layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, 0, if (isLockExpression) dp(8) else dp(4), 0)
        ivExprLock.requestLayout()

        val activeColor = activeTheme.accentKeyBackgroundColor
        val normalColor = activeTheme.keyTextColor

        tabEmoji.background = null
        tabEmoji.setTextColor(if (subTab == 0) activeColor else normalColor)
        tabEmoji.typeface = if (subTab == 0) Typeface.DEFAULT_BOLD else Typeface.DEFAULT

        tabKaomoji.background = null
        tabKaomoji.setTextColor(if (subTab == 1) activeColor else normalColor)
        tabKaomoji.typeface = if (subTab == 1) Typeface.DEFAULT_BOLD else Typeface.DEFAULT

        topExprHeader.post { syncExprTabIndicator() }

        val (mSymbolsEmoji, categories) = when (subTab) {
            1 -> Pair(EmojiconData.emoticonData, kaomojiCategories)
            else -> Pair(EmojiconData.emojiconData, emojiCategories)
        }

        mVPSymbolsView.adapter = SymbolPagerAdapter(context, mSymbolsEmoji, mShowType, { symbol, _ ->
            onItemClickOperate(symbol)
        }, null)

        mBottomTabAdapter = BottomTabAdapter(categories) { pos ->
            mVPSymbolsView.currentItem = pos
        }
        mRVBottomCategoryBar.adapter = mBottomTabAdapter
        mVPSymbolsView.currentItem = 0
    }

    fun getMenuMode(): SymbolMode {
        return mShowType
    }

    /**
     * 顶部标题栏：自己画「贯通底线 + 选中标签上拱的小包」，
     * 画在自身 onDraw 里，坐标就是自己的坐标系，不依赖任何子 View 的测量
     */
    private inner class ExprHeaderLayout(ctx: Context) : LinearLayout(ctx) {
        private var tabLeft = 0f
        private var tabRight = 0f
        private var tabTop = 0f

        private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(1).toFloat()
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = (activeTheme.keyTextColor and 0x00FFFFFF) or 0x33000000
        }

        private val path = Path()

        init {
            setWillNotDraw(false)
        }

        fun showTab(left: Int, right: Int, top: Int) {
            tabLeft = left.toFloat()
            tabRight = right.toFloat()
            tabTop = top.toFloat()
            invalidate()
        }

        fun refreshColor() {
            linePaint.color = (activeTheme.keyTextColor and 0x00FFFFFF) or 0x33000000
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val baseY = height.toFloat() - linePaint.strokeWidth / 2f
            val r = dp(12).toFloat()
            path.reset()
            path.moveTo(0f, baseY)
            if (tabRight - tabLeft > r * 2 + 2f && baseY - r * 2f > linePaint.strokeWidth) {
                // 直线走到选中标签处向上弯起，绕过标签后再落回直线；四个拐角都是圆角
                val topY = tabTop.coerceIn(linePaint.strokeWidth, baseY - r * 2f)
                path.lineTo(tabLeft - r, baseY)
                path.quadTo(tabLeft, baseY, tabLeft, baseY - r)
                path.lineTo(tabLeft, topY + r)
                path.quadTo(tabLeft, topY, tabLeft + r, topY)
                path.lineTo(tabRight - r, topY)
                path.quadTo(tabRight, topY, tabRight, topY + r)
                path.lineTo(tabRight, baseY - r)
                path.quadTo(tabRight, baseY, tabRight + r, baseY)
            }
            path.lineTo(width.toFloat(), baseY)
            canvas.drawPath(path, linePaint)
        }
    }

    /** 把拱起的小包对齐到当前选中的标签 */
    private fun syncExprTabIndicator() {
        val tab = if (mExprSubTab == 1) tabKaomoji else tabEmoji
        val parent = tab.parent as? View ?: return
        topExprHeader.showTab(
            parent.left + tab.left,
            parent.left + tab.right,
            parent.top + tab.top - dp(3)
        )
    }

    /**
     * 表情 / 符号分类栏：一条线贯通分类栏，走到选中分类处绕出一个圆角小包。
     * dipDown=true（表情，分类栏在底部）：线条贴上沿，选中处向下凹成「开口朝上」的兜形；
     * dipDown=false（符号，分类栏在顶部）：线条贴下沿，选中处向上拱成「开口朝下」的小包（与剪切板标签一致）。
     * 位置取自被选中那一列的 itemView（滚动时随之移动）
     */
    private inner class CategoryBarLayout(ctx: Context, private val dipDown: Boolean) : RecyclerView(ctx) {
        private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(1).toFloat()
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = (activeTheme.keyTextColor and 0x00FFFFFF) or 0x33000000
        }

        private val path = Path()

        fun refreshColor() {
            linePaint.color = (activeTheme.keyTextColor and 0x00FFFFFF) or 0x33000000
            invalidate()
        }

        override fun dispatchDraw(canvas: Canvas) {
            super.dispatchDraw(canvas)
            val adapter = if (dipDown) mBottomTabAdapter else mSymbolTabAdapter
            val pos = adapter?.currentSelection ?: -1
            val child = if (pos >= 0) layoutManager?.findViewByPosition(pos) else null
            val r = dp(12).toFloat()
            val w = width.toFloat()
            val baseY = if (dipDown) linePaint.strokeWidth / 2f else height.toFloat() - linePaint.strokeWidth / 2f

            path.reset()
            path.moveTo(0f, baseY)
            if (child != null) {
                // 分类栏可能被横向滚出屏幕，把小包夹在可见范围内
                val left = child.left.toFloat().coerceIn(0f, w)
                val right = child.right.toFloat().coerceIn(0f, w)
                if (right - left > r * 2 + 2f) {
                    // 小包顶点：凹口取 itemView 底边内缩 8dp，拱包取顶边内缩 8dp，并夹在线条与对侧边界之间
                    val peak = if (dipDown) (child.bottom - dp(8)).toFloat() else (child.top + dp(8)).toFloat()
                    val peakY = if (dipDown) {
                        peak.coerceIn(baseY + r * 2f, height.toFloat() - linePaint.strokeWidth / 2f)
                    } else {
                        peak.coerceIn(linePaint.strokeWidth / 2f, baseY - r * 2f)
                    }
                    val dir = if (dipDown) 1f else -1f
                    path.lineTo(left - r, baseY)
                    path.quadTo(left, baseY, left, baseY + r * dir)
                    path.lineTo(left, peakY - r * dir)
                    path.quadTo(left, peakY, left + r, peakY)
                    path.lineTo(right - r, peakY)
                    path.quadTo(right, peakY, right, peakY - r * dir)
                    path.lineTo(right, baseY + r * dir)
                    path.quadTo(right, baseY, right + r, baseY)
                }
            }
            path.lineTo(w, baseY)
            canvas.drawPath(path, linePaint)
        }
    }

    inner class SideTabAdapter(
        private val tabIcons: List<Int>,
        private val onTabClick: (Int) -> Unit
    ) : RecyclerView.Adapter<SideTabAdapter.ViewHolder>() {
        private var selectedIndex = 0

        fun setSelected(position: Int) {
            if (selectedIndex != position && position in tabIcons.indices) {
                val old = selectedIndex
                selectedIndex = position
                notifyItemChanged(old)
                notifyItemChanged(selectedIndex)
            }
        }

        inner class ViewHolder(view: View, val tv: TextView) : RecyclerView.ViewHolder(view)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val tv = TextView(context).apply {
                textSize = 12f
                gravity = Gravity.CENTER
            }
            val view = LinearLayout(context).apply {
                gravity = Gravity.CENTER
                layoutParams = ViewGroup.LayoutParams(dp(56), dp(34))
                addView(tv)
            }
            return ViewHolder(view, tv)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val name = if (position < symbolCategoryNames.size) symbolCategoryNames[position] else "符号"
            holder.tv.text = name
            val isSel = position == selectedIndex
            if (isSel) {
                val bg = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = holder.itemView.dp(6f)
                    setColor(activeTheme.keyBackgroundColor)
                }
                holder.itemView.background = bg
            } else {
                holder.itemView.background = null
            }
            holder.tv.setTextColor(if (isSel) activeTheme.accentKeyBackgroundColor else activeTheme.keyTextColor)
            holder.tv.typeface = if (isSel) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            holder.itemView.setOnClickListener {
                onTabClick(position)
            }
        }

        override fun getItemCount(): Int = tabIcons.size
    }

    inner class BottomTabAdapter(
        private val categories: List<String>,
        private val onTabClick: (Int) -> Unit
    ) : RecyclerView.Adapter<BottomTabAdapter.ViewHolder>() {
        private var selectedIndex = 0

        val currentSelection: Int get() = selectedIndex

        fun setSelected(position: Int) {
            if (selectedIndex != position && position in categories.indices) {
                val old = selectedIndex
                selectedIndex = position
                notifyItemChanged(old)
                notifyItemChanged(selectedIndex)
            }
        }

        inner class ViewHolder(view: View, val text: TextView) : RecyclerView.ViewHolder(view)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val tv = TextView(context).apply {
                textSize = 14f
                gravity = Gravity.CENTER
            }
            val view = LinearLayout(context).apply {
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(4), dp(12), dp(4))
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40))
                addView(tv)
            }
            return ViewHolder(view, tv)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            holder.text.text = categories[position]
            val isSel = position == selectedIndex
            // 选中态不再铺底色，只靠文字变色 + 分类栏自己画的拱包
            holder.itemView.background = null
            holder.text.setTextColor(if (isSel) activeTheme.accentKeyBackgroundColor else activeTheme.keyTextColor)
            holder.text.typeface = if (isSel) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            holder.itemView.setOnClickListener {
                onTabClick(position)
            }
            holder.itemView.post {
                (holder.itemView.parent as? RecyclerView)?.invalidate()
            }
        }

        override fun getItemCount(): Int = categories.size
    }

    override fun updateSkbLayout() {
        super.updateSkbLayout()
        val theme = activeTheme
        val keyTextColor = theme.keyTextColor
        if (::ivExprSend.isInitialized) ivExprSend.drawable?.setTint(keyTextColor)
        if (::ivExprLock.isInitialized) ivExprLock.drawable?.setTint(keyTextColor)
        if (::ivExprDelete.isInitialized) ivExprDelete.drawable?.setTint(keyTextColor)
        if (::ivSymbolReturn.isInitialized) ivSymbolReturn.drawable?.setTint(keyTextColor)
        if (::ivSymbolLock.isInitialized) ivSymbolLock.drawable?.setTint(keyTextColor)
        if (::ivSymbolDelete.isInitialized) ivSymbolDelete.drawable?.setTint(keyTextColor)
        tabEmoji.setTextColor(if (mExprSubTab == 0) theme.accentKeyBackgroundColor else keyTextColor)
        tabKaomoji.setTextColor(if (mExprSubTab == 1) theme.accentKeyBackgroundColor else keyTextColor)
        topExprHeader.refreshColor()
        topExprHeader.post { syncExprTabIndicator() }
        mRVBottomCategoryBar.refreshColor()
        mRVSymbolCategoryBar.refreshColor()
        mSideTabAdapter?.notifyDataSetChanged()
        mBottomTabAdapter?.notifyDataSetChanged()
        mSymbolTabAdapter?.notifyDataSetChanged()
        mVPSymbolsView.adapter?.notifyDataSetChanged()
    }
}
