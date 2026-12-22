
package com.yuyan.imemodule.view.popup

import android.content.Context
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.ViewOutlineProvider
import com.yuyan.imemodule.R
import com.yuyan.imemodule.application.Launcher
import com.yuyan.imemodule.data.theme.ThemeManager
import com.yuyan.imemodule.prefs.behavior.PopupMenuMode
import com.yuyan.imemodule.singleton.EnvironmentSingleton
import splitties.dimensions.dp
import splitties.views.dsl.core.Ui
import splitties.views.dsl.core.add
import splitties.views.dsl.core.frameLayout
import splitties.views.dsl.core.horizontalLayout
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.verticalLayout
import splitties.views.dsl.core.view
import splitties.views.gravityCenter
import splitties.views.gravityEnd
import splitties.views.gravityStart
import kotlin.math.ceil
import kotlin.math.roundToInt

class PopupKeyboardMenuUi(bounds: Rect, onDismissSelf: PopupContainerUi.() -> Unit = {}, private val radius: Float, private val keyWidth: Int, private var isSelect: Boolean, private var popupMenuPair: Pair<PopupMenuMode, String>) : PopupContainerUi(Launcher.instance.context, bounds, onDismissSelf) {

    class PopupKeyUi(override val ctx: Context, val text: String, private val textColor: Int = ThemeManager.activeTheme.keyTextColor) : Ui {
        val textView = view(::AutoScaleTextView) {
            text = this@PopupKeyUi.text
            scaleMode = AutoScaleTextView.Mode.Proportional
            setTextSize(TypedValue.COMPLEX_UNIT_PX, EnvironmentSingleton.instance.keyTextSize * 1.2f)
            setTextColor(textColor)
        }

        override val root = frameLayout {
            add(textView, lParams {
                gravity = gravityCenter
            })
        }
    }

    /** 删除键长按弹出的「上滑清空」提示，配色单独由主题控制 */
    private val isClearHint = popupMenuPair.first == PopupMenuMode.Clear

    private val hintTextColor = if (isClearHint) ThemeManager.activeTheme.deleteSwipeHintTextColor else ThemeManager.activeTheme.keyTextColor

    private val inactiveBackground = GradientDrawable().apply {
        cornerRadius = radius
        setColor(if (isClearHint) ThemeManager.activeTheme.deleteSwipeHintBackgroundColor else ThemeManager.activeTheme.popupBackgroundColor)
    }

    private val focusBackground = GradientDrawable().apply {
        cornerRadius = radius
        setColor(ThemeManager.activeTheme.accentKeyBackgroundColor)
    }

    private val focusBackgroundClear = GradientDrawable().apply {
        cornerRadius = radius
        setColor(ThemeManager.activeTheme.deleteSwipeHintBackgroundColor)
    }

    private val rowCount: Int
    private val columnCount: Int

    private var lastX: Float
    private var lastY: Float

    private val focusRow: Int
    private val focusColumn: Int
    private var popupMenuMode: PopupMenuMode = PopupMenuMode.None

    private var keys:Array<String> = arrayOf(popupMenuPair.second)

    init {
        val keyCount: Float = keys.size.toFloat()
        rowCount = ceil(keyCount / 5).toInt()
        columnCount = (keyCount / rowCount).roundToInt()
        focusRow = 0
        focusColumn = calcInitialFocusedColumn(columnCount, keyWidth, bounds)
        lastX = 0f
        lastY = 0f
    }

    override val offsetY = 0 - bounds.height() * (rowCount - 1)

    private val columnOrder = createColumnOrder(columnCount, focusColumn)

    private val keyOrders = Array(rowCount) { row ->
        IntArray(columnCount) { col -> row * columnCount + columnOrder[col] }
    }

    private var focusedIndex = keyOrders[focusRow][focusColumn]

    private var keyUis = keys.map {
        PopupKeyUi(ctx, it, hintTextColor)
    }

    init {
       if(isSelect)markFocus(focusedIndex)
    }

    override val root = verticalLayout root@{
        background = inactiveBackground
        outlineProvider = ViewOutlineProvider.BACKGROUND
        elevation = dp(2f)
        for (i in rowCount - 1 downTo 0) {
            val order = keyOrders[i]
            add(horizontalLayout row@{
                for (j in 0 until columnCount) {
                    val keyUi = keyUis.getOrNull(order[j])
                    if (keyUi == null) {
                        gravity = if (j == 0) gravityEnd else gravityStart
                    } else {
                        add(keyUi.root, lParams(keyWidth, bounds.height()))
                    }
                }
            }, lParams(width = matchParent))
        }
    }

    private fun markFocus(index: Int) {
        keyUis.getOrNull(index)?.apply {
            root.background =  if(popupMenuPair.first == PopupMenuMode.Clear)focusBackgroundClear else focusBackground
            textView.setTextColor(hintTextColor)
        }
    }

    private fun markInactive() {
        keyUis.getOrNull(0)?.apply {
            root.background = null
            textView.setTextColor(hintTextColor)
        }
    }

    override fun onGestureEvent(distance: Float) {
        isSelect = distance > 5
        if (isSelect) markFocus(0) else markInactive()
    }
    override fun onChangeFocus(x: Float, y: Float): Boolean {
        isSelect = y < -10f || (x * x + y * y > 100f && y < 0)
        if (isSelect) markFocus(0) else markInactive()
        return isSelect
    }

    override fun onTrigger(): Pair<PopupMenuMode, String> {
        return if(isSelect)popupMenuPair else Pair(PopupMenuMode.None, "")
    }
}
