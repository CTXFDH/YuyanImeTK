
package com.yuyan.imemodule.ui.fragment.theme

import android.view.ViewGroup
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.yuyan.imemodule.data.theme.Theme
import com.yuyan.imemodule.data.theme.ThemeManager
import splitties.views.dsl.core.Ui

abstract class ThemeListAdapter : RecyclerView.Adapter<ThemeListAdapter.ViewHolder>() {
    class ViewHolder(val ui: Ui) : RecyclerView.ViewHolder(ui.root)

    /** 列表项：分组标题 / 具体主题 */
    private sealed class Item {
        /** [addAction] 为 true 时标题右侧带「新增主题」入口 */
        data class Section(val title: String, val addAction: Boolean = false) : Item()
        data class Entry(val theme: Theme) : Item()
    }

    private val items = mutableListOf<Item>()

    private var activeIndex = -1
    private var lightIndex = -1
    private var darkIndex = -1

    private fun itemAt(position: Int) = items.getOrNull(position)

    private fun positionOf(theme: Theme?): Int {
        if (theme == null) return -1
        return items.indexOfFirst { it is Item.Entry && it.theme.name == theme.name }
    }

    /** 用户主题区的第一格（「我的主题」标题之后） */
    private fun userSectionInsertIndex(): Int {
        val sectionIndex = items.indexOfFirst { it is Item.Section && it.addAction }
        return if (sectionIndex == -1) 0 else sectionIndex + 1
    }

    fun setThemes(themes: List<Theme>) {
        items.clear()
        val userThemes = themes.filterNot { ThemeManager.isBuiltinTheme(it.name) }
        val builtinThemes = themes.filter { ThemeManager.isBuiltinTheme(it.name) }

        items.add(Item.Section("我的主题 · ${userThemes.size}", addAction = true))
        userThemes.forEach { items.add(Item.Entry(it)) }
        if (builtinThemes.isNotEmpty()) {
            items.add(Item.Section("内置主题 · ${builtinThemes.size}"))
            builtinThemes.forEach { items.add(Item.Entry(it)) }
        }

        activeIndex = -1
        lightIndex = -1
        darkIndex = -1
        notifyDataSetChanged()
    }

    fun setSelectedThemes(active: Theme, light: Theme? = null, dark: Theme? = null) {
        val newActive = positionOf(active)
        val newLight = positionOf(light)
        val newDark = positionOf(dark)
        val changed = linkedSetOf(activeIndex, newActive, lightIndex, newLight, darkIndex, newDark)
        activeIndex = newActive
        lightIndex = newLight
        darkIndex = newDark
        changed.filter { it >= 0 && it < items.size }.forEach { notifyItemChanged(it) }
    }

    fun prependTheme(it: Theme) {
        val insertAt = userSectionInsertIndex()
        items.add(insertAt, Item.Entry(it))
        activeIndex = shiftedByInsert(activeIndex, insertAt)
        lightIndex = shiftedByInsert(lightIndex, insertAt)
        darkIndex = shiftedByInsert(darkIndex, insertAt)
        notifyItemInserted(insertAt)
    }

    fun removeTheme(name: String) {
        val index = items.indexOfFirst { it is Item.Entry && it.theme.name == name }
        if (index == -1) return
        items.removeAt(index)
        activeIndex = shiftedByRemove(activeIndex, index)
        lightIndex = shiftedByRemove(lightIndex, index)
        darkIndex = shiftedByRemove(darkIndex, index)
        notifyItemRemoved(index)
    }

    fun replaceTheme(theme: Theme) {
        val index = items.indexOfFirst { it is Item.Entry && it.theme.name == theme.name }
        if (index != -1) {
            items[index] = Item.Entry(theme)
            notifyItemChanged(index)
        } else {
            prependTheme(theme)
        }
    }

    private fun shiftedByInsert(index: Int, insertAt: Int) =
        if (index >= insertAt) index + 1 else index

    private fun shiftedByRemove(index: Int, removedAt: Int) = when {
        index == -1 -> -1
        index > removedAt -> index - 1
        index == removedAt -> -1
        else -> index
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val ui: Ui = when (viewType) {
            SECTION -> ThemeSectionHeaderUi(parent.context)
            THEME -> ThemeThumbnailUi(parent.context)
            else -> throw IllegalArgumentException(INVALID_TYPE + viewType)
        }
        val holder = ViewHolder(ui)
        if (viewType == SECTION) {
            holder.itemView.layoutParams = GridLayoutManager.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        return holder
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        when (val item = itemAt(position)) {
            is Item.Section -> (holder.ui as ThemeSectionHeaderUi).apply {
                setTitle(item.title)
                if (item.addAction) {
                    setAction("＋ 新增主题") { onAddNewTheme() }
                } else {
                    setAction(null, null)
                }
            }
            is Item.Entry -> (holder.ui as ThemeThumbnailUi).apply {
                val theme = item.theme
                setTheme(theme)
                val isLight = (position == lightIndex)
                val isDark = (position == darkIndex)
                val state = when {
                    isLight && isDark -> ThemeThumbnailUi.State.Selected
                    isLight -> ThemeThumbnailUi.State.LightMode
                    isDark -> ThemeThumbnailUi.State.DarkMode
                    position == activeIndex -> ThemeThumbnailUi.State.Selected
                    else -> ThemeThumbnailUi.State.Normal
                }
                setChecked(state)
                root.setOnClickListener {
                    onSelectTheme(theme)
                }
                // 所有主题都允许编辑/导出；内置主题编辑时会先转成可保存的自定义副本
                onExportClick = { onExportTheme(theme) }
                editButton.setOnClickListener { onEditTheme(theme) }
            }
            null -> Unit
        }
    }

    override fun getItemCount() = items.size

    override fun getItemViewType(position: Int) = when (itemAt(position)) {
        is Item.Section -> SECTION
        is Item.Entry -> THEME
        null -> throw IllegalArgumentException(INVALID_TYPE + position)
    }

    /** 分组标题需要占满整行 */
    fun isFullSpanItem(position: Int) = itemAt(position) is Item.Section

    abstract fun onAddNewTheme()

    abstract fun onSelectTheme(theme: Theme)

    abstract fun onEditTheme(theme: Theme)

    abstract fun onExportTheme(theme: Theme)

    companion object {
        const val THEME = 0
        const val SECTION = 1

        const val INVALID_TYPE = "Invalid ItemView Type: "
    }
}
