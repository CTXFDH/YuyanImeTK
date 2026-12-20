package com.yuyan.imemodule.ui.fragment

import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.yuyan.imemodule.R
import com.yuyan.imemodule.adapter.PrefixSettingsAdapter
import com.yuyan.imemodule.application.Launcher
import com.yuyan.imemodule.data.theme.ThemeManager.activeTheme
import com.yuyan.imemodule.database.DataBaseKT
import com.yuyan.imemodule.database.entry.SideSymbol
import com.yuyan.imemodule.keyboard.KeyboardManager
import com.yuyan.imemodule.libs.recyclerview.SwipeMenu
import com.yuyan.imemodule.libs.recyclerview.SwipeMenuBridge
import com.yuyan.imemodule.libs.recyclerview.SwipeMenuItem
import com.yuyan.imemodule.libs.recyclerview.SwipeRecyclerView
import com.yuyan.imemodule.libs.recyclerview.touch.OnItemMoveListener
import com.yuyan.imemodule.utils.DevicesUtils
import splitties.dimensions.dp
import splitties.views.dsl.core.add
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.textView
import splitties.views.dsl.core.wrapContent
import java.util.Collections

/**
 * 侧边栏符号设置。
 * 观感对齐整个设置页：白色圆角卡片、灰阶小标题、浅色圆角输入框、点阵拖动柄。
 * 序号单独画在列表左侧的固定图层里，拖动排序时它不动，只有符号内容换位。
 */
class PrefixSettingsFragment(type: String) : Fragment() {
    private var mType = "pinyin"
    private var datas: MutableList<SideSymbol>
    private var mAdapter: PrefixSettingsAdapter
    private lateinit var mRVSymbolsView: SwipeRecyclerView
    private var mListBox: FrameLayout? = null
    private var mCard: LinearLayout? = null
    private var mRoot: FrameLayout? = null
    private var mHeader: View? = null
    private var mRowHeight = 0
    private val mIndexColumn by lazy { IndexColumnView(Launcher.instance.context) }

    init {
        mType = type
        datas = if (type == "pinyin")
            DataBaseKT.instance.sideSymbolDao().getAllSideSymbolPinyin().toMutableList()
        else
            DataBaseKT.instance.sideSymbolDao().getAllSideSymbolNumber().toMutableList()
        mAdapter = PrefixSettingsAdapter(datas, mType)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
    }

    /** 改完立刻落库：预览图直接读数据库，不马上写库预览里的顺序不会跟着变 */
    private fun persist() {
        runCatching {
            DataBaseKT.instance.sideSymbolDao().deleteAll(mType)
            DataBaseKT.instance.sideSymbolDao().insertAll(datas.filter { it.symbolKey.isNotBlank() })
            DataBaseKT.invalidateSideSymbolsCache()
        }
        parentFragmentManager.setFragmentResult(SidebarSymbolFragment.KEY_SYMBOLS_CHANGED, Bundle())
    }

    /** 卡片底部那个加号：末尾加一组 */
    private fun addSymbol() {
        datas.add(SideSymbol("", "", type = mType))
        val pos = datas.size - 1
        mAdapter.notifyItemInserted(pos)
        mAdapter.notifyItemRangeChanged(0, mAdapter.itemCount)
        mIndexColumn.count = datas.size
        mIndexColumn.invalidate()
        applyListHeight()
        (mRVSymbolsView.layoutManager as? LinearLayoutManager)?.scrollToPosition(pos)
        mRVSymbolsView.post {
            mIndexColumn.offsetY = mRVSymbolsView.computeVerticalScrollOffset()
            mIndexColumn.invalidate()
        }
        persist()
    }

