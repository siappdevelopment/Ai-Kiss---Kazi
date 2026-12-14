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
 * Checks that a picked photo contains a face before it is accepted (with an ad configured: behind a bottom sheet that stays at least 3 seconds). Uses ML Kit's bundled
 * on-device face detector (works offline). If the check itself breaks, the photo is
 * accepted (never block the user because of our own failure).
 */
object FaceCheck {

    /** true = a photo with no face shows the Invalid Photo sheet (a photo with a face goes straight on); false = no check at all. */
    private const val CHECK_ENABLED = true

    private const val MAX_SIDE = 1024
    private const val FAST_DECODE = 1300
    private val executor = Executors.newSingleThreadExecutor()

    /**
     * Runs the check off the main thread. [onValid] runs when a face is found; otherwise the
     * "Invalid Photo" sheet opens and "Choose Another" calls [onChooseAnother].
     */
    fun verify(
        activity: Activity, uri: Uri, onValid: () -> Unit, onChooseAnother: () -> Unit,
        onSheetDismiss: (() -> Unit)? = null
    ) {
        // check switched off: every picked photo is accepted at once
        if (!CHECK_ENABLED) {
            onValid()
            return
        }
        val ui = android.os.Handler(android.os.Looper.getMainLooper())
        val adConfig = com.ai.kiss.videomz.generator.ads.AdsManager.nativeBottomConfig(activity, "Face_Check_Screen")
        if (adConfig == null) {
            // no ad to show (off, paid user, offline): no sheet and no waiting; a slow check only gets the small progress dialog
            var progress: androidx.appcompat.app.AlertDialog? = null
            var done = false
            ui.postDelayed({
                if (done || activity.isFinishing || activity.isDestroyed) return@postDelayed
                val pad = (22 * activity.resources.displayMetrics.density).toInt()
                val row = android.widget.LinearLayout(activity).apply {
                    orientation = android.widget.LinearLayout.HORIZONTAL
                    gravity = android.view.Gravity.CENTER_VERTICAL
                    setPadding(pad, pad, pad, pad)
                    addView(com.google.android.material.progressindicator.CircularProgressIndicator(activity).apply { isIndeterminate = true })
                    addView(android.widget.TextView(activity).apply {
                        setText(R.string.face_checking)
                        textSize = 15f
                        setTextColor(activity.getColor(R.color.app_fg))
                        setPadding(pad, 0, 0, 0)
                    })
                }
                progress = com.google.android.material.dialog.MaterialAlertDialogBuilder(activity).setView(row).setCancelable(false).show()
            }, 350)
            executor.execute {
                val hasFace = runCatching { detect(activity, uri) }.getOrDefault(true)
                activity.runOnUiThread {
                    done = true
                    runCatching { progress?.dismiss() }
                    progress = null
                    if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                    if (hasFace) onValid() else showInvalid(activity, onValid, onChooseAnother, onSheetDismiss)
                }
            }
            return
        }

        // With an ad: the "Checking photo" bottom sheet (native ad at its bottom). The Wait_Seconds (3 by default) start only when the ad
        // is really on screen; the sheet closes when the check is done AND that time is over. If the ad fails to load there is nothing to wait
        // for: it closes as soon as the check is done. A slow ad is not waited for longer than AD_WAIT_MAX_MS.
        val waitMs = runCatching { com.ai.kiss.videomz.generator.ads.AdRemoteConfig.getInstance().faceCheckSeconds }.getOrDefault(3) * 1000L
        val startedAt = android.os.SystemClock.elapsedRealtime()
        val (sheet, adFrame) = showChecking(activity, adConfig) ?: Pair(null, null)
        val result = java.util.concurrent.atomic.AtomicReference<Boolean?>(null) // null = the check is still running
        executor.execute { result.set(runCatching { detect(activity, uri) }.getOrDefault(true)) }
        var adShownAt = 0L
        ui.post(object : Runnable {
            override fun run() {
                val now = android.os.SystemClock.elapsedRealtime()
                val gone = activity.isFinishing || activity.isDestroyed
                val frame = adFrame
                val adShowing = frame != null && frame.visibility == android.view.View.VISIBLE && frame.childCount > 0 &&
                    frame.getChildAt(0) !is com.facebook.shimmer.ShimmerFrameLayout
                if (adShowing && adShownAt == 0L) adShownAt = now // the ad appeared: the wait starts now
                val adFailed = frame == null || frame.visibility != android.view.View.VISIBLE
                val finished = result.get() != null && (adFailed ||
                    (adShownAt != 0L && now - adShownAt >= waitMs) ||
                    (adShownAt == 0L && now - startedAt >= AD_WAIT_MAX_MS))
                if (!finished && !gone) {
                    ui.postDelayed(this, 100)
                    return
                }
                runCatching { sheet?.dismiss() }
                if (gone) return
                if (result.get() != false) onValid() else showInvalid(activity, onValid, onChooseAnother, onSheetDismiss)
            }
        })
    }

    /** Longest the sheet waits for a slow ad to appear (after that the check result goes on without the 3 s). */
    private const val AD_WAIT_MAX_MS = 8000L

