package com.ai.kiss.videomz.generator.view

import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.annotation.RawRes

/**
 * Plays a bundled (raw) video, muted and looping, inside a [TextureView] with a centre-crop fit
 * ("object-fit: cover"). The owner forwards [onResume] / [onPause] / [release] from its lifecycle.
 * Without a working video nothing is shown and nothing crashes.
 */
class LoopingVideo(
    private val context: Context,
    private val textureView: TextureView,
    @RawRes private val rawRes: Int
) {
    private var player: MediaPlayer? = null
    private var ready = false
    private var wantPlay = false
    private var videoWidth = 0
    private var videoHeight = 0

    init {
        textureView.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> applyCenterCrop() }
        textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                prepare(Surface(surface))
            }

            override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit

            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                releasePlayer()
                return true
            }

            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
        }
    }

    /** Starts (or resumes) playback as soon as the video is ready. */
    fun play() {
        wantPlay = true
        if (ready) runCatching { player?.start() }
    }

    /** Stops playback and goes back to the first frame. */
    fun pauseAndRewind() {
        wantPlay = false
        if (ready) runCatching {
            player?.pause()
            player?.seekTo(0)
        }
    }

    fun onResume() {
        if (wantPlay && ready) runCatching { player?.start() }
    }

    fun onPause() {
        if (ready) runCatching { player?.pause() }
    }

    fun release() {
        textureView.surfaceTextureListener = null
        releasePlayer()
    }

    private fun prepare(surface: Surface) {
        releasePlayer()
        try {
            val mp = MediaPlayer()
            context.resources.openRawResourceFd(rawRes).use {
                mp.setDataSource(it.fileDescriptor, it.startOffset, it.length)
            }
            mp.setSurface(surface)
            mp.setVolume(0f, 0f)
            mp.isLooping = true
            mp.setOnVideoSizeChangedListener { _, w, h ->
                videoWidth = w
                videoHeight = h
                applyCenterCrop()
            }
            mp.setOnPreparedListener {
                ready = true
                if (wantPlay) it.start()
            }
            mp.setOnErrorListener { _, _, _ -> true }
            player = mp
            mp.prepareAsync()
        } catch (e: Exception) {
            player = null
        }
    }

    private fun releasePlayer() {
        ready = false
        player?.let {
            it.setOnPreparedListener(null)
            it.setOnErrorListener(null)
            runCatching { it.release() }
        }
        player = null
    }

    /** Scales the video inside the view so it fills it without distortion (centre crop). */
    private fun applyCenterCrop() {
        val vw = textureView.width.toFloat()
        val vh = textureView.height.toFloat()
        if (vw == 0f || vh == 0f || videoWidth == 0 || videoHeight == 0) return
        val scale = maxOf(vw / videoWidth, vh / videoHeight)
        val matrix = Matrix()
        matrix.setScale(videoWidth * scale / vw, videoHeight * scale / vh, vw / 2f, vh / 2f)
        textureView.setTransform(matrix)
    }
}
