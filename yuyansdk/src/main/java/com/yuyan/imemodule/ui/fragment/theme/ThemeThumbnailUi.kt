package com.yuyan.imemodule.ui.fragment.theme

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.OvalShape
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.isVisible
import com.yuyan.imemodule.R
import com.yuyan.imemodule.data.theme.Theme
import com.yuyan.imemodule.data.theme.ThemeManager
import com.yuyan.imemodule.data.theme.displayName
import com.yuyan.imemodule.utils.DialogStyleUtils
import com.yuyan.imemodule.utils.rippleDrawable
import splitties.dimensions.dp
import splitties.views.dsl.constraintlayout.bottomOfParent
import splitties.views.dsl.constraintlayout.centerHorizontally
import splitties.views.dsl.constraintlayout.centerInParent
import splitties.views.dsl.constraintlayout.constraintLayout
import splitties.views.dsl.constraintlayout.endOfParent
import splitties.views.dsl.constraintlayout.lParams
import splitties.views.dsl.constraintlayout.rightOfParent
import splitties.views.dsl.constraintlayout.topOfParent
import splitties.views.dsl.core.Ui
import splitties.views.dsl.core.add
import splitties.views.dsl.core.imageView
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.textView
import splitties.views.dsl.core.view
import splitties.views.dsl.core.wrapContent
import splitties.views.imageDrawable
import splitties.views.imageResource
import splitties.views.setPaddingDp

class ThemeThumbnailUi(override val ctx: Context) : Ui {

    companion object {
        /** 缩略图尺寸：卡片本身约 120×74dp，240×160 足够清晰 */
        private const val THUMB_W = 240
        private const val THUMB_H = 160
        /** 带背景图的主题每次都要现场做模糊，缓存起来，弹窗重复打开不再卡 */
        private val thumbCache = android.util.LruCache<String, Drawable>(12)
    }

    enum class State { Normal, Selected, LightMode, DarkMode }

    var onExportClick: (() -> Unit)? = null

    var onDeleteClick: (() -> Unit)? = null

    private val bkg = imageView {
        scaleType = ImageView.ScaleType.CENTER_CROP
    }

    private val spaceBar = view(::View)

    private val returnKey = view(::View)

    private val checkMark = imageView {
        scaleType = ImageView.ScaleType.FIT_CENTER
    }

    val editButton = imageView {
        setPaddingDp(16, 4, 4, 16)
        scaleType = ImageView.ScaleType.FIT_CENTER
        imageResource = R.drawable.ic_menu_edit
    }

