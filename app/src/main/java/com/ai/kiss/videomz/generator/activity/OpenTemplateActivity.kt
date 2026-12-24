package com.ai.kiss.videomz.generator.activity

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.ai.kiss.videomz.generator.ads.AdScreenActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.databinding.ActivityOpenTemplateBinding
import com.ai.kiss.videomz.generator.databinding.ViewPhotoSlotBinding
import com.ai.kiss.videomz.generator.model.Template
import com.ai.kiss.videomz.generator.view.ConfirmSheet
import com.ai.kiss.videomz.generator.view.SheetOption
import com.ai.kiss.videomz.generator.viewmodel.OpenTemplateViewModel
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Template detail: preview, the photo slots (1 or 2), consent and the Generate button, laid out
 * exactly like the design. Generation itself is not built yet, so the button only validates.
 */
class OpenTemplateActivity : AdScreenActivity() {
    override val adKey = "Open_Template_Screen"
    override val interScreen = true


    private lateinit var binding: ActivityOpenTemplateBinding
    private val viewModel: OpenTemplateViewModel by viewModels()

    private var twoPhotos = false
    private var isVideo = true

    /** Set for a template from the free mytrend API: generated for real, no coins. */
    private var remote = false
    private var templateId: String? = null

    /** Set for a still-image template of GET /api/images: generated on the server through this endpoint (it charges the coins). */
    private var endpoint: String? = null
    private var apiCost = 0
    private var apiFields: List<String> = emptyList()

