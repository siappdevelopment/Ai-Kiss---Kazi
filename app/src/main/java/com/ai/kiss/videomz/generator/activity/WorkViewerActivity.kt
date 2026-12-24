package com.ai.kiss.videomz.generator.activity

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.MediaController
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import com.ai.kiss.videomz.generator.ads.AdScreenActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.databinding.ActivityWorkViewerBinding
import java.io.File

/** Shows one saved creation inside the app: a photo, or a video with play / pause / seek controls. */
class WorkViewerActivity : AdScreenActivity() {
    /** Bottom ad: the "Work_Viewer_Screen" object of ad_config.json / Remote Config (banner or native). */
    override val adKey = "Work_Viewer_Screen"

    private lateinit var binding: ActivityWorkViewerBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // TODO: screenshot protection is off for now; remove the comment to block screenshots / screen recording of the result
        // window.setFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE, android.view.WindowManager.LayoutParams.FLAG_SECURE)
        binding = ActivityWorkViewerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.viewerRoot) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.btnBack.updateLayoutParams<android.widget.FrameLayout.LayoutParams> {
                topMargin = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars()).top + (12 * resources.displayMetrics.density).toInt()
            }
            insets
        }
        binding.btnBack.setOnClickListener { finish() }

        val path = intent.getStringExtra(EXTRA_PATH)
        val file = path?.let(::File)
        if (file == null || !file.exists()) return fail()

        if (intent.getBooleanExtra(EXTRA_IS_VIDEO, false)) showVideo(file) else showPhoto(file)
    }

    private fun showPhoto(file: File) {
        val bitmap = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() ?: return fail()
        binding.ivPhoto.setImageBitmap(bitmap)
        binding.ivPhoto.visibility = View.VISIBLE
    }

    private fun showVideo(file: File) {
        val video = binding.videoView
        video.visibility = View.VISIBLE
        val controller = MediaController(this)
        controller.setAnchorView(video)
        video.setMediaController(controller)
        video.setOnErrorListener { _, _, _ -> fail(); true }
        video.setOnPreparedListener { it.isLooping = false }
        video.setVideoURI(Uri.fromFile(file))
        video.start()
    }

    private fun fail() {
        Toast.makeText(this, R.string.my_works_open_failed, Toast.LENGTH_SHORT).show()
        finish()
    }

    override fun onPause() {
        super.onPause()
        if (binding.videoView.isPlaying) binding.videoView.pause()
    }

    companion object {
        private const val EXTRA_PATH = "path"
        private const val EXTRA_IS_VIDEO = "is_video"

        fun intent(context: Context, path: String, isVideo: Boolean) =
            Intent(context, WorkViewerActivity::class.java)
                .putExtra(EXTRA_PATH, path)
                .putExtra(EXTRA_IS_VIDEO, isVideo)
    }

    // counted like the AdScreenActivity screens: "interads" "open" = an ad when this screen opens, "back" = an ad when it is left
    private var leaveCounted = false

    override fun finish() {
        if (!leaveCounted && !isFinishing) {
            leaveCounted = true
            if (com.ai.kiss.videomz.generator.ads.AdsManager.onScreenBack(this) { super.finish() }) return
        }
        super.finish()
    }
}
