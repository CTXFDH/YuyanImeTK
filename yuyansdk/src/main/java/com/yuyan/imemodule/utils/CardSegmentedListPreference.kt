package com.yuyan.imemodule.utils

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.preference.ListPreference
import androidx.preference.PreferenceViewHolder
import com.yuyan.imemodule.R

/**
 * 胶囊单选段（分段控件）的统一观感：
 * 一排小胶囊，选中项用主题绿描边 + 淡绿底 + 加粗，未选中是浅灰底。
 *
 * 剪切板条数、全键双拼方案、联想模式、模糊风格……所有「几个档位里挑一个」的设置都走这里，
 * 设置页里不再出现「点一下弹一层列表」的交互，选项直接摊在卡片里。
 */
object CapsuleSegmentUi {

    const val CHIP_TEXT_SIZE = 13.5f

    private const val ROW_MIN_HEIGHT_DP = 40
    private const val CHIP_PADDING_H_DP = 10
    private const val CHIP_PADDING_V_DP = 9
    private const val GAP_DP = 8
    private const val TOP_MARGIN_DP = 12
    private const val RADIUS_DP = 12

    fun build(
        context: Context,
        labels: List<CharSequence>,
        selectedIndex: Int,
        enabled: Boolean,
        maxColumns: Int = 0,
        onSelect: ((Int) -> Unit)? = null
    ): CapsuleFlowLayout {
        val flow = CapsuleFlowLayout(context).apply {
            hGap = DevicesUtils.dip2px(GAP_DP)
            vGap = DevicesUtils.dip2px(GAP_DP)
            this.maxColumns = maxColumns
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = DevicesUtils.dip2px(TOP_MARGIN_DP) }
        }

        labels.forEachIndexed { index, label ->
            val chip = TextView(context).apply {
                text = label
                textSize = CHIP_TEXT_SIZE
                gravity = Gravity.CENTER
                includeFontPadding = false
                maxLines = 2
                setPadding(
                    DevicesUtils.dip2px(CHIP_PADDING_H_DP),
                    DevicesUtils.dip2px(CHIP_PADDING_V_DP),
                    DevicesUtils.dip2px(CHIP_PADDING_H_DP),
                    DevicesUtils.dip2px(CHIP_PADDING_V_DP)
                )
                minHeight = DevicesUtils.dip2px(ROW_MIN_HEIGHT_DP)
                tag = index
                isClickable = onSelect != null && enabled
                isFocusable = onSelect != null && enabled
            }
            if (onSelect != null) {
                chip.setOnClickListener { if (enabled) onSelect(index) }
            }
            styleChip(chip, index == selectedIndex, enabled)
            flow.addView(chip)
        }
        return flow
    }

    /** 选中态：绿描边 + 淡绿底 + 加粗；[enabled] 为 false 时（依赖的开关关掉）整排统一灰底灰字 */
    fun styleChip(chip: TextView, selected: Boolean, enabled: Boolean) {
        val context = chip.context
        val density = context.resources.displayMetrics.density
        val isSelected = selected && enabled

        chip.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = RADIUS_DP * density + 0.5f
            if (isSelected) {
                setColor(ContextCompat.getColor(context, R.color.settings_icon_box_bg))
                setStroke((1 * density + 0.5f).toInt(), ContextCompat.getColor(context, R.color.settings_icon_tint))
            } else {
                setColor(ContextCompat.getColor(context, R.color.settings_segment_bg))
            }
        }
        chip.typeface = if (isSelected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        chip.setTextColor(
            ContextCompat.getColor(
                context,
                if (isSelected) R.color.settings_icon_tint else R.color.settings_summary_text
            )
        )
        chip.isEnabled = enabled
        chip.alpha = if (enabled) 1.0f else 0.6f
    }
}

/**
 * 胶囊流式布局：一行放不下就换行，每行按内容宽度比例撑满整行，
 * 只有一个胶囊独占一行时保持自身宽度，不会被拉成一条长条。
 */
class CapsuleFlowLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : ViewGroup(context, attrs) {

    var hGap: Int = 0
    var vGap: Int = 0

    /** 每行最多几个胶囊（0 = 只按宽度自动折行），用来把 7 个双拼方案排成 4+3 这种两行 */
    var maxColumns: Int = 0

    private val rows = mutableListOf<MutableList<View>>()
    private val rowHeights = mutableListOf<Int>()

    /** 所有胶囊统一宽度：按全排最多的那一行的格数均分整行，多行时也就成了整齐的网格 */
    private var cellWidth = 0

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val available = MeasureSpec.getSize(widthMeasureSpec).coerceAtLeast(0)
        rows.clear()
        rowHeights.clear()
        cellWidth = 0

