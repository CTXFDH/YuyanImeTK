package com.yuyan.imemodule.utils

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.preference.ListPreference
import androidx.preference.PreferenceViewHolder
import com.yuyan.imemodule.R

/**
 * 胶囊单选段（分段控件）的统一观感：
 * 一排真正圆头的胶囊，选中项用主题绿描边 + 淡绿底 + 加粗，未选中是浅灰底。
 *
 * 剪切板条数、全键双拼方案、联想模式、模糊风格……所有「几个档位里挑一个」的设置都走这里，
 * 选项收在设置项里，点一下才展开，展开后也不弹列表，直接点胶囊改值。
 */
object CapsuleSegmentUi {

    const val CHIP_TEXT_SIZE = 13.5f

    /** 胶囊高度，也是圆角半径的两倍：圆角取一半 = 真正的胶囊圆头 */
    private const val CHIP_HEIGHT_DP = 40
    private const val CHIP_PADDING_H_DP = 10
    private const val GAP_DP = 8
    private const val TOP_MARGIN_DP = 12

    /**
     * 生成整块胶囊区：按每行格数切行，行内等宽，最后一行不足时用透明占位补齐，
     * 保证所有胶囊一样宽、边缘对齐。
     *
     * [wrapContentWidth] 为 true 时胶囊宽度随文字内容自适应（不等宽），文字保持统一字号、不自动缩放。
     * [rowColumnCounts] 显式指定每行格数（如第一行 2、第二行 3）；为空时按 [maxColumns] 统一列数。
     */
    fun build(
        context: Context,
        labels: List<CharSequence>,
        selectedIndex: Int,
        enabled: Boolean,
        maxColumns: Int = 0,
        wrapContentWidth: Boolean = false,
        rowColumnCounts: List<Int>? = null,
        rowWeights: List<Float>? = null,
        onSelect: ((Int) -> Unit)? = null
    ): LinearLayout {
        val gap = DevicesUtils.dip2px(GAP_DP)
        val height = DevicesUtils.dip2px(CHIP_HEIGHT_DP)

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = DevicesUtils.dip2px(TOP_MARGIN_DP) }
        }

        // 切行：显式每行格数优先；否则统一列数 chunked。weight 为该行每个胶囊占的份数。
        data class RowSpec(val cols: Int, val weight: Float, val labels: List<CharSequence>)
        val defaultCols = columnsOf(labels.size, maxColumns)
        val rowSpecs: List<RowSpec> = run {
            if (rowColumnCounts.isNullOrEmpty()) {
                labels.chunked(defaultCols).map { RowSpec(defaultCols, 1f, it) }
            } else {
                val specs = mutableListOf<RowSpec>()
                var cursor = 0
                var rowIndex = 0
                rowColumnCounts.filter { it > 0 }.forEach { n ->
                    if (cursor >= labels.size) return@forEach
                    val end = minOf(cursor + n, labels.size)
                    val slice = labels.subList(cursor, end)
                    cursor = end
                    val w = rowWeights?.getOrNull(rowIndex) ?: 1f
                    specs.add(RowSpec(n, w, slice))
                    rowIndex++
                }
                specs
            }
        }

        var baseIndex = 0
        rowSpecs.forEachIndexed { rowIndex, spec ->
            val rowLabels = spec.labels
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    height
                ).apply { if (rowIndex > 0) topMargin = gap }
            }

            rowLabels.forEachIndexed { indexInRow, label ->
                val index = baseIndex + indexInRow
                val chip = TextView(context).apply {
                    text = label
                    textSize = CHIP_TEXT_SIZE
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setPadding(
                        DevicesUtils.dip2px(CHIP_PADDING_H_DP),
                        0,
                        DevicesUtils.dip2px(CHIP_PADDING_H_DP),
                        0
                    )
                    layoutParams = if (wrapContentWidth) {
                        LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.MATCH_PARENT
                        ).apply { if (indexInRow > 0) marginStart = gap }
                    } else {
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, spec.weight).apply {
                            if (indexInRow > 0) marginStart = gap
                        }
                    }
                    isClickable = onSelect != null && enabled
                    isFocusable = onSelect != null && enabled
                }
                // 等宽模式下字数多的胶囊自动缩一点字，别被裁成省略号；自适应模式字号统一不缩
                if (!wrapContentWidth) {
                    androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                        chip, 9, CHIP_TEXT_SIZE.toInt() + 1, 1, android.util.TypedValue.COMPLEX_UNIT_SP
                    )
                }
                if (onSelect != null) {
                    chip.setOnClickListener { if (enabled) onSelect(index) }
                }
                styleChip(chip, index == selectedIndex, enabled)
                row.addView(chip)
            }

            // 最后一行不满：补透明占位，份数与本行胶囊一致，保持格宽对齐
            repeat(spec.cols - rowLabels.size) { spacerIndex ->
                row.addView(TextView(context).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, spec.weight).apply {
                        if (rowLabels.isNotEmpty() || spacerIndex > 0) marginStart = gap
                    }
                })
            }
            baseIndex += rowLabels.size
            container.addView(row)
        }
        return container
    }

    /** 每行放几个：优先用调用方指定的上限，否则按档位数量挑一个不会挤成一条的排布 */
    private fun columnsOf(count: Int, maxColumns: Int): Int {
        if (count <= 0) return 1
        if (maxColumns > 0) return minOf(maxColumns, count)
        return when {
            count <= 4 -> count
            count <= 6 -> 3
            else -> 4
        }
    }

    /** 选中态：绿描边 + 淡绿底 + 加粗；[enabled] 为 false 时（依赖的开关关掉）整排统一灰底灰字 */
    fun styleChip(chip: TextView, selected: Boolean, enabled: Boolean) {
        val context = chip.context
        val density = context.resources.displayMetrics.density
        val isSelected = selected && enabled

        chip.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            // 圆角 = 高度的一半，左右两端是完整的半圆，真胶囊形状
            cornerRadius = CHIP_HEIGHT_DP * density / 2f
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
 * 卡片式「胶囊单选」：标题（+ 当前选中项说明）常显，胶囊档位默认收起，点一下整行才展开；
 * 展开后直接点胶囊改值，不再弹列表对话框。与剪切板条数、保留时间用的是同一套胶囊样式。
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

    /** 每行最多几个胶囊，0 = 按档位数量自动排 */
    var maxChipsPerRow: Int = 0

    /** 显式指定每行格数（如第一行 2、第二行 3）；为空时按 [maxChipsPerRow] 统一列数 */
    var chipRowColumns: List<Int>? = null

    /** 每行每个胶囊占的份数（对应 [chipRowColumns]）；为空时每行等权 1 */
    var chipRowWeights: List<Float>? = null

    /** 胶囊宽度随文字内容自适应（不等宽），文字保持统一字号；默认等宽 */
    var wrapChips: Boolean = false

    /** 常驻展开：胶囊常显，整行点击不再收起；点哪个胶囊一次切换到位 */
    var persistentExpanded: Boolean = false

    private val prefKey: String get() = key ?: title?.toString() ?: ""

    /** 档位是否展开：默认收起，点整行展开；选完值保持展开，方便接着比 */
    var isExpanded: Boolean
        get() = persistentExpanded || (CardPreferenceStyler.expandedStates[prefKey] ?: false)
        set(value) { CardPreferenceStyler.expandedStates[prefKey] = value }

    init {
        layoutResource = R.layout.sdk_item_preference_card_single
        isIconSpaceReserved = false
        isSingleLineTitle = false
    }

    /** 点整行 = 展开 / 收起；改值只认展开后的胶囊 */
    override fun onClick() {
        if (persistentExpanded) return
        isExpanded = !isExpanded
        notifyChanged()
    }

    /** 外部改完 entries / entryValues / chipLabels 后调用，让胶囊重新绑定 */
    fun refreshSlots() {
        notifyChanged()
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        bindCardViewHolder(holder, this)

        // 常驻展开模式：整行不响应点击，点击只归下面的胶囊，避免整行 performClick 与胶囊竞争导致要点两次。
        if (persistentExpanded) {
            holder.findViewById(R.id.card_item_root)?.setOnClickListener(null)
            holder.findViewById(R.id.card_item_content)?.setOnClickListener(null)
        }

        val labels = chipLabels?.toList() ?: entries?.toList().orEmpty()
        val values = entryValues?.toList().orEmpty()
        val selectedIndex = values.indexOf(value).let { if (it < 0) 0 else it }

        // 收起时也得知道现在选的是哪个：没写说明文案的项，用当前档位的完整名称当说明
        val summaryView = holder.findViewById(android.R.id.summary) as? TextView
        if (summaryView != null && summary.isNullOrEmpty()) {
            val currentLabel = entries?.getOrNull(selectedIndex)?.toString()
            if (!currentLabel.isNullOrEmpty()) {
                summaryView.text = currentLabel
                summaryView.isVisible = true
            }
        }

        val arrowRight = holder.findViewById(R.id.arrow_right) as? android.widget.ImageView
        if (arrowRight != null) {
            if (persistentExpanded) {
                arrowRight.isVisible = false
            } else {
                arrowRight.isVisible = true
                arrowRight.animate().rotation(if (isExpanded) 90f else 0f).setDuration(150).start()
            }
        }

        val inline = holder.findViewById(R.id.inline_expand_container) as? LinearLayout ?: return
        inline.removeAllViews()

        if (labels.isEmpty() || values.isEmpty() || !isExpanded) {
            inline.isVisible = false
            return
        }

        inline.isVisible = true
        inline.addView(
            CapsuleSegmentUi.build(
                context = context,
                labels = labels,
                selectedIndex = selectedIndex,
                enabled = isEnabled,
                maxColumns = maxChipsPerRow,
                wrapContentWidth = wrapChips,
                rowColumnCounts = chipRowColumns,
                rowWeights = chipRowWeights,
                onSelect = { index ->
                    values.getOrNull(index)?.toString()?.let { newValue ->
                        if (callChangeListener(newValue)) value = newValue
                    }
                }
            )
        )
    }
}
