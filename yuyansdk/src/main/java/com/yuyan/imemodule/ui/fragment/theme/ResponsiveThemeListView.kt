
package com.yuyan.imemodule.ui.fragment.theme

import android.content.Context
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import splitties.dimensions.dp
import kotlin.math.max

class ResponsiveThemeListView(context: Context) : RecyclerView(context) {

    // 每行排 3 个主题，比原来的 2 个更紧凑
    var itemWidth = dp(ThemeListAdapter.ITEM_WIDTH_DP)
    var itemHeight = dp(ThemeListAdapter.ITEM_HEIGHT_DP)
    var minMargin = dp(10)

    private lateinit var grid: GridLayoutManager

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0) return
        val spanCount = max(1, estimateSpanCount(w))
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
            addItemDecoration(ThemeListItemDecoration(itemWidth, spanCount))
        } else {
            grid.spanCount = spanCount
            invalidateItemDecorations()
        }
    }

    /** 主题列表的分组标题占满整行；其它列表（比如复制内置主题弹窗）保持原样 */
    private fun isFullSpanItem(position: Int): Boolean {
        val listAdapter = adapter as? ThemeListAdapter ?: return false
        if (position < 0 || position >= listAdapter.itemCount) return false
        return listAdapter.isFullSpanItem(position)
    }

    private fun estimateSpanCount(width: Int) = (width - minMargin) / (itemWidth + minMargin)
}