    private val themeNameView = textView {
        textSize = 11.5f
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(Color.parseColor("#B3000000"))
            cornerRadius = dp(4f)
        }
        setPadding(dp(6), dp(2), dp(6), dp(2))
        isVisible = false
    }

    override val root = constraintLayout {
        // 圆角卡片：背景带圆角并裁剪内容，阴影也跟着圆角走
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(10f)
            setColor(Color.TRANSPARENT)
        }
        clipToOutline = true
        elevation = dp(2f)
        add(bkg, lParams(matchParent, matchParent))
        add(themeNameView, lParams(wrapContent, wrapContent) {
            centerHorizontally()
            bottomOfParent(dp(20))
        })
        add(spaceBar, lParams(height = dp(10)) {
            centerHorizontally()
            bottomOfParent(dp(6))
            matchConstraintPercentWidth = 0.5f
        })
        add(returnKey, lParams(dp(14), dp(14)) {
            rightOfParent(dp(4))
            bottomOfParent(dp(4))
        })
        add(checkMark, lParams(dp(60), dp(60)) {
            centerInParent()
        })
        add(editButton, lParams(dp(44), dp(44)) {
            topOfParent()
            endOfParent()
        })
    }

    fun setTheme(theme: Theme, showMenu: Boolean = !ThemeManager.isBuiltinTheme(theme.name)) {
        // 所有主题都允许编辑；导/删等长按菜单只给用户主题，内置主题不弹
        val editable = true
        root.apply {
            foreground = rippleDrawable(theme.keyboardColor)
            setOnLongClickListener { anchorView ->
                if (!showMenu) return@setOnLongClickListener false
                // 解耦键盘选中的主题，按钮背景色严格根据设置页面是深色模式还是浅色模式而决定
                val isDarkUi = DialogStyleUtils.isDarkUiMode(ctx)
                val bgColor = if (isDarkUi) Color.parseColor("#232427") else Color.parseColor("#FFFFFF")
                val textColor = if (isDarkUi) Color.WHITE else Color.parseColor("#1F2937")
                val deleteColor = Color.parseColor("#EF4444")
                val actions = arrayOf("导出主题 (.yus)", "删除主题")

                val popup = androidx.appcompat.widget.ListPopupWindow(ctx).apply {
                    this.anchorView = anchorView
                    isModal = true
                    width = ctx.dp(160)
                    setBackgroundDrawable(GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = ctx.dp(12f)
                        setColor(bgColor)
                        setStroke(ctx.dp(1), if (isDarkUi) 0x30FFFFFF.toInt() else Color.parseColor("#E5E7EB"))
                    })
                    setAdapter(object : android.widget.ArrayAdapter<String>(ctx, android.R.layout.simple_list_item_1, actions) {
                        override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View {
                            val view = super.getView(position, convertView, parent)
                            (view as? android.widget.TextView)?.apply {
                                setTextColor(if (position == 1) deleteColor else textColor)
                                textSize = 13.5f
                                gravity = Gravity.CENTER
                            }
                            return view
                        }
                    })
                    setOnItemClickListener { _, _, position, _ ->
                        if (position == 1) onDeleteClick?.invoke() else onExportClick?.invoke()
                        dismiss()
                    }
                }
                popup.show()
                true
            }
        }
        val thumbKey = if (theme.backgroundImage != null) {
            theme.name + "@" + theme.backgroundBlurRadius + "@" + THUMB_W + "x" + THUMB_H
        } else null
        val thumbDrawable = (thumbKey?.let { thumbCache.get(it) }) ?: run {
            val made = if (theme.backgroundImage != null) {
                try {
                    val customBg = theme.backgroundImage as? Theme.Custom.CustomBackground
                    customBg?.toDrawable(theme.backgroundBlurRadius, reqWidth = THUMB_W, reqHeight = THUMB_H)
                        ?: theme.backgroundDrawable()
                } catch (_: Exception) {
                    theme.backgroundDrawable()
                }
            } else {
                theme.backgroundDrawable()
            }
            if (thumbKey != null && made != null) thumbCache.put(thumbKey, made)
            made
        }
        thumbDrawable?.colorFilter = null
        bkg.imageDrawable = thumbDrawable
        spaceBar.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = ctx.dp(2f)
            setColor(theme.functionKeyBackgroundColor)
        }
        returnKey.background = ShapeDrawable(OvalShape()).apply {
            paint.color = theme.accentKeyBackgroundColor
        }
        val foregroundTint = ColorStateList.valueOf(theme.keyTextColor)
        themeNameView.text = theme.displayName
        themeNameView.isVisible = true
        editButton.apply {
            visibility = if (editable) View.VISIBLE else View.GONE
            background = rippleDrawable(theme.keyBackgroundColor)
            // 铅笔颜色跟随右下角的回车/确认圆点，保持每张卡片自己的强调色
            imageTintList = ColorStateList.valueOf(theme.accentKeyBackgroundColor)
        }
        checkMark.imageTintList = foregroundTint
    }

    fun setChecked(checked: Boolean) {
        checkMark.isVisible = checked
        checkMark.imageResource = R.drawable.ic_menu_done
    }

    fun setChecked(state: State) {
        checkMark.isVisible = state != State.Normal
        checkMark.imageResource = when (state) {
            State.Normal -> 0
            State.Selected -> R.drawable.ic_menu_done
            State.LightMode -> R.drawable.ic_sharp_light_mode_24
            State.DarkMode -> R.drawable.ic_sharp_mode_night_24
        }
    }
}
