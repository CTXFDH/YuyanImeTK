
package com.yuyan.imemodule.ui.fragment.theme

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.yuyan.imemodule.R
import splitties.dimensions.dp
import splitties.views.dsl.core.Ui

/**
 * 主题列表里的分组标题（比如「我的主题」「内置主题」），占据整行宽度。
 * 「我的主题」右侧再挂一个「＋ 新增主题」入口，省掉原来独占一格的卡片。
 */
class ThemeSectionHeaderUi(override val ctx: Context) : Ui {

    private val titleView = TextView(ctx).apply {
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(ContextCompat.getColor(ctx, R.color.settings_title_text))
        isClickable = false
    }

    private val actionView = TextView(ctx).apply {
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(ContextCompat.getColor(ctx, R.color.settings_title_text))
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), dp(4), dp(2), dp(4))
        visibility = View.GONE
        isClickable = true
        isFocusable = true
    }

    override val root = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), dp(18), dp(10), dp(6))
        addView(titleView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(actionView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(32)))
    }

    fun setTitle(title: String) {
        titleView.text = title
    }

    fun setAction(text: String?, onClick: (() -> Unit)?) {
        actionView.text = text.orEmpty()
        actionView.visibility = if (text == null) View.GONE else View.VISIBLE
        actionView.setOnClickListener(onClick?.let { block -> View.OnClickListener { block() } })
    }
}
