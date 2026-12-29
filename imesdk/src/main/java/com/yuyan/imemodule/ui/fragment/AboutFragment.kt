package com.yuyan.imemodule.ui.fragment

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.navigation.fragment.findNavController
import androidx.preference.PreferenceFragmentCompat
import com.yuyan.imemodule.BuildConfig
import com.yuyan.imemodule.R
import com.yuyan.imemodule.application.CustomConstant
import com.yuyan.imemodule.utils.CardPreferenceStyler
import com.yuyan.imemodule.utils.addCategory
import com.yuyan.imemodule.utils.addPreference

class AboutFragment : PreferenceFragmentCompat() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        preferenceScreen = preferenceManager.createPreferenceScreen(requireContext()).apply {
            addCategory("") {
                val fullVersionName = try {
                    val pInfo = requireContext().packageManager.getPackageInfo(requireContext().packageName, 0)
                    pInfo.versionName ?: BuildConfig.versionName
                } catch (_: Exception) {
                    BuildConfig.versionName
                }
                val displayVersionName = if (fullVersionName.contains("K") || fullVersionName.contains("k")) fullVersionName else "$fullVersionName (K1)"
                val versionSummary = "$displayVersionName (点击更新)"

                addPreference(R.string.version, versionSummary) {
                    val uri = Uri.parse("${CustomConstant.YUYAN_IME_REPO}/releases/")
                    startActivity(Intent(Intent.ACTION_VIEW, uri))
                }
                addPreference("K版源代码", getString(R.string.github_repo)) {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(CustomConstant.YUYAN_IME_REPO)))
                }
                // 与原版一致：把构建哈希和构建时间直接摊在版本信息里，方便反馈问题时对齐版本
                addPreference("构建哈希", BuildConfig.AppCommitHead)
                addPreference("构建时间", BuildConfig.AppBuildTime)
                addPreference(R.string.feedback, "反馈建议与社区互动") {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(CustomConstant.FEEDBACK_TXC_REPO)))
                }
            }

            addCategory("") {
                addPreference("鸣谢", "参考的输入法与离线语音模型仓库") {
                    findNavController().navigate(R.id.action_aboutFragment_to_creditsFragment)
                }
            }

            addCategory("") {
                addPreference(R.string.privacy_policy) {
                    findNavController().navigate(R.id.action_aboutFragment_to_privacyPolicyFragment)
                }
                addPreference(R.string.license, "GPL-3.0 license ") {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(CustomConstant.LICENSE_URL)))
                }
            }

            CardPreferenceStyler.stylePreferenceScreen(this)
        }
    }
}
