package com.yuyan.imemodule.keyboard.container

import android.annotation.SuppressLint
import android.content.Context
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.SeekBar
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import com.yuyan.imemodule.R
import com.yuyan.imemodule.data.theme.ThemeManager
import com.yuyan.imemodule.data.theme.ThemePrefs
import com.yuyan.imemodule.data.theme.bds.BdsSkinRepository
import com.yuyan.imemodule.keyboard.InputView
import com.yuyan.imemodule.prefs.AppPrefs
import com.yuyan.imemodule.singleton.EnvironmentSingleton
import com.yuyan.imemodule.utils.KeyboardLoaderUtil
import com.yuyan.imemodule.view.preference.ManagedPreference
import com.yuyan.imemodule.view.widget.setOnChangeListener
import kotlin.math.abs
import kotlin.math.absoluteValue

/**
 * 软键盘View集装箱
 * 所有软键盘（输入、符号、设置等）父容器View。
 */
@SuppressLint("ViewConstructor")
open class BaseContainer(@JvmField val mContext: Context, @JvmField val inputView: InputView) : ConstraintLayout(mContext) {
    private lateinit var mRightPaddingKey: ManagedPreference.PInt
    private lateinit var mBottomPaddingKey: ManagedPreference.PInt
    private var mKeyboardHeightShadow: View? = null
    private val touchSlop by lazy { ViewConfiguration.get(context).scaledTouchSlop.toFloat() }
    private var widthDragStartX = 0f
    private var widthDragStartWidth = 0f
    private var widthDragStartLeft = 0f
    private var widthDragStartRight = 0f

    /**
     * 更新软键盘布局
     */
    open fun updateSkbLayout() {
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val measuredWidth = EnvironmentSingleton.instance.skbWidth
        val measuredHeight = EnvironmentSingleton.instance.skbHeight
        val widthMeasure = MeasureSpec.makeMeasureSpec(measuredWidth, MeasureSpec.EXACTLY)
        val heightMeasure = MeasureSpec.makeMeasureSpec(measuredHeight, MeasureSpec.EXACTLY)
        super.onMeasure(widthMeasure, heightMeasure)
    }

    /**
     * 设置键盘高度
     */
    @SuppressLint("ClickableViewAccessibility")
    fun setKeyboardHeight() {
        if (findViewById<View>(R.id.iv_keyboard_height_Top) != null) return
        val rootView = LayoutInflater.from(context).inflate(R.layout.layout_ime_keyboard_height_shadow, this, false)
        val params = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        this.addView(rootView, params)
        mKeyboardHeightShadow = rootView
        // 调节面板打开期间屏蔽下方键帽：遮罩空白区域消费触摸，事件不下发到按键，避免面板里仍能打字
        rootView.setOnTouchListener { _, _ -> true }

        // 底角贴边键圆角滑块：0 = 关闭（与普通按键圆角一致），>0 = 手动绝对圆角 dp，拖动实时重绘
        val cornerRadiusPref = ThemeManager.prefs.bottomKeyCornerRadiusDp
        val cornerSeekBar = rootView.findViewById<SeekBar>(R.id.sb_bottom_corner_radius)
        val cornerValueView = rootView.findViewById<TextView>(R.id.tv_bottom_corner_radius)
        fun updateCornerValueLabel(progress: Int) {
            cornerValueView.text = if (progress == 0) context.getString(R.string.bottom_key_corner_off)
            else "${progress}dp"
        }
        cornerSeekBar.progress = cornerRadiusPref.getValue()
        updateCornerValueLabel(cornerSeekBar.progress)
        cornerSeekBar.setOnChangeListener { progress ->
            cornerRadiusPref.setValue(progress)
            updateCornerValueLabel(progress)
            inputView.refreshKeyboardCorner()
        }

        rootView.findViewById<View>(R.id.ll_keyboard_height_reset).setOnClickListener {
            EnvironmentSingleton.instance.resetGeometry()
            // 圆角同步复位到出厂默认（28dp）
            cornerRadiusPref.setValue(ThemePrefs.DEFAULT_BOTTOM_CORNER_RADIUS_DP)
            cornerSeekBar.progress = ThemePrefs.DEFAULT_BOTTOM_CORNER_RADIUS_DP
            updateCornerValueLabel(cornerSeekBar.progress)
            inputView.refreshKeyboardCorner()
            KeyboardLoaderUtil.instance.clearKeyboardMap()
            updateSkbLayout()
            inputView.initView(inputView.context)
            // 重置后按键区几何已变化，遮罩层尺寸与层级要跟随，避免手柄/遮罩停留在旧几何上
            updateShadowGeometry()
            inputView.updateTheme()
            inputView.updateBlurWindow()
            requestLayout()
            inputView.requestLayout()
        }
        rootView.findViewById<View>(R.id.ll_keyboard_height_sure).setOnClickListener {
            removeView(rootView)
            mKeyboardHeightShadow = null
        }
        rootView.findViewById<View>(R.id.iv_keyboard_height_Top).setOnTouchListener { v, event -> onModifyKeyboardHeightEvent(v, event) }
        rootView.findViewById<View>(R.id.iv_keyboard_width_left).setOnTouchListener { _, event -> onWidthDrag(event, true) }
        rootView.findViewById<View>(R.id.iv_keyboard_width_right).setOnTouchListener { _, event -> onWidthDrag(event, false) }
        val internalPrefs = AppPrefs.getInstance().internal
        if (EnvironmentSingleton.instance.keyboardModeFloat) {
            mBottomPaddingKey = if (EnvironmentSingleton.instance.isLandscape) internalPrefs.keyboardBottomPaddingLandscapeFloat
            else internalPrefs.keyboardBottomPaddingFloat
            mRightPaddingKey = if (EnvironmentSingleton.instance.isLandscape) internalPrefs.keyboardRightPaddingLandscapeFloat
            else internalPrefs.keyboardRightPaddingFloat
        } else {
            mBottomPaddingKey = internalPrefs.keyboardBottomPadding
            mRightPaddingKey = internalPrefs.keyboardRightPadding
        }
        rootView.findViewById<View>(R.id.iv_keyboard_move).setOnTouchListener { _, event -> onMoveKeyboardEvent(event) }
    }

