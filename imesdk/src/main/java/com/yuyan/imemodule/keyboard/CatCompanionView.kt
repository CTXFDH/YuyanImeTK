package com.yuyan.imemodule.keyboard

import android.content.Context
import android.graphics.Canvas
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import com.yuyan.imemodule.prefs.AppPrefs
import com.yuyan.imemodule.view.preference.ManagedPreference
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * 陪伴猫咪浮层：透明覆盖在键盘卡片最上层，不参与点击、不拦截触摸。
 *
 * 造型由 [CatSkinPainter] 按当前皮肤绘制；本类只负责动画状态机：
 * 定时自动眨眼、呼吸起伏、视线跟随最近按压方向，抬手后视线回中。
 * 帧循环：30fps 驱动重绘；偏好关闭时降频省电。
 */
internal class CatCompanionView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val prefs = AppPrefs.getInstance().internal
    private val catEnablePref = prefs.companionCatEnable
    private val catSkinPref = prefs.companionCatSkin
    private val catPositionPref = prefs.companionCatPosition
    private val catPosXPref = prefs.companionCatPosX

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

    /** 生气表情截止时刻（退格触发），超时后恢复常态 */
    private var angryUntil = 0L

    /** 密码输入框模式：双爪捂眼防窥 */
    private var passwordMode = false

    /** 最近普通打字按压时间戳（用于判定连击流汗），退格不计入 */
    private val recentPresses = ArrayDeque<Long>()

    /** 飞散汗珠对象池：连击时向头两侧交替抛出，受重力走抛物线后淡出 */
    private val sweatDrops = Array(SWEAT_POOL_SIZE) { SweatDrop() }
    /** 上一次生成汗珠的时刻、左右交替标记、上一帧时间戳（算帧间隔） */
    private var lastSweatSpawnMs = 0L
    private var sweatSideToggle = -1
    private var lastFrameMs = 0L

    /** 累计连击数与最近一次按压时刻；停顿超过阈值后重新从 1 计 */
    private var comboCount = 0
    private var lastComboTapMs = 0L
    /** 里程碑连击气泡（×30 / ×50 / ×100 …） */
    private val comboPopup = ComboPopup()

    /** 姿态：true=按压挂起态（身体收缩、豆脚收起），false=静态坐姿；blend 0→1 过渡 */
    private var postureActive = false
    private var postureBlend = 0f
    /** 最近一次按键时刻（含退格），超时后由状态机退回坐姿 */
    private var lastKeyDownMs = 0L
    /** 最近一次落指在猫本地坐标系下的位置（退格连发时用于保持双臂按住） */
    private var lastPressPx = 0f
    private var lastPressPy = 0f

    /** 左右两条弹性爪臂：按压时伸向落指位置，停留后收回 */
    private val leftPaw = PawState(isRight = false)
    private val rightPaw = PawState(isRight = true)
    /** 拍键时散落的爪印粒子池 */
    private val pawPrints = Array(PAW_PRINT_POOL_SIZE) { PawPrintParticle() }

    /** 偏好变化后立刻重绘：猫是常驻显示，不像光效那样要等下一次按键 */
    private val enableListener = ManagedPreference.OnChangeListener<Boolean> { _, _ -> invalidate() }
    private val skinListener = ManagedPreference.OnChangeListener<String> { _, _ -> invalidate() }
    private val positionListener = ManagedPreference.OnChangeListener<String> { _, _ -> invalidate() }
    private val posXListener = ManagedPreference.OnChangeListener<String> { _, _ -> invalidate() }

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

    private fun currentSkin(): CatSkin = CatSkin.fromId(catSkinPref.getValue())

    /**
     * 手指按下：接住落指坐标，触发一次眨眼，并把视线朝按压方向偏。
     * 入参是祖先 [ancestor] 内的坐标，坐标换算与 [KeyGapGlow.onPressFrom] 一致。
     */
    fun onPressFrom(ancestor: View, x: Float, y: Float) {
        if (!isCatOn()) return
        // 密码模式：保持捂眼防窥，普通按键也不伸爪、不偏视线、不记连击（与原版一致）
        if (passwordMode) return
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
        strikeAndPrint(px, py, cx, cy)
        lastPressPx = px
        lastPressPy = py
        lastKeyDownMs = now
        postureActive = true
        registerPress(now)
        invalidate()
    }

    /** 单爪伸向落指位置：按落指相对猫心选偏好爪，偏好爪忙则换另一条；普通按键处撒爪印；密码模式不伸爪 */
    private fun strikeAndPrint(px: Float, py: Float, cx: Float, cy: Float) {
        if (passwordMode) return
        val d = resources.displayMetrics.density
        val chosen = pickPaw(cx, d, preferRight = px > cx - 12f * d)
        chosen.strike(px, py, cx + if (chosen.isRight) SHOULDER_OFFSET_X * d else -SHOULDER_OFFSET_X * d)
        spawnPawPrints(px, py, d)
    }

    /** 选一条爪臂：偏好爪忙则换另一条，双忙则退回偏好爪；与原版单爪调度一致 */
    private fun pickPaw(cx: Float, d: Float, preferRight: Boolean): PawState = when {
        preferRight && !rightPaw.isBusy() -> rightPaw
        !preferRight && !leftPaw.isBusy() -> leftPaw
        preferRight && !leftPaw.isBusy() -> leftPaw
        !preferRight && !rightPaw.isBusy() -> rightPaw
        else -> if (preferRight) rightPaw else leftPaw
    }

    /** 撒 1~2 枚爪印：围绕落指上抛后受重力散开，alpha 随生命周期衰减 */
    private fun spawnPawPrints(px: Float, py: Float, d: Float) {
        val count = if (Random.nextFloat() < 0.55f) 2 else 1
        var spawned = 0
        for (p in pawPrints) {
            if (p.active) continue
            p.active = true
            p.x = px + (Random.nextFloat() * 24f - 12f) * d
            p.y = py - (Random.nextFloat() * 10f + 4f) * d
            p.vx = (Random.nextFloat() * 110f - 55f) * d
            p.vy = -(Random.nextFloat() * 82f + 55f) * d
            p.gravity = 330f * d
            p.ageMs = 0f
            p.lifeMs = 560f + Random.nextFloat() * 180f
            p.baseScale = 0.56f + Random.nextFloat() * 0.30f
            p.rotationDeg = Random.nextFloat() * 44f - 22f
            p.angularVel = Random.nextFloat() * 70f - 35f
            p.alpha = 1f
            spawned++
            if (spawned >= count) break
        }
    }

    /** 记录一次普通打字按压；窗口内达到连击数后，按固定节奏向头两侧交替抛出汗珠；累计连击到里程碑弹气泡 */
    private fun registerPress(now: Long) {
        // 累计连击：停顿超过阈值重新从 1 计，否则累加
        comboCount = if (now - lastComboTapMs > COMBO_RESET_PAUSE_MS) 1 else comboCount + 1
        lastComboTapMs = now
        if (isComboMilestone(comboCount)) showComboPopup(comboCount)

        val windowStart = now - COMBO_WINDOW_MS
        while (recentPresses.isNotEmpty() && recentPresses.first() < windowStart) {
            recentPresses.removeFirst()
        }
        recentPresses.addLast(now)
        if (recentPresses.size >= COMBO_MIN_TAPS && now - lastSweatSpawnMs >= SWEAT_SPAWN_INTERVAL_MS) {
            spawnSweatDrop(now)
            lastSweatSpawnMs = now
        }
    }

    /** 里程碑：30 / 50 / 100，以及 100 之后每满 50 */
    private fun isComboMilestone(count: Int): Boolean =
        count == 30 || count == 50 || count == 100 || (count > 100 && count % 50 == 0)

    private fun showComboPopup(count: Int) {
        comboPopup.active = true
        comboPopup.text = "×$count"
        comboPopup.ageMs = 0f
    }

    /** 生成一颗汗珠：左右交替，从头部侧缘出发，先轻微上抛再受重力下落 */
    private fun spawnSweatDrop(now: Long) {
        val drop = sweatDrops.firstOrNull { !it.active } ?: return
        sweatSideToggle = -sweatSideToggle
        val side = sweatSideToggle
        drop.active = true
        drop.side = side
        drop.offX = side * (BODY_HALF_W + SWEAT_START_OFFSET_DP)
        drop.offY = -6f + Random.nextFloat() * 6f
        drop.vx = side * (16f + Random.nextFloat() * 10f)
        drop.vy = -14f
        drop.ageMs = 0f
        drop.lifeMs = 480f + Random.nextFloat() * 140f
        drop.scale = 0.85f + Random.nextFloat() * 0.3f
    }

    /** 退格键（含长按连发）：切到生气表情，停按一小段时间后由状态机恢复常态；退格打断连击并清掉在飞汗珠与气泡 */
    fun onDeleteKey() {
        if (!isCatOn()) return
        // 密码模式：保持捂眼防窥，删除键不伸爪、不切生气、不挂起（与原版一致）
        if (passwordMode) return
        recentPresses.clear()
        sweatDrops.forEach { it.active = false }
        pawPrints.forEach { it.active = false }
        comboCount = 0
        comboPopup.active = false
        val now = SystemClock.uptimeMillis()
        lastKeyDownMs = now
        postureActive = true
        angryUntil = now + ANGRY_HOLD_MS
        // 退格偏好右爪：单爪重复 strike 到退格位置（连发时维持伸出），偏好爪忙则换另一条；不撒爪印、不抛汗珠
        val d = resources.displayMetrics.density
        val cx = computeCenter(d).first
        if (lastPressPx != 0f || lastPressPy != 0f) {
            val chosen = pickPaw(cx, d, preferRight = true)
            chosen.strike(lastPressPx, lastPressPy, cx + if (chosen.isRight) SHOULDER_OFFSET_X * d else -SHOULDER_OFFSET_X * d)
        }
        invalidate()
    }

    /** 密码输入框：双爪捂眼；退出密码框恢复常态 */
    fun setPasswordMode(enabled: Boolean) {
        if (passwordMode == enabled) return
        passwordMode = enabled
        if (enabled) {
            postureActive = false
            postureBlend = 0f
            leftPaw.reset()
            rightPaw.reset()
        }
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        catEnablePref.registerOnChangeListener(enableListener)
        catSkinPref.registerOnChangeListener(skinListener)
        catPositionPref.registerOnChangeListener(positionListener)
        catPosXPref.registerOnChangeListener(posXListener)
        nextBlinkAt = SystemClock.uptimeMillis() + Random.nextLong(2000, 4000)
        postDelayed(tick, FRAME_INTERVAL_MS)
    }

    override fun onDetachedFromWindow() {
        catEnablePref.unregisterOnChangeListener(enableListener)
        catSkinPref.unregisterOnChangeListener(skinListener)
        catPositionPref.unregisterOnChangeListener(positionListener)
        catPosXPref.unregisterOnChangeListener(posXListener)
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
        val angry = now < angryUntil

        // 帧间隔（首帧为 0，上限 50ms 防掉帧后跳变），推进在飞汗珠的抛物线运动
        val dtMs = if (lastFrameMs == 0L) 0f else (now - lastFrameMs).coerceIn(0L, 50L).toFloat()
        lastFrameMs = now
        val dtSec = dtMs / 1000f
        for (drop in sweatDrops) {
            if (!drop.active) continue
            drop.ageMs += dtMs
            if (drop.ageMs >= drop.lifeMs) {
                drop.active = false
                continue
            }
            drop.vy += SWEAT_GRAVITY_DP_S2 * dtSec
            drop.offX += drop.vx * dtSec
            drop.offY += drop.vy * dtSec
        }

        // 里程碑气泡生命周期：到期关闭
        if (comboPopup.active) {
            comboPopup.ageMs += dtMs
            if (comboPopup.ageMs >= COMBO_POPUP_LIFE_MS) comboPopup.active = false
        }

        // 姿态：挂起超过阈值且双爪都静止，退回坐姿；blend 按 140ms 线性过渡
        if (postureActive && now - lastKeyDownMs > POSTURE_RETURN_MS && !leftPaw.isAnimating() && !rightPaw.isAnimating()) {
            postureActive = false
            targetDirX = 0f
            targetDirY = 0f
        }
        val targetBlend = if (postureActive) 1f else 0f
        val pstep = dtMs / POSTURE_BLEND_MS
        if (abs(postureBlend - targetBlend) > 0.005f) {
            postureBlend = if (postureBlend < targetBlend) min(1f, postureBlend + pstep) else max(0f, postureBlend - pstep)
        } else {
            postureBlend = targetBlend
        }
        // 坐姿系数：1=坐着带豆脚，0=挂起收起；密码框恒为坐姿
        val sitScale = if (passwordMode) 1f else (1f - postureBlend)

        // 视线回中：超过保持时间没有按压，目标方向归零
        if (now - lastPressAt > LOOK_HOLD_MS) {
            targetDirX = 0f
            targetDirY = 0f
        }
        lookDirX += (targetDirX - lookDirX) * LOOK_INTERP
        lookDirY += (targetDirY - lookDirY) * LOOK_INTERP

        // 呼吸起伏：围绕中心的轻微正弦缩放
        val breath = (1f + BREATH_AMP * sin(2.0 * Math.PI * now / BREATH_PERIOD_MS).toFloat())
        val density = resources.displayMetrics.density
        val center = computeCenter(density)
        val cx = center.first
        val cy = center.second

        // 推进两条爪臂的伸出/停留/收回状态机，以及爪印粒子的抛物线
        updatePaw(leftPaw, dtMs, dtSec, density, cx, cy)
        updatePaw(rightPaw, dtMs, dtSec, density, cx, cy)
        for (p in pawPrints) {
            if (!p.active) continue
            p.ageMs += dtMs
            if (p.ageMs >= p.lifeMs) { p.active = false; continue }
            p.vy += p.gravity * dtSec
            p.x += p.vx * dtSec
            p.y += p.vy * dtSec
            p.rotationDeg += p.angularVel * dtSec
            val pt = p.ageMs / p.lifeMs
            p.alpha = (1f - pt * pt).coerceIn(0f, 1f)
        }

        // 层级：爪印粒子最底 → 爪臂(身体后) → 猫身体 → 汗珠/气泡最上
        val skin = currentSkin()
        CatSkinPainter.drawPawPrints(canvas, density, pawPrints, skin)
        CatSkinPainter.drawPaws(canvas, density, leftPaw, rightPaw, skin, cx, cy, postureBlend)
        CatSkinPainter.drawCat(
            canvas = canvas,
            skin = skin,
            cx = cx,
            cy = cy,
            d = density,
            gazeX = lookDirX,
            gazeY = lookDirY,
            eyeClosed = eyeClosed && !angry && !passwordMode,
            angry = angry && !passwordMode,
            coverEyes = passwordMode,
            scale = breath,
            sitScale = sitScale,
            isDarkMode = com.yuyan.imemodule.utils.DialogStyleUtils.isDarkUiMode(context),
        )
        CatSkinPainter.drawSweatDrops(canvas, density, sweatDrops, cx, cy)
        CatSkinPainter.drawComboPopup(canvas, density, comboPopup, cx, cy)
    }

    /** 推进单条爪臂状态机：伸出(easeOut) → 停留 → 收回(easeInOut)，端点 px 为 View 本地坐标 */
    private fun updatePaw(paw: PawState, dtMs: Float, dtSec: Float, d: Float, cx: Float, cy: Float) {
        val anchorX = cx + if (paw.isRight) SHOULDER_OFFSET_X * d else -SHOULDER_OFFSET_X * d
        val anchorY = cy + SHOULDER_OFFSET_Y * d
        val restX = anchorX
        val restY = anchorY + HANG_PAW_LENGTH * d
        if (paw.phase == PawPhase.REST) {
            paw.tipX = restX
            paw.tipY = restY
            return
        }
        paw.elapsedMs += dtMs
        when (paw.phase) {
            PawPhase.EXTENDING -> {
                val t = (paw.elapsedMs / PAW_EXTEND_MS).coerceIn(0f, 1f)
                val eased = 1f - (1f - t) * (1f - t)
                paw.tipX = restX + (paw.targetX - restX) * eased
                paw.tipY = restY + (paw.targetY - restY) * eased
                if (t >= 1f) { paw.phase = PawPhase.HOLDING; paw.elapsedMs = 0f }
            }
            PawPhase.HOLDING -> {
                paw.tipX = paw.targetX
                paw.tipY = paw.targetY
                if (paw.elapsedMs >= PAW_HOLD_MS) { paw.phase = PawPhase.RETRACTING; paw.elapsedMs = 0f }
            }
            PawPhase.RETRACTING -> {
                val t = (paw.elapsedMs / PAW_RETRACT_MS).coerceIn(0f, 1f)
                val eased = t * t * (3f - 2f * t)
                paw.tipX = paw.targetX + (restX - paw.targetX) * eased
                paw.tipY = paw.targetY + (restY - paw.targetY) * eased
                if (t >= 1f) {
                    paw.phase = PawPhase.REST
                    paw.elapsedMs = 0f
                    paw.tipX = restX
                    paw.tipY = restY
                }
            }
            PawPhase.REST -> Unit
        }
    }

    /** 水平位置比例：骑顶边档全宽可调，栏内档只限麦克风与折叠箭头之间；按当前档位夹紧 */
    private fun posXRatio(): Float {
        val v = catPosXPref.getValue().toFloatOrNull() ?: CAT_CENTER_X_RATIO
        val edge = catPositionPref.getValue() == CatPositionPreviewView.POS_EDGE
        val (lo, hi) = if (edge) EDGE_X_MIN_RATIO to EDGE_X_MAX_RATIO else X_MIN_RATIO to X_MAX_RATIO
        return v.coerceIn(lo, hi)
    }

    /** 猫中心坐标（静态，不随呼吸缩放偏移）；垂直按偏好分两档，水平取记忆比例 */
    private fun computeCenter(density: Float): Pair<Float, Float> {
        val cx = width * posXRatio()
        if (catPositionPref.getValue() == CatPositionPreviewView.POS_EDGE) {
            // 骑在键盘上边缘：身体贴顶边、双脚垂入键盘内
            val cy = EDGE_TOP_DP * density
            return cx to cy
        }
        // 工具栏右侧空地（麦克风与折叠箭头之间）：整体上移，避开下方整行胶囊按键
        val cy = (MARGIN_TOP_DP + BODY_TOP_H - INSET_LIFT_DP) * density
        return cx to cy
    }

    /** 内置猫皮肤：id 存偏好，displayName 用于设置页回显 */
    internal enum class CatSkin(
        val id: String,
        val displayName: String,
        val bodyColor: Int,
        val outlineColor: Int,
        val needsLightOutline: Boolean,
        val leftPawColor: Int,
        val rightPawColor: Int,
        val pawPrintPrimary: Int,
        val pawPrintSecondary: Int,
        val eyeWhiteColor: Int,
        val pupilColor: Int,
        val whiskerColor: Int,
        val lidColor: Int,
    ) {
        BLACK(
            id = "black", displayName = "小黑猫",
            bodyColor = 0xFF141518.toInt(),
            outlineColor = 0xFF3D424F.toInt(), needsLightOutline = false,
            leftPawColor = 0xFF141518.toInt(), rightPawColor = 0xFF141518.toInt(),
            pawPrintPrimary = 0xFF191A1F.toInt(), pawPrintSecondary = 0xFF191A1F.toInt(),
            eyeWhiteColor = android.graphics.Color.WHITE, pupilColor = 0xFF141518.toInt(),
            whiskerColor = 0xFFB5B9C2.toInt(), lidColor = 0xFFD8DCE3.toInt(),
        ),
        ORANGE(
            id = "orange", displayName = "大橘猫",
            bodyColor = 0xFFF59D45.toInt(),
            outlineColor = 0xFFC26A1B.toInt(), needsLightOutline = true,
            leftPawColor = 0xFFF59D45.toInt(), rightPawColor = 0xFFF59D45.toInt(),
            pawPrintPrimary = 0xFFE37D22.toInt(), pawPrintSecondary = 0xFFF59D45.toInt(),
            eyeWhiteColor = android.graphics.Color.WHITE, pupilColor = 0xFF2A1A0E.toInt(),
            whiskerColor = 0xFF8A4E1A.toInt(), lidColor = 0xFF7A4212.toInt(),
        ),
        CALICO(
            id = "calico", displayName = "三花猫",
            bodyColor = 0xFFFFFDF9.toInt(),
            outlineColor = 0xFF2A2D34.toInt(), needsLightOutline = true,
            leftPawColor = 0xFFF08C3A.toInt(), rightPawColor = 0xFF23252B.toInt(),
            pawPrintPrimary = 0xFFEC8232.toInt(), pawPrintSecondary = 0xFF2A2D34.toInt(),
            eyeWhiteColor = android.graphics.Color.WHITE, pupilColor = 0xFF1E2026.toInt(),
            whiskerColor = 0xFF656B78.toInt(), lidColor = 0xFF383C46.toInt(),
        ),
        SIAMESE(
            id = "siamese", displayName = "暹罗猫",
            bodyColor = 0xFFEFE3D2.toInt(),
            outlineColor = 0xFF543A2C.toInt(), needsLightOutline = true,
            leftPawColor = 0xFF473025.toInt(), rightPawColor = 0xFF473025.toInt(),
            pawPrintPrimary = 0xFF543A2C.toInt(), pawPrintSecondary = 0xFF7A5946.toInt(),
            eyeWhiteColor = 0xFFE6F6FF.toInt(), pupilColor = 0xFF1E6EC7.toInt(),
            whiskerColor = 0xFFB59E88.toInt(), lidColor = 0xFFD8C7B4.toInt(),
        );

        companion object {
            fun fromId(id: String?): CatSkin = values().firstOrNull { it.id == id } ?: BLACK
        }
    }

    companion object {
        /** 猫本体边界（dp，原点在中心）：胡须端半宽、耳尖向上距离、脚底向下距离 */
        private const val BODY_HALF_W = 19.8f
        private const val BODY_TOP_H = 23.0f

        private const val MARGIN_TOP_DP = 6f
        /** 栏内档（麦克风与折叠箭头之间）猫整体上移量（dp）：抬高避开下方整行胶囊按键 */
        private const val INSET_LIFT_DP = 6f
        /** 猫中心水平默认比例；栏内档可用区间（麦克风与折叠箭头之间） */
        private const val CAT_CENTER_X_RATIO = 0.812f
        private const val X_MIN_RATIO = 0.70f
        private const val X_MAX_RATIO = 0.885f
        /** 骑顶边档水平全宽可调（左右留点边距） */
        private const val EDGE_X_MIN_RATIO = 0.06f
        private const val EDGE_X_MAX_RATIO = 0.94f
        /** 骑上边缘位置：中心距卡片顶边距离（dp，负值表示中心在顶边上方）。
         *  坐姿身体底边约 +16.2dp、脚底约 +25dp，中心上移到此值使斗篷底边贴齐顶边、仅双脚垂入卡内、头身外露。 */
        private const val EDGE_TOP_DP = -16.2f

        /** 一次眨眼持续时长（ms） */
        private const val BLINK_DURATION_MS = 180L
        /** 自动眨眼间隔随机范围（ms） */
        private const val BLINK_MIN_MS = 3000L
        private const val BLINK_MAX_MS = 6000L

        /** 退格生气表情保持时长（ms），停按后恢复常态 */
        private const val ANGRY_HOLD_MS = 230L

        /** 连击判定：窗口时长（ms）与窗口内最少按压次数 */
        private const val COMBO_WINDOW_MS = 1400L
        private const val COMBO_MIN_TAPS = 5

        /** 汗珠对象池大小；连击时两颗汗珠之间的生成间隔（ms） */
        private const val SWEAT_POOL_SIZE = 6
        private const val SWEAT_SPAWN_INTERVAL_MS = 220L
        /** 汗珠从头部侧缘出发的额外外扩（dp）、下落重力（dp/s²） */
        private const val SWEAT_START_OFFSET_DP = 4f
        private const val SWEAT_GRAVITY_DP_S2 = 145f

        /** 连击停顿多久后重新计数（ms）；里程碑气泡存活时长（ms） */
        private const val COMBO_RESET_PAUSE_MS = 2400L
        private const val COMBO_POPUP_LIFE_MS = 900f

        /** 帧循环间隔：开启 30fps，关闭降频省电 */
        private const val FRAME_INTERVAL_MS = 33L
        private const val SLOW_INTERVAL_MS = 200L

        /** 呼吸周期（ms）与幅度（半径相对缩放比例） */
        private const val BREATH_PERIOD_MS = 2400.0
        private const val BREATH_AMP = 0.025f

        /** 视线：按压后保持时间、回中插值系数 */
        private const val LOOK_HOLD_MS = 1500L
        private const val LOOK_INTERP = 0.18f

        /** 爪臂：肩点相对猫中心的横向/纵向偏移、静止下垂长度（dp） */
        private const val SHOULDER_OFFSET_X = 8.8f
        private const val SHOULDER_OFFSET_Y = 11.5f
        private const val HANG_PAW_LENGTH = 27.5f
        /** 爪臂阶段时长：伸出、停留、收回（ms） */
        private const val PAW_EXTEND_MS = 38f
        private const val PAW_HOLD_MS = 26f
        private const val PAW_RETRACT_MS = 120f
        /** 爪印粒子池大小 */
        private const val PAW_PRINT_POOL_SIZE = 40

        /** 挂起态停留：最后一次按键超过该时长且双爪静止后退回坐姿；blend 过渡时长（ms） */
        private const val POSTURE_RETURN_MS = 580L
        private const val POSTURE_BLEND_MS = 140f
    }
}

