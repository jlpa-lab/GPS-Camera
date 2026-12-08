package com.gps.map.camera.and.time.stamp.ui.rating

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.gps.map.camera.and.time.stamp.pref.AppSharedPreferencesApp

/** Coordinates the one-per-session rate prompt and its automatic entry triggers. */
object RateAppManager {
    enum class EntryPoint { AUTOMATIC, SETTINGS }

    private enum class AutomaticTrigger {
        GPS_PHOTO_SAVED,
        TEMPLATE_SAVED,
        MAP_FEATURE_USED,
        AREA_MEASUREMENT_COMPLETED,
        WIDGET_ADDED
    }

    private var shownThisSession = false
    private var automaticTriggerPending = false
    private var automaticLaunchInProgress = false
    private var pendingTrigger: AutomaticTrigger? = null
    private var showWidgetTriggerOnBack = false
    private var widgetTargetReturnedToHome = false
    private var mapFeatureStartedAt: Long? = null
    private var mapFeatureInterstitialShown = false
    private var skipNextAutomaticTrigger = false

    fun markGpsPhotoSaved() = markAutomaticTrigger(AutomaticTrigger.GPS_PHOTO_SAVED)

    fun markTemplateSaved() = markAutomaticTrigger(AutomaticTrigger.TEMPLATE_SAVED)

    fun markAreaMeasurementCompleted() =
        markAutomaticTrigger(AutomaticTrigger.AREA_MEASUREMENT_COMPLETED)

    /** Called when the user enters Earth, Street, Live, or Map View. */
    fun beginMapFeatureSession(context: Context? = null) {
        mapFeatureStartedAt = SystemClock.elapsedRealtime()
        mapFeatureInterstitialShown = false
    }

    /** Marks the map feature after the user has spent at least 25 seconds in it. */
    fun completeMapFeatureSession() {
        val startedAt = mapFeatureStartedAt ?: return
        mapFeatureStartedAt = null
        val qualifies = SystemClock.elapsedRealtime() - startedAt >= MAP_FEATURE_MIN_DURATION_MS
        mapFeatureInterstitialShown = false
        if (qualifies) {
            markAutomaticTrigger(AutomaticTrigger.MAP_FEATURE_USED)
        }
    }