    /** 重置 / 拖动用后，让调节遮罩层尺寸跟随最新键盘宽高，并保持在最上层。 */
    private fun updateShadowGeometry() {
        val shadow = mKeyboardHeightShadow ?: return
        val env = EnvironmentSingleton.instance
        shadow.layoutParams = shadow.layoutParams.apply {
            width = env.skbWidth
            height = env.skbHeight
        }
        shadow.bringToFront()
    }

    private var initialHeightTouchY = 0f
    private var initialHeightRatio = 0f
    private var initialScreenHeightVertical = 0f

    private fun onModifyKeyboardHeightEvent(v: View, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                initialHeightTouchY = event.rawY
                initialHeightRatio = EnvironmentSingleton.instance.keyBoardHeightRatio
                initialScreenHeightVertical = if (initialHeightRatio > 0f) {
                    EnvironmentSingleton.instance.skbHeight / initialHeightRatio
                } else {
                    EnvironmentSingleton.instance.mScreenHeight.toFloat()
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (initialScreenHeightVertical <= 0f) return true
                val dy = event.rawY - initialHeightTouchY
                val deltaRatio = -dy / initialScreenHeightVertical
                val minRatio = if (EnvironmentSingleton.instance.isLandscape) 0.2f else 0.15f
                val maxRatio = if (EnvironmentSingleton.instance.isLandscape) 0.7f else 0.6f
                val newRatio = (initialHeightRatio + deltaRatio).coerceIn(minRatio, maxRatio)

                if (abs(newRatio - EnvironmentSingleton.instance.keyBoardHeightRatio) > 0.001f) {
                    EnvironmentSingleton.instance.keyBoardHeightRatio = newRatio
                    EnvironmentSingleton.instance.initData()
                    KeyboardLoaderUtil.instance.clearKeyboardMap()
                    updateSkbLayout()
                    inputView.initView(inputView.context)
                    updateShadowGeometry()
                    requestLayout()
                    inputView.requestLayout()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                v.performClick()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                return true
            }
        }
        return false
    }

