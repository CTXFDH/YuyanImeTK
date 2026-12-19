package com.yuyan.imemodule.view.preference

import android.content.Context
import android.content.Intent
import android.app.Dialog
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.Window
import android.widget.BaseAdapter
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.yuyan.imemodule.R
import com.yuyan.imemodule.data.theme.Theme
import com.yuyan.imemodule.data.theme.ThemeManager
import com.yuyan.imemodule.data.theme.displayName
import com.yuyan.imemodule.manager.AppThemeModeManager
import com.yuyan.imemodule.ui.fragment.theme.ResponsiveThemeListView
import com.yuyan.imemodule.ui.fragment.theme.SimpleThemeListAdapter
import com.yuyan.imemodule.utils.CardPreferenceStyler
import com.yuyan.imemodule.utils.DialogStyleUtils
import com.yuyan.imemodule.utils.ICardPreferenceItem
import splitties.dimensions.dp

class TwinThemeSelectPreference @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : Preference(context, attrs, defStyleAttr), ICardPreferenceItem {

    override var isFirstInGroup: Boolean = false
    override var isLastInGroup: Boolean = false

    var lightTitle: String = "亮色模式主题"
    var darkTitle: String = "暗色模式主题"

    companion object {
        private const val APP_LIGHT_TITLE = "亮色主题应用"
        private const val APP_DARK_TITLE = "暗色主题应用"
        /** 弹窗标题 + 说明 + 分割线大约占用的高度 */
        private const val CARD_HEADER_DP = 80
        /** 应用列表行高，用于把弹窗高度取整到整行 */
        private const val ROW_HEIGHT_DP = 54

        /** 应用选择弹窗的列表缓存：第二次打开直接出内容，后台再刷新 */
        @Volatile
        private var cachedAppEntries: List<AppEntry>? = null

        /** 每个卡片弹窗标题区的实测高度，内容变化时用它重算窗口高度 */
        private val dialogHeaderPx = java.util.WeakHashMap<Dialog, Int>()
    }

    var lightPref: ManagedPreference<Theme>? = null
    var darkPref: ManagedPreference<Theme>? = null

    private val lightChangeListener = ManagedPreference.OnChangeListener<Theme> { _, _ ->
        notifyChanged()
    }

    private val darkChangeListener = ManagedPreference.OnChangeListener<Theme> { _, _ ->
        notifyChanged()
    }

    override fun onAttached() {
        super.onAttached()
        lightPref?.registerOnChangeListener(lightChangeListener)
        darkPref?.registerOnChangeListener(darkChangeListener)
    }

    override fun onDetached() {
        super.onDetached()
        lightPref?.unregisterOnChangeListener(lightChangeListener)
        darkPref?.unregisterOnChangeListener(darkChangeListener)
    }

