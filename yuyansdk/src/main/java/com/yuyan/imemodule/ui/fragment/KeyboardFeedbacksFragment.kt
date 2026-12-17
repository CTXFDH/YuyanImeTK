package com.yuyan.imemodule.ui.fragment

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.yuyan.imemodule.R
import com.yuyan.imemodule.prefs.AppPrefs
import com.yuyan.imemodule.prefs.InputFeedbacks
import com.yuyan.imemodule.prefs.SoundQuietHours
import com.yuyan.imemodule.utils.DevicesUtils
import com.yuyan.imemodule.utils.DialogStyleUtils
import com.yuyan.imemodule.view.widget.seekbar.SignSeekBar
import splitties.dimensions.dp
import splitties.views.dsl.appcompat.switch
import splitties.views.dsl.constraintlayout.above
import splitties.views.dsl.constraintlayout.before
import splitties.views.dsl.constraintlayout.below
import splitties.views.dsl.constraintlayout.constraintLayout
import splitties.views.dsl.constraintlayout.endOfParent
import splitties.views.dsl.constraintlayout.lParams
import splitties.views.dsl.constraintlayout.matchConstraints
import splitties.views.dsl.constraintlayout.startOfParent
import splitties.views.dsl.constraintlayout.topOfParent
import splitties.views.dsl.constraintlayout.topToTopOf
import splitties.views.dsl.core.add
import splitties.views.dsl.core.horizontalLayout
import splitties.views.dsl.core.textView
import splitties.views.dsl.core.verticalLayout
import splitties.views.gravityCenter
import splitties.views.gravityVerticalCenter

class KeyboardFeedbacksFragment : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View = with(requireContext()) {

        val pageBgColor = ContextCompat.getColor(requireContext(), R.color.settings_page_bg)
        val accentColor = ContextCompat.getColor(requireContext(), R.color.settings_icon_tint)
        val titleTextColor = ContextCompat.getColor(requireContext(), R.color.settings_title_text)
        val summaryTextColor = ContextCompat.getColor(requireContext(), R.color.settings_summary_text)
        val iconBoxBgColor = ContextCompat.getColor(requireContext(), R.color.settings_icon_box_bg)
        val grayColor = ContextCompat.getColor(requireContext(), R.color.color_gray)

        val soundOnKeyPress by AppPrefs.getInstance().internal.soundOnKeyPress
        val vibrationAmplitude by AppPrefs.getInstance().internal.vibrationAmplitude

        val soundQuietEnablePref = AppPrefs.getInstance().internal.soundQuietHoursEnable
        val soundQuietStartPref = AppPrefs.getInstance().internal.soundQuietStartTime
        val soundQuietEndPref = AppPrefs.getInstance().internal.soundQuietEndTime

        val soundEffectStandardPref = AppPrefs.getInstance().internal.soundEffectStandard
        val soundEffectSpaceBarPref = AppPrefs.getInstance().internal.soundEffectSpaceBar
        val soundEffectDeletePref = AppPrefs.getInstance().internal.soundEffectDelete
        val soundEffectReturnPref = AppPrefs.getInstance().internal.soundEffectReturn

        val soundSeekBar = SignSeekBar(requireContext())
        soundSeekBar.getConfigBuilder()
            .min(0f).max(40f).progress(soundOnKeyPress.toFloat())
            .sectionCount(4)
            .trackSize(2)
            .secondTrackSize(2)
            .trackColor(grayColor)
            .secondTrackColor(accentColor)
            .thumbColor(accentColor)
            .thumbRadius(6)
            .thumbRadiusOnDragging(8)
            .showThumbShadow(showThumbShadow = false)
            .showSectionText()
            .sectionTextPosition(SignSeekBar.TextPosition.BELOW_SECTION_MARK)
            .sectionTextColor(summaryTextColor)
            .sectionTextSize(12)
            .bottomSidesLabels(resources.getStringArray(R.array.sound_labels))
            .autoAdjustSectionMark()
            .touchToSeek()
            .build()

