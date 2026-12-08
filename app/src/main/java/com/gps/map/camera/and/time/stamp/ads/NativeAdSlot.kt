package com.gps.map.camera.and.time.stamp.ads

import android.view.View
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LiveData
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.ads.module.ads.wrapper.ApNativeAd
import com.facebook.shimmer.ShimmerFrameLayout
import com.google.android.gms.ads.nativead.NativeAdView
import com.gps.map.camera.and.time.stamp.R

/** Binds a preloaded native ad without tying the screen to a particular ad source. */
fun bindNativeAdSlot(
    activity: AppCompatActivity,
    root: View?,
    adLive: LiveData<ApNativeAd?>,
    loadingLive: LiveData<Boolean>,
    adContainerId: Int,
    shimmerId: Int = R.id.shimmer_native_small,
) {
    root ?: return
    val adContainer = root.findViewById<FrameLayout>(adContainerId) ?: return
    val shimmer = root.findViewById<ShimmerFrameLayout>(shimmerId) ?: return
    var pendingRender: Runnable? = null
    var disposed = false

    fun clearRenderedAd() {
        for (index in adContainer.childCount - 1 downTo 0) {
            (adContainer.getChildAt(index) as? NativeAdView)?.destroy()
        }
        adContainer.removeAllViews()
    }

    fun canRender(): Boolean = !disposed &&
        !activity.isFinishing &&
        !activity.isDestroyed &&
        activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
        root.isAttachedToWindow &&
        root.windowToken != null

    fun cancelPendingRender() {
        pendingRender?.let(root::removeCallbacks)
        pendingRender = null
    }

    fun hide() {
        cancelPendingRender()
        shimmer.stopShimmer()
        shimmer.visibility = View.GONE
        adContainer.visibility = View.GONE
        clearRenderedAd()
        root.visibility = View.GONE
    }

    fun showLoading() {
        pendingRender?.let(root::removeCallbacks)
        pendingRender = null
        root.visibility = View.VISIBLE
        adContainer.visibility = View.GONE
        shimmer.visibility = View.VISIBLE
        shimmer.startShimmer()
    }

    fun render(ad: ApNativeAd) {
        if (!canRender()) return
        showLoading()
        pendingRender = Runnable {
            pendingRender = null
            if (canRender()) {
                adContainer.visibility = View.VISIBLE
                populateNativeAdView(activity, ad, adContainer, shimmer)
            }
        }.also { root.postDelayed(it, 220L) }
    }

    activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
        override fun onPause(owner: LifecycleOwner) {
            // NativeAdView can install an internal global-layout listener that
            // attaches an overlay to the Activity window. Remove it before a
            // child Activity (for example Street View) loses its window token.
            cancelPendingRender()
            clearRenderedAd()
            shimmer.stopShimmer()
            root.visibility = View.GONE
        }

        override fun onResume(owner: LifecycleOwner) {
            when {
                adLive.value != null -> render(adLive.value!!)
                loadingLive.value == true -> showLoading()
                else -> hide()
            }
        }

        override fun onDestroy(owner: LifecycleOwner) {
            disposed = true
            cancelPendingRender()
            clearRenderedAd()
            shimmer.stopShimmer()
            root.visibility = View.GONE
            owner.lifecycle.removeObserver(this)
        }
    })

    when {
        adLive.value != null -> render(adLive.value!!)
        loadingLive.value == true -> showLoading()
        else -> hide()
    }

    loadingLive.observe(activity) { loading ->
        if (loading && adLive.value == null) showLoading()
        else if (!loading && adLive.value == null) hide()
    }
    adLive.observe(activity) { ad ->
        if (ad != null) render(ad)
        else if (loadingLive.value != true) hide()
    }
}
