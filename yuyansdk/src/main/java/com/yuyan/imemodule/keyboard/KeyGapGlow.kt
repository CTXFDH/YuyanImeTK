package com.yuyan.imemodule.keyboard

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import com.yuyan.imemodule.prefs.AppPrefs

/**
 * 键缝光效（触摸特效）。
 *
 * 原理：键盘的按键位图里键帽是不透明的，键缝是全透明的。所以把一层径向光斑画在
 * 按键位图【下方】，光就只会从键缝里透出来 —— 天然就是「点哪个键，哪个键的缝里发光」，
 * 不需要做任何抠图或遮罩。
 *
 * 「特效置底」关闭时改为画在按键位图【上方】，整片泛光（透明度低一点更像辉光）。
 */
internal class KeyGapGlow(private val view: View) {

    private class Spot(val cx: Float, val cy: Float, val startTime: Long)

    private val prefs = AppPrefs.getInstance().internal
    private val spots = ArrayList<Spot>(MAX_SPOTS)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var shader: RadialGradient? = null
    private var shaderRadius = -1f
    private var shaderColors: IntArray? = null

    private val dirtyRect = RectF()

    fun isEnabled(): Boolean = prefs.touchGlowEnable.getValue()

    /** true: 光斑在按键下方（只从键缝透出）；false: 画在按键上方 */
    fun isUnderKeys(): Boolean = prefs.touchGlowUnderKeys.getValue()

    /** 手指按下：在该位置点亮一个光斑 */
    fun onPress(x: Float, y: Float) {
        if (!isEnabled()) return
        if (!ensureShader()) return
        if (spots.size >= MAX_SPOTS) spots.removeAt(0)
        spots.add(Spot(x, y, SystemClock.uptimeMillis()))
        // 先立刻画第一帧，避免等到下一次按键才出现
        postInvalidateRegion(x, y, shaderRadius)
    }

    /** 绘制当前所有光斑，返回时已安排好下一帧（若还有光斑在衰减） */
    fun draw(canvas: Canvas) {
        if (spots.isEmpty()) return
        if (!isEnabled()) {
            spots.clear()
            return
        }
        if (!ensureShader()) {
            spots.clear()
            return
        }
        val radius = shaderRadius
        val duration = prefs.touchGlowDuration.getValue().coerceAtLeast(MIN_DURATION_MS)
        val now = SystemClock.uptimeMillis()

        dirtyRect.setEmpty()
        val iterator = spots.iterator()
        while (iterator.hasNext()) {
            val spot = iterator.next()
            val elapsed = now - spot.startTime
            if (elapsed >= duration) {
                iterator.remove()
                continue
            }
            val remain = 1f - elapsed.toFloat() / duration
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
            view.postInvalidateOnAnimation(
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
        view.postInvalidateOnAnimation(
            (cx - r).toInt() - 1,
            (cy - r).toInt() - 1,
            (cx + r).toInt() + 1,
            (cy + r).toInt() + 1
        )
    }

    /** 扩散半径（像素），扩散范围 1000 = 200dp */
    private fun spreadPx(): Float {
        val ratio = prefs.touchGlowSpread.getValue().coerceIn(0, 1000) / 1000f
        return ratio * MAX_SPREAD_DP * view.resources.displayMetrics.density
    }

    /** 颜色或半径变了就重建渐变，其余帧复用 */
    private fun ensureShader(): Boolean {
        val radius = spreadPx()
        if (radius < 1f) return false
        val colors = intArrayOf(
            prefs.touchGlowColorCenter.getValue(),
            prefs.touchGlowColorInner.getValue(),
            prefs.touchGlowColorOuter.getValue(),
            prefs.touchGlowColorEdge.getValue()
        )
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

    companion object {
        private const val MAX_SPOTS = 4
        private const val MAX_SPREAD_DP = 200f
        private const val MIN_DURATION_MS = 80
    }
}
