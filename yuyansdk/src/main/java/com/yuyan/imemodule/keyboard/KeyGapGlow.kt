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
 * 键缝光效（触摸特效）—— 复刻百度输入法「水波涟漪」式扩散。
 *
 * 原理：按键位图里键帽是不透明的，键缝是全透明的。所以把这一层径向光斑放在
 * 按键【下方】，光就只会从键缝里透出来 —— 天然就是「点哪个键，哪个键的缝里发光」，
 * 不需要做任何抠图或遮罩。
 *
 * 这一层铺满整张键盘卡片（候选工具栏 + 顶筛胶囊 + 按键区 + 底部横条），
 * 所以光斑能一路扩散到胶囊和工具栏后面的缝里，不会在字母键上方被截断。
 *
 * 动画模型（照百度 gvw 引擎的做法）：
 * 一次落指不是「一个光斑原地闪」，而是 [LAPS] 层同心光波，每隔 [LAP_DELAY_MS]
 * 依次出生。每一层的半径都从 [START_SCALE] × 最大半径匀速扩到最大半径，
 * 同时 alpha 先快速升到峰值（前 [FADE_IN] 段）再缓慢收到 0（后 [FADE_OUT] 段）。
 * 于是 内层小而亮 → 外层大而淡，视觉上就是水波一圈一圈推开。
 *
 * 滑动（Logo / 折叠键的单手手势）不画实心笔画，而是每隔 [SWIPE_INTERVAL_MS]
 * 沿路径再「滴」一组同样的水波，于是手指走过的地方是一串错开相位、层层外扩的涟漪，
 * 而不是一坨糊在一起的色斑。
 */