        // 第一遍：按文字自然宽度排布，决定每行放几个
        var current = mutableListOf<View>()
        var used = 0
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child.visibility == View.GONE) continue
            child.measure(
                MeasureSpec.makeMeasureSpec(available, MeasureSpec.AT_MOST),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
            )
            val w = child.measuredWidth
            val need = if (current.isEmpty()) w else used + hGap + w
            val tooWide = current.isNotEmpty() && need > available
            val tooMany = maxColumns > 0 && current.size >= maxColumns
            if (tooWide || tooMany) {
                rows.add(current)
                current = mutableListOf()
                used = 0
            }
            if (current.isNotEmpty()) used += hGap
            current.add(child)
            used += w
        }
        if (current.isNotEmpty()) rows.add(current)

        if (rows.isEmpty()) {
            setMeasuredDimension(available, 0)
            return
        }

        // 第二遍：统一格宽（取最多的那一行的列数），再按这个宽度重新量高度，文字多行也不会被裁
        val columns = rows.maxOf { it.size }
        cellWidth = if (available > 0) {
            ((available - hGap * (columns - 1)).coerceAtLeast(0)) / columns
        } else 0

        rows.forEach { row ->
            row.forEach { child ->
                if (cellWidth > 0) {
                    child.measure(
                        MeasureSpec.makeMeasureSpec(cellWidth, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
                    )
                }
            }
            rowHeights.add(row.maxOf { it.measuredHeight })
        }

        var total = 0
        rowHeights.forEachIndexed { index, height ->
            total += height
            if (index > 0) total += vGap
        }
        setMeasuredDimension(available, total)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val width = r - l
        if (cellWidth <= 0 || rows.isEmpty()) {
            // 还没拿到稳定宽度时先收缩到原点，等下一次测量再摆
            rows.forEach { row -> row.forEach { it.layout(0, 0, it.measuredWidth, it.measuredHeight) } }
            return
        }
        var y = 0
        rows.forEachIndexed { rowIndex, row ->
            val rowHeight = rowHeights.getOrElse(rowIndex) { row.maxOf { it.measuredHeight } }
            var x = 0
            row.forEachIndexed { _, child ->
                child.layout(x, y, x + cellWidth, y + rowHeight)
                x += cellWidth + hGap
            }
            y += rowHeight + vGap
        }
    }

    override fun generateDefaultLayoutParams(): LayoutParams =
        LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)

    override fun generateLayoutParams(attrs: AttributeSet?): LayoutParams =
        LayoutParams(context, attrs)

    override fun generateLayoutParams(lp: LayoutParams): LayoutParams = LayoutParams(lp)
}

/**
 * 卡片式「胶囊单选」：标题（+ 选中说明）+ 一排胶囊，直接点胶囊改值，不再弹列表对话框。
 * 与剪切板条数、保留时间用的是同一套胶囊样式。
 */
open class CardSegmentedListPreference @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : ListPreference(context, attrs, defStyleAttr), ICardPreferenceItem {

    override var isFirstInGroup: Boolean = false
    override var isLastInGroup: Boolean = false

    /** 胶囊上的短标签（entries 可能写得很长，胶囊放不下）；为空时直接用 entries */
    var chipLabels: Array<CharSequence>? = null

    /** 每行最多几个胶囊，0 = 跟着宽度自动折行 */
    var maxChipsPerRow: Int = 0

    init {
        layoutResource = R.layout.sdk_item_preference_card_single
        isIconSpaceReserved = false
        isSingleLineTitle = false
    }

    /** 整行不响应点击，改值只认胶囊，避免误触 */
    override fun onClick() = Unit

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        bindCardViewHolder(holder, this)

        val inline = holder.findViewById(R.id.inline_expand_container) as? LinearLayout ?: return
        inline.removeAllViews()

        val labels = chipLabels?.toList() ?: entries?.toList().orEmpty()
        val values = entryValues?.toList().orEmpty()
        if (labels.isEmpty() || values.isEmpty()) {
            inline.isVisible = false
            return
        }

        inline.isVisible = true
        val selectedIndex = values.indexOf(value).let { if (it < 0) 0 else it }
        val row = CapsuleSegmentUi.build(
            context = context,
            labels = labels,
            selectedIndex = selectedIndex,
            enabled = isEnabled,
            maxColumns = maxChipsPerRow,
            onSelect = { index ->
                values.getOrNull(index)?.toString()?.let { newValue ->
                    if (callChangeListener(newValue)) value = newValue
                }
            }
        )
        inline.addView(row)
    }
}
