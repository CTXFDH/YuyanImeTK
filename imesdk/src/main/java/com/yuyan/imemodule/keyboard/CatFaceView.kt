package com.yuyan.imemodule.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.View
import com.yuyan.imemodule.keyboard.CatCompanionView.CatSkin

/**
 * 设置页用的静态猫头像：按 [CatSkin] 直接自绘一只睁眼猫，不带动画。
 * 选中态由 [selected] 控制：底色与描边高亮为强调色；点击行为由外部通过 [setOnClickListener] 挂载。
 */
internal class CatFaceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private var skin: CatSkin = CatSkin.BLACK
    private var selected: Boolean = false

    /** 强调色（选中描边/底色），由设置页传入主题绿；此处仅兜底 */
    var tintColor: Int = 0xFF10B981.toInt()
    /** 未选中描边色（浅半透，深浅色都可见） */
    var normalStrokeColor: Int = 0x26FFFFFF.toInt()
    /** 未选中底色 */
    var normalBgColor: Int = 0x14FFFFFF.toInt()

    private val bgDrawable = GradientDrawable()

    init {
        bgDrawable.shape = GradientDrawable.RECTANGLE
        bgDrawable.cornerRadius = dp(14f)
        background = bgDrawable
        refreshBackground()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // 普通 View 在 WRAP_CONTENT 下会被测成 0，这里兜底为固定见方，避免头像被压没
        val def = dp(64f).toInt()
        setMeasuredDimension(
            resolveSizeAndState(def, widthMeasureSpec, 0),
            resolveSizeAndState(def, heightMeasureSpec, 0),
        )
    }

    fun setSkin(skin: CatSkin) {
        this.skin = skin
        invalidate()
    }

    fun setChecked(selected: Boolean) {
        this.selected = selected
        refreshBackground()
        invalidate()
    }

    private fun refreshBackground() {
        if (selected) {
            bgDrawable.setColor(alphaOf(tintColor, 0.12f))
            bgDrawable.setStroke(dp(1.6f).toInt(), tintColor)
        } else {
            bgDrawable.setColor(normalBgColor)
            bgDrawable.setStroke(dp(1f).toInt(), normalStrokeColor)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return

        val density = resources.displayMetrics.density
        val pad = dp(10f)
        val availW = width - pad * 2f
        val availH = height - pad * 2f
        // 猫本体在 dp 下近似正方形（宽 39.6、高 39.6），按可用边长等比缩放
        val catDp = 39.6f
        val scale = (minOf(availW, availH) / catDp) / density
        val cx = width / 2f
        val cy = height / 2f
        CatSkinPainter.drawCat(
            canvas = canvas,
            skin = skin,
            cx = cx,
            cy = cy,
            d = density,
            gazeX = 0f,
            gazeY = 0f,
            eyeClosed = false,
            scale = scale,
        )
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density

    private fun alphaOf(color: Int, factor: Float): Int {
        val a = (android.graphics.Color.alpha(color) * factor).toInt().coerceIn(0, 255)
        return (a shl 24) or (color and 0x00FFFFFF)
    }
}
