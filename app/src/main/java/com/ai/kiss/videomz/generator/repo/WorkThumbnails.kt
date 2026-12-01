package com.ai.kiss.videomz.generator.repo

import android.graphics.Bitmap
import android.media.ThumbnailUtils
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.util.Size
import com.ai.kiss.videomz.generator.model.WorkItem
import java.io.File
import java.util.concurrent.Executors

/**
 * Small in-memory thumbnail loader (no image-library dependency). Decoding runs on 2 background
 * threads, results are cached (1/8 of the app heap) and delivered on the main thread; a decode
 * failure is reported as null so the UI can show its error state.
 */
object WorkThumbnails {

    private val executor = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())

    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 1024 / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
    }

    fun load(item: WorkItem, size: Size, onResult: (Bitmap?) -> Unit) {
        val key = "${item.path}#${item.createdAt}"
        cache.get(key)?.let {
            onResult(it)
            return
        }
        executor.execute {
            val bitmap = try {
                val file = File(item.path)
                if (item.isVideo) ThumbnailUtils.createVideoThumbnail(file, size, null)
                else ThumbnailUtils.createImageThumbnail(file, size, null)
            } catch (e: Exception) {
                null
            }
            if (bitmap != null) cache.put(key, bitmap)
            main.post { onResult(bitmap) }
        }
    }
}
