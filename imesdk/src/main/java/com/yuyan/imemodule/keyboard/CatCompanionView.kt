package com.yuyan.imemodule.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import com.yuyan.imemodule.prefs.AppPrefs
import com.yuyan.imemodule.view.preference.ManagedPreference
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * 陪伴猫咪浮层：透明覆盖在键盘卡片最上层，不参与点击、不拦截触摸。
 *
 * 造型：纯代码矢量的一只黑猫——斗篷铃铛形身体（含耳尖隆起）、两只下垂豆脚、
 * 大白眼椭圆配深色竖瞳、两侧各三根胡须、小粉鼻。后续再扩展橘/三花/暹罗配色与切换。
 *
 * 动画能力：
 *  - 定时自动眨眼（隔几秒随机闭一次眼）；
 *  - 呼吸起伏（身体围绕中心轻微缩放）；
 *  - 视线跟随最近一次按压方向，抬手一段时间后视线回中。
 *
 * 帧循环：30fps 驱动重绘；偏好关闭时降频省电。位置、大小与多猫切换、彩蛋状态机留到后续迭代。
 */
internal class CatCompanionView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val prefs = AppPrefs.getInstance().internal
    private val catEnablePref = prefs.companionCatEnable

    // 黑猫配色
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#141518")
    }
    private val footPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#141518")
    }
    private val eyeWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val pupilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#141518")
    }
    private val nosePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#E8929A")
    }
    private val whiskerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#B5B9C2")
    }
    private val lidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#B5B9C2")
    }

    private val bodyPath = Path()
    private val nosePath = Path()
    private val tmpRect = RectF()

    /** 闭眼截止时刻（uptimeMillis），眨眼窗口内画闭眼 */
    private var blinkUntil = 0L
    /** 下一次自动眨眼时刻 */
    private var nextBlinkAt = 0L

    /** 当前视线方向（-1~1）与目标方向，相对猫中心 */
    private var lookDirX = 0f
    private var lookDirY = 0f
    private var targetDirX = 0f
    private var targetDirY = 0f
    /** 最近一次按压时刻，超时后视线回中 */
    private var lastPressAt = 0L

    /** 偏好切换（开/关）后立刻重绘：猫是常驻显示，不像光效那样要等下一次按键 */
    private val catPrefListener = ManagedPreference.OnChangeListener<Boolean> { _, _ -> invalidate() }

    /** 帧循环：开启时 30fps 重绘，关闭时降频等待 */
    private val tick: Runnable = Runnable {
        if (isCatOn()) {
            invalidate()
            postDelayed(tick, FRAME_INTERVAL_MS)
        } else {
            postDelayed(tick, SLOW_INTERVAL_MS)
        }
    }

    init {
        // 这一层只负责画猫：不参与点击、不被无障碍读到、不画背景
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setWillNotDraw(false)
    }

    fun isCatOn(): Boolean = catEnablePref.getValue()

    /**
     * 手指按下：接住落指坐标，触发一次眨眼，并把视线朝按压方向偏。
     * 入参是祖先 [ancestor] 内的坐标，坐标换算与 [KeyGapGlow.onPressFrom] 一致。
     */
    fun onPressFrom(ancestor: View, x: Float, y: Float) {
        if (!isCatOn()) return
        val now = SystemClock.uptimeMillis()
        blinkUntil = now + BLINK_DURATION_MS

        val selfLoc = IntArray(2)
        val ancLoc = IntArray(2)
        getLocationInWindow(selfLoc)
        ancestor.getLocationInWindow(ancLoc)
        val px = x + ancLoc[0] - selfLoc[0]
        val py = y + ancLoc[1] - selfLoc[1]

        val density = resources.displayMetrics.density
        val center = computeCenter(density)
        val cx = center.first
        val cy = center.second

        var dx = px - cx
        var dy = py - cy
        val len = hypot(dx, dy)
        if (len > 1f) {
            dx /= len
            dy /= len
            targetDirX = dx
            targetDirY = dy
            lastPressAt = now
        }
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        catEnablePref.registerOnChangeListener(catPrefListener)
        nextBlinkAt = SystemClock.uptimeMillis() + Random.nextLong(2000, 4000)
        postDelayed(tick, FRAME_INTERVAL_MS)
    }

    override fun onDetachedFromWindow() {
        catEnablePref.unregisterOnChangeListener(catPrefListener)
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (!isCatOn() || width <= 0 || height <= 0) return

        val now = SystemClock.uptimeMillis()

        // 定时自动眨眼：到点闭一次眼，并重排下一次随机间隔
        if (now >= nextBlinkAt) {
            blinkUntil = now + BLINK_DURATION_MS
            nextBlinkAt = now + Random.nextLong(BLINK_MIN_MS, BLINK_MAX_MS)
        }
        val eyeClosed = now < blinkUntil

        // 视线回中：超过保持时间没有按压，目标方向归零
        if (now - lastPressAt > LOOK_HOLD_MS) {
            targetDirX = 0f
            targetDirY = 0f
        }
        // 当前视线向目标方向平滑插值
        lookDirX += (targetDirX - lookDirX) * LOOK_INTERP
        lookDirY += (targetDirY - lookDirY) * LOOK_INTERP

        // 呼吸起伏：围绕中心的轻微正弦缩放
        val breath = (1f + BREATH_AMP * sin(2.0 * Math.PI * now / BREATH_PERIOD_MS).toFloat())
        val density = resources.displayMetrics.density
        val center = computeCenter(density)
        val cx = center.first
        val cy = center.second

        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(breath, breath)

        drawFeet(canvas, density)
        drawBody(canvas, density)
        drawWhiskers(canvas, density)
        drawNose(canvas, density)
        drawEyes(canvas, density, eyeClosed)

        canvas.restore()
    }

    /** 猫中心坐标（静态，不随呼吸缩放偏移） */
    private fun computeCenter(density: Float): Pair<Float, Float> {
        val cx = width - MARGIN_END_DP * density - BODY_HALF_W * density
        val cy = MARGIN_TOP_DP * density + BODY_TOP_H * density
        return cx to cy
    }

    /** 斗篷铃铛形身体：头顶略尖、两侧向上收出耳尖、外弧到底部平沿 */
    private fun drawBody(canvas: Canvas, d: Float) {
        val s = 1f
        val bottomY = BODY_BOTTOM_Y * s
        val flareX = BODY_FLARE_X * s

        bodyPath.reset()
        bodyPath.moveTo(0f, -12.8f * s)
        bodyPath.quadTo(5.2f * s, -13.2f * s, 11.6f * s, -21.6f * s)
        bodyPath.quadTo(13.2f * s, -23.0f * s, 14.0f * s, -20.8f * s)
        bodyPath.cubicTo(
            15.2f * s, -14.0f * s,
            18.6f * s, -5.5f * s,
            18.2f * s, 2.8f * s
        )
        bodyPath.quadTo(17.8f * s, 8.8f * s, 14.6f * s, 11.4f * s)
        bodyPath.lineTo(flareX, bottomY)
        bodyPath.lineTo(-flareX, bottomY)
        bodyPath.lineTo(-14.6f * s, 11.4f * s)
        bodyPath.quadTo(-17.8f * s, 8.8f * s, -18.2f * s, 2.8f * s)
        bodyPath.cubicTo(
            -18.6f * s, -5.5f * s,
            -15.2f * s, -14.0f * s,
            -14.0f * s, -20.8f * s
        )
        bodyPath.quadTo(-13.2f * s, -23.0f * s, -11.6f * s, -21.6f * s)
        bodyPath.quadTo(-5.2f * s, -13.2f * s, 0f, -12.8f * s)
        bodyPath.close()

        // 坐标都是 dp，乘 density 落到像素
        canvas.save()
        canvas.scale(d, d)
        canvas.drawPath(bodyPath, bodyPaint)
        canvas.restore()
    }

    /** 两只下垂豆脚，画在身体下层，脚踝被身体底边盖住 */
    private fun drawFeet(canvas: Canvas, d: Float) {
        val bottomY = BODY_BOTTOM_Y
        val footCenterY = bottomY + 4.2f
        val ankleW = 3.0f
        val footRx = 4.0f
        val footRy = 4.6f

        fun drawOneFoot(fx: Float) {
            // 脚踝
            bodyPath.reset()
            bodyPath.moveTo(fx - ankleW * 0.7f, bottomY - 1.2f)
            bodyPath.lineTo(fx + ankleW * 0.7f, bottomY - 1.2f)
            bodyPath.lineTo(fx + ankleW * 0.7f, footCenterY)
            bodyPath.lineTo(fx - ankleW * 0.7f, footCenterY)
            bodyPath.close()

            canvas.save()
            canvas.scale(d, d)
            canvas.drawPath(bodyPath, footPaint)
            tmpRect.set(fx - footRx, footCenterY - footRy, fx + footRx, footCenterY + footRy)
            canvas.drawOval(tmpRect, footPaint)
            canvas.restore()
        }

        drawOneFoot(-8.6f)
        drawOneFoot(8.6f)
    }

    /** 两侧各三根胡须 */
    private fun drawWhiskers(canvas: Canvas, d: Float) {
        whiskerPaint.strokeWidth = 1.05f
        canvas.save()
        canvas.scale(d, d)

        // 左
        canvas.drawLine(-10.8f, 6.8f, -19.2f, 7.2f, whiskerPaint)
        canvas.drawLine(-10.8f, 8.7f, -19.8f, 10.1f, whiskerPaint)
        canvas.drawLine(-10.6f, 10.5f, -18.6f, 13.0f, whiskerPaint)
        // 右
        canvas.drawLine(10.8f, 6.8f, 19.2f, 7.2f, whiskerPaint)
        canvas.drawLine(10.8f, 8.7f, 19.8f, 10.1f, whiskerPaint)
        canvas.drawLine(10.6f, 10.5f, 18.6f, 13.0f, whiskerPaint)

        canvas.restore()
    }

    /** 小粉鼻（倒三角） */
    private fun drawNose(canvas: Canvas, d: Float) {
        val noseY = 3.0f
        nosePath.reset()
        nosePath.moveTo(-1.2f, noseY)
        nosePath.lineTo(1.2f, noseY)
        nosePath.lineTo(0f, noseY + 1.6f)
        nosePath.close()
        canvas.save()
        canvas.scale(d, d)
        canvas.drawPath(nosePath, nosePaint)
        canvas.restore()
    }

    /** 白眼球 + 竖瞳（视线偏移）；闭眼时画两条短弧线 */
    private fun drawEyes(canvas: Canvas, d: Float, eyeClosed: Boolean) {
        val eyeOffsetX = 6.8f
        val eyeY = -1.0f
        val eyeRx = 5.15f
        val eyeRy = 5.65f
        val pupilRx = 2.05f
        val pupilRy = 3.45f
        val leftEx = -eyeOffsetX
        val rightEx = eyeOffsetX

        val maxShiftX = 2.0f
        val maxShiftY = 1.6f
        val gx = lookDirX * maxShiftX
        val gy = lookDirY * maxShiftY

        canvas.save()
        canvas.scale(d, d)

        if (eyeClosed) {
            lidPaint.strokeWidth = 1.45f
            canvas.drawLine(leftEx - 4.5f, eyeY - 1.4f, leftEx + 4.0f, eyeY + 1.0f, lidPaint)
            canvas.drawLine(rightEx + 4.5f, eyeY - 1.4f, rightEx - 4.0f, eyeY + 1.0f, lidPaint)
            canvas.restore()
            return
        }

        // 左白眼球（外旋 -6°）
        canvas.save()
        canvas.rotate(-6f, leftEx, eyeY)
        tmpRect.set(leftEx - eyeRx, eyeY - eyeRy, leftEx + eyeRx, eyeY + eyeRy)
        canvas.drawOval(tmpRect, eyeWhitePaint)
        canvas.restore()

        // 右白眼球（外旋 +6°）
        canvas.save()
        canvas.rotate(6f, rightEx, eyeY)
        tmpRect.set(rightEx - eyeRx, eyeY - eyeRy, rightEx + eyeRx, eyeY + eyeRy)
        canvas.drawOval(tmpRect, eyeWhitePaint)
        canvas.restore()

        // 竖瞳
        val lpx = leftEx + gx
        val lpy = eyeY + 0.4f + gy
        tmpRect.set(lpx - pupilRx, lpy - pupilRy, lpx + pupilRx, lpy + pupilRy)
        canvas.drawOval(tmpRect, pupilPaint)

        val rpx = rightEx + gx
        val rpy = eyeY + 0.4f + gy
        tmpRect.set(rpx - pupilRx, rpy - pupilRy, rpx + pupilRx, rpy + pupilRy)
        canvas.drawOval(tmpRect, pupilPaint)

        canvas.restore()
    }

    companion object {
        /** 猫本体边界（dp，原点在中心）：胡须端半宽、耳尖向上距离、脚底向下距离 */
        private const val BODY_HALF_W = 19.8f
        private const val BODY_TOP_H = 23.0f
        private const val BODY_BOTTOM_H = 16.6f
        /** 身体底部平沿 Y、底部外扩半宽（dp） */
        private const val BODY_BOTTOM_Y = 12.2f
        private const val BODY_FLARE_X = 17.6f

        private const val MARGIN_END_DP = 12f
        private const val MARGIN_TOP_DP = 6f

        /** 一次眨眼持续时长（ms） */
        private const val BLINK_DURATION_MS = 180L
        /** 自动眨眼间隔随机范围（ms） */
        private const val BLINK_MIN_MS = 3000L
        private const val BLINK_MAX_MS = 6000L

        /** 帧循环间隔：开启 30fps，关闭降频省电 */
        private const val FRAME_INTERVAL_MS = 33L
        private const val SLOW_INTERVAL_MS = 200L

        /** 呼吸周期（ms）与幅度（半径相对缩放比例） */
        private const val BREATH_PERIOD_MS = 2400.0
        private const val BREATH_AMP = 0.025f

        /** 视线：按压后保持时间、回中插值系数 */
        private const val LOOK_HOLD_MS = 1500L
        private const val LOOK_INTERP = 0.18f
    }
}