    override fun onResume() {
        super.onResume()
        (activity as AppCompatActivity).supportActionBar?.setTitle(R.string.setting_ime_prefixs)
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = with(requireContext()) {
        val labelColor = ContextCompat.getColor(this, R.color.settings_summary_text)
        val titleColor = ContextCompat.getColor(this, R.color.settings_title_text)
        val accentColor = ContextCompat.getColor(this, R.color.settings_icon_tint)

        // 表头：灰阶小字，跟设置页分组标题一个层级
        val header = LinearLayout(Launcher.instance.context).apply {
            gravity = Gravity.CENTER_VERTICAL
            add(sectionLabel(labelColor, getString(R.string.skb_prefix_index_tips)),
                lParams(width = dp(32), height = wrapContent))
            add(sectionLabel(labelColor, getString(R.string.skb_prefix_show_tips)),
                lParams(width = 0, weight = 1f, height = wrapContent) { setMargins(0, 0, dp(8), 0) })
            add(sectionLabel(labelColor, getString(R.string.skb_prefix_commit_tips)),
                lParams(width = 0, weight = 1f, height = wrapContent))
            add(sectionLabel(labelColor, getString(R.string.skb_prefix_sort_tips)),
                lParams(width = dp(44), height = wrapContent))
        }

        val mItemMoveListener: OnItemMoveListener = object : OnItemMoveListener {
            override fun onItemMove(srcHolder: RecyclerView.ViewHolder, targetHolder: RecyclerView.ViewHolder): Boolean {
                val fromPosition = srcHolder.bindingAdapterPosition
                val toPosition = targetHolder.bindingAdapterPosition
                if (fromPosition < 0 || fromPosition >= datas.size) return false
                if (toPosition < 0 || toPosition >= datas.size) return false
                Collections.swap(datas, fromPosition, toPosition)
                mAdapter.notifyItemMoved(fromPosition, toPosition)
                mAdapter.notifyItemRangeChanged(0, mAdapter.itemCount)
                persist()
                return true
            }

            override fun onItemDismiss(srcHolder: RecyclerView.ViewHolder?) {}
        }

        val mRVSymbolsView = SwipeRecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context)
            setLongPressDragEnabled(true)
            // 只保留菜单侧滑（露出删除键），关掉 ItemTouchHelper 的整行滑出
            setSwipeEnabled(false)
            setOnItemLongClickListener { _, _ ->
                DevicesUtils.tryVibrate(this)
            }
            setOnItemMoveListener(mItemMoveListener)
            // 关掉增删/移动动画：行是一格一格跳过去的，序号列才不会跟着行滑走
            itemAnimator = null
            setBackgroundColor(Color.TRANSPARENT)
        }
        this@PrefixSettingsFragment.mRVSymbolsView = mRVSymbolsView
        mRVSymbolsView.setSwipeMenuCreator { _: SwipeMenu, rightMenu: SwipeMenu, _: Int ->
            val deleteItem = SwipeMenuItem(context).apply {
                setBackground(R.drawable.sdk_bg_swipe_delete)
                setImage(R.drawable.sdk_ic_delete_white)
                setWidth(dp(72))
                setHeight(dp(38))
            }
            rightMenu.addMenuItem(deleteItem)
        }
        mRVSymbolsView.setOnItemMenuClickListener { menuBridge: SwipeMenuBridge, position: Int ->
            menuBridge.closeMenu()
            if (menuBridge.position == 0 && position < datas.size) {
                datas.removeAt(position)
                mAdapter.notifyItemRemoved(position)
                mAdapter.notifyItemRangeChanged(0, mAdapter.itemCount)
                mIndexColumn.count = datas.size
                mIndexColumn.invalidate()
                applyListHeight()
                persist()
            }
        }
        mRVSymbolsView.setAdapter(mAdapter)