    private val pickPhoto = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val slot = viewModel.pendingSlot
        viewModel.pendingSlot = -1
        if (uri != null && slot >= 0) {
            checkAndSet(slot, uri)
        }
    }

    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val slot = viewModel.pendingSlot
        val uri = viewModel.cameraUri
        viewModel.pendingSlot = -1
        viewModel.cameraUri = null
        if (saved && uri != null && slot >= 0) {
            checkAndSet(slot, uri)
        }
    }

    /** Real template preview video (API url or res/raw/mytrend_<id>); null = simulated progress only. */
    private var previewUri: android.net.Uri? = null

    private fun setupPreviewVideo() {
        if (!isVideo) return
        previewUri = intent.getStringExtra(EXTRA_VIDEO_URL)?.takeIf { it.isNotBlank() }?.let { android.net.Uri.parse(it) }
            ?: templateId?.let { id ->
                resources.getIdentifier("mytrend_" + id.lowercase(), "raw", packageName)
                    .takeIf { it != 0 }
                    ?.let { android.net.Uri.parse("android.resource://$packageName/$it") }
            }
        val uri = previewUri ?: return
        val v = binding.previewVideo
        val radius = 20f * resources.displayMetrics.density
        v.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: android.view.View, outline: android.graphics.Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, radius)
            }
        }
        v.clipToOutline = true
        // the preview is cached on the phone: from the file it starts at once, otherwise it downloads (about 1 s) and then plays;
        // when the download fails the video is streamed from the url
        val remoteUrl = uri.toString().takeIf { it.startsWith("http") }
        if (remoteUrl != null) {
            val cached = com.ai.kiss.videomz.generator.view.PreviewCache.cached(this, remoteUrl)
            if (cached != null) v.setVideoPath(cached.path)
            else com.ai.kiss.videomz.generator.view.PreviewCache.fetch(this, remoteUrl) { f ->
                if (isFinishing || isDestroyed) return@fetch
                if (f != null) v.setVideoPath(f.path) else v.setVideoURI(uri)
            }
        } else v.setVideoURI(uri)
        v.setOnPreparedListener { it.isLooping = false; it.setVolume(0f, 0f) }
        v.setOnCompletionListener {
            viewModel.previewPlaying = false
            viewModel.previewProgress = 100
            binding.ivPreview.visibility = android.view.View.VISIBLE
            v.visibility = android.view.View.GONE
            renderPreview()
        }
        v.setOnErrorListener { _, _, _ ->
            previewUri = null
            viewModel.previewPlaying = false
            v.visibility = android.view.View.GONE
            binding.ivPreview.visibility = android.view.View.VISIBLE
            renderPreview()
            true
        }
        // the real preview plays by itself the first time the screen opens (muted; the play button pauses / replays it)
        if (!viewModel.previewPlaying && viewModel.previewProgress == 0) binding.root.post { if (!isFinishing) togglePreview() }
    }

    /** Advances the simulated preview playback every 200ms (+4%), like the design. */
    private val previewTick = object : Runnable {
        override fun run() {
            if (previewUri != null) {
                val v = binding.previewVideo
                val dur = v.duration
                if (dur > 0) viewModel.previewProgress = (v.currentPosition * 100L / dur).toInt().coerceIn(0, 100)
                if (viewModel.previewPlaying) binding.root.postDelayed(this, TICK_MS)
                renderPreview()
                return
            }
            val next = viewModel.previewProgress + 4
            if (next >= 100) {
                viewModel.previewProgress = 100
                viewModel.previewPlaying = false
            } else {
                viewModel.previewProgress = next
                binding.root.postDelayed(this, TICK_MS)
            }
            renderPreview()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityOpenTemplateBinding.inflate(layoutInflater)
        setContentView(binding.root)

        twoPhotos = intent.getBooleanExtra(EXTRA_TWO_PHOTOS, false)
        if (savedInstanceState == null) com.ai.kiss.videomz.generator.analytics.Track.templateOpen(intent.getStringExtra(EXTRA_NAME).orEmpty(), intent.getBooleanExtra(EXTRA_IS_VIDEO, true))
        isVideo = intent.getBooleanExtra(EXTRA_IS_VIDEO, true)
        remote = intent.getBooleanExtra(EXTRA_REMOTE, false)
        templateId = intent.getStringExtra(EXTRA_TEMPLATE_ID)
        endpoint = intent.getStringExtra(EXTRA_ENDPOINT)
        apiCost = intent.getIntExtra(EXTRA_COST, 0)
        apiFields = intent.getStringArrayListExtra(EXTRA_API_FIELDS).orEmpty()

        val density = resources.displayMetrics.density
        ViewCompat.setOnApplyWindowInsetsListener(binding.templateRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(left = bars.left, right = bars.right)
            binding.topBar.updatePadding(top = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars()).top + (8 * density).toInt())
            binding.ctaBar.updatePadding(bottom = bars.bottom + (16 * density).toInt())
            insets
        }

        binding.tvTitle.text = intent.getStringExtra(EXTRA_NAME).orEmpty()
        com.ai.kiss.videomz.generator.view.EarnChip.bind(binding.btnCredits, binding.tvCredits, binding.tvEarn)
        intent.getIntExtra(EXTRA_THUMB_RES, 0).takeIf { it != 0 }?.let {
            binding.ivPreview.setImageResource(it)
            binding.ivPreviewBg.setImageResource(it)
            binding.ivPhotoC.setImageResource(it)
        }
        setupPreviewBlur()
        if (remote) {
            templateId?.let { com.ai.kiss.videomz.generator.view.RemoteImage.localThumb(this, it) }?.takeIf { it != 0 }?.let {
                binding.ivPreview.setImageResource(it)
                binding.ivPreviewBg.setImageResource(it)
                binding.ivPhotoC.setImageResource(it)
            }
        }
        if ((remote || endpoint != null) && (intent.getStringExtra(EXTRA_THUMB_URL) != null || intent.getStringExtra(EXTRA_VIDEO_URL) != null)) {
            val thumb = intent.getStringExtra(EXTRA_THUMB_URL)
            val video = intent.getStringExtra(EXTRA_VIDEO_URL)
            com.ai.kiss.videomz.generator.view.RemoteImage.load(binding.ivPreview, thumb, video, R.drawable.template_thumb_1)
            com.ai.kiss.videomz.generator.view.RemoteImage.load(binding.ivPreviewBg, thumb, video, R.drawable.template_thumb_1)
            com.ai.kiss.videomz.generator.view.RemoteImage.load(binding.ivPhotoC, thumb, video, R.drawable.template_thumb_1)
        }

        savedStyleIndex = savedInstanceState?.getInt(STATE_STYLE, 0) ?: 0
        setupSlots()
        setupStyle()
        setupPreviewVideo()
        binding.btnBack.setOnClickListener { finish() }
        binding.btnPlay.setOnClickListener { togglePreview() }
        binding.btnGenerate.setOnClickListener { onGenerate() }

        renderSlots()
        renderPreview()
        renderCta()
    }

    // ---- photo slots ----------------------------------------------------------------------

    private fun setupSlots() {
        val first = binding.slotA
        val second = binding.slotB
        // Design: two photos -> two 170dp slots; one photo -> one 190dp slot spanning the width
        second.root.visibility = if (twoPhotos) View.VISIBLE else View.GONE
        val height = ((if (twoPhotos) 170 else 190) * resources.displayMetrics.density).toInt()
        first.root.layoutParams = first.root.layoutParams.also { it.height = height }
        second.root.layoutParams = second.root.layoutParams.also { it.height = height }

        first.tvLabel.setText(if (twoPhotos) R.string.tpl_add_first else R.string.tpl_add_photo)
        first.tvSub.setText(if (twoPhotos) R.string.tpl_photo_1 else R.string.tpl_tap_upload)
        second.tvLabel.setText(R.string.tpl_add_second)
        second.tvSub.setText(R.string.tpl_photo_2)
        // API templates say which person goes where; the order matters for the face swap
        val labels = intent.getStringArrayListExtra(EXTRA_SLOT_LABELS).orEmpty()
        if (remote && twoPhotos && labels.size >= 2) {
            first.tvSub.text = labels[0]
            second.tvSub.text = labels[1]
        }

        bindSlotClicks(first, 0)
        bindSlotClicks(second, 1)
    }

    /** The card sides behind the (fitted) preview show a blurred copy of it. */
    private fun setupPreviewBlur() {
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            binding.ivPreviewBg.setRenderEffect(
                android.graphics.RenderEffect.createBlurEffect(48f, 48f, android.graphics.Shader.TileMode.CLAMP)
            )
        } else binding.ivPreviewBg.alpha = 0.4f
    }

    private var styleIndex = 0

    /** Style chips + a free description, shown only when the API lists style_title / style_desc for this template. */
    private fun setupStyle() {
        if ("style_title" !in apiFields && "style_desc" !in apiFields) return
        styleIndex = savedStyleIndex.coerceIn(0, STYLES.size - 1)
        val inflater = android.view.LayoutInflater.from(this)
        val chips = ArrayList<View>()
        STYLES.forEachIndexed { index, res ->
            val chip = com.ai.kiss.videomz.generator.databinding.ItemStyleChipBinding.inflate(inflater, binding.styleChips, false).root
            chip.id = View.generateViewId()
            chip.setText(res)
            chip.isSelected = index == styleIndex
            chip.setOnClickListener {
                styleIndex = index
                chips.forEachIndexed { i, c -> c.isSelected = i == index }
            }
            binding.styleChips.addView(chip)
            chips.add(chip)
        }
        binding.styleFlow.referencedIds = chips.map { it.id }.toIntArray()
    }

    private var savedStyleIndex = 0

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_STYLE, styleIndex)
    }

    private fun bindSlotClicks(slot: ViewPhotoSlotBinding, index: Int) {
        slot.root.setOnClickListener { if (viewModel.photo(index) == null) pick(index) }
        slot.btnReplace.setOnClickListener { pick(index) }
        slot.btnRemove.setOnClickListener {
            viewModel.setPhoto(index, null)
            renderSlots()
            renderCta()
        }
    }

    /**
     * Fills the slot like centerCrop but keeps the TOP of the photo, so portrait photos do not lose
     * the head (centerCrop trims equally from the top and the bottom). Re-applied when the size changes.
     */
    private fun applyTopCrop(view: android.widget.ImageView) {
        view.scaleType = android.widget.ImageView.ScaleType.MATRIX
        val update = {
            val drawable = view.drawable
            val vw = view.width - view.paddingLeft - view.paddingRight
            val vh = view.height - view.paddingTop - view.paddingBottom
            if (drawable != null && vw > 0 && vh > 0 &&
                drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0
            ) {
                val scale = maxOf(vw / drawable.intrinsicWidth.toFloat(), vh / drawable.intrinsicHeight.toFloat())
                view.imageMatrix = android.graphics.Matrix().apply {
                    setScale(scale, scale)
                    postTranslate((vw - drawable.intrinsicWidth * scale) / 2f, 0f)
                }
            }
        }
        update()
        if (view.getTag(R.id.ivPhoto) == null) {
            view.setTag(R.id.ivPhoto, true)
            view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> update() }
        }
    }

    /** A photo is only accepted when a face is found; otherwise the Invalid Photo sheet opens. */
    private fun checkAndSet(slot: Int, uri: android.net.Uri) =
        com.ai.kiss.videomz.generator.view.FaceCheck.verify(this, uri, {
            viewModel.setPhoto(slot, uri)
            renderSlots()
            renderCta()
        }, { pick(slot) }, { reloadBottomAd() })

    /** Tapping a slot (or Replace) first asks where the photo comes from, for exactly that slot. */
    private fun pick(index: Int) {
        viewModel.pendingSlot = index
        ConfirmSheet.show(
            context = this,
            icon = R.drawable.ic_d_image,
            title = R.string.tpl_source_title,
            message = R.string.tpl_source_body,
            secondary = R.string.setting_cancel,
            options = listOf(
                SheetOption(R.drawable.ic_d_image, R.string.tpl_choose_picker) {
                    com.ai.kiss.videomz.generator.ads.AppOpenLimiter.skipNextReturn()
                    pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                SheetOption(R.drawable.ic_d_camera, R.string.tpl_take_photo) { launchCamera() }
            ),
            onDismiss = { reloadBottomAd() }
        )
    }

    private fun launchCamera() {
        try {
            val folder = java.io.File(cacheDir, "captures").apply { mkdirs() }
            val file = java.io.File.createTempFile("capture_", ".jpg", folder)
            val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            viewModel.cameraUri = uri
            com.ai.kiss.videomz.generator.ads.AppOpenLimiter.skipNextReturn()
            takePhoto.launch(uri)
        } catch (e: android.content.ActivityNotFoundException) {
            Toast.makeText(this, R.string.tpl_no_camera, Toast.LENGTH_SHORT).show()
        } catch (e: java.io.IOException) {
            Toast.makeText(this, R.string.tpl_no_camera, Toast.LENGTH_SHORT).show()
        }
    }

    private fun renderSlots() {
        renderSlot(binding.slotA, 0)
        if (twoPhotos) renderSlot(binding.slotB, 1)
    }

    private fun renderSlot(slot: ViewPhotoSlotBinding, index: Int) {
        val uri = viewModel.photo(index)
        val filled = uri != null
        slot.root.isSelected = filled
        slot.ivPhoto.visibility = if (filled) View.VISIBLE else View.GONE
        if (filled) {
            slot.ivPhoto.setImageURI(uri)
            applyTopCrop(slot.ivPhoto)
        } else {
            slot.ivPhoto.setImageDrawable(null)
        }
        val emptyState = if (filled) View.GONE else View.VISIBLE
        slot.ivPlus.visibility = emptyState
        slot.tvLabel.visibility = emptyState
        slot.tvSub.visibility = emptyState
        val buttons = if (filled) View.VISIBLE else View.GONE
        slot.btnReplace.visibility = buttons
        slot.btnRemove.visibility = buttons
    }

    // ---- preview --------------------------------------------------------------------------

    private fun togglePreview() {
        if (!isVideo) return
        val video = binding.previewVideo
        val real = previewUri != null
        if (viewModel.previewPlaying) {
            viewModel.previewPlaying = false
            binding.root.removeCallbacks(previewTick)
            if (real) video.pause()
        } else {
            if (viewModel.previewProgress >= 100) viewModel.previewProgress = 0
            viewModel.previewPlaying = true
            if (real) {
                video.visibility = android.view.View.VISIBLE
                binding.ivPreview.visibility = android.view.View.INVISIBLE
                video.start()
            }
            binding.root.postDelayed(previewTick, TICK_MS)
        }
        renderPreview()
    }

    private fun renderPreview() {
        if (!isVideo) {
            binding.btnPlay.visibility = View.GONE
            binding.previewProgress.visibility = View.GONE
            binding.tvPreviewLabel.visibility = View.GONE
            binding.previewFade.visibility = View.GONE
            return
        }
        binding.previewProgress.setProgressCompat(viewModel.previewProgress, false)
        binding.btnPlay.setImageResource(if (viewModel.previewPlaying) R.drawable.ic_d_pause else R.drawable.ic_d_play)
    }

    override fun onResume() {
        super.onResume()
        if (!isVideo) return
        // The timer is stopped while the screen is not visible; continue if it was playing
        if (viewModel.previewPlaying) {
            if (previewUri != null) binding.previewVideo.start()
            binding.root.removeCallbacks(previewTick)
            binding.root.postDelayed(previewTick, TICK_MS)
        }
    }

    override fun onPause() {
        if (isVideo) {
            binding.root.removeCallbacks(previewTick)
            if (previewUri != null && binding.previewVideo.isPlaying) binding.previewVideo.pause()
        }
        super.onPause()
    }

    // ---- generate --------------------------------------------------------------------------

    /** Every video costs coins, the kissing templates of the mytrend API too. */
    private val cost: Int get() = if (apiCost > 0) apiCost else if (isVideo) VIDEO_COST else PHOTO_COST

    private fun renderCta() {
        binding.btnGenerate.isSelected = viewModel.isValid(twoPhotos)
        binding.tvGenerate.setText(if (isVideo) R.string.tpl_generate_video else R.string.tpl_generate_photo)
        binding.tvCost.text = cost.toString()
        binding.ivCostCoin.visibility = View.VISIBLE
        binding.tvCost.visibility = View.VISIBLE
    }

    private fun onGenerate() {
        when {
            !viewModel.isValid(twoPhotos) ->
                Toast.makeText(this, R.string.tpl_need_photos, Toast.LENGTH_SHORT).show()
            viewModel.credits < cost -> showNotEnoughCredits()
            endpoint != null -> ConfirmSheet.confirmGenerate(this, cost, viewModel.credits, onDismiss = { reloadBottomAd() }) {
                startImageGeneration()
            }
            remote -> ConfirmSheet.confirmGenerate(this, cost, viewModel.credits, onDismiss = { reloadBottomAd() }, localOnly = true) {
                startFreeGeneration()
            }
            else -> ConfirmSheet.confirmGenerate(this, cost, viewModel.credits, onDismiss = { reloadBottomAd() }) {
                startActivity(GenerationActivity.newIntent(this, isVideo = isVideo, input = viewModel.photoA))
            }
        }
    }

    /**
     * POST <endpoint> (multipart): device_id is added by the API layer, the photos go as `image` (sent twice for two photos).
     * style_title / style_desc are sent only when the template lists them (no preset prompt on the server).
     */
    private fun startImageGeneration() {
        val files = LinkedHashMap<String, String>()
        viewModel.photoA?.let { files["image"] = it.toString() }
        if (twoPhotos) viewModel.photoB?.let { files["image#2"] = it.toString() }
        android.util.Log.d("KissUpload", "GENERATE template=$templateId endpoint=$endpoint twoPhotos=$twoPhotos photoA=${viewModel.photoA} photoB=${viewModel.photoB} files=${files.keys}")
        val fields = HashMap<String, String>()
        val title = getString(STYLES[styleIndex.coerceIn(0, STYLES.size - 1)])
        val typed = binding.etStyleDesc.text?.toString()?.trim().orEmpty()
        if ("style_title" in apiFields) fields["style_title"] = title
        if ("style_desc" in apiFields) fields["style_desc"] = if (typed.isNotEmpty()) typed else "$title style. $DEFAULT_STYLE_DESC"
        val request = com.ai.kiss.videomz.generator.repo.ToolRequest(
            toolId = templateId ?: "ai_photography", endpoint = endpoint.orEmpty(), files = HashMap(files), fields = fields, cost = cost
        )
        startActivity(GenerationActivity.newToolIntent(this, request, viewModel.photoA, isVideo = false))
    }

    /** mytrend API: the coins were taken by the confirm sheet (app side only); the on-screen notice (continuing = confirming) becomes age_confirmed / rights_confirmed. */
    private fun startFreeGeneration() {
        val files = HashMap<String, String>()
        viewModel.photoA?.let { files["image"] = it.toString() }
        if (twoPhotos) viewModel.photoB?.let { files["image_2"] = it.toString() }
        val fields = HashMap<String, String>()
        templateId?.let { fields["template_id"] = it }
        val request = com.ai.kiss.videomz.generator.repo.ToolRequest(
            toolId = "mytrend", endpoint = "/api/mytrend/generate", files = files, fields = fields,
            cost = cost, mytrend = true
        )
        startActivity(GenerationActivity.newToolIntent(this, request, viewModel.photoA, isVideo = true))
    }

    private fun showNotEnoughCredits() {
        com.ai.kiss.videomz.generator.view.NoCoinsSheet.show(this, cost)
    }

    companion object {
        private const val EXTRA_NAME = "extra_name"
        private const val EXTRA_THUMB_RES = "extra_thumb_res"
        private const val EXTRA_TWO_PHOTOS = "extra_two_photos"
        private const val EXTRA_IS_VIDEO = "extra_is_video"
        private const val EXTRA_REMOTE = "extra_remote"
        private const val EXTRA_TEMPLATE_ID = "extra_template_id"
        private const val EXTRA_THUMB_URL = "extra_thumb_url"
        private const val EXTRA_VIDEO_URL = "extra_video_url"
        private const val EXTRA_SLOT_LABELS = "extra_slot_labels"
        private const val STATE_STYLE = "state_style"
        private val STYLES = intArrayOf(
            R.string.ai_style_vintage, R.string.ai_style_dreamy, R.string.ai_style_cinematic,
            R.string.ai_style_realistic, R.string.ai_style_anime, R.string.ai_style_fashion
        )
        private const val EXTRA_ENDPOINT = "extra_endpoint"
        private const val EXTRA_COST = "extra_cost"
        private const val EXTRA_API_FIELDS = "extra_api_fields"
        private const val DEFAULT_STYLE_DESC = "Professional high quality photo, natural lighting, sharp details, realistic skin, flattering pose"
        private const val TICK_MS = 200L
        private const val VIDEO_COST = 30
        private const val PHOTO_COST = 20

        fun newIntent(context: Context, template: Template): Intent =
            Intent(context, OpenTemplateActivity::class.java)
                .putExtra(EXTRA_NAME, template.name)
                .putExtra(EXTRA_THUMB_RES, template.thumbRes)
                .putExtra(EXTRA_TWO_PHOTOS, template.twoPhotos)
                .putExtra(EXTRA_IS_VIDEO, template.isVideo)
                .putExtra(EXTRA_REMOTE, template.remote)
                .putExtra(EXTRA_TEMPLATE_ID, template.id.takeIf { template.remote || template.endpoint != null })
                .putExtra(EXTRA_ENDPOINT, template.endpoint)
                .putExtra(EXTRA_COST, template.cost)
                .putStringArrayListExtra(EXTRA_API_FIELDS, ArrayList(template.apiFields))
                .putExtra(EXTRA_THUMB_URL, template.thumbnailUrl)
                .putExtra(EXTRA_VIDEO_URL, template.videoUrl)
                .putStringArrayListExtra(EXTRA_SLOT_LABELS, ArrayList(template.slotLabels))
    }
}
