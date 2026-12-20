package com.yuyan.imemodule.ui.fragment

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.google.android.material.tabs.TabLayout
import com.yuyan.imemodule.R
import com.yuyan.imemodule.data.theme.ThemeManager.activeTheme
import com.yuyan.imemodule.keyboard.KeyboardManager
import com.yuyan.imemodule.keyboard.KeyboardPreviewView
import com.yuyan.imemodule.manager.InputModeSwitcher
import com.yuyan.imemodule.prefs.AppPrefs
import com.yuyan.imemodule.prefs.behavior.FullDisplayCenterMode
import com.yuyan.imemodule.prefs.behavior.FullDisplayKeyMode
import com.yuyan.imemodule.utils.DevicesUtils
import com.yuyan.imemodule.utils.PortraitMetrics
import splitties.dimensions.dp
import kotlin.math.abs

/**
 * 全面屏键盘优化。
 *
 * 上方是和「主题」页同一规格的真实键盘预览（0.82 缩放、白底整条、下方挂两个页签）；
 * 下面两页「全面屏键盘 / 普通键盘」可以点页签切，也可以左右滑动切。
 * 设置项沿用主题页那套白卡片行（标题 + 当前值 + 箭头，点开在行内展开选项）。
 */
class FullDisplayKeyboardFragment : Fragment() {

    private lateinit var previewUi: KeyboardPreviewView
    private lateinit var previewBar: LinearLayout
    private lateinit var barLeft: ImageView
    private lateinit var barRight: ImageView
    private lateinit var barCenter: TextView
    private lateinit var tabs: TabLayout
    private lateinit var pageAdvanced: LinearLayout
    private lateinit var pageNormal: LinearLayout
    private lateinit var pagerHost: FrameLayout
    private var heightSummary: TextView? = null
    private var seekBar: SeekBar? = null

    private val scaleRatio = 0.82f
    private var origKeyboardWidth = 0
    private var origKeyboardHeight = 0
    private var scaledWidth = 0
    private var switchingTabs = false
    private var currentPage = 0

    private val keyModes = arrayOf(
        FullDisplayKeyMode.SwitchIme,
        FullDisplayKeyMode.SwitchLanguage,
        FullDisplayKeyMode.Clipboard,
        FullDisplayKeyMode.Phrases,
        FullDisplayKeyMode.None
    )
    private val centerModes = arrayOf(FullDisplayCenterMode.MoveCursor, FullDisplayCenterMode.None)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        val titleColor = ContextCompat.getColor(ctx, R.color.settings_title_text)
        val labelColor = ContextCompat.getColor(ctx, R.color.settings_summary_text)
        val accentColor = ContextCompat.getColor(ctx, R.color.settings_icon_tint)

        val extraBottom = ctx.dp(12)
        val portraitMetrics = PortraitMetrics.of(ctx)
        origKeyboardWidth = portraitMetrics[0]
        origKeyboardHeight = portraitMetrics[1] + portraitMetrics[2] + extraBottom
        scaledWidth = (origKeyboardWidth * scaleRatio).toInt()
        val scaledHeight = (origKeyboardHeight * scaleRatio).toInt()
        val leftOffset = (origKeyboardWidth - scaledWidth) / 2

