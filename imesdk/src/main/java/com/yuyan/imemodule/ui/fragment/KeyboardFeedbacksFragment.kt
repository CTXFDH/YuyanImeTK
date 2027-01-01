package com.yuyan.imemodule.ui.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import splitties.dimensions.dp
import splitties.views.dsl.constraintlayout.below
import splitties.views.dsl.constraintlayout.bottomOfParent
import splitties.views.dsl.constraintlayout.centerHorizontally
import splitties.views.dsl.constraintlayout.constraintLayout
import splitties.views.dsl.constraintlayout.endOfParent
import splitties.views.dsl.constraintlayout.lParams
import splitties.views.dsl.constraintlayout.startOfParent
import splitties.views.dsl.constraintlayout.topOfParent
import splitties.views.dsl.core.add
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.wrapContent

/**
 * 「按键效果」顶层分栏：声音与震动 / 特效（键缝光斑、后续猫特效）。
 * 分栏样式对齐「用户词库」页：TabLayout + ViewPager2。
 */
class KeyboardFeedbacksFragment : Fragment() {

    private lateinit var tabLayout: TabLayout
    private lateinit var viewPager: ViewPager2

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = with(requireContext()) {

        viewPager = ViewPager2(this).apply {
            adapter = object : FragmentStateAdapter(this@KeyboardFeedbacksFragment) {
                override fun getItemCount() = 2
                override fun createFragment(position: Int): Fragment = when (position) {
                    0 -> FeedbackSoundFragment()
                    else -> FeedbackEffectFragment()
                }
            }
        }

        tabLayout = TabLayout(this)
        TabLayoutMediator(tabLayout, viewPager) { tab, position ->
            tab.text = when (position) {
                0 -> "声音与震动"
                else -> "特效"
            }
        }.attach()

        val tabWrapper = constraintLayout {
            add(tabLayout, lParams(matchParent, wrapContent) {
                centerHorizontally()
                bottomOfParent()
            })
            elevation = dp(4f)
        }

        val content = constraintLayout {
            add(tabWrapper, lParams(matchParent, wrapContent) {
                topOfParent()
                startOfParent()
                endOfParent()
            })
            add(viewPager, lParams(matchParent, 0) {
                below(tabWrapper)
                startOfParent()
                endOfParent()
                bottomOfParent()
            })
        }

        FrameLayout(this).apply {
            addView(content, FrameLayout.LayoutParams(matchParent, matchParent))
        }
    }
}
