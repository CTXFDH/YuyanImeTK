package com.yuyan.imemodule.view.widget

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.yuyan.imemodule.R
import com.yuyan.imemodule.utils.DialogStyleUtils

/**
 * 数据备份的模块勾选弹窗：标题 + 说明 + 一列带自定义勾选框的模块行。
 * 导入时可在同一弹窗下方直接选「合并 / 覆盖」，不再另外弹一层。
 * 配色、圆角、胶囊都取自设置页那套（settings_* 颜色），日夜模式自动跟随。
 */
object BackupDialog {

    fun show(
        ctx: Context,
        title: String,
        subtitle: String,
        sectionTitle: String?,
        moduleLabels: List<String>,
        checked: BooleanArray,
        modeLabels: List<String>? = null,
        modeHints: List<String>? = null,
        initialMode: Int = 0,
        confirmLabel: String,
        onCancel: (() -> Unit)? = null,
        onConfirm: (BooleanArray, Int) -> Unit,
    ): AlertDialog {
        val density = ctx.resources.displayMetrics.density
        fun dp(value: Float) = (value * density + 0.5f).toInt()

        val titleColor = ContextCompat.getColor(ctx, R.color.settings_title_text)
        val summaryColor = ContextCompat.getColor(ctx, R.color.settings_summary_text)
        val accentColor = ContextCompat.getColor(ctx, R.color.settings_icon_tint)
        val accentBgColor = ContextCompat.getColor(ctx, R.color.settings_icon_box_bg)
        val segmentBgColor = ContextCompat.getColor(ctx, R.color.settings_segment_bg)
        val dividerColor = ContextCompat.getColor(ctx, R.color.settings_divider)

        var selectedMode = initialMode
        var cancelHandled = false

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22f), dp(20f), dp(22f), dp(10f))
        }

        // 标题
        root.addView(TextView(ctx).apply {
            text = title
            textSize = 19f
            includeFontPadding = false
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(titleColor)
        })

        // 说明
        root.addView(TextView(ctx).apply {
            text = subtitle
            textSize = 12.5f
            includeFontPadding = false
            setTextColor(summaryColor)
            setLineSpacing(dp(3f).toFloat(), 1f)
            setPadding(0, dp(7f), 0, 0)
        })

        // 小标题（绿色，和设置页分组标题一致）
        sectionTitle?.let {
            root.addView(sectionHeader(ctx, it, accentColor).apply {
                setPadding(0, dp(18f), 0, dp(2f))
            })
        }

        // 模块行
        val listContainer = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4f), 0, 0)
        }
        moduleLabels.forEachIndexed { index, label ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(50f)
                isClickable = true
                isFocusable = true
                background = selectableItemBackground(ctx)
            }
            val rowText = TextView(ctx).apply {
                text = label
                textSize = 15f
                includeFontPadding = false
                setTextColor(titleColor)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            row.addView(rowText)

            val box = TextView(ctx).apply {
                gravity = Gravity.CENTER
                textSize = 13f
                includeFontPadding = false
                typeface = Typeface.DEFAULT_BOLD
                layoutParams = LinearLayout.LayoutParams(dp(22f), dp(22f))
            }
            row.addView(box)
            renderCheckBox(box, checked[index], accentColor, summaryColor, density)

            row.setOnClickListener {
                checked[index] = !checked[index]
                renderCheckBox(box, checked[index], accentColor, summaryColor, density)
            }
            listContainer.addView(row)

            if (index != moduleLabels.lastIndex) {
                listContainer.addView(divider(ctx, dividerColor, density))
            }
        }
        root.addView(listContainer)

        // 导入方式：直接挂在模块列表下面
        if (modeLabels != null && modeLabels.isNotEmpty()) {
            root.addView(sectionHeader(ctx, ctx.getString(R.string.backup_mode_title), accentColor).apply {
                setPadding(0, dp(20f), 0, dp(2f))
            })

            val hint = TextView(ctx).apply {
                text = modeHints?.getOrNull(selectedMode).orEmpty()
                textSize = 12f
                includeFontPadding = false
                setTextColor(summaryColor)
                setLineSpacing(dp(3f).toFloat(), 1f)
                setPadding(0, dp(10f), 0, 0)
            }

            val chipRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(40f)
                ).apply { topMargin = dp(10f) }
            }

            modeLabels.forEachIndexed { index, label ->
                val chip = TextView(ctx).apply {
                    text = label
                    gravity = Gravity.CENTER
                    textSize = 13.5f
                    includeFontPadding = false
                    maxLines = 1
                    layoutParams = LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        1f
                    ).apply { if (index > 0) marginStart = dp(8f) }
                    isClickable = true
                    isFocusable = true
                }
                chip.setOnClickListener {
                    if (selectedMode == index) return@setOnClickListener
                    selectedMode = index
                    hint.text = modeHints?.getOrNull(index).orEmpty()
                    renderChips(
                        row = chipRow,
                        selected = selectedMode,
                        accentColor = accentColor,
                        accentBgColor = accentBgColor,
                        segmentBgColor = segmentBgColor,
                        summaryColor = summaryColor,
                        density = density
                    )
                }
                chipRow.addView(chip)
            }
            root.addView(chipRow)
            root.addView(hint)

            renderChips(
                row = chipRow,
                selected = selectedMode,
                accentColor = accentColor,
                accentBgColor = accentBgColor,
                segmentBgColor = segmentBgColor,
                summaryColor = summaryColor,
                density = density
            )
        }

        // 底部按钮
        val footer = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(0, dp(18f), 0, 0)
        }
        val cancelBtn = TextView(ctx).apply {
            text = ctx.getString(R.string.backup_dialog_cancel)
            textSize = 15f
            includeFontPadding = false
            setTextColor(summaryColor)
            setPadding(dp(14f), dp(10f), dp(14f), dp(10f))
            isClickable = true
            isFocusable = true
            background = selectableItemBackground(ctx)
        }
        val confirmBtn = TextView(ctx).apply {
            text = confirmLabel
            textSize = 15f
            includeFontPadding = false
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(accentColor)
            setPadding(dp(14f), dp(10f), dp(14f), dp(10f))
            isClickable = true
            isFocusable = true
            background = selectableItemBackground(ctx)
        }
        footer.addView(cancelBtn)
        footer.addView(confirmBtn, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { marginStart = dp(6f) })
        root.addView(footer)

        val dialog = AlertDialog.Builder(ctx)
            .setView(root)
            .create()
        DialogStyleUtils.styleDialog(dialog, ctx)
        dialog.setOnCancelListener {
            if (!cancelHandled) {
                cancelHandled = true
                onCancel?.invoke()
            }
        }
        cancelBtn.setOnClickListener {
            if (!cancelHandled) {
                cancelHandled = true
                onCancel?.invoke()
            }
            dialog.dismiss()
        }
        confirmBtn.setOnClickListener {
            cancelHandled = true
            onConfirm(checked, selectedMode)
            dialog.dismiss()
        }
        dialog.show()
        val screenWidth = ctx.resources.displayMetrics.widthPixels
        dialog.window?.setLayout(screenWidth - dp(56f), ViewGroup.LayoutParams.WRAP_CONTENT)
        return dialog
    }

    private fun sectionHeader(ctx: Context, text: String, color: Int): TextView =
        TextView(ctx).apply {
            this.text = text
            textSize = 12f
            includeFontPadding = false
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(color)
        }

    private fun divider(ctx: Context, color: Int, density: Float): View =
        View(ctx).apply {
            setBackgroundColor(color)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (density + 0.5f).toInt()
            )
        }

    /** 勾选框：未选是灰描边空框，选中是绿底白勾，跟设置页的绿色一致 */
    private fun renderCheckBox(
        box: TextView,
        checked: Boolean,
        accentColor: Int,
        borderColor: Int,
        density: Float,
    ) {
        box.text = if (checked) "✓" else ""
        box.setTextColor(android.graphics.Color.WHITE)
        box.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 7 * density + 0.5f
            if (checked) {
                setColor(accentColor)
                setStroke((1 * density + 0.5f).toInt(), accentColor)
            } else {
                setColor(android.graphics.Color.TRANSPARENT)
                setStroke((1.5f * density + 0.5f).toInt(), borderColor)
            }
        }
    }

    private fun renderChips(
        row: LinearLayout,
        selected: Int,
        accentColor: Int,
        accentBgColor: Int,
        segmentBgColor: Int,
        summaryColor: Int,
        density: Float,
    ) {
        row.childrenTextViews().forEachIndexed { index, chip ->
            val isSelected = index == selected
            chip.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 12 * density + 0.5f
                if (isSelected) {
                    setColor(accentBgColor)
                    setStroke((1 * density + 0.5f).toInt(), accentColor)
                } else {
                    setColor(segmentBgColor)
                }
            }
            chip.typeface = if (isSelected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            chip.setTextColor(if (isSelected) accentColor else summaryColor)
        }
    }

    private fun LinearLayout.childrenTextViews(): List<TextView> =
        (0 until childCount).mapNotNull { getChildAt(it) as? TextView }

    private fun selectableItemBackground(ctx: Context) =
        TypedValue().let { typed ->
            if (ctx.theme.resolveAttribute(android.R.attr.selectableItemBackground, typed, true) && typed.resourceId != 0) {
                ContextCompat.getDrawable(ctx, typed.resourceId)
            } else {
                null
            }
        }
}