    /** The "Checking photo" bottom sheet: spinner + text, the native ad (Face_Check_Screen) underneath. Cannot be dismissed by the user. */
    private fun showChecking(
        activity: Activity, adConfig: com.ai.kiss.videomz.generator.ads.AdUnitConfig
    ): Pair<com.google.android.material.bottomsheet.BottomSheetDialog, android.widget.FrameLayout>? {
        if (activity.isFinishing || activity.isDestroyed) return null
        val d = activity.resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val frame = android.widget.FrameLayout(activity).apply { visibility = android.view.View.GONE }
        val content = android.widget.LinearLayout(activity).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER_HORIZONTAL
            setBackgroundColor(activity.getColor(R.color.app_bg))
            setPadding(0, px(24), 0, 0) // no side padding: the ad frame below runs edge to edge
            addView(com.google.android.material.progressindicator.CircularProgressIndicator(activity).apply { isIndeterminate = true })
            addView(android.widget.TextView(activity).apply {
                setText(R.string.face_checking)
                textSize = 18f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setTextColor(activity.getColor(R.color.app_fg))
                setPadding(0, px(14), 0, 0)
            })
            addView(android.widget.TextView(activity).apply {
                setText(R.string.face_checking_sub)
                textSize = 13f
                setTextColor(activity.getColor(R.color.app_text_secondary))
                setPadding(0, px(4), 0, px(16))
            })
            addView(frame, android.widget.LinearLayout.LayoutParams(-1, -2)) // full width
        }
        val dialog = com.google.android.material.bottomsheet.BottomSheetDialog(activity)
        dialog.setContentView(content)
        dialog.setCancelable(false)
        dialog.setCanceledOnTouchOutside(false)
        dialog.behavior.isDraggable = false
        dialog.setOnShowListener { dialog.behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED }
        dialog.show()
        com.ai.kiss.videomz.generator.ads.AdsManager.loadNativeBottom(activity, frame, adConfig, adConfig.type)
        return Pair(dialog, frame)
    }

    private fun showInvalid(
        activity: Activity, onUseAnyway: () -> Unit, onChooseAnother: () -> Unit, onDismiss: (() -> Unit)?
    ) {
        com.ai.kiss.videomz.generator.analytics.Track.faceInvalid()
        ConfirmSheet.show(
            context = activity,
            icon = R.drawable.ic_d_alert,
            title = R.string.invalid_photo_title,
            message = R.string.invalid_photo_body,
            primary = R.string.invalid_photo_choose,
            onPrimary = onChooseAnother,
            secondary = R.string.setting_cancel,
            // The detector can miss a real face (small, full-body, odd angle): never leave the user stuck
            options = listOf(SheetOption(R.drawable.ic_d_check, R.string.invalid_photo_use_anyway) { onUseAnyway() }),
            onDismiss = onDismiss,
            iconColor = activity.getColor(R.color.app_danger)
        )
    }

    /**
     * Blocking. Returns false when no face is found (or the image cannot be read at all).
     * Fast first: one quick pass at a small size finds almost every normal photo in ~100 ms. Only a photo that
     * fails it goes on to the slower tries (bigger size, other angles, enlarged crops).
     */
    private fun detect(activity: Activity, uri: Uri): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // decodeStream with inJustDecodeBounds always returns null (only "bounds" is filled), so its result must not be tested
        val opened = activity.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds); true } ?: false
        if (!opened || bounds.outWidth <= 0 || bounds.outHeight <= 0) return false

        // Downscaled copy keeps big camera photos fast (never decode more than ~1300 px)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > FAST_DECODE) sample *= 2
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

        fun client(mode: Int) = FaceDetection.getClient(FaceDetectorOptions.Builder().setPerformanceMode(mode).setMinFaceSize(0.01f).build())
        fun hit(d: com.google.mlkit.vision.face.FaceDetector, side: Int, rot: Int) =
            Tasks.await(d.process(InputImage.fromBitmap(fit(bitmap, side), rot))).isNotEmpty()

        var found = false
        val fast = client(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
        val accurate = client(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
        try {
            // 1. quick: small size, the EXIF angle only
            found = hit(fast, 640, rotation)
            // 2. accurate detector at a bigger size
            if (!found) found = hit(accurate, 1024, rotation)
            // 3. other angles (some gallery / cropper photos carry a wrong tag), quick detector
            if (!found) for (rot in listOf(0, 90, 270, 180).filter { it != rotation }) {
                if (hit(fast, 640, rot)) { found = true; break }
            }
        } finally {
            fast.close()
            accurate.close()
        }
        // 4. last: enlarged crops of the picture, for small faces in full-body / group photos
        if (!found) found = scanRegions(bitmap, rotation)
        android.util.Log.d("KissFace", "face found=$found (${bitmap.width}x${bitmap.height}, exif rotation=$rotation)")
        return found
    }

    /** Full-body and group photos hold small faces: look at enlarged crops (halves and thirds) of the picture. */
    private fun scanRegions(bitmap: android.graphics.Bitmap, rotation: Int): Boolean {
        val upright = if (rotation == 0) bitmap else android.graphics.Bitmap.createBitmap(
            bitmap, 0, 0, bitmap.width, bitmap.height,
            android.graphics.Matrix().apply { postRotate(rotation.toFloat()) }, true
        )
        val w = upright.width
        val h = upright.height
        val regions = listOf(
            android.graphics.Rect(0, 0, w, h / 2), android.graphics.Rect(0, 0, w, h / 3),
            android.graphics.Rect(0, h / 3, w, 2 * h / 3), android.graphics.Rect(0, h / 2, w, h),
            android.graphics.Rect(0, 0, w / 2, h), android.graphics.Rect(w / 2, 0, w, h)
        )
        val detector = FaceDetection.getClient(
            FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE).setMinFaceSize(0.01f).build()
        )
        try {
            for (r in regions) {
                if (r.width() < 64 || r.height() < 64) continue
                val crop = android.graphics.Bitmap.createBitmap(upright, r.left, r.top, r.width(), r.height())
                if (Tasks.await(detector.process(InputImage.fromBitmap(fit(crop, MAX_SIDE), 0))).isNotEmpty()) return true
            }
        } finally {
            detector.close()
        }
        return false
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