        // 行高固定，左侧序号图层才能一行一行对得上
        val rowHeight = dp(52)
        mAdapter.rowHeight = rowHeight
        mIndexColumn.rowHeight = rowHeight
        mIndexColumn.count = datas.size
        mIndexColumn.textColor = labelColor
        mRVSymbolsView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                mIndexColumn.offsetY = recyclerView.computeVerticalScrollOffset()
                mIndexColumn.invalidate()
            }
        })

        // 序号不进行里：单独一层盖在列表左侧，拖行排序时它一动不动
        val listBox = FrameLayout(this).apply {
            addView(mRVSymbolsView, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(mIndexColumn, FrameLayout.LayoutParams(dp(32), ViewGroup.LayoutParams.MATCH_PARENT))
        }
        mListBox = listBox
        mRowHeight = rowHeight

        // 右下角悬浮的绿色圆形加号按钮
        val fab = FrameLayout(this).apply {
            background = ContextCompat.getDrawable(context, R.drawable.sdk_bg_fab_circle)
            elevation = dp(6).toFloat()
            isClickable = true
            addView(ImageView(context).apply {
                setImageResource(R.drawable.sdk_ic_add)
                ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(Color.WHITE))
            }, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
            setOnClickListener { addSymbol() }
        }
        mHeader = header

        // 一张卡片装一个分组，和上面的「输入法 / 外观与交互」是同一套卡片样式
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(context, R.drawable.sdk_bg_settings_card_single)
            setPadding(dp(16), dp(8), dp(12), dp(6))
            add(header, lParams(width = matchParent, height = wrapContent) {
                setMargins(0, dp(2), 0, dp(4))
            })
            // 高度先按行数算好，避免首帧用错误高度导致列表自己滚了一截
            add(listBox, lParams(width = matchParent, height = datas.size * rowHeight))
        }
        mCard = card

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            add(card, lParams(width = matchParent, height = wrapContent) {
                setMargins(dp(16), dp(12), dp(16), dp(12))
            })
            // 操作提示放在卡片下面，表头就能保持干净（一列只放一个字）
            add(android.widget.TextView(context).apply {
                text = context.getString(R.string.skb_prefix_sort_hint)
                textSize = 11f
                setTextColor(labelColor)
                setPadding(dp(20), 0, dp(20), 0)
            }, lParams(width = matchParent, height = wrapContent))
            // 行少的时候列表只占自己那点高度，不留一大片空白
            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> applyListHeight() }
        }
        val root = FrameLayout(this).apply {
            addView(content, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(fab, FrameLayout.LayoutParams(dp(56), dp(56), Gravity.BOTTOM or Gravity.END).apply {
                rightMargin = dp(20)
                bottomMargin = dp(24)
            })
        }
        mRoot = root
        root.post { applyListHeight() }
        root
    }

    /** 分组小标题式文案 */
    private fun sectionLabel(color: Int, text: String): android.widget.TextView =
        android.widget.TextView(Launcher.instance.context).apply {
            gravity = Gravity.CENTER
            background = null
            this.text = text
            textSize = 12f
            setTextColor(color)
        }

    /** 列表高度 = 行数 × 行高，最多撑满卡片剩余空间（超了就在列表内部滚动） */
    private fun applyListHeight() {
        val root = mRoot ?: return
        val card = mCard ?: return
        val listBox = mListBox ?: return
        if (root.height == 0 || mRowHeight == 0) return
        val avail = root.height - card.dp(24) - card.paddingTop - card.paddingBottom -
            (mHeader?.height ?: 0) - card.dp(4)
        val desired = datas.size * mRowHeight
        val target = if (avail > 0) minOf(avail, desired) else desired
        if (listBox.height != target) {
            listBox.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, target
            )
        }
    }

    override fun onPause() {
        super.onPause()
        persist()
        KeyboardManager.instance.clearKeyboard()
    }

    /**
     * 固定序号图层：只按「第几行」画 1、2、3…，不看行里是什么符号。
     * 拖动排序时行会跟着手指走，这一层只跟着滚动偏移动，序号永远停在自己那一格。
     */
    class IndexColumnView(context: android.content.Context) : View(context) {
        var count = 0
        var rowHeight = 0
        var offsetY = 0
        var textColor = android.graphics.Color.BLACK
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = android.graphics.Paint.Align.CENTER
            textSize = android.util.TypedValue.applyDimension(
                android.util.TypedValue.COMPLEX_UNIT_SP, 13f, resources.displayMetrics
            )
        }

        override fun onDraw(canvas: android.graphics.Canvas) {
            super.onDraw(canvas)
            if (count <= 0 || rowHeight <= 0) return
            paint.color = textColor
            val cx = width / 2f
            val fm = paint.fontMetrics
            val baselineFix = -(fm.ascent + fm.descent) / 2f
            for (i in 0 until count) {
                val top = i * rowHeight - offsetY
                if (top > height || top + rowHeight < 0) continue
                canvas.drawText((i + 1).toString(), cx, top + rowHeight / 2f + baselineFix, paint)
            }
        }
    }
}

