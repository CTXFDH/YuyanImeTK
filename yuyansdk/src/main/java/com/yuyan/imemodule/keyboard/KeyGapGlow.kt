package com.yuyan.imemodule.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import com.yuyan.imemodule.prefs.AppPrefs

/**
 * 键缝光效（触摸特效）。
 *
 * 原理：按键位图里键帽是不透明的，键缝是全透明的。所以把这一层径向光斑放在
 * 按键【下方】，光就只会从键缝里透出来 —— 天然就是「点哪个键，哪个键的缝里发光」，
 * 不需要做任何抠图或遮罩。
 *
 * 这一层铺满整张键盘卡片（候选工具栏 + 顶筛胶囊 + 按键区 + 底部横条），
 * 所以光斑能一路扩散到胶囊和工具栏后面的缝里，不会在字母键上方被截断。
 *
 * 永远保持在内容层下面（不再提供置顶选项），光只从缝里透出来。
 */
internal class KeyGapGlow @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private class Spot(
        val cx: Float,
        val cy: Float,
        val startTime: Long,
        /** 0 表示用偏好里的持续时间；长按连发时传一个很短的值，形成一闪一闪的效果 */
        val durationMs: Long = 0L
    )

    private val prefs = AppPrefs.getInstance().internal
    private val spots = ArrayList<Spot>(MAX_SPOTS)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var shader: RadialGradient? = null
    private var shaderRadius = -1f
    private var shaderColors: IntArray? = null

    private val dirtyRect = RectF()

    init {
        // 这一层只负责发光：不参与点击、不被无障碍读到、不画背景
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setWillNotDraw(false)
    }

    fun isGlowOn(): Boolean = prefs.touchGlowEnable.getValue()

    /**
     * 手指按下：在该位置点亮一个光斑。
     * 入参是本 View 的祖先 [ancestor] 内的坐标（InputView 里的触摸坐标），这里换算成自己的坐标。
     */
    fun onPressFrom(ancestor: View, x: Float, y: Float, durationMs: Long = 0L) {
        if (!isGlowOn()) return
        if (!ensureShader()) return
        val self = IntArray(2)
        val anc = IntArray(2)
        getLocationInWindow(self)
        ancestor.getLocationInWindow(anc)
        if (spots.size >= MAX_SPOTS) spots.removeAt(0)
        spots.add(
            Spot(
                x + anc[0] - self[0],
                y + anc[1] - self[1],
                SystemClock.uptimeMillis(),
                durationMs
            )
        )
        // 先立刻画第一帧，避免等到下一次按键才出现
        postInvalidateRegion(spots.last().cx, spots.last().cy, shaderRadius)
    }

    override fun onDraw(canvas: Canvas) {
        if (spots.isEmpty()) return
        if (!isGlowOn()) {
            spots.clear()
            return
        }
        if (!ensureShader()) {
            spots.clear()
            return
        }
        val radius = shaderRadius
        val defaultDuration = prefs.touchGlowDuration.getValue().toLong().coerceAtLeast(MIN_DURATION_MS.toLong())
        val now = SystemClock.uptimeMillis()

        dirtyRect.setEmpty()
        val iterator = spots.iterator()
        while (iterator.hasNext()) {
            val spot = iterator.next()
            val duration = if (spot.durationMs > 0L) spot.durationMs else defaultDuration
            val elapsed = now - spot.startTime
            if (elapsed >= duration) {
                iterator.remove()
                continue
            }
            val remain = 1f - elapsed.toFloat() / duration.toFloat()
            paint.shader = shader
            // 二次方衰减：按下瞬间最亮，然后快速收干净
            paint.alpha = (remain * remain * 255f).toInt().coerceIn(0, 255)
            canvas.save()
            canvas.translate(spot.cx, spot.cy)
            canvas.drawCircle(0f, 0f, radius, paint)
            canvas.restore()
            unionDirty(spot.cx, spot.cy, radius)
        }
        paint.shader = null
        paint.alpha = 255

        if (spots.isNotEmpty() && !dirtyRect.isEmpty) {
            postInvalidateOnAnimation(
                dirtyRect.left.toInt() - 1,
                dirtyRect.top.toInt() - 1,
                dirtyRect.right.toInt() + 1,
                dirtyRect.bottom.toInt() + 1
            )
        }
    }

    private fun unionDirty(cx: Float, cy: Float, radius: Float) {
        if (dirtyRect.isEmpty) {
            dirtyRect.set(cx - radius, cy - radius, cx + radius, cy + radius)
        } else {
            dirtyRect.union(cx - radius, cy - radius, cx + radius, cy + radius)
        }
    }

    private fun postInvalidateRegion(cx: Float, cy: Float, radius: Float) {
        val r = radius.coerceAtLeast(1f)
        postInvalidateOnAnimation(
            (cx - r).toInt() - 1,
            (cy - r).toInt() - 1,
            (cx + r).toInt() + 1,
            (cy + r).toInt() + 1
        )
    }

    /** 扩散半径（像素），扩散范围 1000 = 200dp */
    private fun spreadPx(): Float {
        val ratio = prefs.touchGlowSpread.getValue().coerceIn(0, 1000) / 1000f
        return ratio * MAX_SPREAD_DP * resources.displayMetrics.density
    }

    /** 颜色或半径变了就重建渐变，其余帧复用 */
    private fun ensureShader(): Boolean {
        val radius = spreadPx()
        if (radius < 1f) return false
        val colors = buildColors(prefs.touchGlowColorCenter.getValue())
        val cached = shaderColors
        if (shader == null || shaderRadius != radius || cached == null || !cached.contentEquals(colors)) {
            shader = RadialGradient(
                0f, 0f, radius,
                colors, floatArrayOf(0f, 0.35f, 0.7f, 1f),
                Shader.TileMode.CLAMP
            )
            shaderRadius = radius
            shaderColors = colors
        }
        return true
    }

    /**
     * 只用用户选的一个中心色：内圈、外圈、边缘保持同一色相，只把不透明度按梯度降下去，
     * 于是就是一个「由深到浅」的同心光晕，不用再让用户手调四个颜色。
     */
    private fun buildColors(center: Int): IntArray = intArrayOf(
        center,
        withAlphaScale(center, 0.62f),
        withAlphaScale(center, 0.30f),
        withAlphaScale(center, 0f)
    )

    private fun withAlphaScale(color: Int, scale: Float): Int =
        (color and 0x00FFFFFF) or (((Color.alpha(color) * scale).toInt().coerceIn(0, 255)) shl 24)

    companion object {
        private const val MAX_SPOTS = 4
        private const val MAX_SPREAD_DP = 200f
        private const val MIN_DURATION_MS = 80
    }
}
