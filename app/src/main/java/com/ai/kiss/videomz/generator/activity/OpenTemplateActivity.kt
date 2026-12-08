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
import androidx.appcompat.app.AppCompatActivity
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
class OpenTemplateActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOpenTemplateBinding
    private val viewModel: OpenTemplateViewModel by viewModels()

    private var twoPhotos = false
    private var isVideo = true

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

    /** Advances the simulated preview playback every 200ms (+4%), like the design. */
    private val previewTick = object : Runnable {
        override fun run() {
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
        isVideo = intent.getBooleanExtra(EXTRA_IS_VIDEO, true)

        val density = resources.displayMetrics.density
        ViewCompat.setOnApplyWindowInsetsListener(binding.templateRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(left = bars.left, right = bars.right)
            binding.topBar.updatePadding(top = bars.top + (8 * density).toInt())
            binding.ctaBar.updatePadding(bottom = bars.bottom + (16 * density).toInt())
            insets
        }

        binding.tvTitle.text = intent.getStringExtra(EXTRA_NAME).orEmpty()
        binding.tvCredits.text = viewModel.credits.toString()
        intent.getIntExtra(EXTRA_THUMB_RES, 0).takeIf { it != 0 }?.let {
            binding.ivPreview.setImageResource(it)
            binding.ivPhotoC.setImageResource(it)
        }

        setupSlots()
        binding.btnBack.setOnClickListener { finish() }
        binding.btnCredits.setOnClickListener {
            startActivity(
                Intent(this, PurchaseCreditActivity::class.java)
                    .putExtra(PurchaseCreditActivity.EXTRA_CURRENT_CREDITS, viewModel.credits)
                    // A fast double tap must not stack two Credits screens
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }
        binding.btnPlay.setOnClickListener { togglePreview() }
        binding.btnGuidelines.setOnClickListener { showGuidelines() }
        binding.consentCard.setOnClickListener { toggleConsent() }
        binding.btnGenerate.setOnClickListener { onGenerate() }

        renderSlots()
        renderPreview()
        renderConsent()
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

        bindSlotClicks(first, 0)
        bindSlotClicks(second, 1)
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
        }, { pick(slot) })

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
                    pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                SheetOption(R.drawable.ic_d_camera, R.string.tpl_take_photo) { launchCamera() }
            )
        )
    }

    private fun launchCamera() {
        try {
            val folder = java.io.File(cacheDir, "captures").apply { mkdirs() }
            val file = java.io.File.createTempFile("capture_", ".jpg", folder)
            val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            viewModel.cameraUri = uri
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
        if (viewModel.previewPlaying) {
            viewModel.previewPlaying = false
            binding.root.removeCallbacks(previewTick)
        } else {
            if (viewModel.previewProgress >= 100) viewModel.previewProgress = 0
            viewModel.previewPlaying = true
            binding.root.postDelayed(previewTick, TICK_MS)
        }
        renderPreview()
    }

    private fun renderPreview() {
        binding.previewProgress.setProgressCompat(viewModel.previewProgress, false)
        binding.btnPlay.setImageResource(if (viewModel.previewPlaying) R.drawable.ic_d_pause else R.drawable.ic_d_play)
    }

    override fun onResume() {
        super.onResume()
        // The timer is stopped while the screen is not visible; continue if it was playing
        if (viewModel.previewPlaying) {
            binding.root.removeCallbacks(previewTick)
            binding.root.postDelayed(previewTick, TICK_MS)
        }
    }

    override fun onPause() {
        binding.root.removeCallbacks(previewTick)
        super.onPause()
    }

    // ---- consent, guidelines ---------------------------------------------------------------

    private fun toggleConsent() {
        if (viewModel.consent) {
            viewModel.consent = false
            renderConsent()
            renderCta()
        } else {
            // Same behaviour as before (confirm = consent given, cancel = nothing); new bottom-sheet look
            ConfirmSheet.show(
                context = this,
                icon = R.drawable.ic_d_shield,
                title = R.string.tpl_consent_title,
                message = R.string.tpl_consent_body,
                primary = R.string.tpl_i_confirm,
                onPrimary = {
                    viewModel.consent = true
                    renderConsent()
                    renderCta()
                },
                secondary = R.string.setting_cancel
            )
        }
    }

    private fun renderConsent() {
        binding.ivConsent.isSelected = viewModel.consent
        // The check mark is only visible while confirmed
        binding.ivConsent.imageAlpha = if (viewModel.consent) 255 else 0
    }

    private fun showGuidelines() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.tpl_guidelines_title)
            .setMessage(R.string.tpl_guidelines_body)
            .setPositiveButton(R.string.tpl_got_it, null)
            .show()
    }

    // ---- generate --------------------------------------------------------------------------

    private val cost: Int get() = if (isVideo) VIDEO_COST else PHOTO_COST

    private fun renderCta() {
        binding.btnGenerate.isSelected = viewModel.isValid(twoPhotos)
        binding.tvGenerate.setText(if (isVideo) R.string.tpl_generate_video else R.string.tpl_generate_photo)
        binding.tvCost.text = cost.toString()
    }

    private fun onGenerate() {
        when {
            !viewModel.isValid(twoPhotos) ->
                Toast.makeText(this, R.string.tpl_need_photos, Toast.LENGTH_SHORT).show()
            viewModel.credits < cost -> showNotEnoughCredits()
            else -> ConfirmSheet.confirmGenerate(this, cost, viewModel.credits) {
                startActivity(GenerationActivity.newIntent(this, isVideo = isVideo, input = viewModel.photoA))
            }
        }
    }

    private fun showNotEnoughCredits() {
        val openPurchase = {
            startActivity(
                Intent(this, PurchaseActivity::class.java)
                    .putExtra(PurchaseActivity.EXTRA_FROM_HOME, true)
                    // Premium then shows "You need N credits for this creation and have M"
                    .putExtra(PurchaseActivity.EXTRA_NEEDED_CREDITS, cost)
                    .putExtra(PurchaseActivity.EXTRA_CURRENT_CREDITS, viewModel.credits)
            )
        }
        val openCredits = {
            startActivity(
                Intent(this, PurchaseCreditActivity::class.java)
                    .putExtra(PurchaseCreditActivity.EXTRA_CURRENT_CREDITS, viewModel.credits)
                    // A fast double tap must not stack two Credits screens
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }
        // Bottom sheet like the design: "Get Credits" opens the Credits screen, "Upgrade to Pro" opens
        // Premium. Tapping outside or swiping down closes it.
        ConfirmSheet.show(
            context = this,
            icon = R.drawable.ic_d_coin,
            title = R.string.tpl_no_credits_title,
            messageText = getString(R.string.tpl_no_credits_body, cost, viewModel.credits),
            primary = R.string.tpl_get_credits,
            onPrimary = { openCredits() },
            secondary = R.string.tpl_upgrade_pro,
            onSecondary = { openPurchase() }
        )
    }

    companion object {
        private const val EXTRA_NAME = "extra_name"
        private const val EXTRA_THUMB_RES = "extra_thumb_res"
        private const val EXTRA_TWO_PHOTOS = "extra_two_photos"
        private const val EXTRA_IS_VIDEO = "extra_is_video"
        private const val TICK_MS = 200L
        private const val VIDEO_COST = 30
        private const val PHOTO_COST = 20

        fun newIntent(context: Context, template: Template): Intent =
            Intent(context, OpenTemplateActivity::class.java)
                .putExtra(EXTRA_NAME, template.name)
                .putExtra(EXTRA_THUMB_RES, template.thumbRes)
                .putExtra(EXTRA_TWO_PHOTOS, template.twoPhotos)
                .putExtra(EXTRA_IS_VIDEO, template.isVideo)
    }
}
