package com.gps.map.camera.and.time.stamp.ui.gpsvideo

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.util.AttributeSet
import android.view.Surface
import android.view.TextureView
import android.widget.FrameLayout
import kotlin.math.min

/**
 * Texture-backed video player that keeps CameraX's portrait rotation visible
 * in the temporary preview as well as in the final saved-video screen.
 *
 * VideoView uses a SurfaceView, whose surface can ignore a view rotation on
 * some Samsung builds. TextureView is a normal transformable view, so the
 * landscape-coded CameraX frame can be rotated and centered reliably.
 */
class CenteredVideoView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr), TextureView.SurfaceTextureListener {

    private val textureView = TextureView(context).apply {
        isOpaque = false
        surfaceTextureListener = this@CenteredVideoView
    }
    private var mediaPlayer: MediaPlayer? = null
    private var videoUri: Uri? = null
    private var videoSurface: Surface? = null
    private var preparedListener: MediaPlayer.OnPreparedListener? = null
    private var completionListener: MediaPlayer.OnCompletionListener? = null
    private var errorListener: MediaPlayer.OnErrorListener? = null
    private var sourceWidth = 0
    private var sourceHeight = 0
    private var sourceRotation = 0

    init {
        clipChildren = false
        addView(
            textureView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )
    }

    fun setVideoURI(uri: Uri) {
        videoUri = uri
        releasePlayer()
        if (textureView.isAvailable) preparePlayer()
    }

    fun setOnPreparedListener(listener: MediaPlayer.OnPreparedListener?) {
        preparedListener = listener
    }

    fun setOnCompletionListener(listener: MediaPlayer.OnCompletionListener?) {
        completionListener = listener
    }

    fun setOnErrorListener(listener: MediaPlayer.OnErrorListener?) {
        errorListener = listener
    }

    fun start() {
        mediaPlayer?.start()
    }

    fun pause() {
        mediaPlayer?.pause()
    }

    fun stopPlayback() {
        releasePlayer()
        videoUri = null
        sourceWidth = 0
        sourceHeight = 0
        sourceRotation = 0
        this.rotation = 0f
        requestLayout()
    }

    val isPlaying: Boolean
        get() = mediaPlayer?.isPlaying == true

    val currentPosition: Int
        get() = mediaPlayer?.currentPosition ?: 0

    val duration: Int
        get() = mediaPlayer?.duration ?: 0

    fun setVideoSize(width: Int, height: Int, rotation: Int = 0) {
        sourceWidth = width
        sourceHeight = height
        sourceRotation = ((rotation % 360) + 360) % 360
        this.rotation = when (sourceRotation) {
            90 -> 90f
            180 -> 180f
            270 -> -90f
            else -> 0f
        }
        requestLayout()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val availableWidth = MeasureSpec.getSize(widthMeasureSpec)
        val availableHeight = MeasureSpec.getSize(heightMeasureSpec)
        val videoWidth = sourceWidth
        val videoHeight = sourceHeight
        val rotated = sourceRotation % 180 != 0

        if (availableWidth > 0 && availableHeight > 0 && videoWidth > 0 && videoHeight > 0) {
            val displayedWidth = if (rotated) videoHeight else videoWidth
            val displayedHeight = if (rotated) videoWidth else videoHeight
            val scale = min(
                availableWidth.toFloat() / displayedWidth,
                availableHeight.toFloat() / displayedHeight
            )
            // Keep the layout box in the unrotated orientation. The normal
            // View transform then swaps it into the correct portrait bounds.
            setMeasuredDimension(
                (videoWidth * scale).toInt(),
                (videoHeight * scale).toInt()
            )
        } else {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }

    override fun onSurfaceTextureAvailable(surfaceTexture: SurfaceTexture, width: Int, height: Int) {
        videoSurface = Surface(surfaceTexture)
        preparePlayer()
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit

    override fun onSurfaceTextureDestroyed(surfaceTexture: SurfaceTexture): Boolean {
        releasePlayer()
        videoSurface?.release()
        videoSurface = null
        return true
    }

    override fun onSurfaceTextureUpdated(surfaceTexture: SurfaceTexture) = Unit

    override fun onDetachedFromWindow() {
        releasePlayer()
        videoSurface?.release()
        videoSurface = null
        super.onDetachedFromWindow()
    }

    private fun preparePlayer() {
        val uri = videoUri ?: return
        val surface = videoSurface ?: return
        if (mediaPlayer != null) return

        val player = MediaPlayer()
        mediaPlayer = player
        player.setSurface(surface)
        player.setOnPreparedListener { prepared ->
            if (sourceWidth == 0 || sourceHeight == 0) {
                sourceWidth = prepared.videoWidth
                sourceHeight = prepared.videoHeight
                requestLayout()
            }
            preparedListener?.onPrepared(prepared)
        }
        player.setOnCompletionListener { completionListener?.onCompletion(it) }
        player.setOnErrorListener { mp, what, extra ->
            errorListener?.onError(mp, what, extra) ?: false
        }
        try {
            player.setDataSource(context, uri)
            player.prepareAsync()
        } catch (_: Exception) {
            mediaPlayer = null
            player.release()
        }
    }

    private fun releasePlayer() {
        mediaPlayer?.runCatching { reset() }
        mediaPlayer?.runCatching { release() }
        mediaPlayer = null
    }
}