    init {
        layoutResource = R.layout.sdk_item_preference_card_single
        isIconSpaceReserved = false
        isSingleLineTitle = false
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        bindCardViewHolder(holder, this)

        val cardContent = holder.findViewById(R.id.card_item_content) as? LinearLayout ?: return
        val iconBox = holder.findViewById(R.id.icon_box)
        val titleTv = holder.findViewById(android.R.id.title)
        val summaryTv = holder.findViewById(android.R.id.summary)
        val widgetFrame = holder.findViewById(android.R.id.widget_frame)
        val arrowRight = holder.findViewById(R.id.arrow_right)

        // 隐藏单列默认控件
        iconBox?.visibility = View.GONE
        titleTv?.visibility = View.GONE
        summaryTv?.visibility = View.GONE
        widgetFrame?.visibility = View.GONE
        arrowRight?.visibility = View.GONE

        // 移除已被添加的复用 View
        cardContent.findViewWithTag<View>("twin_theme_root")?.let {
            cardContent.removeView(it)
        }

        val primaryColor = ContextCompat.getColor(context, R.color.settings_title_text)
        val summaryColor = ContextCompat.getColor(context, R.color.settings_summary_text)
        val dividerColor = ContextCompat.getColor(context, R.color.settings_divider)

        val lightTheme = lightPref?.getValue() ?: ThemeManager.DefaultTheme
        val darkTheme = darkPref?.getValue() ?: ThemeManager.DefaultTheme
        // 关掉「跟随系统夜间模式」后，亮暗两套主题和按 App 指定都不起作用，四格统一置灰且不可点
        val uiEnabled = isEnabled

        val twinRoot = LinearLayout(context).apply {
            tag = "twin_theme_root"
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL

            // 左列：亮色模式主题
            val leftCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                val typedVal = TypedValue()
                if (context.theme.resolveAttribute(android.R.attr.selectableItemBackground, typedVal, true) && typedVal.resourceId != 0) {
                    background = ContextCompat.getDrawable(context, typedVal.resourceId)
                }
                setPadding(dp(4), dp(4), dp(4), dp(4))

                addView(TextView(context).apply {
                    text = lightTitle
                    textSize = 15f
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                    setTextColor(primaryColor)
                })
                addView(TextView(context).apply {
                    text = lightTheme.displayName
                    textSize = 12.5f
                    setTextColor(summaryColor)
                    setPadding(0, dp(2), 0, 0)
                })

                setOnClickListener {
                    if (uiEnabled) showThemePickerDialog(lightTitle, lightPref)
                }
            }

            // 中间分隔线
            val divider = View(context).apply {
                setBackgroundColor(dividerColor)
            }

            // 右列：暗色模式主题
            val rightCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                val typedVal = TypedValue()
                if (context.theme.resolveAttribute(android.R.attr.selectableItemBackground, typedVal, true) && typedVal.resourceId != 0) {
                    background = ContextCompat.getDrawable(context, typedVal.resourceId)
                }
                setPadding(dp(16), dp(4), dp(4), dp(4))

                addView(TextView(context).apply {
                    text = darkTitle
                    textSize = 15f
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                    setTextColor(primaryColor)
                })
                addView(TextView(context).apply {
                    text = darkTheme.displayName
                    textSize = 12.5f
                    setTextColor(summaryColor)
                    setPadding(0, dp(2), 0, 0)
                })

                setOnClickListener {
                    if (uiEnabled) showThemePickerDialog(darkTitle, darkPref)
                }
            }

            addView(leftCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(divider, LinearLayout.LayoutParams(dp(1), dp(32)))
            addView(rightCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }

        cardContent.addView(twinRoot)

        // 第二行：按 App 单独指定用亮色还是暗色主题（微信这类第三方 App 可以各走一套）。
        // card_item_content 是横向的，塞进去会跑到卡片右边外面，所以挂到卡片根布局（竖向）上
        val cardRoot = cardContent.parent as? LinearLayout
        cardRoot?.findViewWithTag<View>("app_theme_root")?.let {
            cardRoot.removeView(it)
        }
        val lightApps = AppThemeModeManager.lightApps(context)
        val darkApps = AppThemeModeManager.darkApps(context)
        val appRow = LinearLayout(context).apply {
            tag = "app_theme_root"
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, dp(16), dp(12))
            // 与上面两格同步：关掉跟随系统时一起变灰
            alpha = if (uiEnabled) 1.0f else 0.38f

            addView(makeAppCell(APP_LIGHT_TITLE, lightApps, false, uiEnabled), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(View(context).apply { setBackgroundColor(dividerColor) }, LinearLayout.LayoutParams(dp(1), dp(34)))
            addView(makeAppCell(APP_DARK_TITLE, darkApps, true, uiEnabled), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }

        cardRoot?.addView(appRow)
    }

    /** 「亮色主题应用 / 暗色主题应用」的一格：标题 + 已选数量 */
    private fun makeAppCell(title: String, assigned: Set<String>, isDark: Boolean, uiEnabled: Boolean): LinearLayout {
        val primaryColor = ContextCompat.getColor(context, R.color.settings_title_text)
        val summaryColor = ContextCompat.getColor(context, R.color.settings_summary_text)
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            val typedVal = TypedValue()
            if (context.theme.resolveAttribute(android.R.attr.selectableItemBackground, typedVal, true) && typedVal.resourceId != 0) {
                background = ContextCompat.getDrawable(context, typedVal.resourceId)
            }
            setPadding(if (isDark) dp(16) else dp(4), dp(4), dp(4), dp(6))

            addView(TextView(context).apply {
                text = title
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(primaryColor)
            })
            addView(TextView(context).apply {
                text = describeAssignedApps(assigned)
                textSize = 12.5f
                setTextColor(summaryColor)
                setPadding(0, dp(2), 0, 0)
            })

            setOnClickListener { if (uiEnabled) showAppPickerDialog(title, isDark) }
        }
    }

