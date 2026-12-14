package com.ai.kiss.videomz.generator.view

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.io.File
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Keeps the template preview videos (about 9 MB each) in the app cache: a preview that was downloaded once plays at once from the file,
 * and [prefetch] can start the download before the Template screen is even open. One download per url at a time.
 */
object PreviewCache {
    private val io = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())
    private val running = ConcurrentHashMap<String, MutableList<(File?) -> Unit>>()

    private fun dir(c: Context) = File(c.cacheDir, "previews").apply { mkdirs() }
    private fun name(url: String) = Integer.toHexString(url.hashCode()) + ".mp4"

    /** The finished file of [url], or null when it is not downloaded (yet). */
    fun cached(c: Context, url: String): File? = File(dir(c), name(url)).takeIf { it.exists() && it.length() > 0 }

    /** Starts the download if needed; [onDone] (main thread) gets the file, or null when it failed. */
    fun fetch(c: Context, url: String, onDone: ((File?) -> Unit)? = null) {
        cached(c, url)?.let { f -> onDone?.let { main.post { it(f) } }; return }
        val app = c.applicationContext
        synchronized(running) {
            val waiting = running[url]
            if (waiting != null) { onDone?.let { waiting.add(it) }; return }
            running[url] = mutableListOf<(File?) -> Unit>().also { l -> onDone?.let { l.add(it) } }
        }
        io.execute {
            val target = File(dir(app), name(url))
            val part = File(target.path + ".part")
            val ok = runCatching {
                val conn = URL(url).openConnection().apply { connectTimeout = 8000; readTimeout = 15000 }
                conn.getInputStream().use { i -> part.outputStream().use { o -> i.copyTo(o, 64 * 1024) } }
                part.renameTo(target)
            }.getOrDefault(false)
            if (!ok) part.delete()
            val callbacks = synchronized(running) { running.remove(url).orEmpty() }
            val result = if (ok) target else null
            main.post { callbacks.forEach { it(result) } }
        }
    }

    fun prefetch(c: Context, url: String?) { if (!url.isNullOrBlank()) fetch(c, url) }
}
