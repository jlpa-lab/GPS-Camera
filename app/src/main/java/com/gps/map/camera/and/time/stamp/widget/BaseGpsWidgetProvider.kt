package com.gps.map.camera.and.time.stamp.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Location
import android.net.Uri
import android.os.SystemClock
import android.widget.RemoteViews
import com.gps.map.camera.and.time.stamp.R
import com.gps.map.camera.and.time.stamp.utils.location.GpsLocationProvider
import java.net.HttpURLConnection
import java.net.URL

/** Shared RemoteViews implementation for the launcher widgets shown by the Widget tab. */
abstract class BaseGpsWidgetProvider : AppWidgetProvider() {

    protected abstract val widgetLayout: Int
    protected abstract val widgetTitle: Int
    protected abstract val widgetImage: Int
    protected abstract val widgetType: String

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { widgetId ->
            updateWidget(context, manager, widgetId)
        }

        if (this is LiveGpsWidgetProvider) {
            scheduleLiveLocationRefresh(context)
            refreshLiveLocation(context, manager, ids)
        }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        if (this is LiveGpsWidgetProvider) scheduleLiveLocationRefresh(context)
    }

    override fun onDisabled(context: Context) {
        if (this is LiveGpsWidgetProvider) cancelLiveLocationRefresh(context)
        super.onDisabled(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (this is LiveGpsWidgetProvider && intent.action == ACTION_REFRESH_LIVE_GPS) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = currentWidgetIds(context)
            if (ids.isNotEmpty()) onUpdate(context, manager, ids)
        }
    }

    protected fun updateWidget(
        context: Context,
        manager: AppWidgetManager,
        widgetId: Int,
        locationText: String? = null,
        mapBitmap: Bitmap? = null
    ) {
        val views = RemoteViews(context.packageName, widgetLayout).apply {
            if (widgetType != WidgetFlow.LIVE_GPS) {
                setTextViewText(R.id.widget_title, context.getString(widgetTitle))
            }
            if (mapBitmap != null) {
                setImageViewBitmap(R.id.widget_image, mapBitmap)
            } else {
                setImageViewResource(R.id.widget_image, widgetImage)
            }
            locationText?.let { setTextViewText(R.id.widget_location, it) }

            // Decide between cold-start Splash and background Welcome Back at
            // the moment the user taps, not when the widget is refreshed.
            val action = Intent(context, WidgetEntryActivity::class.java).apply {
                putExtra(WidgetFlow.EXTRA_WIDGET_TYPE, widgetType)
                putExtra(WidgetFlow.EXTRA_FROM_DEVICE_WIDGET, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                widgetId,
                action,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            setOnClickPendingIntent(R.id.widget_root, pendingIntent)
            setOnClickPendingIntent(R.id.widget_action, pendingIntent)
        }
        manager.updateAppWidget(widgetId, views)
    }

    private fun refreshLiveLocation(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray
    ) {
        if (ids.isEmpty()) return
        val provider = GpsLocationProvider(context)
        if (!provider.hasPermission()) return

        provider.findCurrentLocation(
            onSuccess = { location ->
                provider.reverseGeocode(location) { locality ->
                    val label = locality ?: formatCoordinates(location)
                    Thread {
                        val mapBitmap = downloadLiveMap(context, location)
                        ids.forEach { widgetId ->
                            updateWidget(context, manager, widgetId, label, mapBitmap)
                        }
                    }.start()
                }
            },
            onFailure = { }
        )
    }

    private fun downloadLiveMap(context: Context, location: Location): Bitmap? {
        val key = runCatching {
            context.packageManager
                .getApplicationInfo(context.packageName, PackageManager.GET_META_DATA)
                .metaData
                ?.getString("com.google.android.geo.API_KEY")
                .orEmpty()
        }.getOrDefault("").trim()
        if (key.isBlank() || key.startsWith("${'$'}{")) return null

        val url = Uri.Builder()
            .scheme("https")
            .authority("maps.googleapis.com")
            .path("maps/api/staticmap")
            .appendQueryParameter("center", "${location.latitude},${location.longitude}")
            .appendQueryParameter("zoom", "15")
            .appendQueryParameter("size", "600x420")
            .appendQueryParameter("scale", "1")
            .appendQueryParameter("maptype", "roadmap")
            .appendQueryParameter("key", key)
            .build()

        val connection = (URL(url.toString()).openConnection() as? HttpURLConnection) ?: return null
        return try {
            connection.connectTimeout = 7_000
            connection.readTimeout = 7_000
            connection.doInput = true
            connection.connect()
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.use(BitmapFactory::decodeStream)
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }

    private fun scheduleLiveLocationRefresh(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        alarmManager.setInexactRepeating(
            AlarmManager.ELAPSED_REALTIME,
            SystemClock.elapsedRealtime() + LIVE_REFRESH_INTERVAL_MS,
            LIVE_REFRESH_INTERVAL_MS,
            refreshPendingIntent(context)
        )
    }

    private fun cancelLiveLocationRefresh(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        alarmManager.cancel(refreshPendingIntent(context))
    }

    private fun refreshPendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        widgetType.hashCode(),
        Intent(context, javaClass).setAction(ACTION_REFRESH_LIVE_GPS),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun formatCoordinates(location: Location): String =
        "%.4f°, %.4f°".format(location.latitude, location.longitude)

    protected fun currentWidgetIds(context: Context): IntArray =
        AppWidgetManager.getInstance(context).getAppWidgetIds(
            ComponentName(context, javaClass)
        )

    private companion object {
        const val ACTION_REFRESH_LIVE_GPS =
            "com.gps.map.camera.and.time.stamp.widget.ACTION_REFRESH_LIVE_GPS"
        const val LIVE_REFRESH_INTERVAL_MS = 15 * 60 * 1000L
    }
}

class LiveGpsWidgetProvider : BaseGpsWidgetProvider() {
    override val widgetLayout = R.layout.appwidget_live_gps
    override val widgetImage = R.drawable.home_map_view
    override val widgetType = WidgetFlow.LIVE_GPS
    override val widgetTitle = R.string.widget_live_gps
}

class WorldViewWidgetProvider : BaseGpsWidgetProvider() {
    override val widgetLayout = R.layout.appwidget_world_view
    override val widgetTitle = R.string.widget_world_view
    override val widgetImage = R.drawable.home_earth_view
    override val widgetType = WidgetFlow.WORLD_VIEW
}

class TrendingViewWidgetProvider : BaseGpsWidgetProvider() {
    override val widgetLayout = R.layout.appwidget_trending_view
    override val widgetTitle = R.string.widget_trending_view
    override val widgetImage = R.drawable.ic_live_video
    override val widgetType = WidgetFlow.TRENDING_VIEW
}
