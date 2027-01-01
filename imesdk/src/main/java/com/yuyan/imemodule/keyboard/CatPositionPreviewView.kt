package com.yuyan.imemodule.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import com.yuyan.imemodule.R
import com.yuyan.imemodule.data.theme.ThemeManager
import com.yuyan.imemodule.keyboard.CatCompanionView.CatSkin
import com.yuyan.imemodule.manager.SkbMenuOrderManager
import kotlin.math.abs
import kotlin.math.hypot

/**
 * 设置页「猫位置」预览条：按当前激活主题渲染一条真实输入法工具栏（真实 Logo、功能图标、麦克风、折叠箭头）。
 * 猫可直接拖拽：水平在麦克风与折叠箭头之间自由滑动、松手记住位置；垂直在「骑顶边 / 栏内右侧」两档间，
 * 松手按更近的一档吸附。落点通过 [onPositionChanged] 回调（垂直档, 水平比例）写回偏好。
 */
internal class CatPositionPreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    /** 强调色（引导线/提示圈），由设置页传入主题绿 */
    var tintColor: Int = 0xFF10B981.toInt()

    private var skin: CatSkin = CatSkin.BLACK
    private var position: String = POS_RIGHT
    private var xRatio: Float = DEFAULT_X

    private var catX = 0f
    private var catY = 0f
    private var anchored = false

    private var dragging = false
    private var dragOffX = 0f
    private var dragOffY = 0f

    private var onPositionChanged: ((String, Float) -> Unit)? = null

    private val d: Float get() = resources.displayMetrics.density

    private val barTop: Float get() = dp(44f)
    private val barH: Float get() = dp(52f)
    private val barCy: Float get() = barTop + barH / 2f

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tmpRect = RectF()

    companion object {
        const val POS_EDGE = "edge"
        const val POS_RIGHT = "right"
        private const val PREVIEW_H_DP = 124f
        private const val DEFAULT_X = 0.812f
        /** 栏内档：只限麦克风与折叠箭头之间的空白 */
        private const val X_MIN = 0.70f
        private const val X_MAX = 0.885f
        /** 骑顶边档：工具栏上缘从最左到最右全宽可调 */
        private const val EDGE_X_MIN = 0.06f
        private const val EDGE_X_MAX = 0.94f
        /** 与真机 CatCompanionView 同口径的垂直偏移（dp，相对工具栏上缘） */
        private const val EDGE_TOP_DP = -16.2f
        private const val MARGIN_TOP_DP = 6f
        private const val BODY_TOP_H = 23f
        private const val INSET_LIFT_DP = 6f
    }

    /** 某一档位的水平可用区间（相对宽度比例） */
    private fun rangeFor(pos: String): Pair<Float, Float> =
        if (pos == POS_EDGE) EDGE_X_MIN to EDGE_X_MAX else X_MIN to X_MAX

    fun setSkin(s: CatSkin) {
        skin = s
        invalidate()
    }

    fun setPosition(pos: String, x: Float) {
        position = if (pos == POS_EDGE) POS_EDGE else POS_RIGHT
        val (lo, hi) = rangeFor(position)
        xRatio = x.coerceIn(lo, hi)
        anchored = false
        invalidate()
    }

    fun setOnPositionChanged(l: (String, Float) -> Unit) {
        onPositionChanged = l
    }

    /** 猫中心相对工具栏上缘的偏移，与真机 CatCompanionView.computeCenter 同口径 */
    private fun anchorY(pos: String): Float =
        if (pos == POS_EDGE) barTop + EDGE_TOP_DP * d
        else barTop + (MARGIN_TOP_DP + BODY_TOP_H - INSET_LIFT_DP) * d

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = resolveSizeAndState(dp(PREVIEW_H_DP).toInt(), heightMeasureSpec, 0)
        setMeasuredDimension(getDefaultSize(0, widthMeasureSpec), h)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (width <= 0) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (hypot(e.x - catX, e.y - catY) <= dp(34f)) {
                    dragging = true
                    dragOffX = e.x - catX
                    dragOffY = e.y - catY
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging) return false
                val (lo, hi) = rangeFor(position)
                catX = (e.x - dragOffX).coerceIn(width * lo, width * hi)
                catY = (e.y - dragOffY).coerceIn(dp(10f), height - dp(10f))
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!dragging) return false
                dragging = false
                val edgeY = anchorY(POS_EDGE)
                val rightY = anchorY(POS_RIGHT)
                val chosen = if (abs(catY - edgeY) <= abs(catY - rightY)) POS_EDGE else POS_RIGHT
                position = chosen
                val (lo, hi) = rangeFor(chosen)
                xRatio = (catX / width).coerceIn(lo, hi)
                catX = width * xRatio
                catY = anchorY(chosen)
                anchored = true
                onPositionChanged?.invoke(chosen, xRatio)
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(e)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return

        if (!anchored) {
            catX = width * xRatio
            catY = anchorY(position)
            anchored = true
        }

        drawToolbarBar(canvas)
        drawPlaceholders(canvas)
        drawTrack(canvas)
        CatSkinPainter.drawCat(
            canvas = canvas,
            skin = skin,
            cx = catX,
            cy = catY,
            d = d,
            gazeX = 0f,
            gazeY = 0f,
            eyeClosed = false,
            scale = 1f,
        )
    }

    /** 工具栏底色：取当前主题键盘区域背景，与真实键盘卡片一体化 */
    private fun drawToolbarBar(canvas: Canvas) {
        val theme = runCatching { ThemeManager.activeTheme }.getOrNull()
        barPaint.style = Paint.Style.FILL
        barPaint.color = theme?.keyboardColor ?: 0xFFE9EDF2.toInt()
        tmpRect.set(0f, barTop, width.toFloat(), barTop + barH)
        val r = dp(16f)
        canvas.drawRoundRect(tmpRect, r, r, barPaint)
    }

    private fun drawPlaceholders(canvas: Canvas) {
        val theme = runCatching { ThemeManager.activeTheme }.getOrNull()
        val logoTint = theme?.logoColor ?: 0xFF10B981.toInt()
        val iconTint = theme?.toolbarTextColor ?: 0xFF8A929C.toInt()
        val arrowTint = theme?.arrowButtonTextColor ?: iconTint

        // 左侧真实 Logo（Debug 版 K 角标）
        drawIcon(canvas, R.drawable.ic_sdk_launcher_transparent_k, 0.06f, logoTint, 28f)

        // 中间真实功能图标：取工具栏实际配置的前 3 条
        val menus = runCatching { SkbMenuOrderManager.barMenus() }.getOrNull().orEmpty()
        val slots = floatArrayOf(0.30f, 0.42f, 0.54f)
        menus.take(3).forEachIndexed { i, item ->
            if (i < slots.size) drawIcon(canvas, item.funImgResource, slots[i], iconTint, 22f)
        }

        // 麦克风（语音键）与右侧折叠箭头
        drawIcon(canvas, R.drawable.ic_menu_voice, 0.66f, iconTint, 22f)
        drawIcon(canvas, R.drawable.ic_arrow_down_pretty, 0.925f, arrowTint, 22f)
    }

    private fun drawIcon(canvas: Canvas, resId: Int, xRatio: Float, tint: Int, sizeDp: Float) {
        val drawable = ContextCompat.getDrawable(context, resId)?.mutate() ?: return
        drawable.setTint(tint)
        val cx = width * xRatio
        val cy = barCy
        val s = dp(sizeDp)
        drawable.setBounds(
            (cx - s / 2f).toInt(), (cy - s / 2f).toInt(),
            (cx + s / 2f).toInt(), (cy + s / 2f).toInt()
        )
        drawable.draw(canvas)
    }

    /** 两档垂直位置的水平引导线与两端刻度：骑顶边档全宽，栏内档只标麦克风右边空白 */
    private fun drawTrack(canvas: Canvas) {
        trackPaint.style = Paint.Style.STROKE
        trackPaint.strokeWidth = dp(1.2f)
        trackPaint.color = tintColor
        for (pos in arrayOf(POS_EDGE, POS_RIGHT)) {
            val (lo, hi) = rangeFor(pos)
            val x0 = width * lo
            val x1 = width * hi
            val y = anchorY(pos)
            val active = pos == position
            trackPaint.alpha = if (active) 90 else 34
            canvas.drawLine(x0, y, x1, y, trackPaint)
            // 两端刻度
            canvas.drawLine(x0, y - dp(5f), x0, y + dp(5f), trackPaint)
            canvas.drawLine(x1, y - dp(5f), x1, y + dp(5f), trackPaint)
        }
        trackPaint.alpha = 255
    }

    private fun dp(v: Float): Float = v * d
}
