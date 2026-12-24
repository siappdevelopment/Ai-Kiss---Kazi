package com.ai.kiss.videomz.generator.activity

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.SeekBar
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.ai.kiss.videomz.generator.ads.AdRemoteConfig
import com.ai.kiss.videomz.generator.ads.AdScreenActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.databinding.ActivityGenerationBinding
import com.ai.kiss.videomz.generator.model.WorkItem
import com.ai.kiss.videomz.generator.repo.ToolRequest
import com.ai.kiss.videomz.generator.repo.WorkRepo
import com.ai.kiss.videomz.generator.view.ConfirmSheet
import com.ai.kiss.videomz.generator.view.ResultVideoPlayer
import com.ai.kiss.videomz.generator.view.SheetOption
import com.ai.kiss.videomz.generator.viewmodel.GenPhase
import com.ai.kiss.videomz.generator.viewmodel.GenerationViewModel
import java.io.File
import java.util.concurrent.Executors

/**
 * The generation flow, as in the design: "Creating Your Magic" progress -> either "Generation
 * Failed" (Retry / Back) or the result (video player or photo with Before / After, Download,
 * Share, Create Again, Report). The generation itself is simulated for now, see
 * [GenerationViewModel]; the finished file is saved into My Works.
 */
class GenerationActivity : AdScreenActivity() {

    /** its own ads: the interstitial at 100%, and Result_Screen back / download */
    override val interScreen = false

    /** The progress screen has the "Generation_Screen" bottom ad, the result the "Result_Screen" one (when that object has its own ad settings). */
    override val adKey: String
        get() = if ((showingResult || viewPath != null) && runCatching { AdRemoteConfig.getInstance().ads.containsKey("Result_Screen") }.getOrDefault(false)) "Result_Screen" else "Generation_Screen"

    private lateinit var binding: ActivityGenerationBinding
    private val viewModel: GenerationViewModel by viewModels()
    private val io = Executors.newSingleThreadExecutor()

    private val isVideo get() = intent.getBooleanExtra(EXTRA_IS_VIDEO, true)
    /** Set when My Works opens a finished creation: this screen then only shows it (no job, no generation ad). */
    private val viewPath: String? get() = intent.getStringExtra(EXTRA_VIEW_PATH)
    private val inputUri: Uri? get() = intent.getStringExtra(EXTRA_INPUT_URI)?.let(Uri::parse)

    /** Present when an AI tool started this flow (API-backed instead of the demo). */
    private val toolRequest: ToolRequest?
        get() = if (android.os.Build.VERSION.SDK_INT >= 33)
            intent.getSerializableExtra(EXTRA_TOOL, ToolRequest::class.java)
        else @Suppress("DEPRECATION") (intent.getSerializableExtra(EXTRA_TOOL) as? ToolRequest)

    private var player: ResultVideoPlayer? = null
    private var durationText = ""
    private var showingResult = false
    private var resultAdPending = false

