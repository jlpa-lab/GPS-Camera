package com.gps.map.camera.and.time.stamp.utils

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.gps.map.camera.and.time.stamp.MainActivity
import com.gps.map.camera.and.time.stamp.app.AppConstants
import com.gps.map.camera.and.time.stamp.ui.gpscamera.CameraActivity
import com.gps.map.camera.and.time.stamp.ui.language.LanguageActivity
import com.gps.map.camera.and.time.stamp.ui.earthview.EarthViewActivity
import com.gps.map.camera.and.time.stamp.ui.gpsvideo.GpsVideoActivity
import com.gps.map.camera.and.time.stamp.ui.gallery.PhotoGalleryActivity
import com.gps.map.camera.and.time.stamp.ui.photogrid.PhotoGridActivity
import com.gps.map.camera.and.time.stamp.ui.stamptemplate.StampTemplateActivity
import com.gps.map.camera.and.time.stamp.ui.livevideo.LiveVideoActivity
import com.gps.map.camera.and.time.stamp.ui.streetview.StreetViewActivity
import com.gps.map.camera.and.time.stamp.ui.mapview.MapViewActivity
import com.gps.map.camera.and.time.stamp.ui.measurement.AreaMeasurementActivity
import com.gps.map.camera.and.time.stamp.ui.location.LocationActivity
import com.gps.map.camera.and.time.stamp.ui.route.RoutePlanActivity
import com.gps.map.camera.and.time.stamp.ui.onboarding.OnBoardingActivity
import com.gps.map.camera.and.time.stamp.ui.permissions.AppPermissionsActivity
import com.gps.map.camera.and.time.stamp.utils.location.LocationDisabledDialog
import com.gps.map.camera.and.time.stamp.ui.splash.SplashActivity
import com.gps.map.camera.and.time.stamp.ui.uninstall.ConfirmUninstallActivity
import com.gps.map.camera.and.time.stamp.ui.welcome.WelcomeActivity
import com.gps.map.camera.and.time.stamp.widget.WidgetFlow
import kotlin.jvm.java

object Routes {
    private fun Activity.launch(target: Class<*>, bundle: Bundle? = null) { startActivity(Intent(this, target).apply { putExtra(
        AppConstants.KEY_TRACKING_SCREEN_FROM, this@launch::class.java.simpleName); bundle?.let(::putExtras) }) }
    fun startMainActivity(fromActivity: Activity) {
        fromActivity.launch(MainActivity::class.java)
    }
    fun startOnBoardingActivity(fromActivity: Activity) = fromActivity.launch(OnBoardingActivity::class.java)
    fun startAppPermissionsActivity(fromActivity: Activity, fromOnboarding: Boolean = false) =
        fromActivity.launch(AppPermissionsActivity::class.java, Bundle().apply {
            putBoolean(AppPermissionsActivity.EXTRA_FROM_ONBOARDING, fromOnboarding)
        })
    fun startLanguageActivity(fromActivity: Activity, bundle: Bundle?) = fromActivity.launch(
        LanguageActivity::class.java, bundle)
    fun startSplashActivity(fromActivity: Activity) = fromActivity.launch(SplashActivity::class.java)
    fun startWidgetFlowActivity(fromActivity: Activity, widgetType: String) {
        fromActivity.launch(
            SplashActivity::class.java,
            Bundle().apply {
                putString(WidgetFlow.EXTRA_WIDGET_TYPE, widgetType)
                putBoolean(WidgetFlow.EXTRA_FROM_DEVICE_WIDGET, false)
            }
        )
    }
    fun startConfirmUninstallActivity(fromActivity: Activity) = fromActivity.launch(
        ConfirmUninstallActivity::class.java)
    fun startWelcomeActivity(fromActivity: Activity) = fromActivity.launch(WelcomeActivity::class.java)
    fun startEarthViewActivity(fromActivity: Activity) = fromActivity.launchLocationFeature(EarthViewActivity::class.java)
    fun startStreetViewActivity(fromActivity: Activity) = fromActivity.launchLocationFeature(StreetViewActivity::class.java)
    fun startMapViewActivity(fromActivity: Activity) = fromActivity.launchLocationFeature(MapViewActivity::class.java)
    fun startAreaMeasurementActivity(fromActivity: Activity) =
        fromActivity.launchLocationFeature(AreaMeasurementActivity::class.java)

