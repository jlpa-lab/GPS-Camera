package com.gps.map.camera.and.time.stamp

import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import com.gps.map.camera.and.time.stamp.ads.AdRemoteConfig
import com.gps.map.camera.and.time.stamp.ads.AdsManager
import com.gps.map.camera.and.time.stamp.ads.banner_collapsible_home
import com.gps.map.camera.and.time.stamp.ui.home.HomeFragment
import com.gps.map.camera.and.time.stamp.ui.settings.SettingsFragment
import com.gps.map.camera.and.time.stamp.ui.tools.ToolsFragment
import com.gps.map.camera.and.time.stamp.ui.widget.WidgetFragment
import com.gps.map.camera.and.time.stamp.ui.rating.RateAppManager
import com.gps.map.camera.and.time.stamp.utils.Routes
import com.gps.map.camera.and.time.stamp.widget.WidgetFlow

class MainActivity : AppCompatActivity() {

    companion object {
        private const val DOUBLE_BACK_WINDOW_MS = 2000L
    }

    private lateinit var navItems: List<View>
    private var lastBackPressedAt = 0L
    private var hasResumedOnce = false
    private var gestureBackCallback: OnBackInvokedCallback? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_main)
        AdsManager.loadInterHome(this, ignoreLimit = true)
        AdsManager.loadInterBack(this, ignoreLimit = true)
        configureSystemBars()
        bindBottomNavigation()
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                handleBackPress()
            }
        })
        registerGestureBackCallback()

        if (savedInstanceState == null) {
            selectTab(0, HomeFragment())
        }
        handleWidgetPinCallback(intent)
    }

    override fun onResume() {
        super.onResume()
        if (hasResumedOnce && navItems.getOrNull(0)?.isSelected == true) {
            // Recover the collapsible banner when returning from a feature
            // screen whose ad request was left in a loading state.
            loadNavigationBanner(0)
        }
        hasResumedOnce = true
        RateAppManager.maybeShowAutomaticRateDialog(this)
    }

    private fun handleBackPress() {
        if (RateAppManager.maybeShowAutomaticRateDialogOnBack(this)) return
        if (navItems.getOrNull(0)?.isSelected != true) {
            returnToHome()
            return
        }

        val now = SystemClock.elapsedRealtime()
        if (now - lastBackPressedAt <= DOUBLE_BACK_WINDOW_MS) {
            lastBackPressedAt = 0L
            showExitConfirmation()
        } else {
            lastBackPressedAt = now
            Toast.makeText(this, R.string.press_back_again_to_exit, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showExitConfirmation() {
        val dialog = Dialog(this)
        dialog.setContentView(R.layout.dialog_exit_app)
        dialog.setCancelable(true)
        dialog.findViewById<View>(R.id.exit_app_cancel).setOnClickListener { dialog.dismiss() }
        dialog.findViewById<View>(R.id.exit_app_action).setOnClickListener {
            dialog.dismiss()
            finishAffinity()
        }
        dialog.setOnShowListener {
            dialog.window?.apply {
                setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                attributes = attributes.apply {
                    height = WindowManager.LayoutParams.WRAP_CONTENT
                    gravity = Gravity.CENTER
                    dimAmount = 0.55f
                }
            }
        }
        dialog.show()
        dialog.window?.setLayout(
            minOf(dp(360), resources.displayMetrics.widthPixels - dp(48)),
            WindowManager.LayoutParams.WRAP_CONTENT
        )
    }

    /**
     * Android 13+ sends edge-swipe back through OnBackInvokedDispatcher. Keep
     * it connected to the same guarded flow used by the app's back callback so
     * a home-screen gesture cannot finish the activity on the first swipe.
     */
    private fun registerGestureBackCallback() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return

        val callback = object : OnBackInvokedCallback {
            override fun onBackInvoked() {
                onBackPressedDispatcher.onBackPressed()
            }
        }
        gestureBackCallback = callback
        onBackInvokedDispatcher.registerOnBackInvokedCallback(
            OnBackInvokedDispatcher.PRIORITY_OVERLAY,
            callback
        )
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetPinCallback(intent)
    }

    private fun handleWidgetPinCallback(intent: Intent) {
        if (!intent.getBooleanExtra(WidgetFlow.EXTRA_WIDGET_PIN_CALLBACK, false)) return

        val widgetType = intent.getStringExtra(WidgetFlow.EXTRA_WIDGET_TYPE).orEmpty()
        intent.removeExtra(WidgetFlow.EXTRA_WIDGET_PIN_CALLBACK)
        intent.removeExtra(WidgetFlow.EXTRA_WIDGET_TYPE)
        if (!WidgetFlow.isAdded(this, widgetType)) return
        RateAppManager.markWidgetAdded(this)
    }

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gestureBackCallback?.let { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it) }
        }
        AdsManager.destroyBanner(findViewById<FrameLayout>(R.id.fr_banner_collapsible_home))
        super.onDestroy()
    }

    private fun configureSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = ContextCompat.getColor(this, R.color.home_navigation)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        val isLightAppearance =
            (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) !=
                android.content.res.Configuration.UI_MODE_NIGHT_YES
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = isLightAppearance
            isAppearanceLightNavigationBars = isLightAppearance
        }

        val bottomNavigation = findViewById<View>(R.id.bottom_navigation_bar)
        val originalPaddingBottom = bottomNavigation.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(bottomNavigation) { view, insets ->
            val navigationBarInset = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            view.setPadding(
                view.paddingLeft,
                view.paddingTop,
                view.paddingRight,
                originalPaddingBottom + navigationBarInset
            )
            insets
        }
        ViewCompat.requestApplyInsets(bottomNavigation)
    }

    private fun bindBottomNavigation() {
        navItems = listOf(
            findViewById(R.id.nav_home),
            findViewById(R.id.nav_tools),
            findViewById(R.id.nav_widget),
            findViewById(R.id.nav_settings)
        )

        navItems.forEachIndexed { index, item ->
            item.setOnClickListener {
                if (index == 3) {
                    selectTab(index, SettingsFragment())
                    return@setOnClickListener
                }
                AdsManager.loadInterBack(this, ignoreLimit = true)
                AdsManager.showInterHome(this, ignoreLimit = true) {
                    when (index) {
                        0 -> selectTab(index, HomeFragment())
                        1 -> selectTab(index, ToolsFragment())
                        2 -> selectTab(index, WidgetFragment())
                    }
                }
            }
        }
    }

    private fun selectTab(index: Int, fragment: Fragment) {
        loadNavigationBanner(index)
        supportFragmentManager.beginTransaction()
            .replace(R.id.main_fragment_container, fragment)
            .commit()

        navItems.forEachIndexed { itemIndex, item ->
            item.isSelected = itemIndex == index
        }
    }

    /** Returns from a top-level tab to Home without closing the app. */
    fun returnToHome() {
        if (navItems.getOrNull(0)?.isSelected == true) return
        lastBackPressedAt = 0L
        selectTab(0, HomeFragment())
    }

    private fun loadNavigationBanner(index: Int) {
        val isHome = index == 0
        AdsManager.loadBanner(
            this, AdRemoteConfig.banner_collapsible_home,
            findViewById(R.id.fr_banner_collapsible_home),
            isCollapse = isHome
        )
    }
}
