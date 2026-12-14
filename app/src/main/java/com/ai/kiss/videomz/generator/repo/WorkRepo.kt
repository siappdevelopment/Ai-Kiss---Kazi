package com.ai.kiss.videomz.generator.repo

import android.content.ContentValues
import android.content.Context
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.model.WorkItem
import java.io.File

/**
 * Where saved creations live and how they are listed. The app has no generation feature yet, so
 * nothing writes here; when one is added it must save its output files into [worksDir]
 * (videos: mp4/webm, images: jpg/png/webp) and they will show up in My Works automatically.
 */
object WorkRepo {

    private const val DIR_NAME = "works"
    private val VIDEO_EXT = setOf("mp4", "webm", "mkv", "3gp")
    private val IMAGE_EXT = setOf("jpg", "jpeg", "png", "webp")

    private data class Sample(val fileName: String, val res: Int, val daysAgo: Int)

    private val SAMPLES = listOf(
        Sample("sample_soak.mp4", R.raw.intro_video_1, 0),
        Sample("sample_french_kiss.png", R.drawable.tpl_french_kiss, 0),
        Sample("sample_casual.png", R.drawable.tpl_casual, 2),
        Sample("sample_sweet_kiss.png", R.drawable.tpl_sweet_kiss, 1),
        Sample("sample_dance.mp4", R.raw.intro_video_2, 3)
    )

    /**
     * DEBUG BUILDS ONLY: copies a few demo creations into [worksDir] once (so the grid, filters and
     * the card buttons can be tried before generation exists). Deleted samples do not come back.
     * Blocking: call it off the main thread.
     */
    fun seedSamplesIfDebug(context: Context) {
        if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) return
        val prefs = context.getSharedPreferences("works_samples", Context.MODE_PRIVATE)
        if (prefs.getBoolean("seeded", false)) return
        val dir = worksDir(context).apply { mkdirs() }
        val now = System.currentTimeMillis()
        SAMPLES.forEach { sample ->
            runCatching {
                val file = File(dir, sample.fileName)
                context.resources.openRawResource(sample.res).use { input ->
                    file.outputStream().use { input.copyTo(it) }
                }
                file.setLastModified(now - sample.daysAgo * DateUtilsMs.DAY)
            }
        }
        prefs.edit().putBoolean("seeded", true).apply()
    }

    private object DateUtilsMs {
        const val DAY = 24L * 60 * 60 * 1000
    }

    /**
     * PROTOTYPE: there is no AI backend, so a finished "generation" saves a demo file into
     * [worksDir] (it then shows in My Works). Replace the copy with the real output. Blocking.
     */
    fun saveDemoResult(context: Context, isVideo: Boolean): WorkItem? = runCatching {
        val dir = worksDir(context).apply { mkdirs() }
        val now = System.currentTimeMillis()
        val file = File(dir, if (isVideo) "kiss_$now.mp4" else "kiss_$now.png")
        val res = if (isVideo) R.raw.intro_video_1 else R.drawable.tpl_french_kiss
        context.resources.openRawResource(res).use { input -> file.outputStream().use { input.copyTo(it) } }
        WorkItem(file.absolutePath, isVideo, now)
    }.getOrNull()

    fun worksDir(context: Context): File = File(context.filesDir, DIR_NAME)

    /** Deletes one saved creation. Returns false when the file could not be removed. */
    fun delete(item: WorkItem): Boolean = java.io.File(item.path).delete()

    fun mimeType(item: WorkItem): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(File(item.path).extension.lowercase())
            ?: if (item.isVideo) "video/mp4" else "image/jpeg"

    /** Content Uri the viewer app can read (granted with FLAG_GRANT_READ_URI_PERMISSION). */
    fun shareUri(context: Context, item: WorkItem): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(item.path))

    /**
     * Uri of a copy of the creation named "KissAI_yyyyMMdd_HHmmss.<ext>" (the name the other app / the receiver sees when it is shared).
     * Older copies are removed first. Blocking (file copy): call it off the main thread. Falls back to the original file's Uri.
     */
    fun shareCopyUri(context: Context, item: WorkItem): Uri = runCatching {
        val source = File(item.path)
        val dir = File(context.cacheDir, "shares").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date())
        val ext = source.extension.ifEmpty { if (item.isVideo) "mp4" else "jpg" }
        val copy = File(dir, "KissAI_$stamp.$ext")
        source.copyTo(copy, overwrite = true)
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", copy)
    }.getOrElse { shareUri(context, item) }

    /**
     * Copies the creation into the public gallery (Movies/Kiss AI or Pictures/Kiss AI). Needs no
     * permission on API 29+. Blocking: call it off the main thread. Returns false on any failure.
     */
    fun saveToGallery(context: Context, item: WorkItem): Boolean {
        val source = File(item.path)
        if (!source.isFile) return false
        val collection = if (item.isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val folder = if (item.isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, source.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType(item))
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$folder/Kiss AI")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val target = resolver.insert(collection, values) ?: return false
        return try {
            resolver.openOutputStream(target)?.use { out -> source.inputStream().use { it.copyTo(out) } }
                ?: error("no output stream")
            resolver.update(target, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            true
        } catch (e: Exception) {
            resolver.delete(target, null, null)
            false
        }
    }

    /** Blocking disk listing, newest first: call it off the main thread. */
    fun listWorks(context: Context): List<WorkItem> {
        val dir = worksDir(context)
        if (!dir.exists()) return emptyList()
        val files = dir.listFiles() ?: throw IllegalStateException("Cannot read ${dir.path}")
        return files.asSequence()
            .filter { it.isFile && it.length() > 0 }
            .mapNotNull { file ->
                val ext = file.extension.lowercase()
                when (ext) {
                    in VIDEO_EXT -> WorkItem(file.absolutePath, true, file.lastModified())
                    in IMAGE_EXT -> WorkItem(file.absolutePath, false, file.lastModified())
                    else -> null
                }
            }
            .sortedByDescending { it.createdAt }
            .toList()
    }
}
