package com.ai.kiss.videomz.generator.view

import android.app.Activity
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import com.ai.kiss.videomz.generator.R
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.util.concurrent.Executors

/**
 * Checks that a picked photo contains a face before it is accepted. Uses ML Kit's bundled
 * on-device face detector (works offline). If the check itself breaks, the photo is
 * accepted (never block the user because of our own failure).
 */
object FaceCheck {

    private const val MAX_SIDE = 1024
    private val executor = Executors.newSingleThreadExecutor()

    /**
     * Runs the check off the main thread. [onValid] runs when a face is found; otherwise the
     * "Invalid Photo" sheet opens and "Choose Another" calls [onChooseAnother].
     */
    fun verify(activity: Activity, uri: Uri, onValid: () -> Unit, onChooseAnother: () -> Unit) {
        executor.execute {
            val hasFace = runCatching { detect(activity, uri) }.getOrDefault(true)
            activity.runOnUiThread {
                if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                if (hasFace) onValid() else showInvalid(activity, onChooseAnother)
            }
        }
    }

    private fun showInvalid(activity: Activity, onChooseAnother: () -> Unit) {
        com.ai.kiss.videomz.generator.analytics.Track.faceInvalid()
        ConfirmSheet.show(
            context = activity,
            icon = R.drawable.ic_d_alert,
            title = R.string.invalid_photo_title,
            message = R.string.invalid_photo_body,
            primary = R.string.invalid_photo_choose,
            onPrimary = onChooseAnother,
            secondary = R.string.setting_cancel,
            iconColor = activity.getColor(R.color.app_danger)
        )
    }

    /**
     * Blocking. Returns false when no face is found (or the image cannot be read at all).
     * ML Kit finds tilted, small and side-on faces too, which the old framework detector missed.
     */
    private fun detect(activity: Activity, uri: Uri): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        activity.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            ?: return false
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false

        // Downscaled copy keeps big camera photos fast; fromFilePath applies the EXIF rotation
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE * 2) sample *= 2
        val bitmap = activity.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return false
        val rotation = activity.contentResolver.openInputStream(uri)?.use { stream ->
            when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } ?: 0

        // Try a few sizes and both detector modes: a miss at one setting often works at another
        val sizes = listOf(MAX_SIDE, 640, 1600).distinct()
        val modes = listOf(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE, FaceDetectorOptions.PERFORMANCE_MODE_FAST)
        var found = false
        loop@ for (mode in modes) {
            val detector = FaceDetection.getClient(
                FaceDetectorOptions.Builder().setPerformanceMode(mode).setMinFaceSize(0.01f).build()
            )
            try {
                for (side in sizes) {
                    val img = fit(bitmap, side)
                    // EXIF rotation first, then the other angles (some gallery/cropper photos carry a wrong tag)
                    for (rot in listOf(rotation, 0, 90, 270, 180).distinct()) {
                        if (Tasks.await(detector.process(InputImage.fromBitmap(img, rot))).isNotEmpty()) {
                            found = true
                            break@loop
                        }
                    }
                }
            } finally {
                detector.close()
            }
        }
        android.util.Log.d("KissFace", "face found=$found (${bitmap.width}x${bitmap.height}, exif rotation=$rotation)")
        return found
    }

    private fun fit(bitmap: android.graphics.Bitmap, side: Int): android.graphics.Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= side) return bitmap
        val f = side.toFloat() / longest
        return android.graphics.Bitmap.createScaledBitmap(
            bitmap, (bitmap.width * f).toInt().coerceAtLeast(1), (bitmap.height * f).toInt().coerceAtLeast(1), true
        )
    }
}
