package com.ai.kiss.videomz.generator.view

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import android.media.MediaMetadataRetriever
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import com.facebook.shimmer.Shimmer
import com.facebook.shimmer.ShimmerDrawable
import java.io.File
import java.net.URL
import java.util.concurrent.Executors

/**
 * Tiny image loader for the template thumbnails (the app has no image library): downloads the
 * picture, or a random frame when only a video url exists, and keeps a small memory cache.
 * A view that is recycled before the download ends is not overwritten (checked by its tag).
 */
object RemoteImage {
    private val io = Executors.newFixedThreadPool(6)
    private val main = Handler(Looper.getMainLooper())
    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** A moving-line shimmer to show while a picture loads. [dark] is for black screens (Reels). */
    fun shimmer(dark: Boolean = false): Drawable = ShimmerDrawable().apply {
        setShimmer(
            Shimmer.ColorHighlightBuilder()
                .setBaseColor(if (dark) 0xFF1A1A1A.toInt() else 0xFFE9E9EE.toInt())
                .setHighlightColor(if (dark) 0xFF3A3A3A.toInt() else 0xFFF8F8FA.toInt())
                .setDirection(Shimmer.Direction.LEFT_TO_RIGHT)
                .setTilt(20f)
                .setDuration(1200)
                .setAutoStart(true)
                .build()
        )
        startShimmer()
    }

    /** Puts [bitmap] on [view] and stops the shimmer that was there. */
    fun setBitmap(view: ImageView, bitmap: Bitmap) {
        (view.drawable as? ShimmerDrawable)?.stopShimmer()
        view.setImageBitmap(bitmap)
    }

    /** Shows a shimmer first, then the picture of [imageUrl] (or the first frame of [videoUrl]); [placeholder] if it fails. */
    fun load(view: ImageView, imageUrl: String?, videoUrl: String?, placeholder: Int, dark: Boolean = false) {
        val key = imageUrl ?: videoUrl
        (view.drawable as? ShimmerDrawable)?.stopShimmer()
        view.tag = key
        if (key == null) {
            view.setImageResource(placeholder)
            return
        }
        cache.get(key)?.let {
            view.setImageBitmap(it)
            return
        }
        view.setImageDrawable(shimmer(dark))
        val disk = File(File(view.context.cacheDir, "thumbs").apply { mkdirs() }, Integer.toHexString(key.hashCode()) + ".jpg")
        io.execute {
            // a thumbnail made once stays on disk: the next time (and the Template screen) it shows at once
            val bitmap = (if (disk.exists()) runCatching { BitmapFactory.decodeFile(disk.path) }.getOrNull() else null)
                ?: runCatching { if (imageUrl != null) download(imageUrl) else frame(videoUrl!!) }.getOrNull()?.also { b ->
                    runCatching { disk.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 82, it) } }
                }
            if (bitmap != null) cache.put(key, bitmap)
            main.post {
                if (view.tag != key) return@post
                if (bitmap != null) setBitmap(view, bitmap)
                else {
                    (view.drawable as? ShimmerDrawable)?.stopShimmer()
                    view.setImageResource(placeholder)
                }
            }
        }
    }

    /**
     * A picture the team put into res/drawable for an API template, named `mytrend_<template id>`
     * (e.g. mytrend_rk_face_kiss.jpg). 0 when there is none.
     */
    fun localThumb(context: android.content.Context, templateId: String): Int =
        context.resources.getIdentifier("mytrend_" + templateId.lowercase().replace(Regex("[^a-z0-9_]"), "_"), "drawable", context.packageName)

    private fun download(url: String): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        URL(url).openStream().use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE) sample *= 2
        return URL(url).openStream().use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    }

    private fun frame(url: String): Bitmap? {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(url, HashMap())
            // The first keyframe (reads the least of the file, so it is the fast one), scaled down: a card is small
            return if (android.os.Build.VERSION.SDK_INT >= 27) r.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 360, 640)
            else r.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        } finally {
            r.release()
        }
    }

    private const val MAX_SIDE = 720
}
