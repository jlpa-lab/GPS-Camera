package com.gps.map.camera.and.time.stamp.ui.theme

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import com.gps.map.camera.and.time.stamp.pref.AppSharedPreferencesApp
import com.gps.map.camera.and.time.stamp.ui.settings.AppearanceOption

/** Applies the saved appearance before an activity creates its views. */
object ThemeManager {
    fun apply(context: Context, appearance: AppearanceOption) {
        AppSharedPreferencesApp(context.applicationContext).appearanceMode = appearance.key
        applyNightMode(appearance)
    }

    fun initialize(context: Context) {
        val preferences = AppSharedPreferencesApp(context.applicationContext)
        // Restore the user's saved choice before the first activity creates
        // its views. Invalid/legacy values safely fall back to Dark.
        val appearance = AppearanceOption.fromKey(preferences.appearanceMode)
        if (preferences.appearanceMode != appearance.key) {
            preferences.appearanceMode = appearance.key
        }
        applyNightMode(appearance)
    }

    private fun applyNightMode(appearance: AppearanceOption) {
        val mode = when (appearance) {
            AppearanceOption.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            AppearanceOption.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            AppearanceOption.DARK -> AppCompatDelegate.MODE_NIGHT_YES
        }
        if (AppCompatDelegate.getDefaultNightMode() != mode) {
            AppCompatDelegate.setDefaultNightMode(mode)
        }
    }
}
