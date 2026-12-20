package com.yuyan.imemodule.ui.fragment

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.google.android.material.tabs.TabLayout
import com.yuyan.imemodule.R
import com.yuyan.imemodule.data.theme.ThemeManager.activeTheme
import com.yuyan.imemodule.keyboard.KeyboardManager
import com.yuyan.imemodule.keyboard.KeyboardPreviewView
import com.yuyan.imemodule.manager.InputModeSwitcher
import com.yuyan.imemodule.prefs.AppPrefs
import com.yuyan.imemodule.prefs.behavior.FullDisplayCenterMode
import com.yuyan.imemodule.prefs.behavior.FullDisplayKeyMode
import com.yuyan.imemodule.utils.DevicesUtils
import com.yuyan.imemodule.utils.PortraitMetrics
import splitties.dimensions.dp

/**
 * 全面屏键盘优化。
 *
 * 上方是和「主题」页同一规格的真实键盘预览（0.82 缩放、白底整条、下方挂两个页签），
 * 切「全面屏键盘 / 普通键盘」时下面的设置与预览一起变。
 */
class FullDisplayKeyboardFragment : Fragment() {

    private lateinit var previewUi: KeyboardPreviewView
    private lateinit var previewBar: LinearLayout
    private lateinit var barLeft: ImageView
    private lateinit var barRight: ImageView
    private lateinit var barCenter: TextView
    private lateinit var tabs: TabLayout
    private lateinit var groupAdvanced: LinearLayout
    private lateinit var groupNormal: LinearLayout
    private lateinit var percentText: TextView

    private val scaleRatio = 0.82f
    private var origKeyboardWidth = 0
    private var origKeyboardHeight = 0
    private var scaledWidth = 0
    private var switchingTabs = false

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        val titleColor = ContextCompat.getColor(ctx, R.color.settings_title_text)
        val labelColor = ContextCompat.getColor(ctx, R.color.settings_summary_text)
        val accentColor = ContextCompat.getColor(ctx, R.color.settings_icon_tint)

        val extraBottom = ctx.dp(12)
        val portraitMetrics = PortraitMetrics.of(ctx)
        origKeyboardWidth = portraitMetrics[0]
        origKeyboardHeight = portraitMetrics[1] + portraitMetrics[2] + extraBottom
        scaledWidth = (origKeyboardWidth * scaleRatio).toInt()
        val scaledHeight = (origKeyboardHeight * scaleRatio).toInt()
        val leftOffset = (origKeyboardWidth - scaledWidth) / 2