    /** Records that a widget was added; the trigger is armed on a widget tap. */
    fun markWidgetAdded(context: Context? = null) {
        if (context == null || AppSharedPreferencesApp(context).isRate || shownThisSession) return
        if (automaticTriggerPending || automaticLaunchInProgress) return
        context.getSharedPreferences(RATE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(PENDING_WIDGET_RATE, true)
            .apply()
    }

    fun markConnectionAdded() {
        markAutomaticTrigger(AutomaticTrigger.WIDGET_ADDED)
    }

    fun markGpsToolUsed() {
        markGpsPhotoSaved()
    }

    fun markNearbyUsed() {
        markAutomaticTrigger(AutomaticTrigger.MAP_FEATURE_USED)
    }

    private fun markAutomaticTrigger(trigger: AutomaticTrigger): Boolean {
        // The first eligible event wins for the current app session. This
        // prevents a burst of completed flows from stacking dialogs.
        if (skipNextAutomaticTrigger) {
            skipNextAutomaticTrigger = false
            return false
        }
        if (shownThisSession || automaticTriggerPending) return false
        pendingTrigger = trigger
        automaticTriggerPending = true
        automaticLaunchInProgress = false
        widgetTargetReturnedToHome = false
        return true
    }

    fun shouldShowAutomaticRateDialog(context: Context): Boolean {
        return !AppSharedPreferencesApp(context).isRate && !shownThisSession &&
            automaticTriggerPending && !automaticLaunchInProgress
    }

    /** Shows a pending prompt after the user returns from its feature screen. */
    fun maybeShowAutomaticRateDialog(activity: Activity): Boolean {
        if (showWidgetTriggerOnBack ||
            (pendingTrigger == AutomaticTrigger.WIDGET_ADDED && !widgetTargetReturnedToHome)
        ) return false
        if (!claimAutomaticRateDialog(activity)) return false
        return launchAutomaticRateDialog(activity)
    }

    /** Compatibility path for widget flows that finish through a Home back callback. */
    fun maybeShowAutomaticRateDialogOnBack(activity: Activity): Boolean {
        val widgetIsReadyForExit = showWidgetTriggerOnBack || widgetTargetReturnedToHome
        if (!widgetIsReadyForExit || !claimAutomaticRateDialog(activity)) return false
        return launchAutomaticRateDialog(activity)
    }

    /** Arms Trigger 5 only after the launcher widget actually opens the app. */
    fun activatePendingWidgetTrigger(context: Context) {
        if (AppSharedPreferencesApp(context).isRate || shownThisSession) return
        if (automaticTriggerPending) {
            if (pendingTrigger == AutomaticTrigger.WIDGET_ADDED) {
                showWidgetTriggerOnBack = true
                widgetTargetReturnedToHome = false
            }
            return
        }

        val pending = context.getSharedPreferences(RATE_PREFS, Context.MODE_PRIVATE)
            .getBoolean(PENDING_WIDGET_RATE, false)
        if (!pending) return

        pendingTrigger = AutomaticTrigger.WIDGET_ADDED
        automaticTriggerPending = true
        automaticLaunchInProgress = false
        showWidgetTriggerOnBack = true
        widgetTargetReturnedToHome = false
        clearPersistedWidgetTrigger(context)
    }

    /** Marks the widget target as completed; Home waits for the device Back. */
    fun prepareWidgetTriggerForHome() {
        if (showWidgetTriggerOnBack && automaticTriggerPending) {
            showWidgetTriggerOnBack = false
            widgetTargetReturnedToHome = true
        }
    }

    private fun launchAutomaticRateDialog(activity: Activity): Boolean {
        return try {
            activity.startActivity(Intent(activity, RateAppActivity::class.java).apply {
                putExtra(RateAppActivity.EXTRA_ENTRY_POINT, EntryPoint.AUTOMATIC.name)
            })
            activity.overridePendingTransition(0, 0)
            true
        } catch (_: Exception) {
            cancelAutomaticRateDialogClaim()
            false
        }
    }

    /** Claims the first automatic prompt before starting its Activity. */
    fun claimAutomaticRateDialog(context: Context): Boolean {
        if (AppSharedPreferencesApp(context).isRate || shownThisSession ||
            !automaticTriggerPending || automaticLaunchInProgress
        ) return false
        automaticLaunchInProgress = true
        return true
    }

    fun canOpenSettingsRateDialog(context: Context): Boolean =
        !AppSharedPreferencesApp(context).isRate

    fun hasShownThisSession(): Boolean = shownThisSession

    /** Atomically claims the dialog so duplicate activity resumes cannot show it twice. */
    fun beginRateDialog(context: Context, entryPoint: EntryPoint): Boolean {
        // Settings is independent from the automatic-trigger session limit.
        // Rated users still enter the activity so it can show the already-rated
        // confirmation instead of opening another rating form.
        if (entryPoint == EntryPoint.SETTINGS) {
            return true
        }
        if (AppSharedPreferencesApp(context).isRate) {
            automaticLaunchInProgress = false
            return false
        }
        if (shownThisSession) {
            automaticLaunchInProgress = false
            return false
        }
        if (entryPoint == EntryPoint.AUTOMATIC &&
            !automaticTriggerPending && !automaticLaunchInProgress
        ) return false

        shownThisSession = true
        automaticTriggerPending = false
        automaticLaunchInProgress = false
        pendingTrigger = null
        showWidgetTriggerOnBack = false
        widgetTargetReturnedToHome = false
        skipNextAutomaticTrigger = false
        clearPersistedWidgetTrigger(context)
        return true
    }

    fun onUserRated(context: Context) {
        AppSharedPreferencesApp(context).isRate = true
        shownThisSession = true
        automaticTriggerPending = false
        automaticLaunchInProgress = false
        pendingTrigger = null
        showWidgetTriggerOnBack = false
        widgetTargetReturnedToHome = false
        skipNextAutomaticTrigger = false
        clearPersistedWidgetTrigger(context)
    }

    fun onRateDialogDismissed(
        context: Context,
        entryPoint: EntryPoint,
    ) {
        // Dismissal blocks the prompt for this session, but is not persisted as Rated.
        if (entryPoint == EntryPoint.AUTOMATIC) {
            shownThisSession = true
            automaticTriggerPending = false
            automaticLaunchInProgress = false
            pendingTrigger = null
            showWidgetTriggerOnBack = false
            widgetTargetReturnedToHome = false
            skipNextAutomaticTrigger = false
            clearPersistedWidgetTrigger(context)
        }
    }

    /** Compatibility hook for feedback submission after a rating was selected. */
    fun onNegativeFeedbackSubmitted(context: Context? = null) {
        // Selecting a rating already marks the user as Rated. Keep this
        // method as a compatibility hook without undoing that state.
        if (context != null) clearPersistedWidgetTrigger(context)
    }

    fun cancelAutomaticRateDialogClaim() {
        automaticLaunchInProgress = false
    }

    /** Consume only the trigger that was followed by an interstitial. */
    fun skipAutomaticTriggerForInterstitial() {
        automaticTriggerPending = false
        automaticLaunchInProgress = false
        pendingTrigger = null
        showWidgetTriggerOnBack = false
        widgetTargetReturnedToHome = false
        skipNextAutomaticTrigger = false
        mapFeatureStartedAt = null
        mapFeatureInterstitialShown = false
    }

    private fun clearPersistedWidgetTrigger(context: Context) {
        context.getSharedPreferences(RATE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(PENDING_WIDGET_RATE)
            .apply()
    }

    private const val RATE_PREFS = "app_shared_preferences_app"
    private const val PENDING_WIDGET_RATE = "rate_pending_widget_added"
    private const val MAP_FEATURE_MIN_DURATION_MS = 25_000L
}
