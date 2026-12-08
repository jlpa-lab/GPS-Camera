package com.gps.map.camera.and.time.stamp.ui.splash

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Dialog
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.os.Build
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import android.provider.Settings
import android.view.Window
import com.ads.module.admob.AppOpenManager
import com.ads.module.ads.ERainAd
import com.ads.module.funtion.AdCallback
import com.gps.map.camera.and.time.stamp.R
import com.gps.map.camera.and.time.stamp.ads.AdRemoteConfig
import com.gps.map.camera.and.time.stamp.ads.AdsManager
import com.gps.map.camera.and.time.stamp.ads.AdsManager.loadNativeLanguage
import com.gps.map.camera.and.time.stamp.ads.RemoteConfigUtils
import com.gps.map.camera.and.time.stamp.ads.banner_splash
import com.gps.map.camera.and.time.stamp.ads.inter_splash
import com.gps.map.camera.and.time.stamp.ads.inter_splash_uninstall
import com.gps.map.camera.and.time.stamp.app.AppConstants
import com.gps.map.camera.and.time.stamp.localization.LocaleManager
import com.gps.map.camera.and.time.stamp.pref.AppSharedPref
import com.gps.map.camera.and.time.stamp.pref.AppSharedPreferencesApp
import com.gps.map.camera.and.time.stamp.service.LocationSharingCoordinator
import com.gps.map.camera.and.time.stamp.bases.ConsentHandler
import com.gps.map.camera.and.time.stamp.databinding.ActivitySplashBinding
import com.gps.map.camera.and.time.stamp.ui.uninstall.ShortcutManager
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.gps.map.camera.and.time.stamp.utils.Routes
import com.gps.map.camera.and.time.stamp.ui.rating.RateAppManager
import com.gps.map.camera.and.time.stamp.widget.WidgetFlow
import com.onesignal.OneSignal


/** Displays the branded launch artwork while startup services initialize. */
class SplashActivity : AppCompatActivity() , RemoteConfigUtils.Listener {
    private val handler = Handler(Looper.getMainLooper())

    private var getConfigSuccess = false
    private var loaderAnimator: ObjectAnimator? = null
    private var splashBackgroundAnimator: ValueAnimator? = null
    private var showLanguageNextTime = true
    private var hasMovedFromSplash = false
    private var isCheckingNetworkForStartup = true
    private var hasStartedStartupFlow = false
    private var startupServicesStarted = false
    private var consentFlowInProgress = false
    private var startupAdsConfigured = false
    private var remoteConfigTimer: CountDownTimer? = null
    private lateinit var binding: ActivitySplashBinding
    private lateinit var consentHandler: ConsentHandler
    private var noInternetDialog: Dialog? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var widgetPinFlowStarted = false
    private var widgetPinRequestInFlight = false

    private val appSharedPref: AppSharedPref by lazy {
        AppSharedPreferencesApp(applicationContext)
    }
    private fun shouldShowLanguageNextTime() = showLanguageNextTime

    private val isFromUninstallShortcut: Boolean
        get() = intent.getStringExtra(AppConstants.FROM_SHORTCUT) == AppConstants.ACTION_OPEN_UNINSTALL
                || intent.action == "android.intent.action.SHORTCUT_UNINSTALL_APP"

//    private val openLanguageScreen = Runnable {
//        startActivity(Intent(this, LanguageActivity::class.java))
//        finish()
//    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Install the Android 12+ splash handoff before Activity.onCreate so
        // the system splash exits as soon as this activity draws its layout.
        installSplashScreen()
        super.onCreate(savedInstanceState)
        // SplashActivity is not a BaseActivity, so apply the saved in-app
        // language before inflating the first screen after a cold start.
        LocaleManager.applyPersisted(this)
        // A new splash marks a new app-launch session. Track Friend may ask
        // for background location again during this session if it is still
        // missing, while the current session remains usable with foreground
        // "While using the app" access.
        LocationSharingCoordinator.resetPermissionPromptSession()
        window.setFlags(
            WindowManager.LayoutParams.FLAG_FULLSCREEN,
            WindowManager.LayoutParams.FLAG_FULLSCREEN
        )
        binding = ActivitySplashBinding.inflate(layoutInflater)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        // Display the same layout instance used by binding so the splash banner is visible.
        setContentView(binding.root)
        Log.d("AppEvent", "SplashActivity")
        animateSplashBackground()
        // OneSignal is initialized after Remote Config resolves so the app can
        // change the provider ID without shipping a new APK. Invalid placeholder
        // IDs are deliberately ignored instead of crashing startup.
    //    RemoteConfigUtils.init(this, this)