        // ---------- 上方预览（与主题页同一规格） ----------
        previewUi = KeyboardPreviewView(ctx).apply {
            pivotX = origKeyboardWidth * 0.5f
            pivotY = 0f
            scaleX = scaleRatio
            scaleY = scaleRatio
            isInteractiveMode = false
            elevation = 0f
            applyWindowTopCornerRadius()
        }
        val previewFrame = FrameLayout(ctx).apply {
            clipChildren = false
            addView(previewUi, FrameLayout.LayoutParams(origKeyboardWidth, origKeyboardHeight).apply {
                leftMargin = -leftOffset
            })
            // 预览只是拿来看的，铺一层遮罩，避免点按落到按键上
            addView(View(ctx).apply { isClickable = true }, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            ))
        }

        barLeft = ImageView(ctx).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        barRight = ImageView(ctx).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        barCenter = TextView(ctx).apply {
            textSize = 10f
            gravity = Gravity.CENTER
            // 文字跟着键盘主题的前景色走，铺在键盘底板上才不会出现浅灰字压浅灰底
            setTextColor(activeTheme.keyTextColor)
            setText(R.string.keyboard_full_display_center_hint)
        }
        previewBar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            // 按真实优化条的 0.82 缩放还原内边距与图标尺寸（真实是 20/4/20/12、图标 38dp）
            setPadding(ctx.dp(16), ctx.dp(3), ctx.dp(16), ctx.dp(10))
            addView(barLeft, LinearLayout.LayoutParams(ctx.dp(31), ctx.dp(31)))
            addView(barCenter, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(barRight, LinearLayout.LayoutParams(ctx.dp(31), ctx.dp(31)))
        }

        // 预览整块（键盘 + 优化条）铺一层键盘面板底色，和真实键盘一样：
        // 优化条不是浮在设置页背景上的，它就在键盘的那块底板上，
        // 所以两个图标所在区域的底色必须和按键区一模一样
        val panelColor = activeTheme.keyboardColor
        val panelRadius = ctx.resources.displayMetrics.density *
            AppPrefs.getInstance().internal.windowCornerRadiusDp.getValue() * scaleRatio
        val panelBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(panelColor)
            cornerRadius = panelRadius
        }

        val previewColumn = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackground(panelBg)
            addView(previewFrame, LinearLayout.LayoutParams(scaledWidth, scaledHeight))
            addView(previewBar, LinearLayout.LayoutParams(scaledWidth, barHeightPx()))
        }

        // ---------- 两个模式页签 ----------
        tabs = TabLayout(ctx).apply {
            tabMode = TabLayout.MODE_FIXED
            isInlineLabel = true
            setSelectedTabIndicatorColor(accentColor)
            setTabTextColors(labelColor, titleColor)
            addTab(newTab().setText(R.string.keyboard_full_display_advanced_title))
            addTab(newTab().setText(R.string.keyboard_full_display_normal_tip))
        }

        val previewWrapper = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            // 预览条底色跟设置卡片走：浅色是白、深色是 #242428，
            // 深色模式下不再是死白底，页签上的浅色文字也不会被白底吞掉
            setBackgroundColor(ContextCompat.getColor(ctx, R.color.settings_card_bg))
            elevation = ctx.dp(4).toFloat()
            addView(previewColumn, LinearLayout.LayoutParams(
                scaledWidth, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = ctx.dp(12) })
            addView(tabs, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = ctx.dp(8) })
        }

        // ---------- 下面两页设置 ----------
        pageAdvanced = buildAdvancedPage(ctx)
        pageNormal = buildNormalPage(ctx)
        pageNormal.visibility = View.GONE

        pagerHost = FrameLayout(ctx).apply {
            addView(pageAdvanced, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
            addView(pageNormal, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }

        val content = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, ctx.dp(24))
            addView(previewWrapper, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
            addView(pagerHost, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = ctx.dp(12) })
        }

        // 预览必须画用户「现在正在用」的那套中文方案（乱序17 / 拼音全键 / 9 键 / 双拼 / 笔画），
        // 不能写死 9 键：写死的话左侧符号栏、按键行列都会按 9 键的几何去摆，跟实际键盘对不上
        val schemeLayout = AppPrefs.getInstance().internal.inputMethodPinyinMode.getValue() and
            InputModeSwitcher.MASK_SKB_LAYOUT
        previewUi.setSkbLayout(schemeLayout)
        previewUi.setPreviewState(KeyboardPreviewView.PreviewMode.MAIN_ZH)
        val advanced = AppPrefs.getInstance().internal.fullDisplayKeyboardEnable.getValue()
        switchingTabs = true
        tabs.getTabAt(if (advanced) 0 else 1)?.select()
        switchingTabs = false
        applyMode(advanced, persist = false)

        tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                if (switchingTabs) return
                applyMode(tab.position == 0, persist = true)
            }

            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })

        return SwipeScrollView(ctx).apply {
            isFillViewport = true
            addView(content, ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }
    }

    // ---------------------------------------------------------------- 预览

    /** 优化条高度：按设置比例算出来，再乘预览缩放比 */
    private fun barHeightPx(): Int {
        val ctx = context ?: return 0
        val ratio = AppPrefs.getInstance().internal.fullDisplayBarHeightRatio.getValue()
        val fullHeight = (origKeyboardHeight * ratio).toInt().coerceAtLeast(DevicesUtils.dip2px(44f))
        return (fullHeight * scaleRatio).toInt().coerceAtLeast(ctx.dp(16))
    }

    private fun updateBarHeight() {
        val lp = previewBar.layoutParams as? LinearLayout.LayoutParams ?: return
        lp.height = barHeightPx()
        previewBar.layoutParams = lp
    }

    private fun refreshBarContent() {
        val prefs = AppPrefs.getInstance().internal
        val textColor = activeTheme.keyTextColor
        val leftIcon = iconOf(FullDisplayKeyMode.decode(prefs.fullDisplayKeyModeLeft.getValue()))
        val rightIcon = iconOf(FullDisplayKeyMode.decode(prefs.fullDisplayKeyModeRight.getValue()))
        if (leftIcon != 0) {
            barLeft.setImageResource(leftIcon)
            barLeft.drawable?.setTint(textColor)
            barLeft.visibility = View.VISIBLE
        } else {
            barLeft.visibility = View.INVISIBLE
        }
        if (rightIcon != 0) {
            barRight.setImageResource(rightIcon)
            barRight.drawable?.setTint(textColor)
            barRight.visibility = View.VISIBLE
        } else {
            barRight.visibility = View.INVISIBLE
        }
        val centerMove = FullDisplayCenterMode.MoveCursor ==
            FullDisplayCenterMode.decode(prefs.fullDisplayCenterMode.getValue())
        barCenter.visibility = if (centerMove) View.VISIBLE else View.INVISIBLE
        updateBarHeight()
    }

    private fun iconOf(mode: FullDisplayKeyMode): Int = when (mode) {
        FullDisplayKeyMode.SwitchIme -> R.drawable.ic_menu_language
        FullDisplayKeyMode.SwitchLanguage -> R.drawable.ic_menu_keyboard_switcher
        FullDisplayKeyMode.Clipboard -> R.drawable.ic_menu_clipboard
        FullDisplayKeyMode.Phrases -> R.drawable.ic_menu_phrases
        else -> 0
    }

    private fun applyMode(advanced: Boolean, persist: Boolean) {
        currentPage = if (advanced) 0 else 1
        if (persist) {
            val pref = AppPrefs.getInstance().internal.fullDisplayKeyboardEnable
            if (pref.getValue() != advanced) {
                pref.setValue(advanced)
                // 键盘正在显示时让它下次重建，设置页本身不做任何重载
                if (KeyboardManager.instance.currentContainer != null) {
                    KeyboardManager.instance.clearKeyboard()
                }
            }
        }
        pageAdvanced.visibility = if (advanced) View.VISIBLE else View.GONE
        pageNormal.visibility = if (advanced) View.GONE else View.VISIBLE
        previewBar.visibility = if (advanced) View.VISIBLE else View.GONE
        if (advanced) refreshBarContent()
    }

    // ---------------------------------------------------------------- 两页内容

    private fun buildAdvancedPage(ctx: Context): LinearLayout {
        val keyLabels = ctx.resources.getStringArray(R.array.FullDisplayKeyMode)
        val centerLabels = ctx.resources.getStringArray(R.array.FullDisplayCenterKeyMode)
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ctx.dp(16), 0, ctx.dp(16), 0)
            addView(choiceRow(
                ctx, R.layout.sdk_item_preference_card_top,
                R.string.keyboard_full_display_key_left,
                keyLabels,
                current = { FullDisplayKeyMode.decode(AppPrefs.getInstance().internal.fullDisplayKeyModeLeft.getValue()).ordinal },
                onPick = {
                    AppPrefs.getInstance().internal.fullDisplayKeyModeLeft.setValue(keyModes[it].name)
                    refreshBarContent()
                }
            ))
            addView(choiceRow(
                ctx, R.layout.sdk_item_preference_card_middle,
                R.string.keyboard_full_display_key_right,
                keyLabels,
                current = { FullDisplayKeyMode.decode(AppPrefs.getInstance().internal.fullDisplayKeyModeRight.getValue()).ordinal },
                onPick = {
                    AppPrefs.getInstance().internal.fullDisplayKeyModeRight.setValue(keyModes[it].name)
                    refreshBarContent()
                }
            ))
            addView(choiceRow(
                ctx, R.layout.sdk_item_preference_card_middle,
                R.string.keyboard_full_display_key_center,
                centerLabels,
                current = { FullDisplayCenterMode.decode(AppPrefs.getInstance().internal.fullDisplayCenterMode.getValue()).ordinal },
                onPick = {
                    AppPrefs.getInstance().internal.fullDisplayCenterMode.setValue(centerModes[it].name)
                    refreshBarContent()
                }
            ))
            addView(heightRow(ctx, R.layout.sdk_item_preference_card_bottom))
        }
    }

    private fun buildNormalPage(ctx: Context): LinearLayout {
        val card = LayoutInflater.from(ctx).inflate(R.layout.sdk_item_preference_card_single, null)
        card.findViewById<View>(R.id.icon_box)?.visibility = View.GONE
        card.findViewById<TextView>(android.R.id.title).setText(R.string.keyboard_full_display_normal_tip)
        card.findViewById<TextView>(android.R.id.summary)
            .setText(R.string.keyboard_full_display_normal_note)
        card.findViewById<View>(R.id.card_item_content).isClickable = false
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ctx.dp(16), 0, ctx.dp(16), 0)
            addView(card, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }
    }

    /**
     * 和主题页一样的卡片行：标题 + 当前值 + 箭头，点一下在行内展开选项（当前项打勾）。
     */
    private fun choiceRow(
        ctx: Context,
        cardLayout: Int,
        titleRes: Int,
        labels: Array<String>,
        current: () -> Int,
        onPick: (Int) -> Unit
    ): View {
        val card = LayoutInflater.from(ctx).inflate(cardLayout, null)
        card.findViewById<View>(R.id.icon_box)?.visibility = View.GONE
        val content = card.findViewById<View>(R.id.card_item_content)
        val title = card.findViewById<TextView>(android.R.id.title)
        val summary = card.findViewById<TextView>(android.R.id.summary)
        val arrow = card.findViewById<ImageView>(R.id.arrow_right)
        val inline = card.findViewById<LinearLayout>(R.id.inline_expand_container)
        title.setText(titleRes)
        arrow.visibility = View.VISIBLE
        summary.text = labels[current()]

        var expanded = false
        fun collapse() {
            expanded = false
            inline.visibility = View.GONE
            arrow.animate().rotation(0f).setDuration(150).start()
        }

        fun renderOptions() {
            inline.removeAllViews()
            val selected = current()
            labels.forEachIndexed { index, label ->
                val isSelected = index == selected
                val item = TextView(ctx).apply {
                    text = if (isSelected) "✓  $label" else "    $label"
                    textSize = 14f
                    typeface = if (isSelected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    setTextColor(ContextCompat.getColor(
                        ctx,
                        if (isSelected) R.color.settings_icon_tint else R.color.settings_title_text
                    ))
                    setPadding(0, ctx.dp(14), 0, ctx.dp(14))
                    isClickable = true
                    isFocusable = true
                    val typedValue = TypedValue()
                    if (ctx.theme.resolveAttribute(
                            android.R.attr.selectableItemBackground, typedValue, true
                        ) && typedValue.resourceId != 0
                    ) {
                        background = ContextCompat.getDrawable(ctx, typedValue.resourceId)
                    }
                    setOnClickListener {
                        onPick(index)
                        summary.text = label
                        collapse()
                    }
                }
                inline.addView(item)
            }
        }

        content.setOnClickListener {
            expanded = !expanded
            if (expanded) {
                renderOptions()
                inline.visibility = View.VISIBLE
                arrow.animate().rotation(90f).setDuration(150).start()
            } else {
                collapse()
            }
        }
        return card
    }

    /** 优化条高度：卡片行 + 行内展开滑杆，拖动时预览里的优化条跟着变高变矮 */
    private fun heightRow(ctx: Context, cardLayout: Int): View {
        val card = LayoutInflater.from(ctx).inflate(cardLayout, null)
        card.findViewById<View>(R.id.icon_box)?.visibility = View.GONE
        val content = card.findViewById<View>(R.id.card_item_content)
        val title = card.findViewById<TextView>(android.R.id.title)
        val summary = card.findViewById<TextView>(android.R.id.summary)
        val arrow = card.findViewById<ImageView>(R.id.arrow_right)
        val inline = card.findViewById<LinearLayout>(R.id.inline_expand_container)
        title.setText(R.string.keyboard_full_display_bar_height)
        arrow.visibility = View.VISIBLE
        heightSummary = summary

        val percentText = TextView(ctx).apply {
            textSize = 13f
            gravity = Gravity.END
            setTextColor(ContextCompat.getColor(ctx, R.color.settings_summary_text))
        }
        val bar = SeekBar(ctx)
        val currentPercent = (AppPrefs.getInstance().internal.fullDisplayBarHeightRatio.getValue() * 100)
            .toInt().coerceIn(MIN_PERCENT, MAX_PERCENT)
        percentText.text = "$currentPercent%"
        summary.text = "$currentPercent%"
        bar.max = MAX_PERCENT - MIN_PERCENT
        bar.progress = currentPercent - MIN_PERCENT
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val percent = progress + MIN_PERCENT
                percentText.text = "$percent%"
                summary.text = "$percent%"
                updateBarHeight()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val percent = (seekBar?.progress ?: return) + MIN_PERCENT
                AppPrefs.getInstance().internal.fullDisplayBarHeightRatio.setValue(percent / 100f)
                if (KeyboardManager.instance.currentContainer != null) {
                    KeyboardManager.instance.clearKeyboard()
                }
                updateBarHeight()
            }
        })
        seekBar = bar

        val rowLayout = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, ctx.dp(12), 0, ctx.dp(8))
            addView(bar, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(percentText, LinearLayout.LayoutParams(ctx.dp(44), ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        inline.addView(rowLayout)
        inline.visibility = View.GONE

        var expanded = false
        content.setOnClickListener {
            expanded = !expanded
            inline.visibility = if (expanded) View.VISIBLE else View.GONE
            arrow.animate().rotation(if (expanded) 90f else 0f).setDuration(150).start()
        }
        return card
    }

    // ---------------------------------------------------------------- 左右滑动切页

    private fun hitSeekBar(rawX: Float, rawY: Float): Boolean {
        val bar = seekBar ?: return false
        if (!bar.isShown) return false
        val rect = Rect()
        bar.getGlobalVisibleRect(rect)
        return rect.contains(rawX.toInt(), rawY.toInt())
    }

    /**
     * 整页都能左右滑：手指按在卡片上、页签上、或者下面那片空白里，往左往右都能切页。
     * 竖向留给 ScrollView 自己滚，横向才会被这里抢过来。
     */
    private inner class SwipeScrollView(context: Context) : ScrollView(context) {
        private var downX = 0f
        private var downY = 0f
        private var dragging = false
        private var startedInSeekBar = false

        private fun begin(ev: MotionEvent) {
            downX = ev.x
            downY = ev.y
            dragging = false
            startedInSeekBar = hitSeekBar(ev.rawX, ev.rawY)
        }

        /** 横向位移够大、且明显比竖向多，才算切页手势。 */
        private fun maybeStartDrag(ev: MotionEvent) {
            if (dragging || startedInSeekBar) return
            val dx = ev.x - downX
            val dy = ev.y - downY
            if (abs(dx) > dp(12).toFloat() && abs(dx) > abs(dy) * 1.3f) dragging = true
        }

        private fun slide(ev: MotionEvent) {
            val maxShift = width * 0.22f
            val shift = ((ev.x - downX) * 0.32f).coerceIn(-maxShift, maxShift)
            // 预览和页签保持不动，只有下面这块设置跟手
            pagerHost.translationX = shift
        }

        private fun release(ev: MotionEvent) {
            val dx = ev.x - downX
            val threshold = dp(48).toFloat()
            val target = when {
                dx < -threshold && currentPage == 0 -> 1
                dx > threshold && currentPage == 1 -> 0
                else -> currentPage
            }
            pagerHost.animate().translationX(0f).setDuration(140).start()
            dragging = false
            if (target != currentPage) tabs.getTabAt(target)?.select()
        }

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> begin(ev)

                MotionEvent.ACTION_MOVE -> {
                    maybeStartDrag(ev)
                    if (dragging) return true
                }

                else -> {}
            }
            return super.onInterceptTouchEvent(ev)
        }

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> begin(ev)

                MotionEvent.ACTION_MOVE -> {
                    maybeStartDrag(ev)
                    if (dragging) {
                        slide(ev)
                        return true
                    }
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (dragging) {
                        release(ev)
                        return true
                    }
                }

                else -> {}
            }
            return super.onTouchEvent(ev)
        }
    }

    override fun onStop() {
        super.onStop()
        KeyboardManager.instance.clearKeyboard()
    }

    private companion object {
        const val MIN_PERCENT = 8
        const val MAX_PERCENT = 40
    }
}
