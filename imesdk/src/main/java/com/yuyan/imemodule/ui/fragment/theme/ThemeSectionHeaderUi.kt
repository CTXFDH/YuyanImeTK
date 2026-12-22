
package com.yuyan.imemodule.ui.fragment.theme

import android.content.Context
import android.graphics.Typeface
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.yuyan.imemodule.R
import splitties.dimensions.dp
import splitties.views.dsl.core.Ui

/**
 * 主题列表里的分组标题（比如「我的主题」「内置主题」），占据整行宽度。
 */
class ThemeSectionHeaderUi(override val ctx: Context) : Ui {

    private val titleView = TextView(ctx).apply {
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(ContextCompat.getColor(ctx, R.color.settings_title_text))
        setPadding(dp(10), dp(18), dp(10), dp(6))
        isClickable = false
    }

    override val root = titleView

    fun setTitle(title: String) {
        titleView.text = title
    }
}
