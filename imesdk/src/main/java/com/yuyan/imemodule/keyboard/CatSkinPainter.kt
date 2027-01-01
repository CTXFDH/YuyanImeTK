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
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val eyeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.9f
    }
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

    private var outlineColor = 0
    private var needsLightOutline = false
    private var pawPrintPrimary = 0
    private var pawPrintSecondary = 0
    private var isDarkMode = false

    private val bodyPath = Path()
    private val markPath = Path()
    private val tmpRect = RectF()

    /**
     * 在 [cx, cy]（像素）处画一只猫。
     *
     * @param d 密度（dp→px）；[gazeX]/[gazeY] 视线方向 -1~1；[eyeClosed] 是否闭眼；
     * @param angry 生气表情（退格时）：怒眉 + 下弯眯眼缝，不画大眼竖瞳；
     * @param coverEyes 捂眼（密码框）：双爪垫盖住双眼；[scale] 整体缩放；
     * @param sitScale 坐姿系数（1=坐着带豆脚、0=挂起收起身体），随姿态过渡。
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
        sitScale: Float = 1f,
        isDarkMode: Boolean = false,
    ) {
        applyColors(skin)
        this.isDarkMode = isDarkMode

        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(scale, scale)

        drawFeet(canvas, d, skin, sitScale)
        drawBody(canvas, d, skin, sitScale)
        drawMarkings(canvas, d, skin)
        drawWhiskers(canvas, d)
        drawEyes(canvas, d, skin, gazeX, gazeY, eyeClosed, angry, coverEyes, sitScale)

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
        outlineColor = skin.outlineColor
        needsLightOutline = skin.needsLightOutline
        pawPrintPrimary = skin.pawPrintPrimary
        pawPrintSecondary = skin.pawPrintSecondary
        leftFootPaint.color = skin.leftPawColor
        rightFootPaint.color = skin.rightPawColor
        eyeWhitePaint.color = skin.eyeWhiteColor
        pupilPaint.color = skin.pupilColor
        whiskerPaint.color = skin.whiskerColor
        lidPaint.color = skin.lidColor
        eyeBorderPaint.color = skin.outlineColor
    }

    private fun buildBodyPath(sitScale: Float = 1f) {
        // 挂起时身体底线上提、底部收窄；坐姿维持原有斗篷轮廓
        val bottomY = BODY_BOTTOM_Y_BASE + BODY_SIT_BOTTOM_DROP * sitScale
        val flareX = BODY_FLARE_X_BASE + BODY_SIT_FLARE_GROW * sitScale
        bodyPath.reset()
        bodyPath.moveTo(0f, -12.8f)
        bodyPath.quadTo(5.2f, -13.2f, 11.6f, -21.6f)
        bodyPath.quadTo(13.2f, -23.0f, 14.0f, -20.8f)
        bodyPath.cubicTo(15.2f, -14.0f, 18.6f, -5.5f, 18.2f, 2.8f)
        bodyPath.quadTo(17.8f, 8.8f, 14.6f, 11.4f)
        bodyPath.lineTo(flareX, bottomY)
        bodyPath.lineTo(-flareX, bottomY)
        bodyPath.lineTo(-14.6f, 11.4f)
        bodyPath.quadTo(-17.8f, 8.8f, -18.2f, 2.8f)
        bodyPath.cubicTo(-18.6f, -5.5f, -15.2f, -14.0f, -14.0f, -20.8f)
        bodyPath.quadTo(-13.2f, -23.0f, -11.6f, -21.6f)
        bodyPath.quadTo(-5.2f, -13.2f, 0f, -12.8f)
        bodyPath.close()
    }

    private fun drawBody(canvas: Canvas, d: Float, skin: CatCompanionView.CatSkin, sitScale: Float) {
        buildBodyPath(sitScale)
        canvas.save()
        canvas.scale(d, d)
        canvas.drawPath(bodyPath, bodyPaint)
        if (needsLightOutline || isDarkMode) {
            outlinePaint.color = if (skin == CatCompanionView.CatSkin.BLACK && isDarkMode) 0xFF3D424F.toInt() else outlineColor
            outlinePaint.strokeWidth = 1.15f
            canvas.drawPath(bodyPath, outlinePaint)
        }
        canvas.restore()
    }

    private fun drawFeet(canvas: Canvas, d: Float, skin: CatCompanionView.CatSkin, sitScale: Float) {
        // 挂起态豆脚收起，不画
        if (sitScale <= 0.05f) return
        val bottomY = BODY_BOTTOM_Y_BASE + BODY_SIT_BOTTOM_DROP * sitScale
        val footCenterY = bottomY + 4.2f * sitScale
        val ankleW = 3.0f * sitScale
        val footRx = 4.0f * sitScale
        val footRy = 4.6f * sitScale

        fun drawOneFoot(fx: Float, pawColor: Int) {
            if (needsLightOutline || isDarkMode) {
                markFillPaint.color = if (skin == CatCompanionView.CatSkin.BLACK) 0xFF3D424F.toInt() else outlineColor
                tmpRect.set(fx - footRx - 1.0f, footCenterY - footRy - 1.0f, fx + footRx + 1.0f, footCenterY + footRy + 1.0f)
                canvas.drawOval(tmpRect, markFillPaint)
            }
            markFillPaint.color = pawColor
            markPath.reset()
            markPath.moveTo(fx - ankleW * 0.7f, bottomY - 1.2f)
            markPath.lineTo(fx + ankleW * 0.7f, bottomY - 1.2f)
            markPath.lineTo(fx + ankleW * 0.7f, footCenterY)
            markPath.lineTo(fx - ankleW * 0.7f, footCenterY)
            markPath.close()
            canvas.drawPath(markPath, markFillPaint)
            tmpRect.set(fx - footRx, footCenterY - footRy, fx + footRx, footCenterY + footRy)
            canvas.drawOval(tmpRect, markFillPaint)
        }

        canvas.save()
        canvas.scale(d, d)
        drawOneFoot(-8.6f, skin.leftPawColor)
        drawOneFoot(8.6f, skin.rightPawColor)
        canvas.restore()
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
        postureBlend: Float,
    ) {
        drawOnePaw(canvas, d, leftPaw, skin, cy, postureBlend)
        drawOnePaw(canvas, d, rightPaw, skin, cy, postureBlend)
    }

    private fun drawOnePaw(canvas: Canvas, d: Float, paw: PawState, skin: CatCompanionView.CatSkin, cy: Float, blend: Float) {
        if (!(blend > 0.05f || paw.isAnimating())) return
        val ax = paw.anchorX
        val ay = cy + PAW_SHOULDER_OFFSET_Y * d
        // 静止垂臂长度随挂起 blend 过渡；动画中用状态机算出的端点
        val tx = paw.tipX
        val ty = if (paw.phase == PawPhase.REST) ay + PAW_HANG_LENGTH_DP * blend * d else paw.tipY

        val dx = tx - ax
        val dy = ty - ay
        val len = Math.max(1f, hypot(dx, dy))
        val nx = -dy / len
        val ny = dx / len

        markPath.reset()
        markPath.moveTo(ax, ay)
        if (paw.phase == PawPhase.RETRACTING) {
            // 收回：弯度按 sin(t·π) 包络，中段向外甩弧最大、首尾收直；弯幅不超过臂长 22%
            val t = (paw.elapsedMs / PAW_RETRACT_MS).coerceIn(0f, 1f)
            val envelope = Math.sin(t * Math.PI).toFloat()
            val bendPx = Math.min(PAW_MAX_BEND_DP * d, len * 0.22f) * envelope * paw.whipSign
            val cpx = (ax + tx) / 2f + nx * bendPx
            val cpy = (ay + ty) / 2f + ny * bendPx
            markPath.quadTo(cpx, cpy, tx, ty)
        } else if (paw.phase == PawPhase.REST) {
            // 挂起态垂臂：轻微外弯的柔软弧线
            val ctrlX = ax + (if (paw.isRight) 1f else -1f) * 1.8f * d
            val ctrlY = (ay + ty) / 2f
            markPath.quadTo(ctrlX, ctrlY, tx, ty)
        } else {
            // 伸出 / 停留：直线伸向按键
            markPath.lineTo(tx, ty)
        }

        val pawColor = if (paw.isRight) skin.rightPawColor else skin.leftPawColor

        markStrokePaint.strokeCap = Paint.Cap.ROUND
        // 浅色品种或深色模式先用轮廓色描一圈，深色身体上手臂不融成黑团
        if (needsLightOutline || isDarkMode) {
            markStrokePaint.color = if (skin == CatCompanionView.CatSkin.BLACK) 0xFF3D424F.toInt() else outlineColor
            markStrokePaint.strokeWidth = PAW_OUTLINE_WIDTH_DP * d
            canvas.drawPath(markPath, markStrokePaint)
        }
        // 再盖爪色主线
        markStrokePaint.color = pawColor
        markStrokePaint.strokeWidth = PAW_PAW_WIDTH_DP * d
        canvas.drawPath(markPath, markStrokePaint)
    }

    /** 画散落的爪印粒子：主垫椭圆 + 四趾圆，主/次色交替，alpha 随生命周期衰减 */
    fun drawPawPrints(canvas: Canvas, d: Float, prints: Array<PawPrintParticle>, skin: CatCompanionView.CatSkin) {
        var index = 0
 for (p in prints) {
            if (!p.active) continue
            markFillPaint.color = when {
                isDarkMode && skin == CatCompanionView.CatSkin.BLACK -> 0xFFE8ECF4.toInt()
                index % 2 == 0 -> pawPrintPrimary
                else -> pawPrintSecondary
            }
            markFillPaint.alpha = (p.alpha * 225f).toInt().coerceIn(0, 255)
            canvas.save()
            canvas.translate(p.x, p.y)
            canvas.rotate(p.rotationDeg)
            canvas.scale(d * p.baseScale, d * p.baseScale)

            tmpRect.set(-4.6f, -1.2f, 4.6f, 5.4f)
            canvas.drawOval(tmpRect, markFillPaint)
            canvas.drawCircle(-5.8f, -2.2f, 1.85f, markFillPaint)
            canvas.drawCircle(5.8f, -2.2f, 1.85f, markFillPaint)
            canvas.drawCircle(-2.2f, -5.2f, 1.95f, markFillPaint)
            canvas.drawCircle(2.2f, -5.2f, 1.95f, markFillPaint)

            canvas.restore()
            index++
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
        sitScale: Float,
    ) {
        val eyeOffsetX = 6.8f
        val eyeY = -1.0f
        val eyeRx = 5.15f
        val eyeRy = 5.65f
        val pupilRx = 2.05f
        val pupilRy = 3.45f
        val leftEx = -eyeOffsetX
        val rightEx = eyeOffsetX
        val needEyeOutline = skin == CatCompanionView.CatSkin.ORANGE || skin == CatCompanionView.CatSkin.CALICO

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
            // 双眼眼白 + 浅色品种轮廓
            tmpRect.set(leftEx - eyeRx, eyeY - eyeRy, leftEx + eyeRx, eyeY + eyeRy)
            canvas.drawOval(tmpRect, eyeWhitePaint)
            if (needEyeOutline) canvas.drawOval(tmpRect, eyeBorderPaint)
            tmpRect.set(rightEx - eyeRx, eyeY - eyeRy, rightEx + eyeRx, eyeY + eyeRy)
            canvas.drawOval(tmpRect, eyeWhitePaint)
            if (needEyeOutline) canvas.drawOval(tmpRect, eyeBorderPaint)

            // 下移、收窄的瞳孔
            tmpRect.set(leftEx + 0.4f - pupilRx, eyeY + 0.9f - pupilRy * 0.85f, leftEx + 0.4f + pupilRx, eyeY + 0.9f + pupilRy * 0.85f)
            canvas.drawOval(tmpRect, pupilPaint)
            tmpRect.set(rightEx - 0.4f - pupilRx, eyeY + 0.9f - pupilRy * 0.85f, rightEx - 0.4f + pupilRx, eyeY + 0.9f + pupilRy * 0.85f)
            canvas.drawOval(tmpRect, pupilPaint)

            // 身体色怒眉三角（暹罗用脸罩色）
            markFillPaint.color = if (skin == CatCompanionView.CatSkin.SIAMESE) 0xFF4A3226.toInt() else skin.bodyColor
            markPath.reset()
            markPath.moveTo(leftEx - eyeRx - 1.5f, eyeY - eyeRy - 1.5f)
            markPath.lineTo(0f, eyeY - eyeRy - 1.5f)
            markPath.lineTo(0f, eyeY + 1.2f)
            markPath.lineTo(leftEx - eyeRx - 1.5f, eyeY - 2.4f)
            markPath.close()
            markPath.moveTo(rightEx + eyeRx + 1.5f, eyeY - eyeRy - 1.5f)
            markPath.lineTo(0f, eyeY - eyeRy - 1.5f)
            markPath.lineTo(0f, eyeY + 1.2f)
            markPath.lineTo(rightEx + eyeRx + 1.5f, eyeY - 2.4f)
            markPath.close()
            canvas.drawPath(markPath, markFillPaint)

            // 浅色品种再叠一道轮廓色怒眉斜线
            if (needEyeOutline) {
                markStrokePaint.color = outlineColor
                markStrokePaint.strokeWidth = 1.3f
                canvas.drawLine(leftEx - eyeRx, eyeY - 2.1f, -0.5f, eyeY + 1.1f, markStrokePaint)
                canvas.drawLine(rightEx + eyeRx, eyeY - 2.1f, 0.5f, eyeY + 1.1f, markStrokePaint)
            }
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

            // 抬起的手臂：浅色品种先描轮廓，再盖爪色主线；深色身体不叠轮廓
            markStrokePaint.strokeCap = Paint.Cap.ROUND
            if (needsLightOutline) {
                markStrokePaint.color = outlineColor
                markStrokePaint.strokeWidth = 9.4f
                canvas.drawLine(-11.0f, 13.0f, -6.8f, -0.5f, markStrokePaint)
                canvas.drawLine(11.0f, 13.0f, 6.8f, -0.5f, markStrokePaint)
            }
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
        if (needEyeOutline) canvas.drawOval(tmpRect, eyeBorderPaint)
        canvas.restore()

        canvas.save()
        canvas.rotate(6f, rightEx, eyeY)
        tmpRect.set(rightEx - eyeRx, eyeY - eyeRy, rightEx + eyeRx, eyeY + eyeRy)
        canvas.drawOval(tmpRect, eyeWhitePaint)
        if (needEyeOutline) canvas.drawOval(tmpRect, eyeBorderPaint)
        canvas.restore()

        // 坐姿瞳孔向内微聚 + 视线偏移
        val idleInward = if (sitScale > 0.5f) 0.55f else 0f
        val lpx = leftEx + idleInward + gx
        val lpy = eyeY + 0.4f + gy
        tmpRect.set(lpx - pupilRx, lpy - pupilRy, lpx + pupilRx, lpy + pupilRy)
        canvas.drawOval(tmpRect, pupilPaint)

        val rpx = rightEx - idleInward + gx
        val rpy = eyeY + 0.4f + gy
        tmpRect.set(rpx - pupilRx, rpy - pupilRy, rpx + pupilRx, rpy + pupilRy)
        canvas.drawOval(tmpRect, pupilPaint)

        // 暹罗蓝瞳高光白点
        if (skin == CatCompanionView.CatSkin.SIAMESE) {
            pupilPaint.color = Color.WHITE
            canvas.drawCircle(lpx - 0.6f, lpy - 1.1f, 0.75f, pupilPaint)
            canvas.drawCircle(rpx - 0.6f, rpy - 1.1f, 0.75f, pupilPaint)
        }

        canvas.restore()
    }

    /** 身体底线/底部外扩：挂起基准值 + 坐姿增量（坐姿系数 1 时为原有斗篷轮廓） */
    private const val BODY_BOTTOM_Y_BASE = 12.2f
    private const val BODY_SIT_BOTTOM_DROP = 4.0f
    private const val BODY_FLARE_X_BASE = 15.2f
    private const val BODY_SIT_FLARE_GROW = 2.4f

    /** 爪臂肩点相对猫中心的纵向偏移（dp） */
    private const val PAW_SHOULDER_OFFSET_Y = 11.5f
    /** 挂起态垂臂长度（dp） */
    private const val PAW_HANG_LENGTH_DP = 27.5f
    /** 爪臂主线/轮廓线宽（dp）；收回阶段最大弯幅（dp）；收回时长（ms） */
    private const val PAW_PAW_WIDTH_DP = 6.8f
    private const val PAW_OUTLINE_WIDTH_DP = 8.8f
    private const val PAW_MAX_BEND_DP = 26f
    private const val PAW_RETRACT_MS = 120f
}
