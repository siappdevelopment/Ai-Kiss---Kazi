package com.ai.kiss.videomz.generator.repo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.ai.kiss.videomz.generator.api.ApiException
import com.ai.kiss.videomz.generator.api.KissApi
import com.ai.kiss.videomz.generator.model.WorkItem
import java.io.File
import java.io.Serializable
import java.net.URL

/**
 * One AI tool job. [files] maps an API field name (image, person_image, ...) to a photo uri,
 * [fields] holds the other form fields. [kind] is the analytics name, [cost] the coin price.
 */
class ToolRequest(
    val toolId: String,
    val endpoint: String,
    val files: HashMap<String, String>,
    val fields: HashMap<String, String>,
    val cost: Int
) : Serializable

/** Runs one tool job: prepare photos -> POST to our server -> download the result into My Works. */
object ToolRepo {

    /** Blocking: call off the main thread. Throws [ApiException] (or an IO error) on failure. */
    fun generate(context: Context, request: ToolRequest, cancelled: () -> Boolean): WorkItem {
        val prepared = LinkedHashMap<String, File>()
        try {
            request.files.forEach { (field, uri) -> prepared[field] = preparePhoto(context, Uri.parse(uri)) }
            if (cancelled()) throw ApiException("Cancelled")
            val result = KissApi.generate(context, request.endpoint, prepared, request.fields)
            if (cancelled()) throw ApiException("Cancelled")
            return save(context, request.toolId, result.imageUrl)
        } finally {
            prepared.values.forEach { it.delete() }
        }
    }

    /** Re-encodes as a bounded JPEG so the upload stays small and in a format the API accepts. */
    private fun preparePhoto(context: Context, uri: Uri): File {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE) sample *= 2
        val bitmap = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: throw ApiException("Cannot read photo")
        // Phone photos carry their orientation in EXIF; bake it in so the server sees it upright
        val degrees = context.contentResolver.openInputStream(uri)?.use { stream ->
            when (android.media.ExifInterface(stream).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
                android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        val upright = if (degrees == 0f) bitmap else Bitmap.createBitmap(
            bitmap, 0, 0, bitmap.width, bitmap.height, android.graphics.Matrix().apply { postRotate(degrees) }, true
        )
        val file = File.createTempFile("upload_", ".jpg", context.cacheDir)
        file.outputStream().use { upright.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        if (upright !== bitmap) upright.recycle()
        bitmap.recycle()
        return file
    }

    /** The result URL may expire, so the picture is copied into My Works right away. */
    private fun save(context: Context, toolId: String, url: String): WorkItem {
        val dir = WorkRepo.worksDir(context).apply { mkdirs() }
        val now = System.currentTimeMillis()
        val file = File(dir, "${toolId}_$now.png")
        URL(url).openStream().use { input -> file.outputStream().use { input.copyTo(it) } }
        if (file.length() == 0L) {
            file.delete()
            throw ApiException("Empty result")
        }
        return WorkItem(file.absolutePath, false, now)
    }

    private const val MAX_SIDE = 2560
}