        // ---------- 上方预览（与主题页同一规格） ----------
        previewUi = KeyboardPreviewView(ctx).apply {
            pivotX = origKeyboardWidth * 0.5f
            pivotY = 0f
            scaleX = scaleRatio
            scaleY = scaleRatio
            isInteractiveMode = false
            elevation = 0f
            applyWindowTopCornerRadius()
        }
        val previewFrame = FrameLayout(ctx).apply {
            clipChildren = false
            addView(previewUi, FrameLayout.LayoutParams(origKeyboardWidth, origKeyboardHeight).apply {
                leftMargin = -leftOffset
            })
            // 预览只是拿来看的，铺一层遮罩，避免点按落到按键上
            addView(View(ctx).apply { isClickable = true }, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            ))
        }

        barLeft = ImageView(ctx).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        barRight = ImageView(ctx).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        barCenter = TextView(ctx).apply {
            textSize = 10f
            gravity = Gravity.CENTER
            setTextColor(labelColor)
            setText(R.string.keyboard_full_display_center_hint)
        }
        previewBar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ctx.dp(16), 0, ctx.dp(16), 0)
            addView(barLeft, LinearLayout.LayoutParams(ctx.dp(22), ctx.dp(22)))
            addView(barCenter, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(barRight, LinearLayout.LayoutParams(ctx.dp(22), ctx.dp(22)))
        }

        val previewColumn = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(previewFrame, LinearLayout.LayoutParams(scaledWidth, scaledHeight))
            addView(previewBar, LinearLayout.LayoutParams(scaledWidth, barHeightPx()))
        }

        // ---------- 两个模式页签 ----------
        tabs = TabLayout(ctx).apply {
            tabMode = TabLayout.MODE_FIXED
            isInlineLabel = true
            setSelectedTabIndicatorColor(accentColor)
            setTabTextColors(labelColor, titleColor)
            addTab(newTab().setText(R.string.keyboard_full_display_advanced_title))
            addTab(newTab().setText(R.string.keyboard_full_display_normal_tip))
        }

        val previewWrapper = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            elevation = ctx.dp(4).toFloat()
            addView(previewColumn, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = ctx.dp(12) })
            addView(tabs, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = ctx.dp(8) })
        }

        // ---------- 下面的设置 ----------
        groupAdvanced = buildAdvancedSettings(ctx, titleColor, labelColor)
        groupNormal = buildNormalSettings(ctx, labelColor)

        val settingsCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(ctx, R.drawable.sdk_bg_settings_card_single)
            setPadding(ctx.dp(16), ctx.dp(6), ctx.dp(16), ctx.dp(6))
            addView(groupAdvanced, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
            addView(groupNormal, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }

        val content = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, ctx.dp(24))
            addView(previewWrapper, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
            addView(settingsCard, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(ctx.dp(16), ctx.dp(12), ctx.dp(16), 0) })
        }

        previewUi.setSkbLayout(InputModeSwitcher.MASK_SKB_LAYOUT_T9_PINYIN)
        previewUi.setPreviewState(KeyboardPreviewView.PreviewMode.MAIN_ZH)
        val advanced = AppPrefs.getInstance().internal.fullDisplayKeyboardEnable.getValue()
        switchingTabs = true
        tabs.getTabAt(if (advanced) 0 else 1)?.select()
        switchingTabs = false
        applyMode(advanced, persist = false)

        tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                if (switchingTabs) return
                applyMode(tab.position == 0, persist = true)
            }

            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })

        return ScrollView(ctx).apply {
            isFillViewport = true
            addView(content, ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }
    }

    // ---------------------------------------------------------------- 预览

    /** 优化条高度：按设置比例算出来，再乘预览缩放比 */
    private fun barHeightPx(): Int {
        val ctx = context ?: return 0
        val ratio = AppPrefs.getInstance().internal.fullDisplayBarHeightRatio.getValue()
        val fullHeight = (origKeyboardHeight * ratio).toInt().coerceAtLeast(DevicesUtils.dip2px(44f))
        return (fullHeight * scaleRatio).toInt().coerceAtLeast(ctx.dp(16))
    }

    private fun updateBarHeight() {
        val lp = previewBar.layoutParams as? LinearLayout.LayoutParams ?: return
        lp.height = barHeightPx()
        previewBar.layoutParams = lp
    }

    private fun refreshBarContent() {
        val prefs = AppPrefs.getInstance().internal
        val textColor = activeTheme.keyTextColor
        val leftIcon = iconOf(FullDisplayKeyMode.decode(prefs.fullDisplayKeyModeLeft.getValue()))
        val rightIcon = iconOf(FullDisplayKeyMode.decode(prefs.fullDisplayKeyModeRight.getValue()))
        if (leftIcon != 0) {
            barLeft.setImageResource(leftIcon)
            barLeft.drawable?.setTint(textColor)
            barLeft.visibility = View.VISIBLE
        } else {
            barLeft.visibility = View.INVISIBLE
        }
        if (rightIcon != 0) {
            barRight.setImageResource(rightIcon)
            barRight.drawable?.setTint(textColor)
            barRight.visibility = View.VISIBLE
        } else {
            barRight.visibility = View.INVISIBLE
        }
        val centerMove = FullDisplayCenterMode.MoveCursor ==
            FullDisplayCenterMode.decode(prefs.fullDisplayCenterMode.getValue())
        barCenter.visibility = if (centerMove) View.VISIBLE else View.INVISIBLE
        updateBarHeight()
    }

    private fun iconOf(mode: FullDisplayKeyMode): Int = when (mode) {
        FullDisplayKeyMode.SwitchIme -> R.drawable.ic_menu_language
        FullDisplayKeyMode.SwitchLanguage -> R.drawable.ic_menu_keyboard_switcher
        FullDisplayKeyMode.Clipboard -> R.drawable.ic_menu_clipboard
        FullDisplayKeyMode.Phrases -> R.drawable.ic_menu_phrases
        else -> 0
    }

    private fun applyMode(advanced: Boolean, persist: Boolean) {
        if (persist) {
            val pref = AppPrefs.getInstance().internal.fullDisplayKeyboardEnable
            if (pref.getValue() != advanced) {
                pref.setValue(advanced)
                // 键盘正在显示时让它下次重建，设置页本身不做任何重载
                if (KeyboardManager.instance.currentContainer != null) {
                    KeyboardManager.instance.clearKeyboard()
                }
            }
        }
        groupAdvanced.visibility = if (advanced) View.VISIBLE else View.GONE
        groupNormal.visibility = if (advanced) View.GONE else View.VISIBLE
        previewBar.visibility = if (advanced) View.VISIBLE else View.GONE
        if (advanced) refreshBarContent()
    }

    // ---------------------------------------------------------------- 设置项

    private fun buildAdvancedSettings(ctx: Context, titleColor: Int, labelColor: Int): LinearLayout {
        val keyModes = arrayOf(
            FullDisplayKeyMode.SwitchIme,
            FullDisplayKeyMode.SwitchLanguage,
            FullDisplayKeyMode.Clipboard,
            FullDisplayKeyMode.Phrases,
            FullDisplayKeyMode.None
        )
        val centerModes = arrayOf(FullDisplayCenterMode.MoveCursor, FullDisplayCenterMode.None)
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            addView(settingRow(
                ctx, titleColor, R.string.keyboard_full_display_key_left,
                R.array.FullDisplayKeyMode,
                FullDisplayKeyMode.decode(
                    AppPrefs.getInstance().internal.fullDisplayKeyModeLeft.getValue()
                ).ordinal
            ) { position ->
                AppPrefs.getInstance().internal.fullDisplayKeyModeLeft.setValue(keyModes[position].name)
                refreshBarContent()
            })
            addView(divider(ctx))
            addView(settingRow(
                ctx, titleColor, R.string.keyboard_full_display_key_right,
                R.array.FullDisplayKeyMode,
                FullDisplayKeyMode.decode(
                    AppPrefs.getInstance().internal.fullDisplayKeyModeRight.getValue()
                ).ordinal
            ) { position ->
                AppPrefs.getInstance().internal.fullDisplayKeyModeRight.setValue(keyModes[position].name)
                refreshBarContent()
            })
            addView(divider(ctx))
            addView(settingRow(
                ctx, titleColor, R.string.keyboard_full_display_key_center,
                R.array.FullDisplayCenterKeyMode,
                FullDisplayCenterMode.decode(
                    AppPrefs.getInstance().internal.fullDisplayCenterMode.getValue()
                ).ordinal
            ) { position ->
                AppPrefs.getInstance().internal.fullDisplayCenterMode.setValue(centerModes[position].name)
                refreshBarContent()
            })
            addView(divider(ctx))
            addView(heightRow(ctx, titleColor, labelColor))
        }
    }

    private fun buildNormalSettings(ctx: Context, labelColor: Int): LinearLayout {
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(ctx).apply {
                textSize = 13f
                setTextColor(labelColor)
                setText(R.string.keyboard_full_display_normal_note)
                setPadding(0, ctx.dp(14), 0, ctx.dp(14))
            }, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }
    }

    private fun divider(ctx: Context): View = View(ctx).apply {
        background = ColorDrawable(Color.parseColor("#F2F2F3"))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
    }

    private fun settingRow(
        ctx: Context,
        titleColor: Int,
        titleRes: Int,
        keyModId: Int,
        select: Int,
        onSelected: (Int) -> Unit
    ): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, ctx.dp(8), 0, ctx.dp(8))
        addView(TextView(ctx).apply {
            textSize = 15f
            setTextColor(titleColor)
            setText(titleRes)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val adapter = ArrayAdapter(
            ctx, android.R.layout.simple_spinner_item, ctx.resources.getStringArray(keyModId)
        )
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        val spinner = Spinner(ctx).apply {
            gravity = Gravity.END
            this.adapter = adapter
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    onSelected(position)
                }

                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
            setSelection(select)
        }
        addView(spinner, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
    }

    private fun heightRow(ctx: Context, titleColor: Int, labelColor: Int): LinearLayout {
        percentText = TextView(ctx).apply {
            textSize = 13f
            gravity = Gravity.END
            setTextColor(labelColor)
        }
        val seekBar = SeekBar(ctx)
        val current = AppPrefs.getInstance().internal.fullDisplayBarHeightRatio.getValue()
        val currentPercent = (current * 100).toInt().coerceIn(MIN_PERCENT, MAX_PERCENT)
        percentText.text = "$currentPercent%"
        seekBar.max = MAX_PERCENT - MIN_PERCENT
        seekBar.progress = currentPercent - MIN_PERCENT
        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                percentText.text = "${progress + MIN_PERCENT}%"
                updateBarHeight()
            }

            override fun onStartTrackingTouch(bar: SeekBar?) {}

            override fun onStopTrackingTouch(bar: SeekBar?) {
                val percent = (bar?.progress ?: return) + MIN_PERCENT
                AppPrefs.getInstance().internal.fullDisplayBarHeightRatio.setValue(percent / 100f)
                if (KeyboardManager.instance.currentContainer != null) {
                    KeyboardManager.instance.clearKeyboard()
                }
                updateBarHeight()
            }
        })
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, ctx.dp(8), 0, ctx.dp(8))
            addView(TextView(ctx).apply {
                textSize = 15f
                setTextColor(titleColor)
                setText(R.string.keyboard_full_display_bar_height)
            }, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
            addView(seekBar, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(ctx.dp(12), 0, ctx.dp(12), 0)
            })
            addView(percentText, LinearLayout.LayoutParams(ctx.dp(44), ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }

    override fun onStop() {
        super.onStop()
        KeyboardManager.instance.clearKeyboard()
    }

    private companion object {
        const val MIN_PERCENT = 8
        const val MAX_PERCENT = 40
    }
}
