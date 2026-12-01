package com.ai.kiss.videomz.generator.repo

import android.content.Context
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

    fun worksDir(context: Context): File = File(context.filesDir, DIR_NAME)

    /** Deletes one saved creation. Returns false when the file could not be removed. */
    fun delete(item: WorkItem): Boolean = java.io.File(item.path).delete()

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