internal class KeyGapGlow @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private class Press(
        val cx: Float,
        val cy: Float,
        val startTime: Long,
        /** 0 表示用偏好里的持续时间；长按连发时传一个很短的值，形成一闪一闪的效果 */
        val durationMs: Long = 0L,
        /** 这一组推几圈水波 */
        val laps: Int = LAPS,
        /** 整体亮度系数 */
        val alphaScale: Float = 1f
    )

    private val prefs = AppPrefs.getInstance().internal
    private val presses = ArrayList<Press>(MAX_PRESSES)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** 上一次为滑动放涟漪的时刻，用于节流 */
    private var lastSwipeTime = 0L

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
     * 手指按下：在该位置点亮一组光波。
     * 入参是本 View 的祖先 [ancestor] 内的坐标（InputView 里的触摸坐标），这里换算成自己的坐标。
     */
    fun onPressFrom(ancestor: View, x: Float, y: Float, durationMs: Long = 0L) {
        if (!isGlowOn()) return
        if (!ensureShader()) return
        val self = IntArray(2)
        val anc = IntArray(2)
        getLocationInWindow(self)
        ancestor.getLocationInWindow(anc)
        addPress(
            x + anc[0] - self[0],
            y + anc[1] - self[1],
            durationMs,
            LAPS,
            1f
        )
        // 新的一次落指，让滑动的节流重新计时
        lastSwipeTime = 0L
    }

    /**
     * 手指滑动：入参与 [onPressFrom] 一致（[ancestor] 内的坐标）。
     * 沿路径按固定节奏补一组水波，形成一串跟着手指推开的涟漪。
     */
    fun onSwipeFrom(ancestor: View, x: Float, y: Float) {
        if (!isGlowOn()) return
        if (!ensureShader()) return
        val self = IntArray(2)
        val anc = IntArray(2)
        getLocationInWindow(self)
        ancestor.getLocationInWindow(anc)
        emitSwipePulse(x + anc[0] - self[0], y + anc[1] - self[1])
    }

    /** 屏幕坐标版：给不在本 View 层级里拿祖先坐标的手势用（如候选栏的 Logo / 折叠键手势） */
    fun onSwipeAtScreen(screenX: Float, screenY: Float) {
        if (!isGlowOn()) return
        if (!ensureShader()) return
        val self = IntArray(2)
        getLocationOnScreen(self)
        emitSwipePulse(screenX - self[0], screenY - self[1])
    }

    /** 抬手：涟漪自己会按寿命散完，这里只把节流复位 */
    fun endSwipe() {
        lastSwipeTime = 0L
    }

    /** 清掉原位落指的水波：手势一变成滑动，起手那团光就不该再留着了 */
    fun cancelPresses() {
        if (presses.isEmpty()) return
        presses.clear()
        invalidate()
    }

    private fun emitSwipePulse(cx: Float, cy: Float) {
        val now = SystemClock.uptimeMillis()
        if (lastSwipeTime != 0L && now - lastSwipeTime < SWIPE_INTERVAL_MS) return
        lastSwipeTime = now
        // 滑动途中用短一点、圈数少一点的涟漪，避免整条路径糊成一片亮带
        addPress(cx, cy, SWIPE_DURATION_MS, SWIPE_LAPS, SWIPE_ALPHA)
    }

    private fun addPress(cx: Float, cy: Float, durationMs: Long, laps: Int, alphaScale: Float) {
        if (presses.size >= MAX_PRESSES) presses.removeAt(0)
        presses.add(Press(cx, cy, SystemClock.uptimeMillis(), durationMs, laps, alphaScale))
        // 先立刻画第一帧，避免等到下一次按键才出现
        postInvalidateRegion(cx, cy, shaderRadius)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = this
    }

    override fun onDetachedFromWindow() {
        if (attached === this) attached = null
        presses.clear()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (presses.isEmpty()) return
        if (!isGlowOn()) {
            presses.clear()
            return
        }
        if (!ensureShader()) {
            presses.clear()
            return
        }
        val radius = shaderRadius
        val baseDuration = prefs.touchGlowDuration.getValue().toLong().coerceAtLeast(MIN_DURATION_MS.toLong())
        val now = SystemClock.uptimeMillis()

        dirtyRect.setEmpty()
        val iterator = presses.iterator()
        while (iterator.hasNext()) {
            val press = iterator.next()
            val duration = if (press.durationMs > 0L) press.durationMs else baseDuration
            val elapsed = (now - press.startTime).toFloat()
            val life = duration + LAP_DELAY_MS * (press.laps - 1)
            if (elapsed >= life) {
                iterator.remove()
                continue
            }
            var drawn = false
            for (lap in 0 until press.laps) {
                val t = elapsed - lap * LAP_DELAY_MS
                if (t < 0f) continue
                val p = t / duration
                if (p >= 1f) continue
                val env = envelope(p)
                if (env <= 0.01f) continue
                // 半径：从 START_SCALE × R 匀速扩到 R
                val scale = START_SCALE + (1f - START_SCALE) * p
                val lapAlpha = LAP_ALPHA[lap.coerceAtMost(LAP_ALPHA.size - 1)]
                val alpha = (255f * env * lapAlpha * press.alphaScale).toInt().coerceIn(0, 255)
                if (alpha <= 0) continue
                paint.shader = shader
                paint.alpha = alpha
                canvas.save()
                canvas.translate(press.cx, press.cy)
                canvas.scale(scale, scale)
                canvas.drawCircle(0f, 0f, radius, paint)
                canvas.restore()
                drawn = true
            }
            if (drawn) unionDirty(press.cx, press.cy, radius)
        }
        paint.shader = null
        paint.alpha = 255

        if (presses.isNotEmpty() && !dirtyRect.isEmpty) {
            postInvalidateOnAnimation(
                dirtyRect.left.toInt() - 1,
                dirtyRect.top.toInt() - 1,
                dirtyRect.right.toInt() + 1,
                dirtyRect.bottom.toInt() + 1
            )
        }
    }

    /**
     * 单层光波的亮度包络：起手 [FADE_IN] 段线性升到 1，尾巴 [FADE_OUT] 段线性收到 0。
     * 中间是一段满亮度，保证「推出去」的那一瞬够亮。
     */
    private fun envelope(p: Float): Float {
        val up = (p / FADE_IN).coerceAtMost(1f)
        val down = ((1f - p) / FADE_OUT).coerceAtMost(1f)
        return up * down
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
                colors, floatArrayOf(0f, 0.30f, 0.52f, 0.85f, 1f),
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
        withAlphaScale(center, 0.55f),
        withAlphaScale(center, 0.95f),
        center,
        withAlphaScale(center, 0.25f),
        withAlphaScale(center, 0f)
    )

    private fun withAlphaScale(color: Int, scale: Float): Int =
        (color and 0x00FFFFFF) or (((Color.alpha(color) * scale).toInt().coerceIn(0, 255)) shl 24)

    companion object {
        /** 当前挂在键盘上的那一层光效，供候选栏这类子 View 的手势直接投递滑动光效 */
        @Volatile
        var attached: KeyGapGlow? = null
            private set

        private const val MAX_PRESSES = 8
        private const val MAX_SPREAD_DP = 200f
        private const val MIN_DURATION_MS = 120

        /** 一次落指推几圈水波 */
        private const val LAPS = 3
        /** 相邻两圈之间隔多久出生（ms），越小越「成片」，越大越「一圈一圈」 */
        private const val LAP_DELAY_MS = 100L
        /** 每一圈起手的半径是最大半径的多少 */
        private const val START_SCALE = 0.30f
        /** 由内到外每圈的亮度权重 */
        private val LAP_ALPHA = floatArrayOf(1f, 0.66f, 0.42f)
        /** 起手段占比（快） */
        private const val FADE_IN = 0.12f
        /** 收尾段占比（慢） */
        private const val FADE_OUT = 0.52f

        /** 滑动时两组涟漪之间的间隔（ms）：太密会糊成亮带，太疏会断档 */
        private const val SWIPE_INTERVAL_MS = 110L
        /** 滑动涟漪的寿命（ms），比点按短，形成一串逐渐消散的水波 */
        private const val SWIPE_DURATION_MS = 300L
        /** 滑动涟漪推几圈 */
        private const val SWIPE_LAPS = 2
        /** 滑动涟漪整体亮度 */
        private const val SWIPE_ALPHA = 0.85f
    }
}
