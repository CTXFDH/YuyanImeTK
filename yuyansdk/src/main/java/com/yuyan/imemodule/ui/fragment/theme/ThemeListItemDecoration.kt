
package com.yuyan.imemodule.ui.fragment.theme

import android.graphics.Rect
import android.view.View
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

/**
 * 主题网格的统一间距：每张卡片在自己的列里居中，横向、纵向留白完全一致。
 */
class ThemeListItemDecoration(val itemWidth: Int, val spanCount: Int) :
    RecyclerView.ItemDecoration() {
    override fun getItemOffsets(
        outRect: Rect,
        view: View,
        parent: RecyclerView,
        state: RecyclerView.State
    ) {
        val lm = parent.layoutManager as? GridLayoutManager ?: return
        val adapter = parent.adapter ?: return
        val position = parent.getChildAdapterPosition(view)
        if (position < 0 || position >= adapter.itemCount) return

        val columnWidth = parent.width / spanCount
        val inset = ((columnWidth - itemWidth) / 2).coerceAtLeast(0)

        val isFullSpan = lm.spanCount > 1 &&
            lm.spanSizeLookup.getSpanSize(position) == lm.spanCount
        if (isFullSpan) {
            // 分组标题：左右跟卡片对齐，上间距大一些，下间距和卡片间距一致
            outRect.set(inset, inset * 3, 0, inset)
            return
        }
        outRect.set(inset, inset, 0, inset)
    }
}
