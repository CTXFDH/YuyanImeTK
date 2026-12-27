package com.yuyan.imemodule.ui.activity

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.commit
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.AppBarConfiguration
import androidx.navigation.ui.setupWithNavController
import com.yuyan.imemodule.R
import com.yuyan.imemodule.databinding.ActivitySettingsBinding
import com.yuyan.imemodule.prefs.AppPrefs
import com.yuyan.imemodule.ui.fragment.ImeSettingsFragment
import splitties.dimensions.dp
import splitties.views.topPadding

open class SettingsActivity : AppCompatActivity() {

    private val viewModel: SettingsViewModel by viewModels()
    private lateinit var binding: ActivitySettingsBinding
    private var navController: NavController? = null
    private var detailController: NavController? = null

    /** 横屏双栏：左栏设置列表，右栏子页 */
    private val isTwoPane: Boolean
        get() = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.yuyan.imemodule.utils.DevicesUtils.applySettingsOrientation(this)
        enableEdgeToEdge()
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, windowInsets ->
            val statusBars = windowInsets.getInsets(WindowInsetsCompat.Type.statusBars())
            val navBars = windowInsets.getInsets(WindowInsetsCompat.Type.navigationBars())
            binding.root.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                leftMargin = navBars.left
                rightMargin = navBars.right
            }
            binding.toolbar.topPadding = statusBars.top
            windowInsets
        }
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)

        if (isTwoPane) {
            setupTwoPane()
        } else {
            setupSinglePane()
        }
    }

    // ------------------------------------------------------------------ 单栏（竖屏，原逻辑）

    private fun setupSinglePane() {
        binding.listContainer.visibility = View.GONE
        binding.splitDivider.visibility = View.GONE
        binding.navHostFragment.visibility = View.VISIBLE
        binding.detailNavHost.visibility = View.GONE
        SettingsNavigator.detailController = null

        val appBarConfiguration = AppBarConfiguration(
            // 设置不显示返回箭头的界面
            topLevelDestinationIds = setOf(R.id.settingsFragment, R.id.privacyPolicyFragment)
        )
        val navHostFragment =
            supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val controller = navHostFragment.navController
        navController = controller

        binding.toolbar.setupWithNavController(controller, appBarConfiguration)
        binding.toolbar.setNavigationOnClickListener {
            // prevent navigate up when child fragment has enabled `OnBackPressedCallback`
            if (onBackPressedDispatcher.hasEnabledCallbacks()) {
                onBackPressedDispatcher.onBackPressed()
                return@setNavigationOnClickListener
            }
            // "minimize" the activity if we can't go back
            controller.navigateUp() || onSupportNavigateUp() || moveTaskToBack(false)
        }
        viewModel.toolbarTitle.observe(this) {
            binding.toolbar.title = it
        }
        viewModel.toolbarShadow.observe(this) {
            binding.toolbar.elevation = dp(if (it) 4f else 0f)
        }
        controller.addOnDestinationChangedListener { _, dest, _ ->
            when (dest.id) {
                R.id.settingsFragment -> {
                    viewModel.enableToolbarShadow()
                    binding.toolbar.title = "语燕输入法K"
                }
                R.id.themeFragment -> viewModel.disableToolbarShadow()
                else -> viewModel.enableToolbarShadow()
            }
        }
        if (!AppPrefs.getInstance().internal.privacyPolicySure.getValue()) {
            controller.navigate(R.id.action_settingsFragment_to_privacyPolicyFragment)
            return
        }
        checkAndRequestMicrophonePermission()
    }

    // ------------------------------------------------------------------ 双栏（横屏）

    private fun setupTwoPane() {
        binding.listContainer.visibility = View.VISIBLE
        binding.splitDivider.visibility = View.VISIBLE
        binding.navHostFragment.visibility = View.GONE
        binding.detailNavHost.visibility = View.VISIBLE

        val detailHost =
            supportFragmentManager.findFragmentById(R.id.detail_nav_host) as NavHostFragment
        val controller = detailHost.navController
        detailController = controller
        SettingsNavigator.detailController = controller
        navController = controller
        registerTwoPaneBackCallback()

        // 左栏：和竖屏一模一样的设置列表
        val listFragment = supportFragmentManager.findFragmentById(R.id.list_container)
        if (listFragment == null) {
            supportFragmentManager.commit {
                replace(R.id.list_container, ImeSettingsFragment(), LIST_TAG)
            }
        }

        // 顶栏跟着右栏内容走
        val startId = controller.graph.startDestinationId
        binding.toolbar.setupWithNavController(controller, AppBarConfiguration(setOf(startId)))
        binding.toolbar.setNavigationOnClickListener {
            if (onBackPressedDispatcher.hasEnabledCallbacks()) {
                onBackPressedDispatcher.onBackPressed()
                return@setNavigationOnClickListener
            }
            if (controller.currentDestination?.id == startId) {
                // 右栏还是空占位，直接收起整个设置页
                moveTaskToBack(false)
            } else {
                controller.popBackStack(startId, false)
            }
        }
        controller.addOnDestinationChangedListener { _, dest, _ ->
            binding.toolbar.title =
                if (dest.id == startId) "语燕输入法K" else (dest.label ?: "语燕输入法K")
            binding.toolbar.elevation = dp(if (dest.id == R.id.themeFragment) 0f else 4f)
        }

        if (!AppPrefs.getInstance().internal.privacyPolicySure.getValue()) {
            controller.navigate(R.id.privacyPolicyFragment)
            return
        }
        checkAndRequestMicrophonePermission()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val controller = detailController
        val startId = controller?.graph?.startDestinationId
        if (isTwoPane && controller != null && startId != null &&
            controller.currentDestination?.id != startId
        ) {
            controller.popBackStack(startId, false)
            return
        }
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }

    /** 横屏双栏：右栏能返回上一级时，系统返回只退右栏，不退出设置页 */
    private fun registerTwoPaneBackCallback() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val controller = detailController
                val startId = controller?.graph?.startDestinationId
                if (controller != null && startId != null &&
                    controller.currentDestination?.id != startId
                ) {
                    controller.popBackStack(startId, false)
                    return
                }
                isEnabled = false
                onBackPressedDispatcher.onBackPressed()
                isEnabled = true
            }
        })
    }

    override fun onDestroy() {
        if (SettingsNavigator.detailController === detailController) {
            SettingsNavigator.detailController = null
        }
        detailController = null
        super.onDestroy()
    }

    private fun checkAndRequestMicrophonePermission() {
        val permission = com.hjq.permissions.Permission.RECORD_AUDIO
        if (!com.hjq.permissions.XXPermissions.isGranted(this, permission)) {
            com.hjq.permissions.XXPermissions.with(this)
                .permission(permission)
                .request(object : com.hjq.permissions.OnPermissionCallback {
                    override fun onGranted(permissions: MutableList<String>, allGranted: Boolean) {}
                    override fun onDenied(permissions: MutableList<String>, doNotAskAgain: Boolean) {}
                })
        }
    }

    fun onclick(view: View) {
        when (view.id) {
            R.id.privacy_policy_sure -> {
                navController?.let { controller ->
                    controller.popBackStack(controller.graph.startDestinationId, false)
                }
                AppPrefs.getInstance().internal.privacyPolicySure.setValue(true)
                checkAndRequestMicrophonePermission()
            }
            R.id.privacy_policy_cancel -> {
                val intent = Intent(Intent.ACTION_DELETE).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
                finish()
            }
        }
    }

    companion object {
        const val LIST_TAG = "settings_list"
    }
}

class LauncherActivity : SettingsActivity()
