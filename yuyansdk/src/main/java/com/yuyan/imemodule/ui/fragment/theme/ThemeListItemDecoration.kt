
package com.yuyan.imemodule.ui.fragment.theme

import android.graphics.Rect
import android.view.View
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.ceil

class ThemeListItemDecoration(val itemWidth: Int, val spanCount: Int) :
    RecyclerView.ItemDecoration() {
    override fun getItemOffsets(
        outRect: Rect,
        view: View,
        parent: RecyclerView,
        state: RecyclerView.State
    ) {
        val columnWidth = parent.width / spanCount
        val offset = (parent.width - itemWidth * spanCount) / (spanCount + 1)
        val halfOffset = offset / 2
        val position = parent.getChildAdapterPosition(view)
        val rowCount = parent.adapter?.run { ceil(itemCount / spanCount.toFloat()).toInt() } ?: -1
        val lm = parent.layoutManager as? GridLayoutManager
        val isFullSpan = lm != null && lm.spanCount > 1 && lm.spanSizeLookup.getSpanSize(position) == lm.spanCount
        if (isFullSpan) {
            // 分组标题占满整行，只留左右边距和一个较大的上间距
            outRect.set(halfOffset, offset, halfOffset, 0)
            return
        }
        val n = position % spanCount

        when (parent.layoutDirection) {
            View.LAYOUT_DIRECTION_LTR -> {
                outRect.set(
                    (n + 1) * offset + n * (itemWidth - columnWidth),
                    if (position < spanCount) offset else halfOffset,
                    0, // (n + 1) * (columnWidth - itemWidth - offset)
                    if (position / spanCount == rowCount - 1) offset else halfOffset
                )
            }
            View.LAYOUT_DIRECTION_RTL -> {
                outRect.set(
                    0,
                    if (position < spanCount) offset else halfOffset,
                    (n + 1) * offset + n * (itemWidth - columnWidth),
                    if (position / spanCount == rowCount - 1) offset else halfOffset
                )
            }
        }
    }
}
