package com.gps.map.camera.and.time.stamp.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context

/** Shared identifiers and launcher-widget state used by the in-app and launcher flows. */
object WidgetFlow {
    const val LIVE_GPS = "live_gps"
    const val WORLD_VIEW = "world_view"
    const val TRENDING_VIEW = "trending_view"

    const val EXTRA_WIDGET_TYPE = "extra_widget_type"
    const val EXTRA_FROM_DEVICE_WIDGET = "extra_from_device_widget"
    const val EXTRA_WIDGET_PIN_CALLBACK = "extra_widget_pin_callback"

    fun providerComponent(context: Context, widgetType: String): ComponentName? = when (widgetType) {
        LIVE_GPS -> ComponentName(context, LiveGpsWidgetProvider::class.java)
        WORLD_VIEW -> ComponentName(context, WorldViewWidgetProvider::class.java)
        TRENDING_VIEW -> ComponentName(context, TrendingViewWidgetProvider::class.java)
        else -> null
    }

    fun isAdded(context: Context, widgetType: String): Boolean {
        val component = providerComponent(context, widgetType) ?: return false
        return AppWidgetManager.getInstance(context).getAppWidgetIds(component).isNotEmpty()
    }
}