        val vibrateSeekBar = SignSeekBar(requireContext())
        vibrateSeekBar.getConfigBuilder()
            .min(0f).max(4f).progress(vibrationAmplitude.toFloat())
            .sectionCount(4)
            .trackSize(2)
            .secondTrackSize(2)
            .trackColor(grayColor)
            .secondTrackColor(accentColor)
            .thumbColor(accentColor)
            .thumbRadius(6)
            .thumbRadiusOnDragging(8)
            .showThumbShadow(showThumbShadow = false)
            .showSectionText()
            .sectionTextPosition(SignSeekBar.TextPosition.BELOW_SECTION_MARK)
            .sectionTextColor(summaryTextColor)
            .sectionTextSize(12)
            .bottomSidesLabels(resources.getStringArray(R.array.vibrate_labels))
            .autoAdjustSectionMark()
            .touchToSeek()
            .build()

        var selectedTab = 0 // 0: 标准, 1: 空格, 2: 删除, 3: 回车

        val tabsInfo = listOf(
            Triple(
                "标准", soundEffectStandardPref, InputFeedbacks.SoundEffect.Standard to arrayOf(
                    "默认", "微信点击",
                    "百度红轴", "百度青轴", "百度茶轴", "百度机械",
                    "百度黑莓", "百度轻敲", "百度经典",
                    "百度可爱", "百度卡通", "百度快板",
                )
            ),
            Triple(
                "空格", soundEffectSpaceBarPref, InputFeedbacks.SoundEffect.SpaceBar to arrayOf(
                    "默认", "微信空格",
                    "百度红轴", "百度青轴", "百度茶轴", "百度机械",
                    "百度黑莓", "百度经典",
                )
            ),
            Triple(
                "删除", soundEffectDeletePref, InputFeedbacks.SoundEffect.Delete to arrayOf(
                    "默认", "微信删除",
                    "百度红轴", "百度青轴", "百度茶轴", "百度机械",
                    "百度黑莓", "百度经典",
                )
            ),
            Triple(
                "回车", soundEffectReturnPref, InputFeedbacks.SoundEffect.Return to arrayOf(
                    "默认", "微信回车", "百度动作",
                    "百度红轴", "百度青轴", "百度茶轴", "百度机械",
                    "百度黑莓",
                )
            )
        )

