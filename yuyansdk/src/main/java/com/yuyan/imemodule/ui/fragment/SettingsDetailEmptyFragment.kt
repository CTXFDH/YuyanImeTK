package com.yuyan.imemodule.ui.fragment

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.yuyan.imemodule.R
import splitties.dimensions.dp

/**
 * 横屏双栏时右栏的默认占位页：还没选设置项时显示一句提示。
 */
class SettingsDetailEmptyFragment : Fragment() {

    override fun onCreateView(
        inflater: android.view.LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val ctx = requireContext()
        val wrap = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(24))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        wrap.addView(TextView(ctx).apply {
            text = "从左侧选择一个设置项"
            setTextColor(requireContext().getColor(R.color.settings_summary_text))
            textSize = 15f
            gravity = Gravity.CENTER
        })
        return wrap
    }
}