    private fun describeAssignedApps(assigned: Set<String>): String {
        if (assigned.isEmpty()) return "未指定（跟随系统）"
        val names = assigned.take(2).map { appLabelOf(it) }
        val suffix = if (assigned.size > 2) " 等" else ""
        return "${assigned.size} 个应用：${names.joinToString("、")}$suffix"
    }

    private fun appLabelOf(packageName: String): String = try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    } catch (_: Throwable) {
        packageName
    }

    /** 列出手机上可启动的应用，供用户勾选归到亮色或暗色 */
    private fun showAppPickerDialog(titleStr: String, isDark: Boolean) {
        val ctx = context
        val assigned = if (isDark) AppThemeModeManager.darkApps(ctx) else AppThemeModeManager.lightApps(ctx)
        val checkedPkgs: MutableSet<String> = HashSet(assigned)

        // 先用上次读到的列表把弹窗弹出来，列表在后台刷新后替换，点一下就有反应
        val entries = ArrayList<AppEntry>(cachedAppEntries.orEmpty())
        val adapter = AppPickerAdapter(entries, checkedPkgs)

        fun listHeightDp(size: Int): Int {
            val maxRows = dialogContentMaxDp(ctx) / ROW_HEIGHT_DP
            return minOf(maxOf(size, 1), maxRows) * ROW_HEIGHT_DP
        }

        val listView = ListView(ctx).apply {
            this.adapter = adapter
            dividerHeight = 0
            isVerticalScrollBarEnabled = false
        }
        val loadingView = TextView(ctx).apply {
            text = "正在读取应用列表…"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(ContextCompat.getColor(ctx, R.color.settings_summary_text))
            visibility = if (entries.isEmpty()) View.VISIBLE else View.GONE
        }
        val body = FrameLayout(ctx).apply {
            addView(listView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            addView(loadingView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }

        listView.setOnItemClickListener { _, _, position, _ ->
            if (position !in entries.indices) return@setOnItemClickListener
            val entry = entries[position]
            val newChecked = !checkedPkgs.contains(entry.pkg)
            if (newChecked) checkedPkgs.add(entry.pkg) else checkedPkgs.remove(entry.pkg)
            // 勾上就归到这一类，取消勾选就回到跟随系统；同一 App 不会同时出现在两边
            AppThemeModeManager.setAppMode(ctx, entry.pkg, if (newChecked) isDark else null)
            // 勾选时列表不重排，避免条目在手指底下跳动；重新打开弹窗时才把已选置顶
            adapter.notifyDataSetChanged()
            notifyChanged()
        }

        // 不再放底部按钮：勾选即时生效，返回键或点击弹窗外即可关闭
        val dialog = buildCardDialog(
            title = titleStr,
            caption = if (isDark) "勾选的应用使用暗色键盘主题" else "勾选的应用使用亮色键盘主题",
            contentView = body,
            contentHeightDp = listHeightDp(maxOf(entries.size, 8)),
            topActionText = "全部清除",
            onTopAction = {
                AppThemeModeManager.clearAll(ctx)
                checkedPkgs.clear()
                // 同样不重排，勾选状态就地清空
                adapter.notifyDataSetChanged()
                notifyChanged()
            }
        )
        dialog.show()

        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        Thread {
            val loaded = loadLaunchableApps(ctx)
            handler.post {
                if (loaded.isEmpty()) {
                    if (entries.isEmpty()) loadingView.text = "没读到可选的应用程序"
                    return@post
                }
                cachedAppEntries = loaded
                val collator = java.text.Collator.getInstance(java.util.Locale.CHINA)
                // 已勾选的排在最上面，同一类里按拼音排序
                val sorted = loaded.sortedWith(
                    compareByDescending<AppEntry> { checkedPkgs.contains(it.pkg) }
                        .thenComparator { a, b -> collator.compare(a.label, b.label) }
                )
                entries.clear()
                entries.addAll(sorted)
                adapter.notifyDataSetChanged()
                loadingView.visibility = View.GONE
                // 列表条数变了就把卡片高度收到整行，避免底部留一大块空白
                resizeCardDialog(dialog, listHeightDp(sorted.size))
            }
        }.start()
    }

    /**
     * 读取可启动的应用。queryIntentActivities 已按优先级排序，
     * 同一个包直接取第一个入口，不再逐个 getLaunchIntentForPackage（那是成百上千次跨进程查询，
     * 正是弹窗卡顿的主因）；图标也不在这里加载，留给列表可见行按需取。
     */
    private fun loadLaunchableApps(ctx: Context): List<AppEntry> {
        val result = ArrayList<AppEntry>()
        try {
            val pm = ctx.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val seen = HashSet<String>()
            pm.queryIntentActivities(intent, 0).forEach { resolved ->
                val appInfo = resolved.activityInfo?.applicationInfo ?: return@forEach
                val pkg = appInfo.packageName ?: return@forEach
                if (pkg == ctx.packageName || !seen.add(pkg)) return@forEach
                val label = runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(pkg)
                result.add(AppEntry(pkg, label))
            }
        } catch (_: Throwable) {
            // 拿不到应用列表就交给调用方提示，不要把设置页拖崩
        }
        return result
    }

    private data class AppEntry(val pkg: String, val label: String)

    /** 弹窗整体可占用的最大高度：屏幕高度的 88%，留出状态栏与边距 */
    private fun dialogMaxTotalDp(ctx: Context): Int {
        val metrics = ctx.resources.displayMetrics
        return (metrics.heightPixels / metrics.density * 0.88f).toInt()
    }

    /** 内容区可用的最大高度：整体上限扣掉标题、说明与分割线 */
    private fun dialogContentMaxDp(ctx: Context): Int = dialogMaxTotalDp(ctx) - CARD_HEADER_DP

    /**
     * 设置页同款卡片弹窗：卡片底色 + 20dp 圆角 + 粗体标题 + 可选右上角文字动作 + 内容区。
     * 高度由调用方按内容估算并受屏幕比例限制，卡片铺满弹窗、内容区自己滚动；
     * 不提供底部按钮，靠返回键或点击弹窗外关闭。
     */
    private fun buildCardDialog(
        title: String,
        caption: String?,
        contentView: View,
        contentHeightDp: Int,
        topActionText: String? = null,
        onTopAction: (() -> Unit)? = null
    ): Dialog {
        val ctx = context
        val titleColor = ContextCompat.getColor(ctx, R.color.settings_title_text)
        val summaryColor = ContextCompat.getColor(ctx, R.color.settings_summary_text)
        val accentColor = ContextCompat.getColor(ctx, R.color.settings_icon_tint)
        val cardColor = ContextCompat.getColor(ctx, R.color.settings_card_bg)
        val lineColor = if (DialogStyleUtils.isDarkUiMode(ctx)) 0x1FFFFFFF else 0x14000000
        val rippleRes = TypedValue().also {
            ctx.theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true)
        }.resourceId

        val titleRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ctx.dp(20), ctx.dp(18), ctx.dp(14), 0)
            addView(TextView(ctx).apply {
                text = title
                textSize = 17f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(titleColor)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            if (!topActionText.isNullOrEmpty() && onTopAction != null) {
                addView(TextView(ctx).apply {
                    text = topActionText
                    textSize = 13f
                    setTextColor(accentColor)
                    gravity = Gravity.CENTER
                    setPadding(ctx.dp(10), ctx.dp(6), ctx.dp(10), ctx.dp(6))
                    setBackgroundResource(rippleRes)
                    isClickable = true
                    setOnClickListener { onTopAction.invoke() }
                })
            }
        }

        val captionView = if (!caption.isNullOrEmpty()) TextView(ctx).apply {
            text = caption
            textSize = 12f
            setTextColor(summaryColor)
            setPadding(ctx.dp(20), ctx.dp(4), ctx.dp(20), ctx.dp(10))
        } else null
        val divider = View(ctx).apply { setBackgroundColor(lineColor) }

        val cardView = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = ctx.dp(20).toFloat()
                setColor(cardColor)
            }
            outlineProvider = ViewOutlineProvider.BACKGROUND
            clipToOutline = true
            addView(titleRow)
            captionView?.let { addView(it) }
            addView(divider, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ctx.dp(1)))
            // 内容区吃掉剩余高度，列表超出时内部滚动
            addView(
                contentView,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            )
        }

        // 标题 + 说明 + 分割线的真实高度要量出来，不能估算：差几 dp 就会让内容区多露半行
        val windowWidthPx = (ctx.resources.displayMetrics.widthPixels * 0.88f).toInt()
        val exactSpec = View.MeasureSpec.makeMeasureSpec(windowWidthPx, View.MeasureSpec.EXACTLY)
        val freeSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        titleRow.measure(exactSpec, freeSpec)
        var headerPx = titleRow.measuredHeight + ctx.dp(1)
        captionView?.let {
            it.measure(exactSpec, freeSpec)
            headerPx += it.measuredHeight
        }

        val dialog = Dialog(ctx)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(
            cardView,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        // 尺寸和位置必须在 show() 之前就落到 window 上。
        // 以前放在 setOnShowListener 里改，而 onShow 是 show() 之后异步派发的：
        // 第一帧先按主题默认的宽高和位置画出来，等回调到了才挪到屏幕中央并收成卡片大小，
        // 肉眼看到的就是「先在右下角顿一下，再跳回正常位置」。
        dialog.window?.let { win ->
            win.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
            // 只保留纯透明度淡入，避免主题自带的位移/缩放窗口动画造成同样的错位感
            win.setWindowAnimations(android.R.style.Animation_Dialog)
            val metrics = ctx.resources.displayMetrics
            val lp = win.attributes
            lp.width = (metrics.widthPixels * 0.88f).toInt()
            lp.height = minOf(
                headerPx + ctx.dp(contentHeightDp),
                ctx.dp(dialogMaxTotalDp(ctx))
            )
            lp.gravity = Gravity.CENTER
            lp.horizontalMargin = 0f
            lp.verticalMargin = 0f
            lp.dimAmount = 0.55f
            win.attributes = lp
        }
        dialogHeaderPx[dialog] = headerPx
        return dialog
    }

    /** 内容高度变化后同步窗口高度；差值太小时不动，避免每次刷新都让卡片抖一下 */
    private fun resizeCardDialog(dialog: Dialog, newContentHeightDp: Int) {
        val win = dialog.window ?: return
        val headerPx = dialogHeaderPx[dialog] ?: return
        val targetPx = minOf(
            headerPx + context.dp(newContentHeightDp),
            context.dp(dialogMaxTotalDp(context))
        )
        if (kotlin.math.abs(targetPx - win.attributes.height) < context.dp(40)) return
        val lp = win.attributes
        lp.height = targetPx
        win.attributes = lp
    }

    private inner class AppPickerAdapter(
        private val entries: MutableList<AppEntry>,
        private val checkedPkgs: Set<String>
    ) : BaseAdapter() {

        /** 图标按需加载并缓存：只为真正显示出来的行取图标 */
        private val iconCache = HashMap<String, Drawable?>()

        override fun getCount(): Int = entries.size

        override fun getItem(position: Int): Any = entries[position]

        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val row = (convertView as? CheckBox) ?: CheckBox(context).apply {
                layoutParams = android.widget.AbsListView.LayoutParams(
                    android.widget.AbsListView.LayoutParams.MATCH_PARENT, dp(54)
                )
                setPadding(dp(20), 0, dp(20), 0)
                textSize = 15f
                isClickable = false
                isFocusable = false
                compoundDrawablePadding = dp(12)
                setTextColor(ContextCompat.getColor(context, R.color.settings_title_text))
                buttonTintList = android.content.res.ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.settings_icon_tint)
                )
            }
            val entry = entries[position]
            row.text = entry.label
            row.isChecked = checkedPkgs.contains(entry.pkg)
            val icon = iconCache.getOrPut(entry.pkg) {
                runCatching { context.packageManager.getApplicationIcon(entry.pkg) }.getOrNull()
            }?.mutate()
            if (icon != null) {
                icon.setBounds(0, 0, context.dp(26), context.dp(26))
                row.setCompoundDrawables(icon, null, null, null)
            } else {
                row.setCompoundDrawables(null, null, null, null)
            }
            return row
        }
    }

    private fun showThemePickerDialog(titleStr: String, targetPref: ManagedPreference<Theme>?) {
        if (targetPref == null) return
        var dialog: Dialog? = null
        val currentTheme = targetPref.getValue()
        val wantDark = titleStr == darkTitle
        // 选亮色模式主题时亮色主题排前面，选暗色模式主题时暗色主题排前面；
        // 两组内部都保持主题页原本的顺序，弹窗不会因为排序把常用的挪得找不到
        val (preferredThemes, otherThemes) = ThemeManager.getAllThemes().partition { it.isDark == wantDark }
        val allThemes = preferredThemes + otherThemes
        val targetState = if (titleStr == lightTitle) com.yuyan.imemodule.ui.fragment.theme.ThemeThumbnailUi.State.LightMode else com.yuyan.imemodule.ui.fragment.theme.ThemeThumbnailUi.State.DarkMode
        val adapter = object : SimpleThemeListAdapter<Theme>(allThemes) {
            override fun onClick(theme: Theme) {
                targetPref.setValue(theme)
                notifyChanged()
                dialog?.dismiss()
            }
        }.apply {
            selected = allThemes.indexOfFirst { it.name == currentTheme.name }
            itemState = targetState
        }
        val view = ResponsiveThemeListView(context).apply {
            clipToPadding = false
            this.adapter = adapter
        }
        // 与主题页同一套列数和卡片尺寸（默认 3 列，窄屏等比收窄），
        // 行高按 卡片高 + 上下间距 估算，再按可用高度取整到整行，避免最后一行被卡片圆角切掉一半
        val span = ResponsiveThemeListView.TARGET_COLUMNS
        val totalRows = (allThemes.size + span - 1) / span
        val rowPitchDp = 92
        val fitRows = maxOf(1, (dialogContentMaxDp(context) - 32) / rowPitchDp)
        val gridHeight = minOf(totalRows, fitRows) * rowPitchDp + 32
        // 与「主题应用」选择框同一套卡片规范，选中即应用并关闭
        dialog = buildCardDialog(
            title = titleStr,
            caption = "当前：${currentTheme.displayName}",
            contentView = view,
            contentHeightDp = gridHeight
        )
        dialog.show()
    }
}
