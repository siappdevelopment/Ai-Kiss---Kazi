package com.ai.kiss.videomz.generator.repo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.ai.kiss.videomz.generator.api.ApiException
import com.ai.kiss.videomz.generator.api.KissApi
import com.ai.kiss.videomz.generator.api.MyTrendApi
import com.ai.kiss.videomz.generator.api.TrendStatus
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
    val cost: Int,
    /** True = the free mytrend video API (photos in `files` are image / image_2, `fields["template_id"]` is optional). */
    val mytrend: Boolean = false
) : Serializable

/** Runs one tool job: prepare photos -> POST to our server -> download the result into My Works. */
object ToolRepo {

    /** Blocking: call off the main thread. Throws [ApiException] (or an IO error) on failure. */
    fun generate(context: Context, request: ToolRequest, cancelled: () -> Boolean, onProgress: (Int) -> Unit = {}): WorkItem {
        if (request.mytrend) return generateTrendVideo(context, request, cancelled, onProgress)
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

    /** Free video job: upload -> poll the task until it is done -> copy the video into My Works. */
    private fun generateTrendVideo(context: Context, request: ToolRequest, cancelled: () -> Boolean, onProgress: (Int) -> Unit): WorkItem {
        val prepared = LinkedHashMap<String, File>()
        try {
            // Two big photos can exceed the server's upload limit (HTTP 413): retry smaller
            var taskId: String? = null
            for ((side, quality) in TREND_SIZES) {
                prepared.values.forEach { it.delete() }
                prepared.clear()
                request.files.forEach { (field, uri) -> prepared[field] = preparePhoto(context, Uri.parse(uri), side, quality, faceCrop = true) }
                val first = prepared["image"] ?: throw ApiException("Cannot read photo")
                if (cancelled()) throw ApiException("Cancelled")
                try {
                    taskId = startJob(first, prepared["image_2"], request.fields["template_id"])
                    break
                } catch (e: ApiException) {
                    val msg = e.message.orEmpty()
                    // 422: the server could not use the photos (it hides the reason), say what usually helps
                    if (msg.contains("couldn't process", ignoreCase = true)) {
                        throw ApiException(context.getString(com.ai.kiss.videomz.generator.R.string.trend_photos_rejected))
                    }
                    if (!msg.contains("413")) throw e
                }
            }
            if (taskId == null) throw ApiException("The photos are too large. Please choose smaller photos.")
            val deadline = System.currentTimeMillis() + POLL_LIMIT_MS
            var misses = 0
            while (true) {
                if (cancelled()) throw ApiException("Cancelled")
                if (System.currentTimeMillis() > deadline) throw ApiException("The video is taking too long. Please try again.")
                Thread.sleep(POLL_MS)
                val status = try {
                    MyTrendApi.status(taskId).also { misses = 0 }
                } catch (e: java.io.IOException) {
                    // A short network drop must not lose a job that is still running on the server
                    if (++misses >= 5) throw e
                    TrendStatus.Pending()
                }
                when (status) {
                    is TrendStatus.Failed -> throw ApiException(status.message)
                    is TrendStatus.Done -> return saveVideo(context, status.videoUrl)
                    is TrendStatus.Pending -> onProgress(status.progress)
                }
            }
        } finally {
            prepared.values.forEach { it.delete() }
        }
    }

    /**
     * The server currently answers 422 for any explicit template_id (tested with every id it lists)
     * but accepts the same photos without one and picks a template itself. So: try the chosen
     * template first, and on that 422 send the job again without it.
     */
    private fun startJob(first: File, second: File?, templateId: String?): String =
        try {
            MyTrendApi.start(first, second, templateId)
        } catch (e: ApiException) {
            if (templateId.isNullOrBlank() || e.message?.contains("couldn't process", ignoreCase = true) != true) throw e
            MyTrendApi.start(first, second, null)
        }

    private fun saveVideo(context: Context, url: String): WorkItem {
        val dir = WorkRepo.worksDir(context).apply { mkdirs() }
        val now = System.currentTimeMillis()
        val file = File(dir, "kiss_$now.mp4")
        URL(url).openStream().use { input -> file.outputStream().use { input.copyTo(it) } }
        if (file.length() == 0L) {
            file.delete()
            throw ApiException("Empty result")
        }
        return WorkItem(file.absolutePath, true, now)
    }

    /** Re-encodes as a bounded JPEG so the upload stays small and in a format the API accepts. */
    private fun preparePhoto(context: Context, uri: Uri, maxSide: Int = MAX_SIDE, quality: Int = 95, faceCrop: Boolean = false): File {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        // A face crop is cut from a larger decode so the face keeps its detail
        val decodeSide = if (faceCrop) maxOf(maxSide, 2048) else maxSide
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > decodeSide) sample *= 2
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
        val framed = if (faceCrop) cropToFace(upright, maxSide) else upright
        val file = File.createTempFile("upload_", ".jpg", context.cacheDir)
        file.outputStream().use { framed.compress(Bitmap.CompressFormat.JPEG, quality, it) }
        if (framed !== upright) framed.recycle()
        if (upright !== bitmap) upright.recycle()
        bitmap.recycle()
        return file
    }

    /**
     * The video API swaps the faces, and a small face inside a full photo gives a smeared result.
     * Cuts a square around the biggest face (3x its size, so hair and chin stay in) and scales it to
     * [maxSide]. When no face is found, or anything fails, the whole photo is used.
     */
    private fun cropToFace(src: Bitmap, maxSide: Int): Bitmap {
        val detector = com.google.mlkit.vision.face.FaceDetection.getClient(
            com.google.mlkit.vision.face.FaceDetectorOptions.Builder()
                .setPerformanceMode(com.google.mlkit.vision.face.FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE).build()
        )
        try {
            val faces = com.google.android.gms.tasks.Tasks.await(
                detector.process(com.google.mlkit.vision.common.InputImage.fromBitmap(src, 0))
            )
            val box = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }?.boundingBox ?: return fitTo(src, maxSide)
            val side = (maxOf(box.width(), box.height()) * 3f).toInt().coerceAtMost(minOf(src.width, src.height))
            val left = (box.centerX() - side / 2).coerceIn(0, src.width - side)
            val top = (box.centerY() - side / 2).coerceIn(0, src.height - side)
            return fitTo(Bitmap.createBitmap(src, left, top, side, side), maxSide)
        } catch (e: Exception) {
            return fitTo(src, maxSide)
        } finally {
            detector.close()
        }
    }

    private fun fitTo(src: Bitmap, maxSide: Int): Bitmap {
        val longest = maxOf(src.width, src.height)
        if (longest <= maxSide) return src
        val f = maxSide.toFloat() / longest
        return Bitmap.createScaledBitmap(src, (src.width * f).toInt().coerceAtLeast(1), (src.height * f).toInt().coerceAtLeast(1), true)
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
    /** (longest side, JPEG quality) tried in turn for the video API: ~0.5 MB, then ~0.2 MB per photo. */
    private val TREND_SIZES = listOf(1024 to 90, 640 to 80)
    private const val POLL_MS = 3_000L
    private const val POLL_LIMIT_MS = 10 * 60_000L
}