/** 一颗飞散汗珠：坐标/速度以 dp 为单位、相对猫中心；ageMs 为已存活毫秒 */
internal data class SweatDrop(
    var active: Boolean = false,
    var side: Int = -1,
    var offX: Float = 0f,
    var offY: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var ageMs: Float = 0f,
    var lifeMs: Float = 520f,
    var scale: Float = 1f,
)

/** 里程碑连击气泡：text 如「×30」，ageMs 为已存活毫秒 */
internal data class ComboPopup(
    var active: Boolean = false,
    var text: String = "",
    var ageMs: Float = 0f,
    var lifeMs: Float = 900f,
)

/** 爪臂状态：静止下垂 → 伸出 → 停留 → 收回 */
internal enum class PawPhase { REST, EXTENDING, HOLDING, RETRACTING }

/** 一条弹性爪臂：端点 tipX/tipY 为 View 本地 px；忙时另一爪可并发 */
internal class PawState(val isRight: Boolean) {
    var phase: PawPhase = PawPhase.REST
    var elapsedMs = 0f
    var targetX = 0f
    var targetY = 0f
    var tipX = 0f
    var tipY = 0f
    var anchorX = 0f
    var whipSign: Float = 1f

    fun strike(tx: Float, ty: Float, ax: Float) {
        targetX = tx
        targetY = ty
        anchorX = ax
        phase = PawPhase.EXTENDING
        elapsedMs = 0f
        // 目标在锚点哪一侧，收回时就向反方向甩出，形成自然面条弧
        whipSign = if (tx < ax) -1f else 1f
    }

    fun reset() {
        phase = PawPhase.REST
        elapsedMs = 0f
    }

    fun isBusy() = phase == PawPhase.EXTENDING || phase == PawPhase.HOLDING
    fun isAnimating() = phase != PawPhase.REST
}

/** 一枚爪印粒子：坐标/速度以 px 为单位，相对 View 本地；alpha 随生命周期衰减 */
internal class PawPrintParticle {
    var active = false
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f
    var gravity = 0f
    var ageMs = 0f
    var lifeMs = 650f
    var baseScale = 1f
    var rotationDeg = 0f
    var angularVel = 0f
    var alpha = 1f
}
