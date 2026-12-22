package com.yuyan.imemodule.ui.fragment

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import com.yuyan.imemodule.R
import com.yuyan.imemodule.keyboard.KeyboardPreviewView
import splitties.dimensions.dp
import splitties.resources.styledColor
import splitties.views.backgroundColor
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

class SidebarSymbolFragment : Fragment(){

    companion object {
        /** 列表里增删/改顺序后，子页会发这个通知让顶部预览重画 */
        const val KEY_SYMBOLS_CHANGED = "sidebar_symbols_changed"
    }

    private lateinit var tabLayout: TabLayout

    private lateinit var viewPager: ViewPager2

    private lateinit var previewUi: com.yuyan.imemodule.keyboard.KeyboardPreviewView

    /** 拼音侧边栏的预览用「当前输入模式」：英文布局就画英文键盘，其余画中文键盘（乱序17、9键、26键都跟着走） */
    private fun chinesePreviewMode(): com.yuyan.imemodule.keyboard.KeyboardPreviewView.PreviewMode {
        val layout = com.yuyan.imemodule.manager.InputModeSwitcher.skbLayout
        return if (layout == com.yuyan.imemodule.manager.InputModeSwitcher.MASK_SKB_LAYOUT_QWERTY_ABC) {
            com.yuyan.imemodule.keyboard.KeyboardPreviewView.PreviewMode.MAIN_EN
        } else {
            com.yuyan.imemodule.keyboard.KeyboardPreviewView.PreviewMode.MAIN_ZH
        }
    }

    /**
     * 刷新顶部预览。拼音侧边栏显示「当前实际在用的键盘」：
     * 现在切到乱序17 就画乱序17，切到9键就画9键，切到26键就画26键，
     * 而不是永远画「默认布局」。
     */
    private fun refreshPreview(tabPosition: Int) {        if (!::previewUi.isInitialized) return
        if (tabPosition == 0) {
            val switcher = com.yuyan.imemodule.manager.InputModeSwitcher
            val layout = switcher.skbLayout and switcher.MASK_SKB_LAYOUT
            if (layout > 0) previewUi.setSkbLayout(layout)
            previewUi.setPreviewState(chinesePreviewMode())
        } else {
            previewUi.setPreviewState(com.yuyan.imemodule.keyboard.KeyboardPreviewView.PreviewMode.NUMBER)
        }
    }

    override fun onResume() {
        super.onResume()
        (activity as AppCompatActivity).supportActionBar?.setTitle(R.string.setting_ime_prefixs)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View = with(requireContext()) {

        // 真实键盘预览：直接用键盘自己的绘制组件（当前输入模式是什么就画什么，
        // 乱序17 / 9键 / 26键都跟着走），不再用两张手绘的假缩略图
        val extraBottom = dp(12)
        // 预览固定按竖屏几何：横屏下也不变形
        val portraitMetrics = com.yuyan.imemodule.utils.PortraitMetrics.of(this)
        val origWidth = portraitMetrics[0]
        val origHeight = portraitMetrics[1] + portraitMetrics[2] + extraBottom
        val scaleRatio = 0.62f
        val scaledWidth = (origWidth * scaleRatio).toInt()
        val scaledHeight = (origHeight * scaleRatio).toInt()
        val leftOffset = ((origWidth - scaledWidth) / 2)

        previewUi = KeyboardPreviewView(this).apply {
            pivotX = origWidth * 0.5f
            pivotY = 0f
            scaleX = scaleRatio
            scaleY = scaleRatio
            isInteractiveMode = false
            elevation = 0f
            applyWindowTopCornerRadius()
        }

        val previewScaleContainer = android.widget.FrameLayout(this).apply {
            clipChildren = false
            val lp = android.widget.FrameLayout.LayoutParams(origWidth, origHeight).apply {
                leftMargin = -leftOffset
            }
            addView(previewUi, lp)
            // 铺一层透明遮罩：预览只是拿来看的，点按不要选中按键区域
            addView(View(context).apply { isClickable = true }, android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            ))
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(previewScaleContainer,
                LinearLayout.LayoutParams(scaledWidth, scaledHeight))
            setPadding(0, dp(10), 0, dp(6))
        }

        tabLayout = TabLayout(this)

        viewPager = ViewPager2(this).apply {
            adapter = object : FragmentStateAdapter(this@SidebarSymbolFragment) {
                override fun getItemCount() = 2
                override fun createFragment(position: Int): Fragment = when (position) {
                    0 -> PrefixSettingsFragment("pinyin")
                    else -> PrefixSettingsFragment("number")
                }
            }
        }

        TabLayoutMediator(tabLayout, viewPager) { tab, position ->
            tab.text = getString(
                when (position) {
                    0 -> R.string.sidebar_symbol_pinyin
                    else -> R.string.sidebar_symbol_number
                }
            )
        }.attach()

        tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                refreshPreview(tab.position)
            }

            override fun onTabUnselected(tab: TabLayout.Tab) {}

            override fun onTabReselected(tab: TabLayout.Tab) {}
        })
        refreshPreview(0)

        // 下面两个列表里改了顺序 / 增删符号，顶部预览要立刻跟着变
        childFragmentManager.setFragmentResultListener(
            KEY_SYMBOLS_CHANGED, viewLifecycleOwner
        ) { _, _ ->
            if (::viewPager.isInitialized) refreshPreview(viewPager.currentItem)
        }

        val previewWrapper = constraintLayout {
            add(header, lParams(matchParent, wrapContent) {
                startOfParent()
                endOfParent()
            })
            add(tabLayout, lParams(matchParent, wrapContent) {
                below(header)
                centerHorizontally()
                bottomOfParent()
            })
            backgroundColor = styledColor(android.R.attr.colorPrimary)
            elevation = dp(1f)
        }
        constraintLayout {
            add(previewWrapper, lParams(height = wrapContent) {
                topOfParent()
                startOfParent()
                endOfParent()
            })
            add(viewPager, lParams {
                below(previewWrapper)
                startOfParent()
                endOfParent()
                bottomOfParent()
            })
        }
    }
}
