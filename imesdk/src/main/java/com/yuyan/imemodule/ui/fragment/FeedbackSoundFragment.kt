package com.yuyan.imemodule.ui.fragment

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.yuyan.imemodule.R
import com.yuyan.imemodule.prefs.AppPrefs
import com.yuyan.imemodule.prefs.InputFeedbacks
import com.yuyan.imemodule.prefs.SoundQuietHours
import com.yuyan.imemodule.utils.DevicesUtils
import com.yuyan.imemodule.utils.applySettingsSwitch
import com.yuyan.imemodule.view.widget.seekbar.SignSeekBar
import splitties.dimensions.dp
import splitties.views.dsl.appcompat.switch
import splitties.views.dsl.core.add
import splitties.views.dsl.core.horizontalLayout
import splitties.views.dsl.core.textView
import splitties.views.dsl.core.verticalLayout
import splitties.views.gravityCenter
import splitties.views.gravityVerticalCenter

/**
 * 「按键效果」设置页 —— 声音与震动分栏：按键振动、按键音与静音时段、按键音效。
 */
class FeedbackSoundFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = with(requireContext()) {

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

        val soundEffectsCategoryTitle = textView {
            setText(R.string.sound_effect_category)
            textSize = 13.5f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(accentColor)
            setPadding(dp(22), dp(18), dp(22), dp(8))
        }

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

        ScrollView(requireContext()).apply {
            setBackgroundColor(pageBgColor)
            addView(verticalLayout {
                setPadding(dp(16), dp(12), dp(16), dp(24))
                add(vibrationCategoryTitle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                add(vibrationCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                add(soundVolumeCategoryTitle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                add(soundVolumeCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                add(soundEffectsCategoryTitle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                add(optionsCardContainer, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
    }
}