    private val backWhileRunning = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() = askCancel()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // TODO: screenshot protection is off for now; remove the comment to block screenshots / screen recording of the result
        // window.setFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE, android.view.WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        binding = ActivityGenerationBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.genRoot) { v, insets ->
            // ignoringVisibility: the share sheet hides the status bar for a moment, and the screen must not jump up with it
            val bars = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(left = bars.left, top = bars.top, right = bars.right)
            insets
        }
        onBackPressedDispatcher.addCallback(this, backWhileRunning)
        onBackPressedDispatcher.addCallback(this, backOnResult)

        setupProgress()
        setupFailed()
        setupResultTexts()

        val existing = viewPath
        if (existing != null) viewModel.showExisting(WorkItem(existing, isVideo, File(existing).lastModified()))
        else viewModel.startIfNeeded(isVideo, toolRequest)
        viewModel.progress.observe(this) { renderProgress(it) }
        viewModel.phase.observe(this) { renderPhase(it) }
    }

    // ---- progress ----------------------------------------------------------------------------

    private fun setupProgress() {
        inputUri?.let {
            binding.ivGenPhoto.imageTintList = null
            binding.ivGenPhoto.setPadding(0, 0, 0, 0)
            binding.ivGenPhoto.scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            binding.ivGenPhoto.setImageURI(it)
        }
        binding.btnBackground.setOnClickListener { openWorks() }
        binding.btnCancel.setOnClickListener { askCancel() }
        // Debug builds only: long-press the percentage to preview the "Generation Failed" screen
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            binding.tvPercent.setOnLongClickListener {
                viewModel.fail()
                true
            }
        }
    }

    private fun renderProgress(percent: Int) {
        binding.ring.setProgressCompat(percent, true)
        binding.tvPercent.text = getString(R.string.gen_percent, percent)
        binding.tvStage.setText(
            when {
                percent < 25 -> R.string.gen_stage_1
                percent < 50 -> R.string.gen_stage_2
                percent < 85 -> R.string.gen_stage_3
                else -> R.string.gen_stage_4
            }
        )
    }

    private fun askCancel() {
        ConfirmSheet.show(
            context = this,
            icon = R.drawable.ic_d_alert,
            title = R.string.gen_cancel_title,
            message = R.string.gen_cancel_body,
            primary = R.string.gen_cancel_no,
            secondary = R.string.gen_cancel_yes,
            onSecondary = {
                viewModel.cancel()
                finish()
            }
        )
    }

    // ---- failed ------------------------------------------------------------------------------

    private fun setupFailed() {
        binding.tvFailedBody.setText(if (isVideo) R.string.gen_failed_video else R.string.gen_failed_photo)
        binding.btnRetry.setOnClickListener { viewModel.retry() }
        binding.btnFailedBack.setOnClickListener { finish() }
    }

    // ---- phases ------------------------------------------------------------------------------

    private fun renderPhase(phase: GenPhase) {
        // 100% -> interstitial -> result: the screen stays on the finished ring until the ad is closed
        if (phase == GenPhase.RESULT && !viewModel.resultAdDone) {
            if (resultAdPending) return
            resultAdPending = true
            binding.root.postDelayed({
                if (isFinishing || isDestroyed) return@postDelayed
                com.ai.kiss.videomz.generator.ads.AdsManager.onGenerationDone(this) {
                    viewModel.resultAdDone = true
                    resultAdPending = false
                    if (!isFinishing && !isDestroyed) renderPhase(GenPhase.RESULT)
                }
            }, 600)
            return
        }
        binding.panelProgress.visibility = if (phase == GenPhase.RUNNING) View.VISIBLE else View.GONE
        binding.panelFailed.visibility = if (phase == GenPhase.FAILED) View.VISIBLE else View.GONE
        binding.panelResult.visibility = if (phase == GenPhase.RESULT) View.VISIBLE else View.GONE
        // While running, Back asks to cancel; afterwards it just leaves
        backWhileRunning.isEnabled = phase == GenPhase.RUNNING
        backOnResult.isEnabled = phase == GenPhase.RESULT
        if (phase == GenPhase.FAILED) {
            val msg = viewModel.errorMessage
            if (!msg.isNullOrBlank() && toolRequest != null) binding.tvFailedBody.text = msg
        }
        if (phase == GenPhase.RESULT) viewModel.result?.let { showResult(it) }
    }

    // ---- result ------------------------------------------------------------------------------

    private fun setupResultTexts() {
        val video = isVideo
        binding.tvResultTitle.setText(if (video) R.string.gen_result_video else R.string.gen_result_photo)
        binding.tvDownload.setText(if (video) R.string.gen_download_video else R.string.gen_download_photo)
        binding.tvShare.setText(if (video) R.string.gen_share_video else R.string.gen_share_photo)
        binding.btnAgain.setText(if (video) R.string.gen_again_video else R.string.gen_again_photo)
        binding.btnAnotherStyle.visibility = if (video) View.GONE else View.VISIBLE
        // the video plays in its own screen (the play icon), so there is no seek bar here
        binding.rowSeek.visibility = View.GONE
        binding.rowBeforeAfter.visibility = if (video || viewPath != null) View.GONE else View.VISIBLE
    }

    private fun showResult(item: WorkItem) {
        if (showingResult) return
        showingResult = true
        // opened from My Works the screen started with the result ad already
        if (viewPath == null && adKey == "Result_Screen") switchBottomAd()

        binding.btnResultBack.setOnClickListener { leaveResult() }
        binding.btnToWorks.setOnClickListener { openWorks() }
        binding.btnDownload.setOnClickListener { downloadAfterAd(item) }
        renderDownloadButton()
        binding.btnShare.setOnClickListener { share(item) }

        if (item.isVideo) showVideo(item) else showPhoto(item)
    }

    /** The back arrow (and the back key on the result): the interstitial of Result_Screen "Back_Interstitial" first, then the screen closes. */
    private fun leaveResult() {
        // AdsManager.onAction: with "interads": "open" the back ad is skipped, it only runs in "back" mode
        com.ai.kiss.videomz.generator.ads.AdsManager.onAction(this, "inter_result_back") { finish() }
    }

    private val backOnResult = object : androidx.activity.OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = leaveResult()
    }

    private fun downloadAdKind(): String = runCatching { com.ai.kiss.videomz.generator.ads.AdRemoteConfig.getInstance().resultDownloadAd }.getOrDefault("none")

    /** With a Download ad on (Result_Screen "Download_Ad") the button wears the premium crown and says "Show Ad". */
    private fun renderDownloadButton() {
        val withAd = downloadAdKind() != "none" && !com.ads.module.billing.AppPurchase.getInstance().isPurchased(this)
        binding.ivDownload.setImageResource(if (withAd) R.drawable.ic_d_crown else R.drawable.ic_d_download)
        binding.tvDownload.setText(if (isVideo) R.string.gen_download_video else R.string.gen_download_photo)
        binding.tvDownloadAd.visibility = if (withAd) View.VISIBLE else View.GONE
    }

    /** Download: first the ad ("reward" = a rewarded ad, "inter" = an interstitial), then the file is saved. An ad that cannot load never blocks the download. */
    private fun downloadAfterAd(item: WorkItem) {
        val premium = com.ads.module.billing.AppPurchase.getInstance().isPurchased(this)
        when (if (premium) "none" else downloadAdKind()) {
            "reward" -> com.ai.kiss.videomz.generator.view.NoCoinsSheet.loadRewarded(this) { earned ->
                // watched = download; ad that could not be shown = download anyway; closed early = no download
                if (earned || !com.ai.kiss.videomz.generator.ads.AdsManager.rewardedUnavailable) download(item)
            }
            "inter" -> com.ai.kiss.videomz.generator.ads.AdsManager.onAction(this, "inter_result_download") { download(item) }
            else -> download(item)
        }
    }

    private fun showVideo(item: WorkItem) {
        binding.resultVideo.visibility = View.VISIBLE
        binding.tvMediaInfo.visibility = View.VISIBLE
        // The preview only shows the first frame; the play icon (or a tap on the video) opens the player screen
        binding.btnPlay.visibility = View.VISIBLE
        val p = ResultVideoPlayer(
            textureView = binding.resultVideo,
            path = item.path,
            onProgress = { },
            onPlayingChanged = { },
            onDuration = { ms ->
                durationText = formatDuration(ms)
                binding.tvMediaInfo.text = durationText
            }
        )
        player = p
        val openPlayer = View.OnClickListener {
            startActivity(com.ai.kiss.videomz.generator.activity.WorkViewerActivity.intent(this, item.path, true))
        }
        binding.resultVideo.setOnClickListener(openPlayer)
        binding.btnPlay.setOnClickListener(openPlayer)
        binding.btnReplay.setOnClickListener(openPlayer)
    }

    private fun showPhoto(item: WorkItem) {
        binding.resultImage.visibility = View.VISIBLE
        binding.resultBlur.visibility = View.VISIBLE
        val after = Uri.fromFile(File(item.path))
        val before = inputUri
        fun render(showAfter: Boolean) {
            binding.btnAfter.isSelected = showAfter
            binding.btnBefore.isSelected = !showAfter
            val uri = if (showAfter) after else before
            if (uri != null) {
                binding.resultImage.setImageURI(uri)
                binding.resultBlur.setImageBitmap(com.ai.kiss.videomz.generator.view.CreateForm.blurSource(binding.resultBlur, uri))
            } else {
                binding.resultImage.setImageResource(R.drawable.tpl_casual)
                binding.resultBlur.setImageResource(R.drawable.tpl_casual)
            }
        }
        binding.btnBefore.setOnClickListener { render(false) }
        binding.btnAfter.setOnClickListener { render(true) }
        render(true)
    }

    private fun formatDuration(ms: Int): String {
        val total = (ms + 500) / 1000
        return "%d:%02d".format(total / 60, total % 60)
    }

    private fun download(item: WorkItem) {
        io.execute {
            val ok = WorkRepo.saveToGallery(applicationContext, item)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (ok) showDownloadSuccess()
                else Toast.makeText(this, R.string.my_works_download_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** Design "Download Success" sheet: Done closes it, Open My Works jumps to the My Works tab. */
    private fun showDownloadSuccess() {
        ConfirmSheet.show(
            context = this,
            icon = R.drawable.ic_d_check,
            title = R.string.gen_download_success,
            message = R.string.gen_download_success_body,
            primary = R.string.gen_done,
            secondary = R.string.gen_open_works,
            onSecondary = { openWorks() },
            iconColor = getColor(R.color.app_success)
        )
    }

    private fun share(item: WorkItem) {
        // the copy (named with the date and time) is made off the main thread; the chooser opens when it is ready
        io.execute {
            val uri = WorkRepo.shareCopyUri(applicationContext, item)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val send = Intent(Intent.ACTION_SEND)
                    .setType(WorkRepo.mimeType(item))
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                try {
                    startActivity(Intent.createChooser(send, null))
                } catch (e: ActivityNotFoundException) {
                    Toast.makeText(this, R.string.gen_share_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun report() {
        val reasons = intArrayOf(R.string.gen_report_1, R.string.gen_report_2, R.string.gen_report_3, R.string.gen_report_4)
        ConfirmSheet.show(
            context = this,
            icon = R.drawable.ic_d_flag,
            title = R.string.gen_report_title,
            message = R.string.gen_report_body,
            secondary = R.string.setting_cancel,
            options = reasons.map { reason ->
                // TODO: send the report to the backend once it exists
                SheetOption(R.drawable.ic_d_flag, reason) {
                    Toast.makeText(this, R.string.gen_report_thanks, Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    /** Leaves this screen and opens My Works (generation keeps going in the ViewModel only while open). */
    private fun openWorks() {
        // opened from My Works: it is the screen below this one
        if (viewPath != null) { finish(); return }
        startActivity(
            Intent(this, MyWorkActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )
        finish()
    }

    override fun onPause() {
        super.onPause()
        player?.onPause()
    }

    override fun onDestroy() {
        player?.release()
        player = null
        io.shutdown()
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_IS_VIDEO = "is_video"
        private const val EXTRA_INPUT_URI = "input_uri"
        private const val EXTRA_TOOL = "tool_request"
        private const val EXTRA_VIEW_PATH = "view_path"

        /** A finished creation from My Works: shows the result screen (Download / Share) for that file. */
        fun viewIntent(context: android.content.Context, path: String, isVideo: Boolean): Intent =
            newIntent(context, isVideo = isVideo).putExtra(EXTRA_VIEW_PATH, path)

        /** An AI tool job: the photos and fields in [request] are sent to our API; [input] is the "Before" photo. */
        fun newToolIntent(context: android.content.Context, request: ToolRequest, input: Uri?, isVideo: Boolean = false): Intent =
            newIntent(context, isVideo = isVideo, input = input).putExtra(EXTRA_TOOL, request)

        /** [input] is the user's photo (shown in the progress ring and as the "Before" image). */
        fun newIntent(context: android.content.Context, isVideo: Boolean, input: Uri? = null): Intent =
            Intent(context, GenerationActivity::class.java)
                .putExtra(EXTRA_IS_VIDEO, isVideo)
                .putExtra(EXTRA_INPUT_URI, input?.toString())
    }
}
