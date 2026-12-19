
package com.yuyan.imemodule.ui.fragment.theme

import android.content.Context
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import splitties.dimensions.dp
import kotlin.math.max
import kotlin.math.min

class ResponsiveThemeListView(context: Context) : RecyclerView(context) {

    companion object {
        /** 主题卡片每行固定 3 个；屏幕不够宽时缩小卡片，而不是退回 2 列 */
        const val TARGET_COLUMNS = 3
        /** 卡片宽度下限，太窄就不缩放（仅极端窄屏才会生效） */
        private const val MIN_ITEM_WIDTH_DP = 88
    }

    // 主题卡片实际尺寸：默认 120×74dp，屏幕排不下 3 列时按比例收窄
    var itemWidth = dp(ThemeListAdapter.ITEM_WIDTH_DP)
        private set
    var itemHeight = dp(ThemeListAdapter.ITEM_HEIGHT_DP)
        private set
    var minMargin = dp(10)

    /** 期望的列数：主题页固定 3 列；主题选择弹窗沿用原来的 2 列 */
    var targetColumns = TARGET_COLUMNS

    /** Adapter 创建 ViewHolder 时用它给卡片定尺寸，保证与这里算出的列宽一致 */
    val cardWidthPx: Int get() = itemWidth
    val cardHeightPx: Int get() = itemHeight

    private lateinit var grid: GridLayoutManager
    private var decoration: ThemeListItemDecoration? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0) return

        val preferredWidth = dp(ThemeListAdapter.ITEM_WIDTH_DP)
        // 先按目标列数反算每列可用宽度，取不超过设计值的那一个
        val columns = max(1, targetColumns)
        val fitWidth = (w - minMargin) / columns - minMargin
        val newWidth = min(preferredWidth, max(fitWidth, dp(MIN_ITEM_WIDTH_DP)))
        // 高度随宽度等比缩放，保持卡片原来的观感
        val newHeight = (newWidth.toFloat() * ThemeListAdapter.ITEM_HEIGHT_DP /
            ThemeListAdapter.ITEM_WIDTH_DP).toInt()
        val sizeChanged = newWidth != itemWidth || newHeight != itemHeight
        itemWidth = newWidth
        itemHeight = newHeight

        val spanCount = max(1, (w - minMargin) / (itemWidth + minMargin))
        if (!this::grid.isInitialized) {
            grid = object : GridLayoutManager(context, spanCount) {
                override fun generateDefaultLayoutParams() = LayoutParams(itemWidth, itemHeight)
            }.apply {
                spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                    override fun getSpanSize(position: Int): Int =
                        if (isFullSpanItem(position)) spanCount else 1
                }
            }
            layoutManager = grid
            decoration = ThemeListItemDecoration(itemWidth, spanCount).also { addItemDecoration(it) }
        } else {
            grid.spanCount = spanCount
            decoration?.itemWidth = itemWidth
            decoration?.spanCount = spanCount
            invalidateItemDecorations()
            // 卡片尺寸变了，已创建的卡片要按新尺寸重建一次
            if (sizeChanged) {
                post { adapter?.notifyDataSetChanged() }
            }
        }
    }

    /** 主题列表的分组标题占满整行；其它列表（比如复制内置主题弹窗）保持原样 */
    private fun isFullSpanItem(position: Int): Boolean {
        val listAdapter = adapter as? ThemeListAdapter ?: return false
        if (position < 0 || position >= listAdapter.itemCount) return false
        return listAdapter.isFullSpanItem(position)
    }
}