        fun createCapsuleDrawable(color: Int, radiusDp: Float = 16f): GradientDrawable {
            return GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(radiusDp)
                setColor(color)
            }
        }

        val tabsLayout = horizontalLayout {
            weightSum = 4f
        }

        val optionsContainer = verticalLayout {
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }

        fun renderTabsAndOptions(enabled: Boolean) {
            tabsLayout.removeAllViews()
            optionsContainer.removeAllViews()

            // 1. Render 4 Tab Buttons
            tabsInfo.forEachIndexed { index, (tabName, _, _) ->
                val isTabSelected = (index == selectedTab)
                val tabBtn = textView {
                    text = tabName
                    textSize = 14f
                    gravity = gravityCenter
                    setPadding(dp(8), dp(8), dp(8), dp(8))

                    val bgCol = when {
                        !enabled -> grayColor
                        isTabSelected -> accentColor
                        else -> iconBoxBgColor
                    }
                    val textCol = when {
                        !enabled -> summaryTextColor
                        isTabSelected -> Color.WHITE
                        else -> titleTextColor
                    }

                    background = createCapsuleDrawable(bgCol, 16f)
                    setTextColor(textCol)
                    isEnabled = enabled

                    setOnClickListener {
                        if (enabled && selectedTab != index) {
                            selectedTab = index
                            renderTabsAndOptions(enabled)
                        }
                    }
                }

                tabsLayout.add(tabBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (index > 0) leftMargin = dp(8)
                })
            }

            // 2. Render Options for currently selected tab
            val (_, currentPref, effectPair) = tabsInfo[selectedTab]
            val (effect, options) = effectPair
            val selectedOptionValue = currentPref.getValue()

            var currentRow: LinearLayout? = null
            options.forEachIndexed { optIndex, optionText ->
                if (optIndex % 2 == 0) {
                    val newRow = horizontalLayout {
                        weightSum = 2f
                    }
                    currentRow = newRow
                    optionsContainer.add(newRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        if (optIndex > 0) topMargin = dp(10)
                    })
                }

                val activeRow = currentRow ?: return@forEachIndexed
                val isOptionSelected = (optionText == selectedOptionValue)
                val optionChip = textView {
                    text = optionText
                    textSize = 13.5f
                    gravity = gravityCenter
                    setPadding(dp(12), dp(10), dp(12), dp(10))

                    val chipBgCol = when {
                        !enabled -> grayColor
                        isOptionSelected -> accentColor
                        else -> iconBoxBgColor
                    }
                    val chipTextCol = when {
                        !enabled -> summaryTextColor
                        isOptionSelected -> Color.WHITE
                        else -> titleTextColor
                    }

                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(16f)
                        setColor(chipBgCol)
                    }
                    setTextColor(chipTextCol)
                    isEnabled = enabled

                    setOnClickListener {
                        if (enabled) {
                            currentPref.setValue(optionText)
                            renderTabsAndOptions(enabled)

                            when (effect) {
                                InputFeedbacks.SoundEffect.Standard -> DevicesUtils.tryPlayKeyDown(KeyEvent.KEYCODE_A, preview = true)
                                InputFeedbacks.SoundEffect.SpaceBar -> DevicesUtils.tryPlayKeyDown(KeyEvent.KEYCODE_SPACE, preview = true)
                                InputFeedbacks.SoundEffect.Delete -> DevicesUtils.tryPlayKeyDown(KeyEvent.KEYCODE_DEL, preview = true)
                                InputFeedbacks.SoundEffect.Return -> DevicesUtils.tryPlayKeyDown(KeyEvent.KEYCODE_ENTER, preview = true)
                            }
                        }
                    }
                }

                activeRow.add(optionChip, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (optIndex % 2 == 1) leftMargin = dp(10)
                })
            }

            val lastRow = currentRow
            if (options.size % 2 == 1 && lastRow != null) {
                val dummyView = View(context)
                lastRow.add(dummyView, LinearLayout.LayoutParams(0, 0, 1f))
            }
        }

        val isSoundActive = (soundOnKeyPress < 5) || (soundOnKeyPress > 10)
        soundSeekBar.isEnabled = isSoundActive
        renderTabsAndOptions(isSoundActive)

        val soundSwitch = switch {
            isChecked = isSoundActive
            setOnCheckedChangeListener { _, isChecked ->
                if (isChecked) {
                    soundSeekBar.setProgress(0f)
                    AppPrefs.getInstance().internal.soundOnKeyPress.setValue(0)
                    soundSeekBar.isEnabled = true
                    renderTabsAndOptions(true)
                } else {
                    soundSeekBar.setProgress(10f)
                    AppPrefs.getInstance().internal.soundOnKeyPress.setValue(10)
                    soundSeekBar.isEnabled = false
                    renderTabsAndOptions(false)
                }
            }
        }

        soundSeekBar.setOnProgressChangedListener(object : SignSeekBar.OnProgressChangedListener {
            override fun onProgressChanged(signSeekBar: SignSeekBar?, progress: Int, progressFloat: Float, fromUser: Boolean) {}
            override fun getProgressOnFinally(signSeekBar: SignSeekBar?, progress: Int, progressFloat: Float, fromUser: Boolean) {}
            override fun getProgressOnActionUp(signSeekBar: SignSeekBar?, progress: Int, progressFloat: Float) {
                AppPrefs.getInstance().internal.soundOnKeyPress.setValue(progress)
                DevicesUtils.tryPlayKeyDown(preview = true)
            }
        })

        val isVibrationActive = vibrationAmplitude != 1
        vibrateSeekBar.isEnabled = isVibrationActive

        val vibrationSwitch = switch {
            isChecked = isVibrationActive
            setOnCheckedChangeListener { _, isChecked ->
                if (isChecked) {
                    vibrateSeekBar.setProgress(0f)
                    AppPrefs.getInstance().internal.vibrationAmplitude.setValue(0)
                    vibrateSeekBar.isEnabled = true
                } else {
                    vibrateSeekBar.setProgress(1f)
                    AppPrefs.getInstance().internal.vibrationAmplitude.setValue(1)
                    vibrateSeekBar.isEnabled = false
                }
            }
        }

        vibrateSeekBar.setOnProgressChangedListener(object : SignSeekBar.OnProgressChangedListener {
            override fun onProgressChanged(signSeekBar: SignSeekBar?, progress: Int, progressFloat: Float, fromUser: Boolean) {}
            override fun getProgressOnActionUp(signSeekBar: SignSeekBar?, progress: Int, progressFloat: Float) {}

            override fun getProgressOnFinally(signSeekBar: SignSeekBar?, progress: Int, progressFloat: Float, fromUser: Boolean) {
                AppPrefs.getInstance().internal.vibrationAmplitude.setValue(progress)
                signSeekBar?.let { DevicesUtils.tryVibrate(it) }
            }
        })

        val soundTitle = textView {
            setText(R.string.button_sound_volume)
            textSize = 15.5f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(titleTextColor)
            gravity = gravityVerticalCenter
        }

        val soundQuietTitle = textView {
            setText(R.string.sound_quiet_hours_title)
            textSize = 15.5f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(titleTextColor)
            gravity = gravityVerticalCenter
        }

        val soundQuietSwitch = switch {
            isChecked = soundQuietEnablePref.getValue()
        }

        val startTimeLabel = textView {
            setText(R.string.sound_start_time)
            textSize = 13.5f
            setTextColor(summaryTextColor)
        }
        val startTimeValTv = textView {
            text = soundQuietStartPref.getValue()
            textSize = 14f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(accentColor)
        }
        val startTimeBtn = horizontalLayout {
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = createCapsuleDrawable(iconBoxBgColor, 12f)
            gravity = gravityCenter
            add(startTimeLabel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            add(startTimeValTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(8) })
        }

        val endTimeLabel = textView {
            setText(R.string.sound_end_time)
            textSize = 13.5f
            setTextColor(summaryTextColor)
        }
        val endTimeValTv = textView {
            text = soundQuietEndPref.getValue()
            textSize = 14f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(accentColor)
        }
        val endTimeBtn = horizontalLayout {
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = createCapsuleDrawable(iconBoxBgColor, 12f)
            gravity = gravityCenter
            add(endTimeLabel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            add(endTimeValTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(8) })
        }

        val quietHint = textView {
            setText(R.string.sound_quiet_hours_summary)
            textSize = 12.5f
            setTextColor(summaryTextColor)
            setPadding(0, dp(2), 0, dp(12))
        }

        val timePickerLayout = horizontalLayout {
            weightSum = 2f
            setPadding(0, 0, 0, dp(12))
            add(startTimeBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(6) })
            add(endTimeBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = dp(6) })
        }

        fun updateTimePickerState(enabled: Boolean) {
            timePickerLayout.visibility = if (enabled) View.VISIBLE else View.GONE
            quietHint.visibility = if (enabled) View.VISIBLE else View.GONE
        }

        updateTimePickerState(soundQuietEnablePref.getValue())

        soundQuietSwitch.setOnCheckedChangeListener { _, isChecked ->
            soundQuietEnablePref.setValue(isChecked)
            updateTimePickerState(isChecked)
        }

        startTimeBtn.setOnClickListener {
            val curMinutes = SoundQuietHours.parseMinutes(soundQuietStartPref.getValue(), 22 * 60)
            android.app.TimePickerDialog(requireContext(), { _, h, m ->
                val formatted = String.format(java.util.Locale.getDefault(), "%02d:%02d", h, m)
                soundQuietStartPref.setValue(formatted)
                startTimeValTv.text = formatted
            }, curMinutes / 60, curMinutes % 60, true).show()
        }

        endTimeBtn.setOnClickListener {
            val curMinutes = SoundQuietHours.parseMinutes(soundQuietEndPref.getValue(), 7 * 60)
            android.app.TimePickerDialog(requireContext(), { _, h, m ->
                val formatted = String.format(java.util.Locale.getDefault(), "%02d:%02d", h, m)
                soundQuietEndPref.setValue(formatted)
                endTimeValTv.text = formatted
            }, curMinutes / 60, curMinutes % 60, true).show()
        }

        val vibrationTitle = textView {
            setText(R.string.button_vibration_amplitude)
            textSize = 15.5f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(titleTextColor)
            gravity = gravityVerticalCenter
        }

        val soundEffectsCategoryTitle = textView {
            setText(R.string.sound_effect_category)
            textSize = 13.5f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(accentColor)
            setPadding(dp(22), dp(18), dp(22), dp(8))
        }

        val mainContentCard = constraintLayout {
            val lineHeight = dp(48)
            val itemMargin = dp(16)

            // 1. 触感强度 (最上边)
            add(vibrationTitle, lParams(matchConstraints, lineHeight) {
                topOfParent()
                startOfParent(itemMargin)
                before(vibrationSwitch)
                above(vibrateSeekBar)
            })
            add(vibrationSwitch, lParams(matchConstraints, lineHeight) {
                topToTopOf(vibrationTitle)
                endOfParent(itemMargin)
            })
            add(vibrateSeekBar, lParams(width = LinearLayout.LayoutParams.MATCH_PARENT, height = LinearLayout.LayoutParams.WRAP_CONTENT) {
                below(vibrationTitle)
                startOfParent(itemMargin)
                endOfParent(itemMargin)
                above(soundTitle)
            })

            // 2. 按键音量
            add(soundTitle, lParams(matchConstraints, lineHeight) {
                below(vibrateSeekBar)
                startOfParent(itemMargin)
                before(soundSwitch)
                above(soundSeekBar)
            })
            add(soundSwitch, lParams(matchConstraints, lineHeight) {
                topToTopOf(soundTitle)
                endOfParent(itemMargin)
            })
            add(soundSeekBar, lParams(width = LinearLayout.LayoutParams.MATCH_PARENT, height = LinearLayout.LayoutParams.WRAP_CONTENT) {
                below(soundTitle)
                startOfParent(itemMargin)
                endOfParent(itemMargin)
                above(soundQuietTitle)
            })

            // 3. 按键音静音时段（默认 22:00 至次日 07:00）
            add(soundQuietTitle, lParams(matchConstraints, lineHeight) {
                below(soundSeekBar)
                startOfParent(itemMargin)
                before(soundQuietSwitch)
                above(timePickerLayout)
            })
            add(soundQuietSwitch, lParams(matchConstraints, lineHeight) {
                topToTopOf(soundQuietTitle)
                endOfParent(itemMargin)
            })
            add(timePickerLayout, lParams(width = LinearLayout.LayoutParams.MATCH_PARENT, height = LinearLayout.LayoutParams.WRAP_CONTENT) {
                below(soundQuietTitle)
                startOfParent(itemMargin)
                endOfParent(itemMargin)
            })
            add(quietHint, lParams(matchConstraints, LinearLayout.LayoutParams.WRAP_CONTENT) {
                below(timePickerLayout)
                startOfParent(itemMargin)
                endOfParent(itemMargin)
            })
        }

        val mainCardContainer = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(16))
            background = ContextCompat.getDrawable(context, R.drawable.sdk_bg_settings_card_single)
            clipToOutline = true
            outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
            addView(mainContentCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }

        // ===================== 触摸特效（键缝光效） =====================
        val glowEnablePref = AppPrefs.getInstance().internal.touchGlowEnable
        val glowUnderKeysPref = AppPrefs.getInstance().internal.touchGlowUnderKeys
        val glowSpreadPref = AppPrefs.getInstance().internal.touchGlowSpread
        val glowDurationPref = AppPrefs.getInstance().internal.touchGlowDuration
        val glowColorCenterPref = AppPrefs.getInstance().internal.touchGlowColorCenter
        val glowColorInnerPref = AppPrefs.getInstance().internal.touchGlowColorInner
        val glowColorOuterPref = AppPrefs.getInstance().internal.touchGlowColorOuter
        val glowColorEdgePref = AppPrefs.getInstance().internal.touchGlowColorEdge

        val glowCategoryTitle = textView {
            text = "触摸特效"
            textSize = 13.5f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(accentColor)
            setPadding(dp(22), dp(18), dp(22), dp(8))
        }

        fun capsuleDrawable(color: Int): GradientDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(11f)
            setColor(color)
            setStroke(dp(1), Color.parseColor("#33000000"))
        }

        // 光斑只有落在键缝里才看得见，所以这里放一个迷你示意：一排小方块 + 中间一道发光缝隙
        val glowPreview = KeyGapGlowPreview(requireContext()).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(56))
            setPadding(0, dp(6), 0, dp(8))
            bind(
                getCenter = { glowColorCenterPref.getValue() },
                getInner = { glowColorInnerPref.getValue() },
                getOuter = { glowColorOuterPref.getValue() },
                getEdge = { glowColorEdgePref.getValue() },
            )
        }

        fun switchRow(title: String, summary: String, s: android.widget.CompoundButton): LinearLayout = horizontalLayout {
            setPadding(0, dp(8), 0, dp(8))
            gravity = gravityVerticalCenter
            add(verticalLayout {
                add(textView {
                    text = title
                    textSize = 15.5f
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                    setTextColor(titleTextColor)
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                add(textView {
                    text = summary
                    textSize = 12.5f
                    setTextColor(summaryTextColor)
                    setPadding(0, dp(2), dp(8), 0)
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            add(s, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }

        fun sliderBlock(title: String, bar: SignSeekBar): LinearLayout = verticalLayout {
            add(textView {
                text = title
                textSize = 15f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setTextColor(titleTextColor)
                setPadding(0, dp(8), 0, 0)
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            add(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }

        fun colorRow(title: String, get: () -> Int, set: (Int) -> Unit): LinearLayout = horizontalLayout {
            isClickable = true
            setPadding(0, dp(10), 0, dp(10))
            gravity = gravityVerticalCenter
            add(textView {
                text = title
                textSize = 15f
                setTextColor(titleTextColor)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            val capsule = View(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(44), dp(22))
                background = capsuleDrawable(get())
            }
            add(capsule, LinearLayout.LayoutParams(dp(44), dp(22)))
            setOnClickListener {
                showGlowColorDialog(title, get()) { newColor ->
                    set(newColor)
                    capsule.background = capsuleDrawable(newColor)
                    glowPreview.invalidate()
                }
            }
        }

        val glowSwitch = switch {
            isChecked = glowEnablePref.getValue()
        }

        val glowUnderKeysSwitch = switch {
            isChecked = glowUnderKeysPref.getValue()
            isEnabled = glowEnablePref.getValue()
            setOnCheckedChangeListener { _, isChecked -> glowUnderKeysPref.setValue(isChecked) }
        }

        glowSwitch.setOnCheckedChangeListener { _, isChecked ->
            glowEnablePref.setValue(isChecked)
            glowUnderKeysSwitch.isEnabled = isChecked
            glowPreview.invalidate()
        }

        val glowSpreadBar = SignSeekBar(requireContext())
        glowSpreadBar.getConfigBuilder()
            .min(0f).max(1000f).progress(glowSpreadPref.getValue().toFloat())
            .sectionCount(4)
            .trackSize(2)
            .secondTrackSize(2)
            .trackColor(grayColor)
            .secondTrackColor(accentColor)
            .thumbColor(accentColor)
            .thumbRadius(6)
            .thumbRadiusOnDragging(8)
            .showThumbShadow(showThumbShadow = false)
            .showSectionText()
            .sectionTextPosition(SignSeekBar.TextPosition.BELOW_SECTION_MARK)
            .sectionTextColor(summaryTextColor)
            .sectionTextSize(12)
            .bottomSidesLabels(arrayOf("很窄", "较窄", "适中", "较宽", "很宽"))
            .autoAdjustSectionMark()
            .touchToSeek()
            .build()
        glowSpreadBar.setOnProgressChangedListener(object : SignSeekBar.OnProgressChangedListener {
            override fun onProgressChanged(signSeekBar: SignSeekBar?, progress: Int, progressFloat: Float, fromUser: Boolean) {}
            override fun getProgressOnFinally(signSeekBar: SignSeekBar?, progress: Int, progressFloat: Float, fromUser: Boolean) {}
            override fun getProgressOnActionUp(signSeekBar: SignSeekBar?, progress: Int, progressFloat: Float) {
                glowSpreadPref.setValue(progress)
                glowPreview.invalidate()
            }
        })

        val glowDurationBar = SignSeekBar(requireContext())
        glowDurationBar.getConfigBuilder()
            .min(200f).max(1200f).progress(glowDurationPref.getValue().toFloat())
            .sectionCount(4)
            .trackSize(2)
            .secondTrackSize(2)
            .trackColor(grayColor)
            .secondTrackColor(accentColor)
            .thumbColor(accentColor)
            .thumbRadius(6)
            .thumbRadiusOnDragging(8)
            .showThumbShadow(showThumbShadow = false)
            .showSectionText()
            .sectionTextPosition(SignSeekBar.TextPosition.BELOW_SECTION_MARK)
            .sectionTextColor(summaryTextColor)
            .sectionTextSize(12)
            .bottomSidesLabels(arrayOf("较短", "偏短", "适中", "偏长", "较长"))
            .autoAdjustSectionMark()
            .touchToSeek()
            .build()
        glowDurationBar.setOnProgressChangedListener(object : SignSeekBar.OnProgressChangedListener {
            override fun onProgressChanged(signSeekBar: SignSeekBar?, progress: Int, progressFloat: Float, fromUser: Boolean) {}
            override fun getProgressOnFinally(signSeekBar: SignSeekBar?, progress: Int, progressFloat: Float, fromUser: Boolean) {}
            override fun getProgressOnActionUp(signSeekBar: SignSeekBar?, progress: Int, progressFloat: Float) {
                glowDurationPref.setValue(progress)
            }
        })

        val glowContent = verticalLayout {
            setPadding(dp(16), dp(4), dp(16), dp(12))
            add(switchRow("启用触摸特效", "按下按键时，光效只从键缝里透出来", glowSwitch), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            add(switchRow("特效置底", "开启：光在键帽下方，只从键缝透出；关闭：光会压在按键之上", glowUnderKeysSwitch), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            add(glowPreview, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(56)))
            add(sliderBlock("扩散范围", glowSpreadBar), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            add(sliderBlock("持续时间", glowDurationBar), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            add(colorRow("光斑中心色", { glowColorCenterPref.getValue() }) { v -> glowColorCenterPref.setValue(v) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            add(colorRow("内圈色", { glowColorInnerPref.getValue() }) { v -> glowColorInnerPref.setValue(v) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            add(colorRow("外圈色", { glowColorOuterPref.getValue() }) { v -> glowColorOuterPref.setValue(v) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            add(colorRow("边缘色", { glowColorEdgePref.getValue() }) { v -> glowColorEdgePref.setValue(v) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }

        val glowCardContainer = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(context, R.drawable.sdk_bg_settings_card_single)
            clipToOutline = true
            outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
            addView(glowContent, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }

        val root = ScrollView(requireContext()).apply {
            setBackgroundColor(pageBgColor)
            addView(verticalLayout {
                setPadding(dp(16), dp(12), dp(16), dp(24))
                add(mainCardContainer, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                add(glowCategoryTitle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                add(glowCardContainer, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                add(soundEffectsCategoryTitle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

                val optionsCardContainer = LinearLayout(requireContext()).apply {
                    orientation = LinearLayout.VERTICAL
                    background = ContextCompat.getDrawable(context, R.drawable.sdk_bg_settings_card_single)
                    clipToOutline = true
                    outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
                    add(tabsLayout, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        setPadding(dp(12), dp(12), dp(12), 0)
                    })
                    add(optionsContainer, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                }
                add(optionsCardContainer, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }

        root
    }

    /** 触摸特效四段色值的取色对话框：支持 #AARRGGBB / #RRGGBB，另附常用色与透明度快捷键 */
    private fun showGlowColorDialog(title: String, current: Int, onPicked: (Int) -> Unit) {
        val ctx = requireContext()
        val density = ctx.resources.displayMetrics.density
        fun dpi(value: Int): Int = (value * density).toInt()
        fun dpf(value: Float): Float = value * density

        val isDark = DialogStyleUtils.isDarkUiMode(ctx)
        val textColor = if (isDark) Color.WHITE else Color.parseColor("#18181B")
        val inputBgColor = if (isDark) Color.parseColor("#2D2D32") else Color.parseColor("#F3F4F6")
        val labelColor = if (isDark) Color.parseColor("#A1A1AA") else Color.parseColor("#71717A")

        var picked = current

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpi(20), dpi(14), dpi(20), dpi(4))
        }

        val previewRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val swatch = View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(dpi(36), dpi(36)).apply { marginEnd = dpi(12) }
        }
        previewRow.addView(swatch)

        val input = EditText(ctx).apply {
            setTextColor(textColor)
            textSize = 15f
            typeface = android.graphics.Typeface.MONOSPACE
            inputType = android.text.InputType.TYPE_CLASS_TEXT
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpf(10f)
                setColor(inputBgColor)
            }
            setPadding(dpi(14), dpi(10), dpi(14), dpi(10))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        previewRow.addView(input)
        root.addView(previewRow)

        fun applyPicked(color: Int) {
            picked = color
            input.setText(String.format("#%08X", color))
            swatch.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpf(10f)
                setColor(color)
                setStroke(dpi(1), Color.parseColor("#33000000"))
            }
        }
        applyPicked(picked)

        fun addLabel(text: String) {
            root.addView(TextView(ctx).apply {
                this.text = text
                textSize = 12.5f
                setTextColor(labelColor)
                setPadding(0, dpi(12), 0, dpi(6))
            })
        }

        addLabel("透明度（越靠外越应该透明）")
        val alphaRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val alphaSteps = intArrayOf(0, 25, 50, 75, 100)
        alphaSteps.forEach { percent ->
            val alpha = percent * 255 / 100
            val chip = TextView(ctx).apply {
                text = "$percent%"
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(textColor)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dpf(14f)
                    setColor(inputBgColor)
                }
                layoutParams = LinearLayout.LayoutParams(0, dpi(34), 1f).apply { marginEnd = dpi(6) }
                setOnClickListener {
                    applyPicked((picked and 0x00FFFFFF) or (alpha shl 24))
                }
            }
            alphaRow.addView(chip)
        }
        root.addView(alphaRow)

        addLabel("常用色（保留当前透明度）")
        val presetColors = intArrayOf(
            Color.parseColor("#FFFFFF"), Color.parseColor("#66D9FF"), Color.parseColor("#3EA6FF"),
            Color.parseColor("#7C5CFF"), Color.parseColor("#FF5CA8"), Color.parseColor("#FF3B30"),
            Color.parseColor("#34D399"), Color.parseColor("#FFD60A"), Color.parseColor("#C0C0C0"),
            Color.parseColor("#8E8E93"), Color.parseColor("#2C3238"), Color.parseColor("#000000"),
        )
        val presetGrid = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        var presetRow: LinearLayout? = null
        presetColors.forEachIndexed { index, color ->
            if (index % 6 == 0) {
                presetRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dpi(6) }
                }
                presetGrid.addView(presetRow)
            }
            val cell = View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(0, dpi(32), 1f).apply { marginEnd = dpi(6) }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dpf(10f)
                    setColor(color)
                    setStroke(dpi(1), Color.parseColor("#33000000"))
                }
                setOnClickListener {
                    val alpha = (picked ushr 24) and 0xFF
                    applyPicked((alpha shl 24) or (color and 0x00FFFFFF))
                }
            }
            presetRow?.addView(cell)
        }
        root.addView(presetGrid)

        val dialog = androidx.appcompat.app.AlertDialog.Builder(ctx)
            .setTitle("选择色值 - $title")
            .setView(root)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val text = input.text.toString().trim()
                try {
                    val color = Color.parseColor(if (text.startsWith("#")) text else "#$text")
                    onPicked(color)
                } catch (_: Exception) {
                    android.widget.Toast.makeText(ctx, "颜色格式不正确，例：#66D9FF 或 #CC66D9FF", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        DialogStyleUtils.styleDialog(dialog, ctx)
        dialog.show()
    }
}

/** 设置页里的迷你示意：一排键帽盖在一团光斑上，光只从键缝透出来 */
private class KeyGapGlowPreview(context: android.content.Context) : View(context) {

    private var getCenter: () -> Int = { 0xCC66D9FF.toInt() }
    private var getInner: () -> Int = { 0x994FC3F7.toInt() }
    private var getOuter: () -> Int = { 0x4D3EA6FF.toInt() }
    private var getEdge: () -> Int = { 0x003EA6FF }

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#17171C") }
    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#3A3A44") }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    fun bind(getCenter: () -> Int, getInner: () -> Int, getOuter: () -> Int, getEdge: () -> Int) {
        this.getCenter = getCenter
        this.getInner = getInner
        this.getOuter = getOuter
        this.getEdge = getEdge
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val radius = dpLocal(14f)
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, radius, radius, bgPaint)

        val gap = dpLocal(6f)
        val sidePadding = dpLocal(10f)
        val keyCount = 5
        val keyWidth = (w - sidePadding * 2 - gap * (keyCount - 1)) / keyCount
        val keyTop = dpLocal(6f)
        val keyBottom = h - dpLocal(6f)

        // 光斑落在第 2、3 个键之间
        val glowCx = sidePadding + keyWidth * 2 + gap * 1.5f
        val glowCy = h / 2f
        glowPaint.shader = RadialGradient(
            glowCx, glowCy, (h * 0.95f),
            intArrayOf(getCenter(), getInner(), getOuter(), getEdge()),
            floatArrayOf(0f, 0.35f, 0.7f, 1f),
            android.graphics.Shader.TileMode.CLAMP
        )
        canvas.drawCircle(glowCx, glowCy, h * 0.95f, glowPaint)
        glowPaint.shader = null

        for (i in 0 until keyCount) {
            val left = sidePadding + (keyWidth + gap) * i
            rect.set(left, keyTop, left + keyWidth, keyBottom)
            canvas.drawRoundRect(rect, dpLocal(8f), dpLocal(8f), keyPaint)
        }
    }

    private fun dpLocal(value: Float): Float = value * resources.displayMetrics.density
}

