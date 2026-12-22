package com.yuyan.imemodule.adapter

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import androidx.core.widget.doOnTextChanged
import androidx.recyclerview.widget.RecyclerView
import com.yuyan.imemodule.R
import com.yuyan.imemodule.application.Launcher
import com.yuyan.imemodule.database.entry.SideSymbol
import splitties.dimensions.dp
import splitties.views.dsl.core.add
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.matchParent

/**
 * 一行 = 一组的编辑行。序号不在这里（拖动排序时序号要固定不动），
 * 行首只留 32dp 空白，数字由 PrefixSettingsFragment 的固定图层画。
 * 观感跟设置页统一：卡片里的浅色圆角输入框 + 点阵拖动柄。
 */
class PrefixSettingsAdapter(
    private val mDatas: MutableList<SideSymbol>,
    @Suppress("UNUSED_PARAMETER") type: String = "pinyin",
) : RecyclerView.Adapter<PrefixSettingsAdapter.PrefixSettingsHolder>() {

    /** 行高固定住，左侧序号图层才能一行一行对得上（0 = 自适应） */
    var rowHeight: Int = 0

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PrefixSettingsHolder {
        val ctx = Launcher.instance.context
        val titleColor = ContextCompat.getColor(ctx, R.color.settings_title_text)
        val content = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            // 序号占位：宽度跟表头「序号」一致，数字本身画在列表外面
            add(View(ctx), lParams(width = dp(32), height = matchParent))
            add(symbolInput(ctx, titleColor, R.id.et_prefix_setting_key),
                lParams(width = 0, weight = 1f, height = dp(38)) {
                    setMargins(0, 0, dp(8), 0)
                })
            add(symbolInput(ctx, titleColor, R.id.et_prefix_setting_value),
                lParams(width = 0, weight = 1f, height = dp(38)))
            // 拖动柄：Material 点阵图标，跟设置页其它图标一套观感
            add(FrameLayout(ctx).apply {
                addView(ImageView(ctx).apply {
                    setImageResource(R.drawable.sdk_ic_drag_indicator)
                    ImageViewCompat.setImageTintList(
                        this, ColorStateList.valueOf(Color.parseColor("#9CA3AF"))
                    )
                }, FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))
            }, lParams(width = dp(44), height = matchParent))
        }
        return PrefixSettingsHolder(content, rowHeight)
    }

    /** 两侧输入框：浅色圆角底、居中、加粗，跟卡片标题一个色系 */
    private fun symbolInput(ctx: Context, color: Int, id: Int): EditText = EditText(ctx).apply {
        this.id = id
        background = ContextCompat.getDrawable(ctx, R.drawable.sdk_bg_icon_box)
        gravity = Gravity.CENTER
        setTextColor(color)
        textSize = 15f
        setTypeface(typeface, Typeface.BOLD)
        isSingleLine = true
        includeFontPadding = true
        setPadding(dp(8), 0, dp(8), 0)
    }

    override fun onBindViewHolder(holder: PrefixSettingsHolder, position: Int) {
        // 复用到的行可能还带着上一次的侧滑偏移，先归位，免得整行停在屏幕外
        holder.itemView.scrollTo(0, 0)
        holder.keyWatcher?.let { holder.etPrefixKey.removeTextChangedListener(it) }
        holder.valueWatcher?.let { holder.etPrefixValue.removeTextChangedListener(it) }

        if (position in mDatas.indices) {
            holder.etPrefixKey.setText(mDatas[position].symbolKey)
            holder.etPrefixValue.setText(mDatas[position].symbolValue)
        }

        val keyWatcher = holder.etPrefixKey.doOnTextChanged { s, _, _, _ ->
            val key = s.toString()
            val bindPos = holder.bindingAdapterPosition
            if (bindPos in mDatas.indices) {
                mDatas[bindPos].symbolKey = key
            }
        }
        val valueWatcher = holder.etPrefixValue.doOnTextChanged { s, _, _, _ ->
            val value = s.toString()
            val bindPos = holder.bindingAdapterPosition
            if (bindPos in mDatas.indices) {
                mDatas[bindPos].symbolValue = value
            }
        }
        holder.keyWatcher = keyWatcher
        holder.valueWatcher = valueWatcher
    }

    override fun getItemCount(): Int {
        return mDatas.size
    }

    class PrefixSettingsHolder(view: View, rowHeight: Int = 0) : RecyclerView.ViewHolder(view) {
        var etPrefixKey: EditText
        var etPrefixValue: EditText
        var keyWatcher: android.text.TextWatcher? = null
        var valueWatcher: android.text.TextWatcher? = null

        init {
            // 行高固定成同一个值：左侧序号图层按同样的行高一行一行画，才对得上
            val height = if (rowHeight > 0) rowHeight else RecyclerView.LayoutParams.WRAP_CONTENT
            view.layoutParams = RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, height)
            etPrefixKey = view.findViewById(R.id.et_prefix_setting_key)
            etPrefixValue = view.findViewById(R.id.et_prefix_setting_value)
        }
    }
}