    private fun onWidthDrag(event: MotionEvent, fromLeft: Boolean): Boolean {
        val env = EnvironmentSingleton.instance
        // 单手 / 悬浮由既有占位与边距逻辑控制，不参与宽度比例拖动
        if (env.keyboardModeFloat || AppPrefs.getInstance().keyboardSetting.oneHandedModSwitch.getValue()) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val available = env.keyboardAvailableWidth.toFloat().coerceAtLeast(1f)
                val spare = (available - env.skbWidth).coerceAtLeast(0f)
                val startRatio = env.keyBoardOffsetRatio
                widthDragStartX = event.rawX
                widthDragStartWidth = env.skbWidth.toFloat()
                widthDragStartLeft = spare / 2f * (1f + startRatio)
                widthDragStartRight = spare / 2f * (1f - startRatio)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - widthDragStartX
                if (abs(dx) <= touchSlop) return true
                val available = env.keyboardAvailableWidth.toFloat().coerceAtLeast(1f)
                val minWidth = available * env.keyboardMinWidthRatio
                // 左右边距独立维护：左手柄只动左缘，右手柄只动右缘，另一侧保持贴边
                val left: Float
                val right: Float
                if (fromLeft) {
                    left = (widthDragStartLeft + dx)
                        .coerceIn(0f, (available - widthDragStartRight - minWidth).coerceAtLeast(0f))
                    right = widthDragStartRight
                } else {
                    right = (widthDragStartRight - dx)
                        .coerceIn(0f, (available - widthDragStartLeft - minWidth).coerceAtLeast(0f))
                    left = widthDragStartLeft
                }
                val newWidth = (available - left - right).coerceAtLeast(minWidth)
                val newOffsetRatio = if (left + right > 0f) (left - right) / (left + right) else 0f
                if (abs(newWidth / available - env.keyBoardWidthRatio) > 0.001f ||
                    abs(newOffsetRatio - env.keyBoardOffsetRatio) > 0.001f
                ) {
                    env.keyBoardWidthRatio = newWidth / available
                    env.keyBoardOffsetRatio = newOffsetRatio
                    env.initData()
                    KeyboardLoaderUtil.instance.clearKeyboardMap()
                    updateSkbLayout()
                    inputView.initView(inputView.context)
                    updateShadowGeometry()
                    requestLayout()
                    inputView.requestLayout()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                inputView.updateTheme()
                return true
            }
        }
        return false
    }

    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var rightPaddingValue = 0  // 右侧边距
    private var bottomPaddingValue = 0  // 底部边距
    private var mSkbRootHeight = 0  // 键盘高度
    private var mSkbRootWidth = 0  // 键盘宽度
    private var verticalTarget: View? = null  // 普通态纵向拖拽作用对象（模糊/百度=前景，其余=根）

    /** 模糊/百度皮肤：上推距离放在前景 padding，根不抬升，背景与边线贴底固定。与 InputView.initView 分配一致。 */
    private fun isBlurLike(): Boolean {
        val activeTheme = ThemeManager.activeTheme
        val bds = BdsSkinRepository.hasSkin(activeTheme.name)
        val blur = AppPrefs.getInstance().internal.keyboardBlurEnable.getValue() &&
            ThemeManager.isBlurAllowed(activeTheme)
        return bds || blur
    }

    private fun onMoveKeyboardEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                bottomPaddingValue = mBottomPaddingKey.getValue()
                rightPaddingValue = mRightPaddingKey.getValue()
                initialTouchX = event.rawX
                initialTouchY = event.rawY
                mSkbRootHeight = inputView.mSkbRoot.height
                mSkbRootWidth = inputView.mSkbRoot.width
                val fg: View? = inputView.mSkbRoot.findViewById<View>(R.id.ll_foreground_content)
                verticalTarget = if (EnvironmentSingleton.instance.keyboardModeFloat) inputView
                else if (isBlurLike()) fg else inputView.mSkbRoot
                inputView.dismissBlurWindow()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx: Float = event.rawX - initialTouchX
                val dy: Float = event.rawY - initialTouchY
                val viewWidth = inputView.width
                val viewHeight = inputView.height
                if (dx.absoluteValue > 10) {
                    rightPaddingValue -= dx.toInt()
                    rightPaddingValue = when {
                        rightPaddingValue < 0 -> 0
                        rightPaddingValue > (viewWidth - mSkbRootWidth) -> (viewWidth - mSkbRootWidth)
                        else -> rightPaddingValue
                    }
                    initialTouchX = event.rawX
                    val targetView = if (EnvironmentSingleton.instance.keyboardModeFloat) inputView else inputView.mSkbRoot
                    targetView.setPadding(targetView.paddingLeft, targetView.paddingTop, rightPaddingValue, targetView.paddingBottom)
                }
                if (dy.absoluteValue > 10) {
                    bottomPaddingValue -= dy.toInt()
                    bottomPaddingValue = when {
                        bottomPaddingValue < 0 -> 0
                        bottomPaddingValue > (viewHeight - mSkbRootHeight) -> (viewHeight - mSkbRootHeight)
                        else -> bottomPaddingValue
                    }
                    initialTouchY = event.rawY
                    val vTarget = verticalTarget ?: inputView.mSkbRoot
                    vTarget.setPadding(vTarget.paddingLeft, vTarget.paddingTop, vTarget.paddingRight, bottomPaddingValue)
                }
                inputView.updateBlurWindow()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                mRightPaddingKey.setValue(rightPaddingValue)
                mBottomPaddingKey.setValue(bottomPaddingValue)
                inputView.updateBlurWindow()
            }
        }
        return false
    }
}