    fun startRoutePlanActivity(fromActivity: Activity) =
        fromActivity.launchLocationFeature(RoutePlanActivity::class.java)

    fun startLocationActivity(fromActivity: Activity) =
        fromActivity.launchLocationFeature(LocationActivity::class.java)

    fun startCameraActivity(fromActivity: Activity) =
        fromActivity.launchCameraFeature(CameraActivity::class.java)

    fun startToolsCameraActivity(fromActivity: Activity) =
        fromActivity.launchCameraFeature(
            CameraActivity::class.java,
            Bundle().apply { putBoolean(CameraActivity.EXTRA_TOOLS_CAMERA, true) }
        )

    fun startGpsVideoActivity(fromActivity: Activity) =
        fromActivity.launchCameraFeature(GpsVideoActivity::class.java)

    fun startPhotoGridActivity(fromActivity: Activity) =
        fromActivity.launch(PhotoGridActivity::class.java)

    fun startPhotoGalleryActivity(fromActivity: Activity) =
        fromActivity.launch(PhotoGalleryActivity::class.java)

    fun startStampTemplateActivity(fromActivity: Activity) =
        fromActivity.launch(StampTemplateActivity::class.java)

    fun startLiveVideoActivity(fromActivity: Activity) =
        fromActivity.launch(LiveVideoActivity::class.java)

    fun startWidgetTargetActivity(fromActivity: Activity, widgetType: String): Boolean {
        val target = when (widgetType) {
            WidgetFlow.LIVE_GPS -> {
                if (LocationDisabledDialog.showIfLocationDisabled(fromActivity)) return false
                MapViewActivity::class.java
            }
            WidgetFlow.WORLD_VIEW -> {
                if (LocationDisabledDialog.showIfLocationDisabled(fromActivity)) return false
                EarthViewActivity::class.java
            }
            WidgetFlow.TRENDING_VIEW -> LiveVideoActivity::class.java
            else -> return false
        }

        val targetIntent = Intent(fromActivity, target)
        val fromDeviceWidget = fromActivity.intent.getBooleanExtra(
            WidgetFlow.EXTRA_FROM_DEVICE_WIDGET,
            false,
        )

        if (fromDeviceWidget && (fromActivity is SplashActivity || fromActivity is WelcomeActivity)) {
            // A launcher tap starts Splash/Welcome in a task that has no Home
            // activity underneath it. Put Home below the selected feature so
            // Back returns inside the app instead of returning to the launcher.
            fromActivity.startActivities(
                arrayOf(
                    Intent(fromActivity, MainActivity::class.java),
                    targetIntent,
                )
            )
            fromActivity.finish()
        } else {
            // In-app widget previews keep the normal MainActivity back stack.
            fromActivity.startActivity(targetIntent)
        }
        return true
    }

    fun startShortcutTargetActivity(fromActivity: Activity, shortcutAction: String): Boolean {
        val target = when (shortcutAction) {
            AppConstants.ACTION_OPEN_GPS_CAMERA -> {
                if (LocationDisabledDialog.showIfCameraAccessDisabled(fromActivity)) return false
                if (LocationDisabledDialog.showIfLocationDisabled(fromActivity)) return false
                CameraActivity::class.java
            }
            AppConstants.ACTION_OPEN_EARTH_VIEW -> {
                if (LocationDisabledDialog.showIfLocationDisabled(fromActivity)) return false
                EarthViewActivity::class.java
            }
            else -> return false
        }

        // The shortcut starts Welcome as the task root. Add Home underneath
        // the selected feature so Back returns to the app instead of the launcher.
        fromActivity.startActivities(
            arrayOf(
                Intent(fromActivity, MainActivity::class.java),
                Intent(fromActivity, target),
            )
        )
        fromActivity.finish()
        return true
    }

    private fun Activity.launchLocationFeature(target: Class<*>) {
        if (LocationDisabledDialog.showIfLocationDisabled(this)) return
        launch(target)
    }

    private fun Activity.launchCameraFeature(target: Class<*>, bundle: Bundle? = null) {
        if (LocationDisabledDialog.showIfCameraAccessDisabled(this)) return
        if (LocationDisabledDialog.showIfLocationDisabled(this)) return
        launch(target, bundle)
    }

}
