package com.gps.map.camera.and.time.stamp

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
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

    private lateinit var navItems: List<View>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_main)
        AdsManager.loadInterHome(this, ignoreLimit = true)
        AdsManager.loadInterBack(this, ignoreLimit = true)
        configureSystemBars()
        bindBottomNavigation()

        if (savedInstanceState == null) {
            selectTab(0, HomeFragment())
        }
        handleWidgetPinCallback(intent)
    }

    override fun onResume() {
        super.onResume()
        RateAppManager.maybeShowAutomaticRateDialog(this)
    }

    override fun onBackPressed() {
        if (RateAppManager.maybeShowAutomaticRateDialogOnBack(this)) return
        super.onBackPressed()
    }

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

    private fun loadNavigationBanner(index: Int) {
        val isHome = index == 0
        AdsManager.loadBanner(
            this, AdRemoteConfig.banner_collapsible_home,
            findViewById(R.id.fr_banner_collapsible_home),
            isCollapse = isHome
        )
    }
}
