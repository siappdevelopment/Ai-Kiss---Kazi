package com.ai.kiss.videomz.generator.view

import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView

/**
 * Plays one local video file full-bleed (centre-crop, like a reel). A TextureView, so it scrolls and fades inside the pager without
 * the black flashes a SurfaceView gives. [onFirstFrame] = the picture on top can go; [onCompleted] = the video reached its end.
 */
class ReelPlayerView(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {
    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var path: String? = null
    private var videoW = 0
    private var videoH = 0
    private var prepared = false

    var wantPlay = true
        set(v) { field = v; apply() }
    var muted = true
        set(v) { field = v; player?.setVolume(if (v) 0f else 1f, if (v) 0f else 1f) }

    var onFirstFrame: (() -> Unit)? = null
    var onCompleted: (() -> Unit)? = null

    init {
        surfaceTextureListener = this
        isOpaque = false
    }

    fun load(file: String) {
        if (file == path && player != null) { apply(); return }
        release()
        path = file
        open()
    }

    private fun open() {
        val file = path ?: return
        val st = surfaceTexture ?: return // continues in onSurfaceTextureAvailable
        val s = surface ?: Surface(st).also { surface = it }
        val mp = MediaPlayer()
        player = mp
        prepared = false
        runCatching {
            mp.setDataSource(file)
            mp.setSurface(s)
            mp.isLooping = false
            mp.setVolume(if (muted) 0f else 1f, if (muted) 0f else 1f)
            mp.setOnVideoSizeChangedListener { _, w, h -> videoW = w; videoH = h; crop() }
            mp.setOnInfoListener { _, what, _ ->
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) onFirstFrame?.invoke()
                false
            }
            mp.setOnCompletionListener { onCompleted?.invoke() }
            mp.setOnErrorListener { _, what, extra ->
                android.util.Log.w("ReelPlayer", "MediaPlayer error what=$what extra=$extra file=$file")
                true
            }
            mp.setOnPreparedListener { prepared = true; apply() }
            mp.prepareAsync()
        }.onFailure { android.util.Log.w("ReelPlayer", "open failed: $file", it) }
    }

    private var startedOnce = false

    private fun apply() {
        val mp = player ?: return
        if (!prepared) return
        runCatching { if (wantPlay) { if (!mp.isPlaying) mp.start() } else if (mp.isPlaying) mp.pause() }
        if (wantPlay && !startedOnce) {
            startedOnce = true
            // the "first frame" callback is not sent by every phone: take the picture off anyway shortly after the video started
            postDelayed({ if (player === mp) onFirstFrame?.invoke() }, 500)
        }
    }

    /** 0..100 of the video played, or null before it plays. */
    fun progress(): Float? {
        val mp = player ?: return null
        if (!prepared) return null
        return runCatching { mp.duration.takeIf { it > 0 }?.let { mp.currentPosition * 100f / it } }.getOrNull()
    }

    fun restart() { runCatching { if (prepared) player?.seekTo(0) }; apply() }

    fun release() {
        runCatching { player?.release() }
        player = null
        prepared = false
        startedOnce = false
        path = null
    }

    /** centre-crop the video into the view */
    private fun crop() {
        if (videoW == 0 || videoH == 0 || width == 0 || height == 0) return
        val scale = maxOf(width.toFloat() / videoW, height.toFloat() / videoH)
        val m = Matrix()
        m.setScale(videoW * scale / width, videoH * scale / height, width / 2f, height / 2f)
        setTransform(m)
    }

    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
        surface = Surface(st)
        if (path != null && player == null) open() else player?.setSurface(surface)
        crop()
    }

    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = crop()

    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
        runCatching { player?.release() }
        player = null
        prepared = false
        startedOnce = false
        surface?.release()
        surface = null
        return true
    }

    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
}
