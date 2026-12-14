package com.ai.kiss.videomz.generator.view

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.TextureView

/**
 * Plays one finished video file in a [TextureView] (centre-crop, with sound, no loop) and reports
 * progress. The owner forwards [onPause] / [release] from its lifecycle. Never throws.
 */
class ResultVideoPlayer(
    private val textureView: TextureView,
    private val path: String,
    private val onProgress: (fraction: Float) -> Unit,
    private val onPlayingChanged: (playing: Boolean) -> Unit,
    private val onDuration: (millis: Int) -> Unit
) {
    private var player: MediaPlayer? = null
    private var ready = false
    private var autoStart = false
    private var videoW = 0
    private var videoH = 0
    private val handler = Handler(Looper.getMainLooper())

    private val ticker = object : Runnable {
        override fun run() {
            val p = player ?: return
            if (ready) runCatching {
                val d = p.duration
                if (d > 0) onProgress(p.currentPosition.toFloat() / d)
            }
            handler.postDelayed(this, 100)
        }
    }

    val isPlaying: Boolean get() = ready && runCatching { player?.isPlaying == true }.getOrDefault(false)

    init {
        textureView.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> applyCrop() }
        textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) = prepare(Surface(s))
            override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) = Unit
            override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean {
                releasePlayer()
                return true
            }
            override fun onSurfaceTextureUpdated(s: SurfaceTexture) = Unit
        }
    }

    fun play() {
        autoStart = true
        if (!ready) return
        runCatching {
            val p = player ?: return
            // Finished: start again from the beginning
            if (p.duration > 0 && p.currentPosition >= p.duration - 150) p.seekTo(0)
            p.start()
        }
        onPlayingChanged(true)
    }

    fun pause() {
        autoStart = false
        if (ready) runCatching { player?.pause() }
        onPlayingChanged(false)
    }

    fun toggle() = if (isPlaying) pause() else play()

    fun replay() {
        if (ready) runCatching { player?.seekTo(0) }
        play()
    }

    fun seekTo(fraction: Float) {
        if (!ready) return
        runCatching { player?.let { it.seekTo((it.duration * fraction).toInt()) } }
    }

    fun onPause() {
        if (isPlaying) pause()
    }

    fun release() {
        textureView.surfaceTextureListener = null
        releasePlayer()
    }

    private fun prepare(surface: Surface) {
        releasePlayer()
        try {
            val mp = MediaPlayer()
            mp.setDataSource(path)
            mp.setSurface(surface)
            mp.setOnVideoSizeChangedListener { _, w, h ->
                videoW = w
                videoH = h
                applyCrop()
            }
            mp.setOnPreparedListener {
                ready = true
                onDuration(it.duration)
                if (autoStart) play() else runCatching { it.seekTo(1) } // paints the first frame
            }
            mp.setOnCompletionListener {
                onProgress(1f)
                onPlayingChanged(false)
            }
            mp.setOnErrorListener { _, _, _ -> true }
            player = mp
            mp.prepareAsync()
            handler.post(ticker)
        } catch (e: Exception) {
            player = null
        }
    }

    private fun releasePlayer() {
        handler.removeCallbacks(ticker)
        ready = false
        player?.let {
            it.setOnPreparedListener(null)
            it.setOnCompletionListener(null)
            it.setOnErrorListener(null)
            runCatching { it.release() }
        }
        player = null
    }

    private fun applyCrop() {
        val vw = textureView.width.toFloat()
        val vh = textureView.height.toFloat()
        if (vw == 0f || vh == 0f || videoW == 0 || videoH == 0) return
        val scale = maxOf(vw / videoW, vh / videoH)
        val m = Matrix()
        m.setScale(videoW * scale / vw, videoH * scale / vh, vw / 2f, vh / 2f)
        textureView.setTransform(m)
    }
}
