package com.gps.map.camera.and.time.stamp.widget

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.Log
import com.gps.map.camera.and.time.stamp.GlobalApplication
import com.gps.map.camera.and.time.stamp.app.AppConstants
import com.gps.map.camera.and.time.stamp.app.ResumeAdsEntryRule
import com.gps.map.camera.and.time.stamp.ui.splash.SplashActivity
import com.gps.map.camera.and.time.stamp.ui.welcome.WelcomeActivity

/** Chooses the correct cold-start/background entry for a launcher shortcut. */
class ShortcutEntryActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        try {
            val currentActivity = GlobalApplication.currentActivity
            val appIsRunning = currentActivity != null &&
                currentActivity !== this &&
                !currentActivity.isFinishing &&
                !currentActivity.isDestroyed
            val entryActivity = if (appIsRunning) {
                ResumeAdsEntryRule.suppressNextResume()
                WelcomeActivity::class.java
            } else {
                SplashActivity::class.java
            }

            startActivity(Intent(this, entryActivity).apply {
                putExtra(
                    AppConstants.FROM_SHORTCUT,
                    intent.getStringExtra(AppConstants.FROM_SHORTCUT)
                )
            })
        } catch (error: Exception) {
            Log.e("ShortcutEntry", "Could not route shortcut", error)
            runCatching {
                startActivity(Intent(this, SplashActivity::class.java).apply {
                    putExtra(
                        AppConstants.FROM_SHORTCUT,
                        intent.getStringExtra(AppConstants.FROM_SHORTCUT)
                    )
                })
            }
        } finally {
            finish()
        }
    }
}