        val track = findViewById<View>(R.id.splash_loader_track)
        val segment = findViewById<View>(R.id.splash_loader_segment)

        // Move a fixed segment continuously across the loading track.
        track.post {
            loaderAnimator = ObjectAnimator.ofFloat(
                segment,
                View.TRANSLATION_X,
                -segment.width.toFloat(),
                track.width.toFloat()
            ).apply {
                duration = 700L
                interpolator = LinearInterpolator()
                repeatCount = ValueAnimator.INFINITE
                start()
            }
        }

//        waitForRemoteConfig()
        registerNetworkCallback()
        consentHandler = ConsentHandler(
            activity = this,
            appSharedPref = appSharedPref,
            trackingSuffix = 1,
            onConsentFlowCompleted = {
                consentFlowInProgress = false
                checkRemoteConfigResult()
            }
        )
        // NEW: Initial network check to start app flow or show no internet dialog
        checkAndStartAppFlow()
    }

    private fun animateSplashBackground() {
        binding.splashBackground.post {
            if (isFinishing || isDestroyed) return@post
            val globe = binding.splashBackground
            val screenWidth = globe.width.toFloat()
            val startX = -screenWidth * 0.12f
            val endX = screenWidth * 0.06f

            globe.scaleX = 1.2f
            globe.scaleY = 1.2f
            globe.translationY = 0f
            globe.translationX = startX
            globe.alpha = 0f

            splashBackgroundAnimator?.cancel()
            splashBackgroundAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 2_200L
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener { animation ->
                    val progress = animation.animatedValue as Float
                    globe.translationX = startX + ((endX - startX) * progress)
                    globe.alpha = when {
                        progress < 0.40f -> progress / 0.40f
                        progress >= 0.75f -> 1f - ((progress - 0.75f) / 0.25f)
                        else -> 1f
                    }
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationRepeat(animation: Animator) {
                        // Reset invisibly to the left before the next
                        // left-to-right pass; no right-to-left motion is shown.
                        globe.translationX = startX
                        globe.alpha = 0f
                    }
                })
                start()
            }
        }
    }


    private fun startAppFlow() {
        if (startupServicesStarted) return
        startupServicesStarted = true
        RemoteConfigUtils.init(this, this)
        waitForRemoteConfig()
        AdsManager.loadNativeLanguage(
            this,
            true,
            R.layout.layout_native_language_click
        )
    }

    private fun checkAndStartAppFlow() {
        if (isNetwork()) {
            noInternetDialog?.dismiss()
            binding.frBanner.visibility = View.VISIBLE
            if (isCheckingNetworkForStartup) {
                isCheckingNetworkForStartup = false
                startAppFlow()
            } else if (!hasStartedStartupFlow && !startupServicesStarted) {
                // Remote Config may have timed out while the device was
                // offline. Restart the startup services after validation.
                startAppFlow()
            }
        } else {
            showNoInternetDialog()
        }
    }

    private fun unregisterNetworkCallback() {
        networkCallback?.let {
            val connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            try {
                connectivityManager?.unregisterNetworkCallback(it)
            } catch (_: Exception) {}
        }
        networkCallback = null
    }

    private fun registerNetworkCallback() {
        val connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                // Connection restored: Resume startup flow on main thread
                handler.post {
                    checkAndStartAppFlow()
                }
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                // onAvailable can arrive before DNS validation completes.
                // Re-check when Android reports the validated capability too.
                handler.post {
                    checkAndStartAppFlow()
                }
            }

            override fun onLost(network: Network) {
                // Connection lost: Show dialog on main thread
                handler.post {
                    if (!isNetwork()) {
                        showNoInternetDialog()
                    }
                }
            }
        }
        try {
            connectivityManager.registerDefaultNetworkCallback(networkCallback!!)
        } catch (_: Exception) {}
    }
    private fun showNoInternetDialog() {
        binding.frBanner.visibility = View.GONE
        if (noInternetDialog == null) {
            val dialog = Dialog(this)
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
            dialog.setContentView(R.layout.dialog_no_internet)
            dialog.setCancelable(false) // Prevent user from dismissing dialog without internet
            dialog.window?.apply {
                setBackgroundDrawableResource(android.R.color.transparent)
                setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT
                )
            }
            // Direct user to Wi-Fi settings when clicking "Connect" button
            dialog.findViewById<View>(R.id.btnConnectInternet)?.setOnClickListener {
                try {
                    startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
                } catch (_: Exception) {
                    try {
                        startActivity(Intent(Settings.ACTION_SETTINGS))
                    } catch (_: Exception) {}
                }
            }
            noInternetDialog = dialog
        }
        noInternetDialog?.takeIf { !it.isShowing }?.show()
    }
    private fun waitForRemoteConfig() {
        remoteConfigTimer = object : CountDownTimer(AppConstants.DEFAULT_TIME_SPLASH, 100) {
            override fun onTick(millisUntilFinished: Long) {
                if (getConfigSuccess && millisUntilFinished < AppConstants.DEFAULT_LIMIT_TIME_SPLASH) {
                    startConsentOrContinue()
                    cancel()
                }
            }

            override fun onFinish() {
                startConsentOrContinue()
            }
        }.also { it.start() }
    }

    private fun startConsentOrContinue() {
        if (hasStartedStartupFlow || isFinishing || isDestroyed) return
        if (!isNetwork()) {
            startupServicesStarted = false
            showNoInternetDialog()
            return
        }
        hasStartedStartupFlow = true

        val shouldRequestConsent = RemoteConfigUtils.getOnShowDialogConsent() &&
            appSharedPref.isConfirmConsent.not() &&
            appSharedPref.isUserGlobal.not() &&
            isNetwork()
        Log.d(
            "SplashConsent",
            "enabled=${RemoteConfigUtils.getOnShowDialogConsent()} " +
                "confirmed=${appSharedPref.isConfirmConsent} " +
                "global=${appSharedPref.isUserGlobal} request=$shouldRequestConsent"
        )
        if (shouldRequestConsent) {
            consentFlowInProgress = true
            consentHandler.requestConsent()
        } else {
            checkRemoteConfigResult()
        }
    }

    override fun loadSuccess() {
        getConfigSuccess = true
        // Reconcile launcher shortcuts immediately after Remote Config resolves,
        // including removal of stale shortcuts when the flag is turned off.
        ShortcutManager.initIfEligible(this)
        if (!RemoteConfigUtils.getShowAds()) {
            AdsManager.clearAll()
        }
        initializeOneSignalIfConfigured()
    }

    override fun onResume() {
        super.onResume()
        // requestPinAppWidget pauses this activity while the launcher popup is
        // visible. Re-check only after returning from that popup so a declined
        // request can be offered again without restarting the splash flow.
        if (widgetPinFlowStarted && widgetPinRequestInFlight) {
            widgetPinRequestInFlight = false
            handler.postDelayed({ continueWidgetFlowAfterPin() }, 350L)
            return
        }
        // Re-check network state when returning to app (e.g. after changing settings in Wi-Fi screen)
        // Never show a splash/app-open ad over the consent form. The reference
        // ad-logic flow configures ads only after consent has completed.
        if (startupAdsConfigured && !consentFlowInProgress && !isCheckingNetworkForStartup && isNetwork() && RemoteConfigUtils.getShowAds()) {
            noInternetDialog?.dismiss()
            ERainAd.getInstance().onCheckShowSplashWhenFail(this@SplashActivity, object : AdCallback() {
                override fun onNextAction() {
                    super.onNextAction()
                    moveActivity()
                }
            }, 1000)
        } else if (!isNetwork()) {
            showNoInternetDialog()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(WidgetFlow.EXTRA_WIDGET_PIN_CALLBACK, false)) {
            widgetPinRequestInFlight = false
            handler.postDelayed({ continueWidgetFlowAfterPin() }, 350L)
        }
    }

    private fun checkRemoteConfigResult() {
        if (startupAdsConfigured || isFinishing || isDestroyed) return
        startupAdsConfigured = true
        AdRemoteConfig.initialize(this, RemoteConfigUtils.getAdRemoteConfig())
        if (!RemoteConfigUtils.getShowAds()) {
            AdsManager.clearAll()
            AppOpenManager.getInstance().disableAppResume()
            moveActivity()
            return
        }
        loadSplashBanner()
        if (!isFromUninstallShortcut) {
            loadNativeLanguage(
                this@SplashActivity,
                appSharedPref.firstLanguage,
                R.layout.layout_native_language
            )
        }
        val splashInterConfig = if (isFromUninstallShortcut) {
            AdRemoteConfig.inter_splash_uninstall
        } else {
            AdRemoteConfig.inter_splash
        }
        if (splashInterConfig.isEnable && isNetwork()) {
            ERainAd.getInstance().loadSplashInterstitialAds(
                this, splashInterConfig.id, 30000, 5000, object : AdCallback() {
                    override fun onNextAction() {
                        super.onNextAction()
                        moveActivity()
                    }

                    override fun onAdLoaded() {
                        super.onAdLoaded()
                    }
                })
        } else {
            moveActivity()
        }
//        if (ResumeAdsEntryRule.shouldEnableOpenResume()) {
//            AppOpenManager.getInstance().setAppResumeAdId(AdRemoteConfig.open_resume.id)
//            AppOpenManager.getInstance().enableAppResume()
//        } else {
//            AppOpenManager.getInstance().disableAppResume()
//        }
    }


    private fun moveActivity() {
        if (hasMovedFromSplash || isFinishing || isDestroyed) return
        hasMovedFromSplash = true
        loaderAnimator?.cancel()
        when {
            isFromUninstallShortcut -> Routes.startConfirmUninstallActivity(this)
            intent.getStringExtra(AppConstants.FROM_SHORTCUT) == AppConstants.ACTION_OPEN_GPS_CAMERA ||
                intent.getStringExtra(AppConstants.FROM_SHORTCUT) == AppConstants.ACTION_OPEN_EARTH_VIEW -> {
                val shortcutAction = intent.getStringExtra(AppConstants.FROM_SHORTCUT).orEmpty()
                if (!Routes.startShortcutTargetActivity(this, shortcutAction)) finishAndRemoveTask()
            }
            intent.getStringExtra(WidgetFlow.EXTRA_WIDGET_TYPE) != null -> {
                val widgetType = intent.getStringExtra(WidgetFlow.EXTRA_WIDGET_TYPE).orEmpty()
                if (intent.getBooleanExtra(WidgetFlow.EXTRA_FROM_DEVICE_WIDGET, false)) {
                    openWidgetFeature(widgetType)
                } else {
                    beginInAppWidgetFlow(widgetType)
                    return
                }
            }
            shouldShowLanguageNextTime() || appSharedPref.firstOnBoarding -> Routes.startLanguageActivity(
                this,
                null
            )

            else -> Routes.startMainActivity(this)
        }
       finish()
    }

    private fun beginInAppWidgetFlow(widgetType: String) {
        widgetPinFlowStarted = true
        if (WidgetFlow.isAdded(this, widgetType)) {
            openWidgetFeature(widgetType)
        } else {
            requestWidgetPin(widgetType)
        }
    }

    private fun continueWidgetFlowAfterPin() {
        if (!widgetPinFlowStarted || isFinishing || isDestroyed) return
        val widgetType = intent.getStringExtra(WidgetFlow.EXTRA_WIDGET_TYPE).orEmpty()
        if (WidgetFlow.isAdded(this, widgetType)) {
            RateAppManager.markWidgetAdded(this)
            openWidgetFeature(widgetType)
        } else {
            requestWidgetPin(widgetType)
        }
    }

    private fun requestWidgetPin(widgetType: String) {
        if (widgetPinRequestInFlight) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            finishWidgetFlowWithMessage()
            return
        }
        val provider = WidgetFlow.providerComponent(this, widgetType)
        val manager = AppWidgetManager.getInstance(this)
        if (provider == null || !manager.isRequestPinAppWidgetSupported) {
            finishWidgetFlowWithMessage()
            return
        }

        val callbackIntent = Intent(this, SplashActivity::class.java).apply {
            putExtra(WidgetFlow.EXTRA_WIDGET_TYPE, widgetType)
            putExtra(WidgetFlow.EXTRA_FROM_DEVICE_WIDGET, false)
            putExtra(WidgetFlow.EXTRA_WIDGET_PIN_CALLBACK, true)
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val callback = PendingIntent.getActivity(
            this,
            widgetType.hashCode(),
            callbackIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        widgetPinRequestInFlight = manager.requestPinAppWidget(provider, null, callback)
        if (!widgetPinRequestInFlight) finishWidgetFlowWithMessage()
    }

    private fun finishWidgetFlowWithMessage() {
        widgetPinFlowStarted = false
        Toast.makeText(this, R.string.widget_add_unavailable, Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun openWidgetFeature(widgetType: String) {
        widgetPinFlowStarted = false
        widgetPinRequestInFlight = false
        if (!Routes.startWidgetTargetActivity(this, widgetType)) return
        finish()
    }
    private fun loadSplashBanner() {
        val bannerConfig = AdRemoteConfig.banner_splash
        AdsManager.loadBanner(
            this,
            bannerConfig,
            binding.frBanner,
            isCollapse = false
        )
    }

    override fun onDestroy() {
        // Clean up callbacks and dialog references
        unregisterNetworkCallback()
        noInternetDialog?.dismiss()
        noInternetDialog = null
        remoteConfigTimer?.cancel()
        if (::consentHandler.isInitialized) {
            consentHandler.clear()
        }
        if (::binding.isInitialized) {
            splashBackgroundAnimator?.cancel()
            splashBackgroundAnimator = null
        }
        loaderAnimator?.cancel()
        super.onDestroy()
    }

    private fun isNetwork(): Boolean {
        val connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val activeNetwork = connectivityManager.activeNetwork ?: return false
        val networkCapabilities = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return false

        val hasTransport = networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) || // 0
                networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||     // 1
                networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)   // 3
        return hasTransport && networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun initializeOneSignalIfConfigured() {
        val appId = RemoteConfigUtils.getOneSignalAppId(this).trim()
        val isUuid = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-5][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}$")
            .matches(appId)
        if (!isUuid || appId == "00000000-0000-0000-0000-000000000000") return

        runCatching {
            OneSignal.initWithContext(applicationContext, appId)
        }.onFailure { error ->
            Log.w("OneSignal", "OneSignal initialization skipped", error)
        }
    }


    companion object {
        // Use the project-defined Splash duration instead of the old 1-second shortcut.
        private const val SPLASH_DURATION_MS = AppConstants.DEFAULT_TIME_SPLASH
    }
}










