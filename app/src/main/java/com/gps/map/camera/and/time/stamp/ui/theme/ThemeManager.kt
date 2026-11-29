package com.gps.map.camera.and.time.stamp.ui.theme

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import com.gps.map.camera.and.time.stamp.pref.AppSharedPreferencesApp
import com.gps.map.camera.and.time.stamp.ui.settings.AppearanceOption

/** Applies the saved appearance before an activity creates its views. */
object ThemeManager {
    fun apply(context: Context, appearance: AppearanceOption) {
        AppSharedPreferencesApp(context.applicationContext).appearanceMode = appearance.key
        val mode = when (appearance) {
            AppearanceOption.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            AppearanceOption.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            AppearanceOption.DARK -> AppCompatDelegate.MODE_NIGHT_YES
        }
        AppCompatDelegate.setDefaultNightMode(mode)
    }

    fun initialize(context: Context) {
        val preferences = AppSharedPreferencesApp(context.applicationContext)
        // Only the dark theme is currently supported. Normalize older saved
        // System/Light selections so the Settings screen and the actual app
        // theme stay consistent.
        val appearance = AppearanceOption.DARK
        if (preferences.appearanceMode != appearance.key) {
            preferences.appearanceMode = appearance.key
        }
        val mode = when (appearance) {
            AppearanceOption.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            AppearanceOption.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            AppearanceOption.DARK -> AppCompatDelegate.MODE_NIGHT_YES
        }
        AppCompatDelegate.setDefaultNightMode(mode)
    }
}
