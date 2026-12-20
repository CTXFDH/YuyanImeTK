package com.yuyan.imemodule.ui.fragment

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.yuyan.imemodule.R
import com.yuyan.imemodule.adapter.PrefixSettingsAdapter
import com.yuyan.imemodule.application.Launcher
import com.yuyan.imemodule.data.theme.ThemeManager.activeTheme
import com.yuyan.imemodule.database.DataBaseKT
import com.yuyan.imemodule.database.entry.SideSymbol
import com.yuyan.imemodule.utils.DevicesUtils
import com.yuyan.imemodule.keyboard.KeyboardManager
import com.yuyan.imemodule.libs.recyclerview.SwipeMenu
import com.yuyan.imemodule.libs.recyclerview.SwipeMenuBridge
import com.yuyan.imemodule.libs.recyclerview.SwipeMenuItem
import com.yuyan.imemodule.libs.recyclerview.SwipeRecyclerView
import com.yuyan.imemodule.libs.recyclerview.touch.OnItemMoveListener
import splitties.dimensions.dp
import splitties.views.dsl.core.add
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.textView
import splitties.views.dsl.core.wrapContent
import java.util.Collections

class PrefixSettingsFragment(type:String) : Fragment(){
    private var  mType = "pinyin"
    private var  datas:MutableList<SideSymbol>
    private var mAdapter:PrefixSettingsAdapter
    private lateinit var mRVSymbolsView: SwipeRecyclerView
    init {
        mType = type
        datas = if(type == "pinyin")DataBaseKT.instance.sideSymbolDao().getAllSideSymbolPinyin().toMutableList() else DataBaseKT.instance.sideSymbolDao().getAllSideSymbolNumber().toMutableList()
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

    /** 列表最下方那个加号：末尾加一组 */
    private fun addSymbol() {
        datas.add(SideSymbol("", "", type = mType))
        val pos = datas.size - 1
        mAdapter.notifyItemInserted(pos)
        // 拖动 / 增删后序号要重排，否则会出现 1、5、2、3、4 这种错位
        mAdapter.notifyItemRangeChanged(0, mAdapter.itemCount)
        (mRVSymbolsView.layoutManager as? LinearLayoutManager)?.scrollToPosition(pos)
        persist()
    }

    override fun onResume() {
        super.onResume()
        (activity as AppCompatActivity).supportActionBar?.setTitle(R.string.setting_ime_prefixs)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View = with(requireContext()) {
        val header = LinearLayout(Launcher.instance.context).apply {
            gravity = Gravity.CENTER_VERTICAL
            // 序号列：宽度跟每一行固定死的 36dp 对齐
            add(textView {
                gravity = Gravity.CENTER
                background = null
                text = context.getString(R.string.skb_prefix_index_tips)
                setTextColor(activeTheme.keyTextColor)
            }, lParams(width = dp(36), height = wrapContent))
            add(textView {
                gravity = Gravity.CENTER
                background = null
                text = context.getString(R.string.skb_prefix_show_tips)
                setTextColor(activeTheme.keyTextColor)
            }, lParams(width = 0, weight = 1f){
                setMargins(dp(10), 0, dp(10), 0)
            })

            add(textView {
                gravity = Gravity.CENTER
                background = null
                text = context.getString(R.string.skb_prefix_commit_tips)
                setTextColor(activeTheme.keyTextColor)
            }, lParams(width = 0, weight = 1f){
                setMargins(dp(10), 0, dp(10), 0)
            })

            add(textView {
                gravity = Gravity.CENTER
                background = null
                text = context.getString(R.string.skb_prefix_sort_tips)
                setTextColor(activeTheme.keyTextColor)
            }, lParams(width = 0, weight = 1f))
        }

        val mItemMoveListener: OnItemMoveListener = object :
            OnItemMoveListener {
            override fun onItemMove(srcHolder: RecyclerView.ViewHolder, targetHolder: RecyclerView.ViewHolder): Boolean {
                val fromPosition = srcHolder.bindingAdapterPosition
                val toPosition = targetHolder.bindingAdapterPosition
                if(fromPosition < 0 || fromPosition >= datas.size) return false
                if(toPosition < 0 || toPosition >= datas.size) return false
                Collections.swap(datas, fromPosition, toPosition)
                mAdapter.notifyItemMoved(fromPosition, toPosition)
                // 行是跟着 view 一起挪的，序号/内容得重绑一次，否则序号还是旧位置
                mAdapter.notifyItemRangeChanged(0, mAdapter.itemCount)
                persist()
                return true
            }
            override fun onItemDismiss(srcHolder: RecyclerView.ViewHolder?) {
            }
        }

        val mRVSymbolsView = SwipeRecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context)
            setLongPressDragEnabled(true)
            setOnItemLongClickListener{ _, _ ->
              DevicesUtils.tryVibrate(this)
            }
            setOnItemMoveListener(mItemMoveListener)
        }
        this@PrefixSettingsFragment.mRVSymbolsView = mRVSymbolsView
        mRVSymbolsView.setSwipeMenuCreator{ _: SwipeMenu, rightMenu: SwipeMenu, _: Int ->
            val deleteItem = SwipeMenuItem(context).apply {
                setImage(R.drawable.ic_menu_delete)
            }
            rightMenu.addMenuItem(deleteItem)
        }
        mRVSymbolsView.setOnItemMenuClickListener { menuBridge: SwipeMenuBridge, position: Int ->
            menuBridge.closeMenu()
            if(menuBridge.position == 0 && position < datas.size) {
                datas.removeAt(position)
                mAdapter.notifyItemRemoved(position)
                mAdapter.notifyItemRangeChanged(0, mAdapter.itemCount)
                persist()
            }
        }
        mRVSymbolsView.setAdapter(mAdapter)

        // 右上角的「新增」去掉了，改到列表最下面：排序手柄那一列下面放一个加号
        val addRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            setOnClickListener { addSymbol() }
            add(View(context), lParams(width = dp(36), height = 1))
            add(View(context), lParams(width = 0, weight = 1f, height = 1))
            add(View(context), lParams(width = 0, weight = 1f, height = 1))
            add(textView {
                gravity = Gravity.CENTER
                text = "+"
                textSize = 26f
                setTextColor(activeTheme.keyTextColor)
            }, lParams(width = 0, weight = 1f, height = matchParent))
        }

        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            add(header, lParams(width = matchParent, height = wrapContent) {
                setMargins(0, dp(20), 0, dp(0))
            })
            add(mRVSymbolsView, lParams(width = matchParent, height = 0, weight = 1f))
            add(addRow, lParams(width = matchParent, height = dp(60)) {
                setMargins(0, dp(4), 0, dp(12))
            })
        }
    }

    override fun onPause() {
        super.onPause()
        persist()
        KeyboardManager.instance.clearKeyboard()
    }
}