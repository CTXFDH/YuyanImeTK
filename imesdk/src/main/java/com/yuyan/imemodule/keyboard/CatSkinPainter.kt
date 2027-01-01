package com.yuyan.imemodule.keyboard

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.hypot

/**
 * 猫咪静态矢量绘制器：键盘浮层 [CatCompanionView] 与设置页猫头像共用，避免两份绘制代码漂移。
 *
 * 坐标以猫中心为原点、单位 dp；调用方负责 translate/scale 与密度换算。
 * 造型：斗篷铃铛形身体 + 耳尖 + 两只豆脚 + 白眼球竖瞳 + 两侧胡须 + 小粉鼻，斑纹按皮肤绘制。
 */
internal object CatSkinPainter {

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val leftFootPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rightFootPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val eyeWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pupilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val nosePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#E8929A")
    }
    private val whiskerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val lidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val markFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val markStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val blushPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F68DA7") }
    private val sweatPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#7EC8FF")
    }
    private val comboTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#10B981")
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
    }
    private val comboEchoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#3BE0A0")
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
    }

    private val bodyPath = Path()
    private val markPath = Path()
    private val tmpRect = RectF()

    /**
     * 在 [cx, cy]（像素）处画一只猫。
     *
     * @param d 密度（dp→px）；[gazeX]/[gazeY] 视线方向 -1~1；[eyeClosed] 是否闭眼；
     * @param angry 生气表情（退格时）：怒眉 + 下弯眯眼缝，不画大眼竖瞳；
     * @param coverEyes 捂眼（密码框）：双爪垫盖住双眼；[scale] 整体缩放。
     */
    fun drawCat(
        canvas: Canvas,
        skin: CatCompanionView.CatSkin,
        cx: Float,
        cy: Float,
        d: Float,
        gazeX: Float = 0f,
        gazeY: Float = 0f,
        eyeClosed: Boolean = false,
        angry: Boolean = false,
        coverEyes: Boolean = false,
        scale: Float = 1f,
    ) {
        applyColors(skin)

        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(scale, scale)

        drawFeet(canvas, d, skin)
        drawBody(canvas, d)
        drawMarkings(canvas, d, skin)
        drawWhiskers(canvas, d)
        drawNose(canvas, d)
        drawEyes(canvas, d, skin, gazeX, gazeY, eyeClosed, angry, coverEyes)

        canvas.restore()
    }

    /**
     * 绘制在飞汗珠。位置/速度由 [CatCompanionView] 推进为抛物线，这里只按生命周期淡入淡出并画水滴。
     */
    fun drawSweatDrops(canvas: Canvas, d: Float, drops: Array<SweatDrop>, cx: Float, cy: Float) {
        for (drop in drops) {
            if (!drop.active) continue
            val t = (drop.ageMs / drop.lifeMs).coerceIn(0f, 1f)
            sweatPaint.alpha = (Math.sin(t * Math.PI) * 235).toInt().coerceIn(0, 255)
            val sx = cx + drop.offX * d
            val sy = cy + drop.offY * d
            val angleDeg = (Math.atan2(drop.vy.toDouble(), drop.vx.toDouble()) * 180.0 / Math.PI).toFloat() - 90f

            canvas.save()
            canvas.translate(sx, sy)
            canvas.scale(d, d)
            canvas.rotate(angleDeg * 0.25f)
            canvas.scale(drop.scale, drop.scale)

            markPath.reset()
            markPath.moveTo(0f, -4.2f)
            markPath.quadTo(3.0f, 0.6f, 0f, 3.0f)
            markPath.quadTo(-3.0f, 0.6f, 0f, -4.2f)
            markPath.close()
            canvas.drawPath(markPath, sweatPaint)
            canvas.restore()
        }
    }

    private fun applyColors(skin: CatCompanionView.CatSkin) {
        bodyPaint.color = skin.bodyColor
        leftFootPaint.color = skin.leftPawColor
        rightFootPaint.color = skin.rightPawColor
        eyeWhitePaint.color = skin.eyeWhiteColor
        pupilPaint.color = skin.pupilColor
        whiskerPaint.color = skin.whiskerColor
        lidPaint.color = skin.lidColor
    }

    private fun buildBodyPath() {
        bodyPath.reset()
        bodyPath.moveTo(0f, -12.8f)
        bodyPath.quadTo(5.2f, -13.2f, 11.6f, -21.6f)
        bodyPath.quadTo(13.2f, -23.0f, 14.0f, -20.8f)
        bodyPath.cubicTo(15.2f, -14.0f, 18.6f, -5.5f, 18.2f, 2.8f)
        bodyPath.quadTo(17.8f, 8.8f, 14.6f, 11.4f)
        bodyPath.lineTo(BODY_FLARE_X, BODY_BOTTOM_Y)
        bodyPath.lineTo(-BODY_FLARE_X, BODY_BOTTOM_Y)
        bodyPath.lineTo(-14.6f, 11.4f)
        bodyPath.quadTo(-17.8f, 8.8f, -18.2f, 2.8f)
        bodyPath.cubicTo(-18.6f, -5.5f, -15.2f, -14.0f, -14.0f, -20.8f)
        bodyPath.quadTo(-13.2f, -23.0f, -11.6f, -21.6f)
        bodyPath.quadTo(-5.2f, -13.2f, 0f, -12.8f)
        bodyPath.close()
    }

    private fun drawBody(canvas: Canvas, d: Float) {
        buildBodyPath()
        canvas.save()
        canvas.scale(d, d)
        canvas.drawPath(bodyPath, bodyPaint)
        canvas.restore()
    }

    private fun drawFeet(canvas: Canvas, d: Float, skin: CatCompanionView.CatSkin) {
        val bottomY = BODY_BOTTOM_Y
        val footCenterY = bottomY + 4.2f
        val ankleW = 3.0f
        val footRx = 4.0f
        val footRy = 4.6f

        fun drawOneFoot(fx: Float, paw: Paint) {
            markPath.reset()
            markPath.moveTo(fx - ankleW * 0.7f, bottomY - 1.2f)
            markPath.lineTo(fx + ankleW * 0.7f, bottomY - 1.2f)
            markPath.lineTo(fx + ankleW * 0.7f, footCenterY)
            markPath.lineTo(fx - ankleW * 0.7f, footCenterY)
            markPath.close()

            canvas.save()
            canvas.scale(d, d)
            canvas.drawPath(markPath, paw)
            tmpRect.set(fx - footRx, footCenterY - footRy, fx + footRx, footCenterY + footRy)
            canvas.drawOval(tmpRect, paw)
            canvas.restore()
        }

        drawOneFoot(-8.6f, leftFootPaint)
        drawOneFoot(8.6f, rightFootPaint)
    }

    private fun drawMarkings(canvas: Canvas, d: Float, skin: CatCompanionView.CatSkin) {
        when (skin) {
            CatCompanionView.CatSkin.BLACK -> return
            CatCompanionView.CatSkin.ORANGE -> drawOrange(canvas, d)
            CatCompanionView.CatSkin.CALICO -> drawCalico(canvas, d)
            CatCompanionView.CatSkin.SIAMESE -> drawSiamese(canvas, d)
        }
    }

    private fun drawOrange(canvas: Canvas, d: Float) {
        canvas.save()
        canvas.scale(d, d)
        buildBodyPath()
        canvas.clipPath(bodyPath)

        markFillPaint.color = Color.parseColor("#FFD2C2")
        markPath.reset()
        markPath.moveTo(-12.2f, -19.2f)
        markPath.lineTo(-14.0f, -12.2f)
        markPath.lineTo(-7.6f, -13.5f)
        markPath.close()
        canvas.drawPath(markPath, markFillPaint)
        markPath.reset()
        markPath.moveTo(12.2f, -19.2f)
        markPath.lineTo(14.0f, -12.2f)
        markPath.lineTo(7.6f, -13.5f)
        markPath.close()
        canvas.drawPath(markPath, markFillPaint)

        markStrokePaint.color = Color.parseColor("#C96A18")
        markStrokePaint.strokeWidth = 2.0f
        canvas.drawLine(0f, -13.5f, 0f, -8.2f, markStrokePaint)
        canvas.drawLine(-3.6f, -13.2f, -2.8f, -8.8f, markStrokePaint)
        canvas.drawLine(3.6f, -13.2f, 2.8f, -8.8f, markStrokePaint)

        markFillPaint.color = Color.parseColor("#FFF0D8")
        tmpRect.set(-9.5f, 6.0f, 9.5f, 17.5f)
        canvas.drawOval(tmpRect, markFillPaint)

        canvas.restore()
    }

    private fun drawCalico(canvas: Canvas, d: Float) {
        canvas.save()
        canvas.scale(d, d)
        buildBodyPath()
        canvas.clipPath(bodyPath)

        markFillPaint.color = Color.parseColor("#F08C3A")
        tmpRect.set(-23f, -25f, 2.5f, -4.0f)
        canvas.drawOval(tmpRect, markFillPaint)

        markFillPaint.color = Color.parseColor("#26282E")
        tmpRect.set(3.0f, -25f, 24f, 3.5f)
        canvas.drawOval(tmpRect, markFillPaint)

        markFillPaint.color = Color.parseColor("#F08C3A")
        canvas.drawCircle(13.5f, 12.5f, 6.5f, markFillPaint)

        blushPaint.alpha = 115
        tmpRect.set(-13.5f, 4.6f, -8.0f, 7.4f)
        canvas.drawOval(tmpRect, blushPaint)
        tmpRect.set(8.0f, 4.6f, 13.5f, 7.4f)
        canvas.drawOval(tmpRect, blushPaint)

        canvas.restore()
    }

    private fun drawSiamese(canvas: Canvas, d: Float) {
        canvas.save()
        canvas.scale(d, d)
        buildBodyPath()
        canvas.clipPath(bodyPath)

        markFillPaint.color = Color.parseColor("#473025")
        tmpRect.set(-22f, -26f, -3.0f, -9.5f)
        canvas.drawOval(tmpRect, markFillPaint)
        tmpRect.set(3.0f, -26f, 22f, -9.5f)
        canvas.drawOval(tmpRect, markFillPaint)

        markFillPaint.color = Color.parseColor("#4A3226")
        tmpRect.set(-14.0f, -8.0f, 14.0f, 10.5f)
        canvas.drawOval(tmpRect, markFillPaint)

        canvas.restore()
    }

    private fun drawWhiskers(canvas: Canvas, d: Float) {
        whiskerPaint.strokeWidth = 1.05f
        canvas.save()
        canvas.scale(d, d)
        canvas.drawLine(-10.8f, 6.8f, -19.2f, 7.2f, whiskerPaint)
        canvas.drawLine(-10.8f, 8.7f, -19.8f, 10.1f, whiskerPaint)
        canvas.drawLine(-10.6f, 10.5f, -18.6f, 13.0f, whiskerPaint)
        canvas.drawLine(10.8f, 6.8f, 19.2f, 7.2f, whiskerPaint)
        canvas.drawLine(10.8f, 8.7f, 19.8f, 10.1f, whiskerPaint)
        canvas.drawLine(10.6f, 10.5f, 18.6f, 13.0f, whiskerPaint)
        canvas.restore()
    }

    private fun drawNose(canvas: Canvas, d: Float) {
        val noseY = 3.0f
        markPath.reset()
        markPath.moveTo(-1.2f, noseY)
        markPath.lineTo(1.2f, noseY)
        markPath.lineTo(0f, noseY + 1.6f)
        markPath.close()
        canvas.save()
        canvas.scale(d, d)
        canvas.drawPath(markPath, nosePaint)
        canvas.restore()
    }

    /**
     * 绘制里程碑连击气泡。位置/生命周期由 [CatCompanionView] 推进，这里做弹性回弹入场、回声放大淡出与收尾淡出。
     */
    fun drawComboPopup(canvas: Canvas, d: Float, popup: ComboPopup, cx: Float, cy: Float) {
        if (!popup.active) return
        val t = (popup.ageMs / popup.lifeMs).coerceIn(0f, 1f)
        val headRadiusX = 19.8f
        val baseX = cx - headRadiusX * d - 8f * d
        val baseY = cy - 6f * d - 12f * d * t

        // 入场弹性回弹：前段放大过冲，随后稳定到 1
        val popScale = if (t < 0.18f) {
            val k = t / 0.18f
            0.65f + 0.50f * Math.sin(k * Math.PI * 0.65).toFloat()
        } else 1f

        // 短暂放大上飘的浅色回声
        if (t < 0.35f) {
            val echoT = t / 0.35f
            comboEchoPaint.textSize = 17.5f * d
            comboEchoPaint.alpha = ((1f - echoT) * 185f).toInt().coerceIn(0, 255)
            canvas.save()
            canvas.translate(baseX + 4f * d, baseY - 2f * d - 6f * d * echoT)
            val es = 1f + 0.25f * echoT
            canvas.scale(es, es)
            canvas.drawText(popup.text, 0f, 0f, comboEchoPaint)
            canvas.restore()
        }

        comboTextPaint.textSize = 14.5f * d
        comboTextPaint.alpha = if (t > 0.55f) {
            ((1f - (t - 0.55f) / 0.45f) * 255f).toInt().coerceIn(0, 255)
        } else 255
        canvas.save()
        canvas.translate(baseX, baseY)
        canvas.scale(popScale, popScale)
        canvas.drawText(popup.text, 0f, 0f, comboTextPaint)
        canvas.restore()
    }

    /**
     * 画两条正在动画的弹性爪臂：肩点到落指端点走二次贝塞尔，先描轮廓再盖爪色主线，端点补爪垫。
     * 只画处于动画中的爪臂；REST 态手臂藏在身体后，不露出避免和底部豆脚混淆。
     */
    fun drawPaws(
        canvas: Canvas,
        d: Float,
        leftPaw: PawState,
        rightPaw: PawState,
        skin: CatCompanionView.CatSkin,
        cx: Float,
        cy: Float,
    ) {
        drawOnePaw(canvas, d, leftPaw, skin, cy)
        drawOnePaw(canvas, d, rightPaw, skin, cy)
    }

    private fun drawOnePaw(canvas: Canvas, d: Float, paw: PawState, skin: CatCompanionView.CatSkin, cy: Float) {
        if (!paw.isAnimating()) return
        val ax = paw.anchorX
        val ay = cy + PAW_SHOULDER_OFFSET_Y * d
        val tx = paw.tipX
        val ty = paw.tipY

        val dx = tx - ax
        val dy = ty - ay
        val len = hypot(dx, dy)
        if (len < 1f) return
        val nx = -dy / len
        val ny = dx / len
        val bend = if (paw.phase == PawPhase.RETRACTING) 4.5f * d else 1.5f * d
        val cpx = (ax + tx) / 2f + nx * bend * paw.whipSign
        val cpy = (ay + ty) / 2f + ny * bend * paw.whipSign

        val pawColor = if (paw.isRight) skin.rightPawColor else skin.leftPawColor

        markStrokePaint.strokeCap = Paint.Cap.ROUND
        markPath.reset()
        markPath.moveTo(ax, ay)
        markPath.quadTo(cpx, cpy, tx, ty)

        // 先用闭眼色描一圈轮廓，深色身体上手臂不融成黑团
        markStrokePaint.color = skin.lidColor
        markStrokePaint.strokeWidth = 8.5f * d
        canvas.drawPath(markPath, markStrokePaint)
        // 再盖爪色主线
        markStrokePaint.color = pawColor
        markStrokePaint.strokeWidth = 6.5f * d
        canvas.drawPath(markPath, markStrokePaint)

        // 端点爪垫
        markFillPaint.color = pawColor
        tmpRect.set(tx - 3.4f * d, ty - 3.8f * d, tx + 3.4f * d, ty + 3.8f * d)
        canvas.drawOval(tmpRect, markFillPaint)
    }

    /** 画散落的爪印粒子：主垫椭圆 + 四趾圆，颜色取胡须色保证深浅键盘上都可见，alpha 随生命周期衰减 */
    fun drawPawPrints(canvas: Canvas, d: Float, prints: Array<PawPrintParticle>, skin: CatCompanionView.CatSkin) {
        markFillPaint.color = skin.whiskerColor
        for (p in prints) {
            if (!p.active) continue
            markFillPaint.alpha = (p.alpha * 225f).toInt().coerceIn(0, 255)
            canvas.save()
            canvas.translate(p.x, p.y)
            canvas.rotate(p.rotationDeg)
            canvas.scale(d * p.baseScale, d * p.baseScale)

            tmpRect.set(-2.3f, -1.2f, 2.3f, 5.4f)
            canvas.drawOval(tmpRect, markFillPaint)
            canvas.drawCircle(-5.8f, -2.2f, 1.85f, markFillPaint)
            canvas.drawCircle(5.8f, -2.2f, 1.85f, markFillPaint)
            canvas.drawCircle(-2.2f, -5.2f, 1.95f, markFillPaint)
            canvas.drawCircle(2.2f, -5.2f, 1.95f, markFillPaint)

            canvas.restore()
        }
        markFillPaint.alpha = 255
    }

    private fun drawEyes(
        canvas: Canvas,
        d: Float,
        skin: CatCompanionView.CatSkin,
        gazeX: Float,
        gazeY: Float,
        eyeClosed: Boolean,
        angry: Boolean,
        coverEyes: Boolean,
    ) {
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
        val gx = gazeX * maxShiftX
        val gy = gazeY * maxShiftY

        canvas.save()
        canvas.scale(d, d)

        if (eyeClosed) {
            lidPaint.strokeWidth = 1.45f
            canvas.drawLine(leftEx - 4.5f, eyeY - 1.4f, leftEx + 4.0f, eyeY + 1.0f, lidPaint)
            canvas.drawLine(rightEx + 4.5f, eyeY - 1.4f, rightEx - 4.0f, eyeY + 1.0f, lidPaint)
            canvas.restore()
            return
        }

        if (angry) {
            // 怒眉：内侧低、外侧高的两条斜线；下弯半月形眯眼缝。用 lidColor，深色身体上也可见
            lidPaint.strokeWidth = 1.8f
            canvas.drawLine(-3.2f, -3.6f, -8.8f, -5.8f, lidPaint)
            canvas.drawLine(3.2f, -3.6f, 8.8f, -5.8f, lidPaint)
            markPath.reset()
            markPath.moveTo(-3.6f, -0.2f)
            markPath.quadTo(-6.8f, 1.6f, -9.6f, -0.2f)
            canvas.drawPath(markPath, lidPaint)
            markPath.reset()
            markPath.moveTo(3.6f, -0.2f)
            markPath.quadTo(6.8f, 1.6f, 9.6f, -0.2f)
            canvas.drawPath(markPath, lidPaint)
            canvas.restore()
            return
        }

        if (coverEyes) {
            // 捂眼也先露出一点眼白（不画瞳孔），再用两条抬起的手臂斜线挡在眼前
            canvas.save()
            canvas.rotate(-6f, leftEx, eyeY)
            tmpRect.set(leftEx - eyeRx, eyeY - eyeRy, leftEx + eyeRx, eyeY + eyeRy)
            canvas.drawOval(tmpRect, eyeWhitePaint)
            canvas.restore()

            canvas.save()
            canvas.rotate(6f, rightEx, eyeY)
            tmpRect.set(rightEx - eyeRx, eyeY - eyeRy, rightEx + eyeRx, eyeY + eyeRy)
            canvas.drawOval(tmpRect, eyeWhitePaint)
            canvas.restore()

            // 抬起的手臂：先用闭眼色描一圈轮廓，深色身体上手臂不融成黑团；再盖爪色主线
            markStrokePaint.strokeCap = Paint.Cap.ROUND
            markStrokePaint.color = skin.lidColor
            markStrokePaint.strokeWidth = 9.4f
            canvas.drawLine(-11.0f, 13.0f, -6.8f, -0.5f, markStrokePaint)
            canvas.drawLine(11.0f, 13.0f, 6.8f, -0.5f, markStrokePaint)
            markStrokePaint.strokeWidth = 7.4f
            markStrokePaint.color = skin.leftPawColor
            canvas.drawLine(-11.0f, 13.0f, -6.8f, -0.5f, markStrokePaint)
            markStrokePaint.color = skin.rightPawColor
            canvas.drawLine(11.0f, 13.0f, 6.8f, -0.5f, markStrokePaint)

            canvas.restore()
            return
        }

        canvas.save()
        canvas.rotate(-6f, leftEx, eyeY)
        tmpRect.set(leftEx - eyeRx, eyeY - eyeRy, leftEx + eyeRx, eyeY + eyeRy)
        canvas.drawOval(tmpRect, eyeWhitePaint)
        canvas.restore()

        canvas.save()
        canvas.rotate(6f, rightEx, eyeY)
        tmpRect.set(rightEx - eyeRx, eyeY - eyeRy, rightEx + eyeRx, eyeY + eyeRy)
        canvas.drawOval(tmpRect, eyeWhitePaint)
        canvas.restore()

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

    const val BODY_BOTTOM_Y = 12.2f
    const val BODY_FLARE_X = 17.6f

    /** 爪臂肩点相对猫中心的纵向偏移（dp） */
    private const val PAW_SHOULDER_OFFSET_Y = 11.5f
}
