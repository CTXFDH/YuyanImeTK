package com.yuyan.imemodule.adapter

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.emoji2.widget.EmojiTextView
import androidx.recyclerview.widget.RecyclerView
import com.yuyan.imemodule.R
import com.yuyan.imemodule.application.Launcher
import com.yuyan.imemodule.callback.OnRecyclerItemClickListener
import com.yuyan.imemodule.data.theme.Theme
import com.yuyan.imemodule.data.theme.ThemeManager
import com.yuyan.imemodule.service.DictDecoder
import com.yuyan.imemodule.service.EnglishWordStore
import com.yuyan.imemodule.service.UserDictCandidateDeleter
import com.yuyan.imemodule.singleton.EnvironmentSingleton.Companion.instance
import com.yuyan.inputmethod.CustomEngine
import com.yuyan.inputmethod.RimeEngine
import splitties.dimensions.dp

/**
 * 候选词界面适配器
 */
class CandidatesBarAdapter(context: Context?) :
    RecyclerView.Adapter<CandidatesBarAdapter.SymbolHolder>() {
    private val inflater: LayoutInflater
    private val appContext: Context? = context
    private var mOnItemClickListener: OnRecyclerItemClickListener? = null
    private var mActiveCandNo:Int = 0
    private var overrideTheme: Theme? = null
    /** 样式版本：主题/字体变化时 +1，候选项只有版本变了才重新套样式 */
    private var styleVersion = 0
    private var typefaceVersion = -1
    private var cachedTypeface: android.graphics.Typeface? = null
    private var styleFontSize = -1f
    var activeTheme: Theme
        get() = overrideTheme ?: ThemeManager.activeTheme
        set(value) {
            overrideTheme = value
            styleVersion++
        }
    fun setOnItemClickLitener(mOnItemClickLitener: OnRecyclerItemClickListener?) {
        mOnItemClickListener = mOnItemClickLitener
    }

    init {
        mActiveCandNo = 0
        inflater = LayoutInflater.from(context)
    }

    companion object {
        private const val VIEW_TYPE_FIRST = 0
        private const val VIEW_TYPE_NORMAL = 1
    }

    override fun getItemViewType(position: Int): Int {
        return if (position == 0) VIEW_TYPE_FIRST else VIEW_TYPE_NORMAL
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SymbolHolder {
        val view = inflater.inflate(R.layout.sdk_item_recyclerview_candidates_bar, parent, false)
        return SymbolHolder(view)
    }

    private var activeBgDrawable: GradientDrawable? = null
    private var activeBgColor: Int = 0

    private fun getActiveBgDrawable(color: Int, radiusPx: Float): GradientDrawable {
        if (activeBgDrawable == null || activeBgColor != color) {
            activeBgColor = color
            activeBgDrawable = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(color)
            }
        }
        return activeBgDrawable!!
    }

    override fun onBindViewHolder(holder: SymbolHolder, position: Int) {
        if (DictDecoder.isCandidatesEmpty || (position !in DictDecoder.candidates.indices)) return
        val text = DictDecoder.candidates[position].text
        // setText 的文本没变就不要重设：TextView 一旦重设就会 invalidate，每键白画一遍
        if (holder.textView.text.toString() != text) holder.textView.text = text

        val view = holder.textView
        val activePosition = if (mActiveCandNo > 0) mActiveCandNo - 1 else 0
        val isActive = position == activePosition

        // 字号 / 字体 / 内边距 / 外边距这些"样式"以前每个按键、每个可见项都重设一遍，
        // 每设一次都会触发 requestLayout，于是每敲一下键整条候选栏都要重新测量布局，
        // 这正是一边打字一边掉帧的主因。样式只在变化时应用一次。
        if (holder.appliedStyleVersion != styleVersion || holder.appliedActive != isActive) {
            if (typefaceVersion != styleVersion) {
                typefaceVersion = styleVersion
                cachedTypeface = appContext?.let { com.yuyan.imemodule.data.theme.CustomFontManager.getTypeface(it) }
            }
            holder.appliedStyleVersion = styleVersion
            holder.appliedActive = isActive
            holder.textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, instance.candidateTextSize)
            holder.textView.typeface = cachedTypeface ?: android.graphics.Typeface.DEFAULT
            val lp = view.layoutParams as? ViewGroup.MarginLayoutParams
            if (isActive) {
                view.background = getActiveBgDrawable(activeTheme.candidateActiveBackgroundColor, view.dp(6f))
                view.setPadding(view.dp(12f).toInt(), 0, view.dp(12f).toInt(), 0)
                lp?.let {
                    val verticalMargin = view.dp(5f).toInt()
                    val sideMargin = view.dp(4f).toInt()
                    it.setMargins(sideMargin, verticalMargin, sideMargin, verticalMargin)
                    view.layoutParams = it
                }
            } else {
                view.background = null
                view.setPadding(view.dp(10f).toInt(), 0, view.dp(10f).toInt(), 0)
                lp?.let {
                    it.setMargins(0, 0, 0, 0)
                    view.layoutParams = it
                }
            }
            view.setTextColor(activeTheme.candidateTextColor)
        }
    }

    /** 可删除词的来源 */
    private enum class DeletableSource {
        /** Rime 用户词典里的词（自造词 / 自动学习词），走引擎精确删除 */
        RIME_USER_DICT,

        /** 英文自造词（英文键盘上打过的词，自动学进来的），删掉本地词表里那条 */
        ENGLISH_USER_DICT
    }

    /**
     * 判定这条候选能不能删。
     *
     * 与原版一致：只有引擎自己认定"来自用户词典"的候选才允许删，系统词库/导入词库一律提示不可删。
     * 英文自造词同理：只有本机学过的那几个词能删，内置英文词表里的常见词不给删。
     */
    private fun resolveDeletableSource(position: Int, word: String): DeletableSource? {
        val rimeIndex = DictDecoder.indexInRimeCandidates(position)
        if (rimeIndex >= 0 && RimeEngine.isRimeUserDictCandidate(rimeIndex)) {
            return DeletableSource.RIME_USER_DICT
        }
        if (word.all { it in 'a'..'z' || it in 'A'..'Z' } && EnglishWordStore.contains(word)) {
            return DeletableSource.ENGLISH_USER_DICT
        }
        return null
    }

    /**
     * 找键盘视图（InputView）作为弹窗锚点：原版就是把确认框以键盘为中心弹出的。
     */
    private fun findKeyboardAnchor(from: View): View {
        var current: View? = from
        while (current != null) {
            if (current is com.yuyan.imemodule.keyboard.InputView) return current
            current = current.parent as? View
        }
        return from.rootView
    }


    /**
     * 真正的删除（原版逻辑）：把词从用户词典里真正抹掉，而不是拉黑屏蔽，删完之后还能重新造出来。
     */
    private fun performDeleteCandidate(rawWord: String, source: DeletableSource) {
        val appContext = try {
            Launcher.instance.context
        } catch (e: Throwable) {
            null
        }
        runCatching {
            val cleanWord = rawWord.trim()
            if (cleanWord.isEmpty()) return

            // 原版路径：让引擎精确删掉这一条用户词典记录（只删这一条，系统词库和其它学习词不动）
            if (source == DeletableSource.RIME_USER_DICT) {
                val rimeIndex = RimeEngine.showCandidates.indexOfFirst { it.text == cleanWord }
                if (rimeIndex >= 0) {
                    RimeEngine.deleteRimeUserDictCandidate(rimeIndex)
                }
            } else {
                // 英文自造词：从本地词表里抹掉，下次再打这个前缀就不出了（再打一遍这个词还会重新学到）
                EnglishWordStore.remove(cleanWord)
            }

            // 清缓存并原地刷新候选栏（不新建窗口、不重载 Schema，键盘保持展开）
            DictDecoder.updateDecodingCandidate()

            appContext?.let {
                Toast.makeText(
                    it,
                    it.getString(R.string.user_dict_candidate_deleted_toast, cleanWord),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }.onFailure { e ->
            e.printStackTrace()
            appContext?.let {
                Toast.makeText(it, R.string.user_dict_candidate_delete_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun getItemCount(): Int {
        return DictDecoder.candidateSize
    }

    fun activeCandidates(activeCandNo:Int) {
        mActiveCandNo = activeCandNo
    }

    /** 上一次真正刷给 RecyclerView 的内容快照：文本 + 注释 + 高亮项 */
    private var lastSnapshot: ArrayList<String>? = null
    private var lastActive: Int = -1
    private val snapshotBuffer = ArrayList<String>(32)

    /**
     * 刷新候选栏。
     *
     * 一次按键里 [com.yuyan.imemodule.view.CandidatesBar.showCandidates] 会多次调到这里，
     * 而候选内容往往是同一个。以前每次都 notifyDataSetChanged，等于每键把可见项全量解绑重绑
     * 好几遍（实测占到每键 10~25ms），这是「打字发滞」的主要来源。
     * 现在只有内容/高亮真的变了才刷。
     */
    fun notifyChanged(force: Boolean = false) {
        // 候选栏重绘（继续打字、翻页、上屏）时顺手收起确认框，避免它挂在一个已经不存在的候选上
        UserDictCandidateDeleter.dismiss()
        // 字号在设置里改过时让候选项重新套一次样式（平时不重排）
        val size = instance.candidateTextSize
        if (size != styleFontSize) {
            styleFontSize = size
            styleVersion++
            forceRefresh = true
        }
        if (force) forceRefresh = true

        val count = itemCount
        val buffer = snapshotBuffer
        buffer.clear()
        val candidates = DictDecoder.candidates
        for (i in 0 until count) {
            val item = candidates.getOrNull(i)
            buffer.add(item?.text.orEmpty() + '\u0001' + item?.comment.orEmpty())
        }
        val unchanged = !forceRefresh && mActiveCandNo == lastActive && buffer == lastSnapshot
        if (unchanged) return

        forceRefresh = false
        lastActive = mActiveCandNo
        lastSnapshot = if (lastSnapshot == null) ArrayList(buffer) else {
            lastSnapshot!!.clear()
            lastSnapshot!!.addAll(buffer)
            lastSnapshot!!
        }
        notifyDataSetChanged()
    }

    /** 下一次 notifyChanged 必须真刷（主题/字号切换等场景置位） */
    private var forceRefresh: Boolean = true

    inner class SymbolHolder(view: View) : RecyclerView.ViewHolder(view) {
        var textView: EmojiTextView = view.findViewById(R.id.gv_candidates_bar_item)
        /** 已经套过的样式版本 / 是否高亮，用来避免每次 bind 都重设样式触发重排 */
        var appliedStyleVersion: Int = -1
        var appliedActive: Boolean? = null

        init {
            textView.setTextColor(activeTheme.candidateTextColor)
            // 点击/长按只挂一次，别在每个按键的 bind 里新建闭包
            textView.setOnClickListener { v ->
                val pos = bindingAdapterPosition
                if (pos == RecyclerView.NO_POSITION) return@setOnClickListener
                mOnItemClickListener?.onItemClick(this@CandidatesBarAdapter, v, pos)
            }
            textView.setOnLongClickListener {
                val currentPosition = bindingAdapterPosition
                if (currentPosition == RecyclerView.NO_POSITION || DictDecoder.isAssociate) {
                    return@setOnLongClickListener false
                }
                val word = DictDecoder.getCandidate(currentPosition)?.text.orEmpty().trim()
                if (word.isBlank()) return@setOnLongClickListener false

                val source = resolveDeletableSource(currentPosition, word)
                if (source == null) {
                    // 系统词库 / 导入词库里的词，原版就是一句提示，不给删
                    Toast.makeText(textView.context, R.string.user_dict_candidate_not_deletable, Toast.LENGTH_SHORT).show()
                    return@setOnLongClickListener true
                }

                // 确认框和位置都照原版：非聚焦 PopupWindow，以键盘视图为中心弹出
                UserDictCandidateDeleter.confirmDelete(findKeyboardAnchor(textView), word) {
                    performDeleteCandidate(word, source)
                }
                true
            }
        }
    }
}
