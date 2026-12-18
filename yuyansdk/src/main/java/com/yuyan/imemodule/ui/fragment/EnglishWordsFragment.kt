package com.yuyan.imemodule.ui.fragment

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputFilter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.yuyan.imemodule.R
import com.yuyan.imemodule.service.EnglishCandidatePredictor
import com.yuyan.imemodule.service.EnglishWordStore
import com.yuyan.imemodule.ui.fragment.base.CsPreferenceFragment
import com.yuyan.imemodule.utils.CardPreferenceStyler
import com.yuyan.imemodule.utils.DialogStyleUtils
import com.yuyan.imemodule.utils.addCategory
import com.yuyan.imemodule.utils.addPreference
import splitties.dimensions.dp

/**
 * 用户词库 → 【英文自造词】
 *
 * 内置英文词表只有通用单词，用户自己的专业词、人名、缩写、项目代号永远打不出来。
 * 这里让用户直接维护一份英文词表，加上之后在 9 键 / 乱序 17 键的中英混输里，
 * 打到对应的键码就会出词，并且排在英文候选第一位。
 */
class EnglishWordsFragment : CsPreferenceFragment() {

    override fun onResume() {
        super.onResume()
        (activity as AppCompatActivity).supportActionBar?.title = "用户词库"
        onCreatePreferences(null, null)
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val ctx = requireContext()
        val words = runCatching { EnglishWordStore.list() }.getOrDefault(emptyList())

        preferenceScreen = preferenceManager.createPreferenceScreen(ctx).apply {
            addCategory("") {
                isIconSpaceReserved = false

                addPreference(
                    "英文自造词",
                    "需要开启「中英混输」，在 9 键 / 乱序 17 键上打到对应键码就会出现在候选栏最前面",
                    R.drawable.ic_menu_language
                )

                if (words.isEmpty()) {
                    addPreference(
                        "暂无英文自造词",
                        "点击右下角加号按钮，添加你自己常用的英文单词",
                        R.drawable.ic_menu_phrases
                    )
                } else {
                    for (word in words) {
                        val codes = runCatching {
                            "9键: ${EnglishCandidatePredictor.t9CodeOfWord(word)} · " +
                                "17键: ${EnglishCandidatePredictor.lx17CodeOfWord(word)}"
                        }.getOrDefault("")
                        addPreference(word, codes, R.drawable.ic_menu_language) {
                            showDeleteDialog(word)
                        }
                    }
                }
            }

            CardPreferenceStyler.stylePreferenceScreen(this)
        }
    }

    private fun showDeleteDialog(word: String) {
        val context = requireContext()
        val dialog = AlertDialog.Builder(context)
            .setTitle(word)
            .setItems(arrayOf("🗑️ 删除这个词")) { _, _ ->
                val removed = runCatching { EnglishWordStore.remove(word) }.getOrDefault(false)
                Toast.makeText(
                    context,
                    if (removed) "已删除「$word」" else "删除失败",
                    Toast.LENGTH_SHORT
                ).show()
                onCreatePreferences(null, null)
            }
            .create()
        DialogStyleUtils.styleDialog(dialog, context)
        dialog.show()
    }

    fun showAddWordDialog() {
        val context = requireContext()
        val isDarkUi = DialogStyleUtils.isDarkUiMode(context)

        val labelTextColor = if (isDarkUi) Color.parseColor("#E5E7EB") else Color.parseColor("#374151")
        val inputTextColor = if (isDarkUi) Color.WHITE else Color.parseColor("#111827")
        val inputHintColor = if (isDarkUi) Color.parseColor("#9CA3AF") else Color.parseColor("#6B7280")
        val inputBgColor = if (isDarkUi) Color.parseColor("#33353A") else Color.parseColor("#F3F4F6")
        val strokeColor = if (isDarkUi) 0x30FFFFFF.toInt() else Color.parseColor("#E5E7EB")

        val rootLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(20), context.dp(16), context.dp(20), context.dp(8))
        }

        rootLayout.addView(TextView(context).apply {
            text = "只能输入字母（2–32 个），不分大小写"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (isDarkUi) Color.parseColor("#10B981") else Color.parseColor("#047857"))
            setPadding(context.dp(4), 0, context.dp(4), context.dp(10))
        })

        val etWord = EditText(context).apply {
            hint = "例如 kurumi、yuyanime、acme"
            textSize = 15f
            setTextColor(inputTextColor)
            setHintTextColor(inputHintColor)
            setPadding(context.dp(14), context.dp(12), context.dp(14), context.dp(12))
            filters = arrayOf(InputFilter.LengthFilter(32))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = context.dp(10f)
                setColor(inputBgColor)
                setStroke(context.dp(1), strokeColor)
            }
        }
        rootLayout.addView(etWord)

        val dialog = AlertDialog.Builder(context)
            .setTitle("添加英文自造词")
            .setView(rootLayout)
            .setPositiveButton("保存") { _, _ ->
                val word = etWord.text.toString().trim()
                if (!EnglishWordStore.isValidWord(word)) {
                    Toast.makeText(context, "只能填 2–32 个英文字母", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val saved = runCatching { EnglishWordStore.add(word) }.getOrDefault(false)
                if (saved) {
                    Toast.makeText(context, "已添加「${word.lowercase()}」", Toast.LENGTH_SHORT).show()
                    onCreatePreferences(null, null)
                } else {
                    Toast.makeText(context, "保存失败", Toast.LENGTH_SHORT).show()
                }
            }
            .create()

        DialogStyleUtils.styleDialog(dialog, context)
        dialog.show()
    }
}
