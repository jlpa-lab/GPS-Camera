package com.gps.map.camera.and.time.stamp.widget

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.Log
import com.gps.map.camera.and.time.stamp.GlobalApplication
import com.gps.map.camera.and.time.stamp.app.ResumeAdsEntryRule
import com.gps.map.camera.and.time.stamp.ui.rating.RateAppManager
import com.gps.map.camera.and.time.stamp.ui.splash.SplashActivity
import com.gps.map.camera.and.time.stamp.ui.welcome.WelcomeActivity

/** Routes a launcher-widget tap based on the app state at tap time. */
class WidgetEntryActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        try {
            RateAppManager.activatePendingWidgetTrigger(this)
            val currentActivity = GlobalApplication.currentActivity
            val isAppInBackground = currentActivity != null &&
                    currentActivity !== this &&
                    !currentActivity.isFinishing &&
                    !currentActivity.isDestroyed
            val entryActivity = if (isAppInBackground) {
                ResumeAdsEntryRule.suppressNextResume()
                WelcomeActivity::class.java
            } else {
                SplashActivity::class.java
            }

            startActivity(Intent(this, entryActivity).apply {
                putExtra(WidgetFlow.EXTRA_WIDGET_TYPE, intent.getStringExtra(WidgetFlow.EXTRA_WIDGET_TYPE))
                putExtra(WidgetFlow.EXTRA_FROM_DEVICE_WIDGET, true)
            })
        } catch (error: Exception) {
            // A launcher can deliver a stale PendingIntent after an app
            // update. Fall back to a normal splash instead of leaving the
            // launcher tap looking like an app crash.
            Log.e("WidgetEntry", "Could not route widget tap", error)
            runCatching { startActivity(Intent(this, SplashActivity::class.java)) }
        } finally {
            finish()
        }
    }
}
