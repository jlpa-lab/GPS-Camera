package com.gps.map.camera.and.time.stamp.ui.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.fragment.app.Fragment
import com.gps.map.camera.and.time.stamp.MainActivity
import com.gps.map.camera.and.time.stamp.R
import com.gps.map.camera.and.time.stamp.ads.AdsManager
import com.gps.map.camera.and.time.stamp.utils.Routes
import com.gps.map.camera.and.time.stamp.widget.WidgetFlow

class WidgetFragment : Fragment(R.layout.fragment_widget) {

    private var widgetPinRequestInFlight = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        AdsManager.loadInterHome(requireActivity(), ignoreLimit = true)
        AdsManager.loadInterBack(requireActivity(), ignoreLimit = true)

        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                AdsManager.showInterHomeBack(requireActivity(), onAction = { _ ->
                    requireActivity().finish()
                })
            }
        })
        view.findViewById<View>(R.id.widget_live_gps_card).setOnClickListener {
            handleWidgetTap(WidgetFlow.LIVE_GPS)
        }
        view.findViewById<View>(R.id.widget_world_card).setOnClickListener {
            handleWidgetTap(WidgetFlow.WORLD_VIEW)
        }
        view.findViewById<View>(R.id.widget_trending_card).setOnClickListener {
            handleWidgetTap(WidgetFlow.TRENDING_VIEW)
        }
    }

    override fun onResume() {
        super.onResume()
        // requestPinAppWidget does not report a cancelled picker through its
        // callback. Clearing this guard when the picker returns lets the user
        // tap a card again without reopening the picker automatically.
        widgetPinRequestInFlight = false
    }

    private fun handleWidgetTap(widgetType: String) {
        val activity = requireActivity()
        if (WidgetFlow.isAdded(activity, widgetType)) {
            openWidgetFeature(widgetType)
            return
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            showWidgetUnavailable()
            return
        }

        val manager = AppWidgetManager.getInstance(activity)
        val provider = WidgetFlow.providerComponent(activity, widgetType)
        if (provider == null || !manager.isRequestPinAppWidgetSupported) {
            showWidgetUnavailable()
            return
        }
        if (widgetPinRequestInFlight) return

        val callbackIntent = Intent(activity, MainActivity::class.java).apply {
            putExtra(WidgetFlow.EXTRA_WIDGET_TYPE, widgetType)
            putExtra(WidgetFlow.EXTRA_WIDGET_PIN_CALLBACK, true)
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val callback = PendingIntent.getActivity(
            activity,
            widgetType.hashCode(),
            callbackIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        widgetPinRequestInFlight = manager.requestPinAppWidget(provider, null, callback)
        if (!widgetPinRequestInFlight) showWidgetUnavailable()
    }

    private fun openWidgetFeature(widgetType: String) {
        when (widgetType) {
            WidgetFlow.LIVE_GPS -> Routes.startMapViewActivity(requireActivity())
            WidgetFlow.WORLD_VIEW -> Routes.startEarthViewActivity(requireActivity())
            WidgetFlow.TRENDING_VIEW -> Routes.startLiveVideoActivity(requireActivity())
        }
    }

    private fun showWidgetUnavailable() {
        Toast.makeText(requireContext(), R.string.widget_add_unavailable, Toast.LENGTH_SHORT).show()
    }

}
