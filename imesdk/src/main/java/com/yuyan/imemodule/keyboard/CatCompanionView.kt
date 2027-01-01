package com.yuyan.imemodule.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import com.yuyan.imemodule.prefs.AppPrefs
import com.yuyan.imemodule.view.preference.ManagedPreference

/**
 * 陪伴猫咪浮层：透明覆盖在键盘卡片最上层，不参与点击、不拦截触摸。
 *
 * MVP：一只简化矢量猫常驻角落，按键时眨一下眼。视线追踪、呼吸起伏、多猫切换、
 * 彩蛋状态机留到后续迭代；本层只负责把猫画出来，并把落指事件接住。
 */
internal class CatCompanionView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val prefs = AppPrefs.getInstance().internal
    private val catEnablePref = prefs.companionCatEnable

    private val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#E8D9C8")
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
        color = Color.parseColor("#33000000")
    }
    private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#2B211D")
    }
    private val nosePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#D98A8A")
    }
    private val earPath = Path()

    /** 闭眼截止时刻（uptimeMillis），眨眼窗口内画闭眼 */
    private var blinkUntil = 0L

    private val blinkReset = Runnable { invalidate() }

    /** 偏好切换（开/关）后立刻重绘：猫是常驻显示，不像光效那样要等下一次按键 */
    private val catPrefListener = ManagedPreference.OnChangeListener<Boolean> { _, _ -> invalidate() }

    init {
        // 这一层只负责画猫：不参与点击、不被无障碍读到、不画背景
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setWillNotDraw(false)
    }

    fun isCatOn(): Boolean = catEnablePref.getValue()

    /**
     * 手指按下：接住落指坐标（供后续视线/点头动画使用），MVP 只触发一次眨眼。
     * 入参是祖先 [ancestor] 内的坐标，坐标换算与 [KeyGapGlow.onPressFrom] 一致。
     */
    fun onPressFrom(ancestor: View, x: Float, y: Float) {
        if (!isCatOn()) return
        val now = android.os.SystemClock.uptimeMillis()
        blinkUntil = now + BLINK_DURATION_MS
        invalidate()
        removeCallbacks(blinkReset)
        postDelayed(blinkReset, BLINK_DURATION_MS)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        catEnablePref.registerOnChangeListener(catPrefListener)
    }

    override fun onDetachedFromWindow() {
        catEnablePref.unregisterOnChangeListener(catPrefListener)
        removeCallbacks(blinkReset)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (!isCatOn() || width <= 0 || height <= 0) return

        val density = resources.displayMetrics.density
        val catSize = 52f * density
        val r = catSize / 2f
        // 固定在卡片右上角，避开底部拖拽横条与右侧边缘
        val marginEnd = 12f * density
        val marginTop = 6f * density
        val cx = width - marginEnd - r
        val cy = marginTop + r

        val eyeClosed = android.os.SystemClock.uptimeMillis() < blinkUntil

        // 耳朵（先画，根部被头圆盖住）
        drawEar(canvas, cx - r * 0.62f, cy - r * 0.55f, cx - r * 0.82f, cy - r * 1.18f, cx - r * 0.18f, cy - r * 0.82f)
        drawEar(canvas, cx + r * 0.62f, cy - r * 0.55f, cx + r * 0.82f, cy - r * 1.18f, cx + r * 0.18f, cy - r * 0.82f)

        // 头
        canvas.drawCircle(cx, cy, r, headPaint)
        canvas.drawCircle(cx, cy, r, strokePaint)

        // 眼睛
        val eyeDX = r * 0.36f
        val eyeY = cy - r * 0.05f
        if (eyeClosed) {
            // 闭眼：两条短横线
            eyePaint.strokeWidth = 1.6f * density
            canvas.drawLine(cx - eyeDX - r * 0.12f, eyeY, cx - eyeDX + r * 0.12f, eyeY, eyePaint)
            canvas.drawLine(cx + eyeDX - r * 0.12f, eyeY, cx + eyeDX + r * 0.12f, eyeY, eyePaint)
        } else {
            canvas.drawCircle(cx - eyeDX, eyeY, r * 0.09f, eyePaint)
            canvas.drawCircle(cx + eyeDX, eyeY, r * 0.09f, eyePaint)
        }

        // 鼻子：小倒三角
        val noseY = cy + r * 0.18f
        earPath.reset()
        earPath.moveTo(cx - r * 0.10f, noseY)
        earPath.lineTo(cx + r * 0.10f, noseY)
        earPath.lineTo(cx, noseY + r * 0.12f)
        earPath.close()
        canvas.drawPath(earPath, nosePaint)
    }

    private fun drawEar(
        canvas: Canvas,
        x1: Float, y1: Float,
        x2: Float, y2: Float,
        x3: Float, y3: Float,
    ) {
        earPath.reset()
        earPath.moveTo(x1, y1)
        earPath.lineTo(x2, y2)
        earPath.lineTo(x3, y3)
        earPath.close()
        canvas.drawPath(earPath, headPaint)
        canvas.drawPath(earPath, strokePaint)
    }

    companion object {
        /** 一次眨眼持续时长（ms） */
        private const val BLINK_DURATION_MS = 180L
    }
}
