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
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.yuyan.imemodule.R
import com.yuyan.imemodule.prefs.AppPrefs
import com.yuyan.imemodule.prefs.InputFeedbacks
import com.yuyan.imemodule.prefs.SoundQuietHours
import com.yuyan.imemodule.utils.DevicesUtils
import com.yuyan.imemodule.utils.DialogStyleUtils
import com.yuyan.imemodule.utils.applySettingsSwitch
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
        applySettingsSwitch(soundQuietSwitch)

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

        val soundEffectsCategoryTitle = textView {
            setText(R.string.sound_effect_category)
            textSize = 13.5f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(accentColor)
            setPadding(dp(22), dp(18), dp(22), dp(8))
        }

        // ===================== 触摸特效（键缝光效） =====================
        val glowEnablePref = AppPrefs.getInstance().internal.touchGlowEnable
        val glowSpreadPref = AppPrefs.getInstance().internal.touchGlowSpread
        val glowDurationPref = AppPrefs.getInstance().internal.touchGlowDuration
        val glowColorCenterPref = AppPrefs.getInstance().internal.touchGlowColorCenter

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

        fun switchRow(title: String, summary: String, s: android.widget.CompoundButton): LinearLayout = horizontalLayout {
            applySettingsSwitch(s)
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

        fun settingsCard(content: View): LinearLayout = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(context, R.drawable.sdk_bg_settings_card_single)
            clipToOutline = true
            outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
            addView(
                content,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            )
        }

        // ===================== 触感强度（独立大类） =====================
        val vibrationCategoryTitle = textView {
            setText(R.string.button_vibration_amplitude)
            textSize = 13.5f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(accentColor)
            setPadding(dp(22), dp(18), dp(22), dp(8))
        }

        val vibrationCard = settingsCard(verticalLayout {
            setPadding(dp(16), dp(4), dp(16), dp(12))
            add(
                switchRow("启用按键振动", "按下按键时给出振动反馈", vibrationSwitch),
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            )
            add(
                vibrateSeekBar,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            )
        })

        // ===================== 按键音量（独立大类） =====================
        val soundVolumeCategoryTitle = textView {
            setText(R.string.button_sound_volume)
            textSize = 13.5f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(accentColor)
            setPadding(dp(22), dp(18), dp(22), dp(8))
        }

        val soundVolumeCard = settingsCard(verticalLayout {
            setPadding(dp(16), dp(4), dp(16), dp(12))
            add(
                switchRow("启用按键音", "按键时播放按键音效", soundSwitch),
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            )
            add(
                soundSeekBar,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            )
            // 按键音静音时段（默认 22:00 至次日 07:00）
            add(horizontalLayout {
                setPadding(0, dp(8), 0, dp(8))
                gravity = gravityVerticalCenter
                add(
                    soundQuietTitle,
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                )
                add(
                    soundQuietSwitch,
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                )
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            add(
                timePickerLayout,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            )
            add(
                quietHint,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            )
        })

        val glowSwitch = switch {
            isChecked = glowEnablePref.getValue()
        }

        glowSwitch.setOnCheckedChangeListener { _, isChecked ->
            glowEnablePref.setValue(isChecked)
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

        // ── 光斑颜色：不弹窗，点这一行就地展开（透明度滑杆 + 预选色胶囊） ──
        // 胶囊规格与「按键客制化」的色块一致：26dp 高、13dp 圆角、间距 6dp
        val glowColorCapsule = View(requireContext()).apply {
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(22))
            background = capsuleDrawable(glowColorCenterPref.getValue())
        }

        fun currentGlowAlphaPercent(): Int =
            ((glowColorCenterPref.getValue() ushr 24) and 0xFF) * 100 / 255

        val glowPresetColors = intArrayOf(
            Color.parseColor("#66D9FF"), Color.parseColor("#3EA6FF"), Color.parseColor("#7C5CFF"),
            Color.parseColor("#FF5CA8"), Color.parseColor("#FF3B30"), Color.parseColor("#FFD60A"),
            Color.parseColor("#34D399"), Color.parseColor("#C0C0C0"), Color.parseColor("#2C3238"),
            Color.parseColor("#FFFFFF"), Color.parseColor("#000000"),
        )
        val glowSwatchHost = verticalLayout()

        fun glowSwatchBackground(color: Int, selected: Boolean): GradientDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(13).toFloat()
            setColor(color)
            when {
                selected -> setStroke(dp(2), Color.parseColor("#10B981"))
                color == Color.WHITE || color == Color.parseColor("#F8FAFC") ||
                    color == Color.parseColor("#F1F5F9") || color == Color.parseColor("#E2E8F0") ->
                    setStroke(dp(1), Color.parseColor("#CBD5E1"))
                else -> setStroke(0, 0)
            }
        }

        val writeGlowColor: (Int) -> Unit = { color ->
            glowColorCenterPref.setValue(color)
            glowColorCapsule.background = capsuleDrawable(color)
        }
        lateinit var rebuildGlowSwatches: () -> Unit
        lateinit var commitGlowColor: (Int) -> Unit

        val glowAlphaValue = textView {
            textSize = 13.5f
            setTextColor(summaryTextColor)
        }
        glowAlphaValue.text = "${currentGlowAlphaPercent()}%"

        val glowAlphaBar = SignSeekBar(requireContext())
        glowAlphaBar.getConfigBuilder()
            .min(0f).max(100f).progress(currentGlowAlphaPercent().toFloat())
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
            .bottomSidesLabels(arrayOf("0", "25", "50", "75", "100"))
            .touchToSeek()
            .build()
        // 不吸分区，0~100 任意值都能拖到（比如 80%）
        glowAlphaBar.setOnProgressChangedListener(object : SignSeekBar.OnProgressChangedListener {
            override fun onProgressChanged(signSeekBar: SignSeekBar?, progress: Int, progressFloat: Float, fromUser: Boolean) {
                if (!fromUser) return
                glowAlphaValue.text = "$progress%"
                writeGlowColor((progress * 255 / 100 shl 24) or (glowColorCenterPref.getValue() and 0x00FFFFFF))
            }
            override fun getProgressOnFinally(signSeekBar: SignSeekBar?, progress: Int, progressFloat: Float, fromUser: Boolean) {}
            override fun getProgressOnActionUp(signSeekBar: SignSeekBar?, progress: Int, progressFloat: Float) {
                glowAlphaValue.text = "$progress%"
                writeGlowColor((progress * 255 / 100 shl 24) or (glowColorCenterPref.getValue() and 0x00FFFFFF))
                rebuildGlowSwatches()
            }
        })

        rebuildGlowSwatches = {
            glowSwatchHost.removeAllViews()
            val current = glowColorCenterPref.getValue()
            val currentRgb = current and 0x00FFFFFF
            val isCustom = glowPresetColors.none { (it and 0x00FFFFFF) == currentRgb }
            val cells = ArrayList<View>(glowPresetColors.size + 1)

            // 第一位：加号胶囊，手输色值
            cells.add(FrameLayout(requireContext()).apply {
                background = if (isCustom) {
                    glowSwatchBackground(currentRgb or 0xFF000000.toInt(), false)
                } else {
                    GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(13).toFloat()
                        setColor(Color.parseColor("#E6F7F0"))
                        setStroke(dp(1), Color.parseColor("#10B981"))
                    }
                }
                addView(textView {
                    text = "+"
                    textSize = 15f
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setTextColor(if (isCustom) Color.WHITE else Color.parseColor("#047857"))
                }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                setOnClickListener {
                    val current = glowColorCenterPref.getValue()
                    showGlowHexColorDialog(currentRgb) { rgb, alphaFromInput ->
                        // 8 位输入自带透明度就用它；只给了颜色则沿用当前滑杆透明度
                        val alpha = alphaFromInput ?: ((current ushr 24) and 0xFF)
                        commitGlowColor((alpha shl 24) or (rgb and 0x00FFFFFF))
                    }
                }
            })

            glowPresetColors.forEach { color ->
                cells.add(View(requireContext()).apply {
                    background = glowSwatchBackground(color, selected = ((color and 0x00FFFFFF) == currentRgb))
                    setOnClickListener {
                        val alpha = (glowColorCenterPref.getValue() ushr 24) and 0xFF
                        commitGlowColor((alpha shl 24) or (color and 0x00FFFFFF))
                    }
                })
            }

            cells.chunked(6).forEach { rowCells ->
                glowSwatchHost.add(horizontalLayout {
                    rowCells.forEachIndexed { i, cell ->
                        add(
                            cell,
                            LinearLayout.LayoutParams(0, dp(26), 1f).apply {
                                if (i < rowCells.lastIndex) marginEnd = dp(6)
                            }
                        )
                    }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                })
            }
        }

        commitGlowColor = { color ->
            writeGlowColor(color)
            val percent = ((color ushr 24) and 0xFF) * 100 / 255
            glowAlphaValue.text = "$percent%"
            glowAlphaBar.progress = percent
            rebuildGlowSwatches()
        }

        val glowColorPanel = verticalLayout {
            visibility = View.GONE
            setPadding(0, dp(8), 0, dp(4))
            add(horizontalLayout {
                gravity = gravityVerticalCenter
                add(textView {
                    text = "透明度"
                    textSize = 15f
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                    setTextColor(titleTextColor)
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                add(glowAlphaValue, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            add(glowAlphaBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            add(glowSwatchHost, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }

        val glowColorRow = horizontalLayout {
            isClickable = true
            setPadding(0, dp(10), 0, dp(10))
            gravity = gravityVerticalCenter
            add(textView {
                text = "光斑颜色"
                textSize = 15f
                setTextColor(titleTextColor)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            add(glowColorCapsule, LinearLayout.LayoutParams(dp(44), dp(22)))
            setOnClickListener {
                val expand = glowColorPanel.visibility != View.VISIBLE
                glowColorPanel.visibility = if (expand) View.VISIBLE else View.GONE
            }
        }

        rebuildGlowSwatches()

        val glowContent = verticalLayout {
            setPadding(dp(16), dp(4), dp(16), dp(12))
            add(switchRow("启用触摸特效", "按下按键时，光效只从键缝里透出来", glowSwitch), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            add(sliderBlock("扩散范围", glowSpreadBar), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            add(sliderBlock("持续时间", glowDurationBar), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            add(glowColorRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            add(glowColorPanel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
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
                add(vibrationCategoryTitle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                add(vibrationCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                add(soundVolumeCategoryTitle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                add(soundVolumeCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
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

    /**
     * 光斑颜色：手输十六进制色值（点预选色第一位的加号胶囊触发）。
     * 支持 6 位 RRGGBB 与 8 位 AARRGGBB；只输 6 位时 alpha 由滑杆决定（回调 alpha 传 null）。
     */
    private fun showGlowHexColorDialog(currentRgb: Int, onColorEntered: (rgb: Int, alpha: Int?) -> Unit) {
        val ctx = requireContext()
        val isDark = DialogStyleUtils.isDarkUiMode(ctx)
        val textColor = if (isDark) Color.WHITE else Color.parseColor("#18181B")
        val inputBgColor = if (isDark) Color.parseColor("#2D2D32") else Color.parseColor("#F3F4F6")
        val hintColor = if (isDark) Color.parseColor("#A1A1AA") else Color.parseColor("#71717A")

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ctx.dp(20), ctx.dp(16), ctx.dp(20), ctx.dp(8))
        }

        val inputRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val preview = View(ctx).apply {
            val size = ctx.dp(36)
            layoutParams = LinearLayout.LayoutParams(size, size).apply { marginEnd = ctx.dp(12) }
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = ctx.dp(13).toFloat()
                setColor(currentRgb or 0xFF000000.toInt())
            }
        }

        val input = EditText(ctx).apply {
            val hex = String.format("%06X", currentRgb and 0xFFFFFF)
            setText(hex)
            setSelection(0, hex.length)
            filters = arrayOf(android.text.InputFilter.LengthFilter(8))
            setOnFocusChangeListener { _, has -> if (has) setSelection(0, text.length) }
            textSize = 16f
            // 走 visible-password 变体：输入法会自动切到英文键盘，方便直接敲十六进制
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            setTextColor(textColor)
            typeface = android.graphics.Typeface.MONOSPACE
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = ctx.dp(8).toFloat()
                setColor(inputBgColor)
            }
            setPadding(ctx.dp(12), ctx.dp(8), ctx.dp(12), ctx.dp(8))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: android.text.Editable?) {
                    parseHexColor(s?.toString().orEmpty())?.let { (rgb, alpha) ->
                        preview.background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = ctx.dp(13).toFloat()
                            setColor(((alpha ?: 0xFF) shl 24) or (rgb and 0x00FFFFFF))
                        }
                    }
                }
            })
        }

        inputRow.addView(preview)
        inputRow.addView(input)
        root.addView(inputRow)

        root.addView(TextView(ctx).apply {
            text = "可输入 6 位 RRGGBB 或 8 位 AARRGGBB，如 66D9FF、8066D9FF；只输 6 位时沿用上面拖动条的透明度"
            textSize = 12.5f
            setTextColor(hintColor)
            setPadding(0, ctx.dp(10), 0, 0)
        })

        val dialog = AlertDialog.Builder(ctx)
            .setTitle("自定义光斑颜色")
            .setView(root)
            .setPositiveButton("确定") { _, _ ->
                val parsed = parseHexColor(input.text.toString())
                if (parsed == null) {
                    Toast.makeText(ctx, "请输入 6 位或 8 位十六进制色值", Toast.LENGTH_SHORT).show()
                } else {
                    onColorEntered(parsed.first, parsed.second)
                }
            }
            .create()

        DialogStyleUtils.styleDialog(dialog, ctx)
        // 打开即全选现有色值，直接敲新的就会整体替换，不用先手动删
        dialog.setOnShowListener {
            input.requestFocus()
            input.setSelection(0, input.text.length)
        }
        dialog.show()
    }

    /**
     * 宽松解析十六进制色值：允许带 #、允许 6 位 RRGGBB 与 8 位 AARRGGBB、不足 6 位前面补 0。
     * 返回 (RGB, alpha?)；alpha 为 null 表示用户只给了颜色，透明度沿用当前设置。
     */
    private fun parseHexColor(text: String): Pair<Int, Int?>? {
        val digits = text.trim().removePrefix("#").filter { it.isDigit() || it.lowercaseChar() in 'a'..'f' }
        if (digits.isEmpty()) return null
        return if (digits.length >= 8) {
            val argb = runCatching { Color.parseColor("#" + digits.takeLast(8)) }.getOrNull()
                ?: return null
            Pair(argb and 0x00FFFFFF, (argb ushr 24) and 0xFF)
        } else {
            val rgb = if (digits.length >= 6) digits.takeLast(6) else digits.padStart(6, '0')
            val color = runCatching { Color.parseColor("#$rgb") }.getOrNull() ?: return null
            Pair(color and 0x00FFFFFF, null)
        }
    }

}
