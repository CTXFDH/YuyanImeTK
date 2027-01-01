package com.yuyan.imemodule.ui.fragment

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.yuyan.imemodule.application.CustomConstant
import com.yuyan.imemodule.ui.fragment.base.CsPreferenceFragment
import com.yuyan.imemodule.utils.CardPreferenceStyler
import com.yuyan.imemodule.utils.addCategory
import com.yuyan.imemodule.utils.addPreference

/**
 * 鸣谢二级页：参考的开源输入法与离线语音模型仓库链接。
 */
class CreditsFragment : CsPreferenceFragment() {

    override fun onResume() {
        super.onResume()
        (activity as AppCompatActivity).supportActionBar?.setTitle("鸣谢")
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val rootCtx = requireContext()
        val openUrl: (String) -> Unit = { url ->
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (_: Exception) {
                Toast.makeText(rootCtx, "无法唤起浏览器打开链接", Toast.LENGTH_LONG).show()
            }
        }

        preferenceScreen = preferenceManager.createPreferenceScreen(rootCtx).apply {
            addCategory("输入法参考") {
                isIconSpaceReserved = false
                addPreference("语燕输入法原版", CustomConstant.ORIGINAL_YUYAN_REPO) {
                    openUrl(CustomConstant.ORIGINAL_YUYAN_REPO)
                }
                addPreference("曦码输入法", CustomConstant.XIME_REPO) {
                    openUrl(CustomConstant.XIME_REPO)
                }
                addPreference("CyIME 输入法", CustomConstant.CYIME_REPO) {
                    openUrl(CustomConstant.CYIME_REPO)
                }
                addPreference("猫咪输入法", "github.com/maobao-ai/cat-keyboard") {
                    openUrl(CustomConstant.CAT_KEYBOARD_REPO)
                }
            }

            addCategory("离线语音模型") {
                isIconSpaceReserved = false
                val credits = listOf(
                    Triple("TinyASR", "github.com/dkaraush/tinyasr", "https://github.com/dkaraush/tinyasr"),
                    Triple("sherpa-onnx（模型打包）", "github.com/k2-fsa/sherpa-onnx", "https://github.com/k2-fsa/sherpa-onnx"),
                    Triple("SenseVoice（原始模型）", "github.com/QwenAudio/SenseVoice", "https://github.com/QwenAudio/SenseVoice"),
                    Triple("ONNX Runtime（推理运行时）", "github.com/microsoft/onnxruntime", "https://github.com/microsoft/onnxruntime"),
                )
                credits.forEach { (title, sub, url) ->
                    addPreference(title, sub) { openUrl(url) }
                }
            }

            CardPreferenceStyler.stylePreferenceScreen(this)
        }
    }
}
