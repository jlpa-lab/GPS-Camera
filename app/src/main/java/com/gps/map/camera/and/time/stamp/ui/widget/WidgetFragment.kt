package com.gps.map.camera.and.time.stamp.ui.widget

import android.app.Dialog
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.gps.map.camera.and.time.stamp.MainActivity
import com.gps.map.camera.and.time.stamp.R
import com.gps.map.camera.and.time.stamp.ads.AdsManager
import com.gps.map.camera.and.time.stamp.utils.Routes
import com.gps.map.camera.and.time.stamp.widget.WidgetFlow

class WidgetFragment : Fragment(R.layout.fragment_widget) {

    private var widgetPinRequestInFlight = false

    private val widgetPreviews = listOf(
        WidgetPreview(
            WidgetFlow.LIVE_GPS,
            R.string.widget_live_gps,
            R.string.widget_live_gps_description,
            R.drawable.home_map_view,
        ),
        WidgetPreview(
            WidgetFlow.WORLD_VIEW,
            R.string.widget_world_view,
            R.string.widget_world_view_description,
            R.drawable.home_earth_view,
        ),
        WidgetPreview(
            WidgetFlow.TRENDING_VIEW,
            R.string.widget_trending_view,
            R.string.widget_trending_view_description,
            R.drawable.ic_live_video,
        ),
    )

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
            showWidgetCarousel(WidgetFlow.LIVE_GPS)
        }
        view.findViewById<View>(R.id.widget_world_card).setOnClickListener {
            showWidgetCarousel(WidgetFlow.WORLD_VIEW)
        }
        view.findViewById<View>(R.id.widget_trending_card).setOnClickListener {
            showWidgetCarousel(WidgetFlow.TRENDING_VIEW)
        }
        view.findViewById<View>(R.id.widget_live_add_button).setOnClickListener {
            showWidgetCarousel(WidgetFlow.LIVE_GPS)
        }
        view.findViewById<View>(R.id.widget_world_add_button).setOnClickListener {
            showWidgetCarousel(WidgetFlow.WORLD_VIEW)
        }
        view.findViewById<View>(R.id.widget_trending_add_button).setOnClickListener {
            showWidgetCarousel(WidgetFlow.TRENDING_VIEW)
        }
        view.findViewById<View>(R.id.widget_live_view_button).setOnClickListener {
            openWidgetFeature(WidgetFlow.LIVE_GPS)
        }
        view.findViewById<View>(R.id.widget_world_view_button).setOnClickListener {
            openWidgetFeature(WidgetFlow.WORLD_VIEW)
        }
        view.findViewById<View>(R.id.widget_trending_view_button).setOnClickListener {
            openWidgetFeature(WidgetFlow.TRENDING_VIEW)
        }
        val row = view.findViewById<View>(R.id.widget_small_cards_row)
        row.post {
            // Measure the row after the ScrollView has laid it out. Using the
            // fragment width during the first pass could return 0 and shrink
            // both preview cards to a single pixel.
            val availableWidth = row.width
                .takeIf { it > 0 }
                ?: (resources.displayMetrics.widthPixels - dp(row, 40))
            val cardWidth = ((availableWidth - dp(row, 10)) / 2)
                .coerceAtLeast(dp(row, 160))
            // World and Trending are portrait 3x4 widgets, so keep the
            // in-app cards at the same 3:4 ratio as their launcher widgets.
            val cardHeight = cardWidth * 4 / 3
            row.layoutParams = row.layoutParams.apply { height = cardHeight }
            // Keep the image and footer proportional as the card grows; a
            // fixed image height leaves an oversized blank area above the
            // title on taller 3:4 cards.
            val imageHeight = (cardHeight - dp(row, 70)).coerceAtLeast(dp(row, 112))
            listOf(R.id.widget_world_image, R.id.widget_trending_image).forEach { imageId ->
                row.findViewById<View>(imageId)?.layoutParams =
                    row.findViewById<View>(imageId)?.layoutParams?.apply {
                        height = imageHeight
                    }
            }
            row.requestLayout()
        }
    }

    override fun onResume() {
        super.onResume()
        // requestPinAppWidget does not report a cancelled picker through its
        // callback. Clear this guard when the picker returns so the user can
        // open the carousel and try another widget again.
        widgetPinRequestInFlight = false
    }

    private fun showWidgetCarousel(initialWidgetType: String) {
        if (WidgetFlow.isAdded(requireContext(), initialWidgetType)) {
            showWidgetAlreadyAdded()
            return
        }
        val dialog = Dialog(requireContext())
        dialog.setContentView(R.layout.dialog_widget_carousel)
        dialog.setCanceledOnTouchOutside(true)

        val pager = dialog.findViewById<ViewPager2>(R.id.widget_carousel)
        pager.adapter = WidgetPreviewAdapter(
            previews = widgetPreviews,
            onAdd = { widgetType ->
                dialog.dismiss()
                requestWidgetPin(widgetType)
            },
            onView = { widgetType ->
                dialog.dismiss()
                openWidgetFeature(widgetType)
            },
        )
        pager.offscreenPageLimit = widgetPreviews.size
        pager.setCurrentItem(
            widgetPreviews.indexOfFirst { it.type == initialWidgetType }.coerceAtLeast(0),
            false,
        )
        val indicators = listOf(
            dialog.findViewById<TextView>(R.id.widget_carousel_dot_live),
            dialog.findViewById<TextView>(R.id.widget_carousel_dot_world),
            dialog.findViewById<TextView>(R.id.widget_carousel_dot_trending),
        )
        fun updateCarouselIndicator(position: Int) {
            indicators.forEachIndexed { index, indicator ->
                indicator.setTextColor(
                    ContextCompat.getColor(
                        requireContext(),
                        if (index == position) R.color.home_accent else R.color.secondary_text_color,
                    )
                )
            }
        }
        val pageChangeCallback = object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                updateCarouselIndicator(position)
            }
        }
        pager.registerOnPageChangeCallback(pageChangeCallback)
        updateCarouselIndicator(pager.currentItem)
        dialog.findViewById<View>(R.id.widget_dialog_close).setOnClickListener {
            dialog.dismiss()
        }
        dialog.setOnDismissListener {
            pager.unregisterOnPageChangeCallback(pageChangeCallback)
        }

        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setLayout(
                (resources.displayMetrics.widthPixels * 0.92f).toInt(),
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
        }
    }

    private fun requestWidgetPin(widgetType: String) {
        val activity = requireActivity()
        if (WidgetFlow.isAdded(activity, widgetType)) {
            showWidgetAlreadyAdded()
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
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        widgetPinRequestInFlight = manager.requestPinAppWidget(provider, null, callback)
        if (!widgetPinRequestInFlight) showWidgetUnavailable()
    }

    private fun openWidgetFeature(widgetType: String) {
        if (!Routes.startWidgetTargetActivity(requireActivity(), widgetType)) {
            showWidgetUnavailable()
        }
    }

    private fun showWidgetUnavailable() {
        Toast.makeText(requireContext(), R.string.widget_add_unavailable, Toast.LENGTH_SHORT).show()
    }

    private fun showWidgetAlreadyAdded() {
        Toast.makeText(requireContext(), R.string.widget_already_added, Toast.LENGTH_SHORT).show()
    }

    private fun dp(view: View, value: Int): Int =
        (value * view.resources.displayMetrics.density).toInt()

    private data class WidgetPreview(
        val type: String,
        val titleRes: Int,
        val descriptionRes: Int,
        val imageRes: Int,
    )

    private class WidgetPreviewAdapter(
        private val previews: List<WidgetPreview>,
        private val onAdd: (String) -> Unit,
        private val onView: (String) -> Unit,
    ) : RecyclerView.Adapter<WidgetPreviewAdapter.PreviewViewHolder>() {

        override fun getItemViewType(position: Int): Int = position

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PreviewViewHolder =
            LayoutInflater.from(parent.context).inflate(
                when (viewType) {
                    0 -> R.layout.appwidget_live_gps
                    1 -> R.layout.appwidget_world_view
                    else -> R.layout.appwidget_trending_view
                },
                parent,
                false,
            ).let { surface ->
                PreviewViewHolder(
                    FrameLayout(parent.context).apply {
                        // ViewPager2 requires every page root to fill the pager.
                        // The visual card is sized inside this full-page wrapper.
                        layoutParams = RecyclerView.LayoutParams(
                            RecyclerView.LayoutParams.MATCH_PARENT,
                            RecyclerView.LayoutParams.MATCH_PARENT,
                        )
                        clipChildren = false
                        clipToPadding = false
                        addView(
                            surface,
                            FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                Gravity.CENTER,
                            ),
                        )
                    },
                    surface,
                )
            }

        override fun onBindViewHolder(holder: PreviewViewHolder, position: Int) {
            val preview = previews[position]
            holder.bind(preview, onAdd, onView)
        }

        override fun getItemCount(): Int = previews.size

        class PreviewViewHolder(itemView: View, private val surface: View) : RecyclerView.ViewHolder(itemView) {
            fun bind(
                preview: WidgetPreview,
                onAdd: (String) -> Unit,
                onView: (String) -> Unit,
            ) {
                itemView.post {
                    val pager = itemView.parent as? View ?: return@post
                    val availableWidth = (pager.width - dp(itemView, 8)).coerceAtLeast(1)
                    val isWideWidget = preview.type == WidgetFlow.LIVE_GPS
                    val surfaceWidth = if (isWideWidget) {
                        availableWidth
                    } else {
                        minOf(availableWidth, dp(itemView, 260))
                    }
                    val surfaceHeight = if (isWideWidget) {
                        surfaceWidth * 3 / 4
                    } else {
                        surfaceWidth * 4 / 3
                    }
                    surface.layoutParams = surface.layoutParams.apply {
                        width = surfaceWidth
                        height = surfaceHeight
                    }
                    surface.translationX = 0f
                    surface.translationY = 0f
                }

                itemView.setOnClickListener { onAdd(preview.type) }
                itemView.findViewById<View>(R.id.widget_carousel_view)?.setOnClickListener {
                    onView(preview.type)
                }
            }

            private fun dp(view: View, value: Int): Int =
                (value * view.resources.displayMetrics.density).toInt()
        }
    }
}
