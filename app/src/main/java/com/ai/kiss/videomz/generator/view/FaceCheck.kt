package com.ai.kiss.videomz.generator.view

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.FaceDetector
import android.net.Uri
import com.ai.kiss.videomz.generator.R
import java.util.concurrent.Executors

/**
 * Checks that a picked photo contains a face before it is accepted. Uses the on-device
 * [FaceDetector] (no extra dependency). It only finds fairly upright, front-facing faces, which is
 * what the design's "front-facing photo" message asks for. If the check itself breaks, the photo is
 * accepted (never block the user because of our own failure).
 */
object FaceCheck {

    private const val MAX_SIDE = 640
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

    /** Blocking. Returns false when no face is found (or the image cannot be read at all). */
    private fun detect(activity: Activity, uri: Uri): Boolean {
        val resolver = activity.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return false
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false

        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE * 2) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: return false

        val rotation = resolver.openInputStream(uri)?.use { stream ->
            when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f

        // Scale down and rotate upright; FaceDetector needs RGB_565 with an even width
        val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(decoded.width, decoded.height))
        val matrix = Matrix().apply { postRotate(rotation); postScale(scale, scale) }
        val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        var width = upright.width
        if (width % 2 != 0) width -= 1
        val frame = Bitmap.createBitmap(upright, 0, 0, width, upright.height)
        val rgb565 = frame.copy(Bitmap.Config.RGB_565, false)

        val faces = arrayOfNulls<FaceDetector.Face>(1)
        val found = FaceDetector(rgb565.width, rgb565.height, 1).findFaces(rgb565, faces)
        return found > 0
    }
}
