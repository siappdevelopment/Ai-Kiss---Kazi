package com.ai.kiss.videomz.generator.activity

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.databinding.ActivityImageToVideoBinding
import com.ai.kiss.videomz.generator.databinding.ItemT2vSuggestionBinding
import com.ai.kiss.videomz.generator.databinding.ViewPhotoSlotBinding
import com.ai.kiss.videomz.generator.view.ConfirmSheet
import com.ai.kiss.videomz.generator.view.CreateForm
import com.ai.kiss.videomz.generator.view.SheetOption
import com.ai.kiss.videomz.generator.viewmodel.ImageToVideoViewModel
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File
import java.io.IOException

/**
 * Image to Video form, laid out exactly like the design: One / Two Photos switch, photo slots,
 * optional motion prompt + suggestions, Duration / Resolution options, Sound and Generate.
 * Generation itself is not built yet, so the button only validates.
 */
class ImageToVideoActivity : AppCompatActivity() {

    private lateinit var binding: ActivityImageToVideoBinding
    private val viewModel: ImageToVideoViewModel by viewModels()

    private val pickPhoto = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val slot = viewModel.pendingSlot
        viewModel.pendingSlot = -1
        if (uri != null && slot >= 0) checkAndSet(slot, uri)
    }

    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val slot = viewModel.pendingSlot
        val uri = viewModel.cameraUri
        viewModel.pendingSlot = -1
        viewModel.cameraUri = null
        if (saved && uri != null && slot >= 0) checkAndSet(slot, uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityImageToVideoBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val density = resources.displayMetrics.density
        ViewCompat.setOnApplyWindowInsetsListener(binding.i2vRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.updatePadding(left = bars.left, right = bars.right)
            binding.topBar.updatePadding(top = bars.top + (8 * density).toInt())
            // Keeps the Generate button above the keyboard while typing
            binding.ctaBar.updatePadding(bottom = maxOf(bars.bottom, ime.bottom) + (16 * density).toInt())
            insets
        }

        binding.tvCredits.text = viewModel.credits.toString()
        binding.btnBack.setOnClickListener { finish() }
        binding.btnCredits.setOnClickListener { openCredits() }

        binding.chipOne.setOnClickListener { changeMode(two = false) }
        binding.chipTwo.setOnClickListener { changeMode(two = true) }
        bindSlotClicks(binding.slotA, 0)
        bindSlotClicks(binding.slotB, 1)
        binding.btnGuidelines.setOnClickListener { showGuidelines() }

        setupPrompt()
        setupSuggestions()
        CreateForm.buildOptions(binding.rowDuration, DURATIONS, viewModel.durationIndex) { viewModel.durationIndex = it }
        CreateForm.buildOptions(binding.rowResolution, RESOLUTIONS, viewModel.resolutionIndex) { viewModel.resolutionIndex = it }
        setupSound()

        renderMode()
        renderSlots()
        renderCta()
        binding.btnGenerate.setOnClickListener { onGenerate() }
    }

    // ---- mode + photo slots ------------------------------------------------------------------

    private fun changeMode(two: Boolean) {
        if (viewModel.twoPhotos == two) return
        viewModel.setMode(two)
        renderMode()
        renderSlots()
        renderCta()
    }

    /** Switch chips, and the slot sizes / texts of the chosen mode (1 x 200dp or 2 x 170dp). */
    private fun renderMode() {
        val two = viewModel.twoPhotos
        binding.chipOne.isSelected = !two
        binding.chipTwo.isSelected = two

        binding.slotB.root.visibility = if (two) View.VISIBLE else View.GONE
        val height = ((if (two) 170 else 200) * resources.displayMetrics.density).toInt()
        binding.slotA.root.layoutParams = binding.slotA.root.layoutParams.also { it.height = height }
        binding.slotB.root.layoutParams = binding.slotB.root.layoutParams.also { it.height = height }

        binding.slotA.tvLabel.setText(if (two) R.string.tpl_photo_1 else R.string.i2v_upload_label)
        binding.slotA.tvSub.setText(if (two) R.string.tpl_tap_upload else R.string.i2v_upload_sub)
        binding.slotB.tvLabel.setText(R.string.tpl_photo_2)
        binding.slotB.tvSub.setText(R.string.tpl_tap_upload)
    }

    private fun bindSlotClicks(slot: ViewPhotoSlotBinding, index: Int) {
        slot.root.setOnClickListener { if (viewModel.photo(index) == null) pick(index) }
        slot.btnReplace.setOnClickListener { pick(index) }
        slot.btnRemove.setOnClickListener { setPhoto(index, null) }
    }

    /** A photo is only accepted when a face is found; otherwise the Invalid Photo sheet opens. */
    private fun checkAndSet(slot: Int, uri: android.net.Uri) =
        com.ai.kiss.videomz.generator.view.FaceCheck.verify(this, uri, { setPhoto(slot, uri) }, { pick(slot) })

    private fun setPhoto(slot: Int, uri: android.net.Uri?) {
        viewModel.setPhoto(slot, uri)
        renderSlots()
        renderCta()
    }

    private fun renderSlots() {
        CreateForm.renderSlot(binding.slotA, viewModel.photo(0))
        if (viewModel.twoPhotos) CreateForm.renderSlot(binding.slotB, viewModel.photo(1))
    }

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
            val folder = File(cacheDir, "captures").apply { mkdirs() }
            val file = File.createTempFile("capture_", ".jpg", folder)
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            viewModel.cameraUri = uri
            takePhoto.launch(uri)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.tpl_no_camera, Toast.LENGTH_SHORT).show()
        } catch (e: IOException) {
            Toast.makeText(this, R.string.tpl_no_camera, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showGuidelines() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.tpl_guidelines_title)
            .setMessage(R.string.tpl_guidelines_body)
            .setPositiveButton(R.string.tpl_got_it, null)
            .show()
    }

    // ---- prompt ------------------------------------------------------------------------------

    private fun setupPrompt() {
        // Set the saved text BEFORE the listener exists, so restoring it does not count as typing
        binding.etPrompt.setText(viewModel.prompt)
        renderCount()
        binding.etPrompt.doAfterTextChanged {
            viewModel.prompt = it?.toString().orEmpty()
            renderCount()
        }
    }

    private fun renderCount() {
        binding.tvPromptCount.text = getString(R.string.t2v_prompt_count, viewModel.prompt.length)
    }

    private fun setupSuggestions() {
        val inflater = LayoutInflater.from(this)
        val ids = ArrayList<Int>()
        intArrayOf(
            R.string.i2v_suggestion_1, R.string.i2v_suggestion_2,
            R.string.i2v_suggestion_3, R.string.i2v_suggestion_4
        ).forEach { res ->
            val chip = ItemT2vSuggestionBinding.inflate(inflater, binding.suggestContainer, false).root
            chip.id = View.generateViewId()
            chip.setText(res)
            chip.setOnClickListener {
                // A suggestion replaces the prompt, like the design
                binding.etPrompt.setText(getString(res))
                binding.etPrompt.setSelection(binding.etPrompt.length())
            }
            binding.suggestContainer.addView(chip)
            ids.add(chip.id)
        }
        binding.suggestFlow.referencedIds = ids.toIntArray()
    }

    // ---- sound -------------------------------------------------------------------------------

    private fun setupSound() {
        renderSound(animate = false)
        binding.soundRow.setOnClickListener {
            viewModel.sound = !viewModel.sound
            renderSound(animate = true)
        }
    }

    private fun renderSound(animate: Boolean) =
        CreateForm.renderSwitch(binding.switchTrack, binding.switchKnob, viewModel.sound, animate)

    // ---- generate ----------------------------------------------------------------------------

    private fun renderCta() {
        binding.btnGenerate.isSelected = viewModel.isValid
        binding.tvCost.text = VIDEO_COST.toString()
    }

    private fun onGenerate() {
        when {
            !viewModel.isValid -> Toast.makeText(this, R.string.i2v_need_photo, Toast.LENGTH_SHORT).show()
            viewModel.credits < VIDEO_COST -> showNotEnoughCredits()
            else -> ConfirmSheet.confirmGenerate(this, VIDEO_COST, viewModel.credits) {
                startActivity(GenerationActivity.newIntent(this, isVideo = true, input = viewModel.photoA))
            }
        }
    }

    private fun showNotEnoughCredits() {
        ConfirmSheet.show(
            context = this,
            icon = R.drawable.ic_d_coin,
            title = R.string.tpl_no_credits_title,
            messageText = getString(R.string.tpl_no_credits_body, VIDEO_COST, viewModel.credits),
            primary = R.string.tpl_get_credits,
            onPrimary = { openCredits() },
            secondary = R.string.tpl_upgrade_pro,
            onSecondary = {
                startActivity(
                    Intent(this, PurchaseActivity::class.java)
                        .putExtra(PurchaseActivity.EXTRA_FROM_HOME, true)
                        .putExtra(PurchaseActivity.EXTRA_NEEDED_CREDITS, VIDEO_COST)
                        .putExtra(PurchaseActivity.EXTRA_CURRENT_CREDITS, viewModel.credits)
                )
            }
        )
    }

    private fun openCredits() {
        startActivity(
            Intent(this, PurchaseCreditActivity::class.java)
                .putExtra(PurchaseCreditActivity.EXTRA_CURRENT_CREDITS, viewModel.credits)
                // A fast double tap must not stack two Credits screens
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )
    }

    private companion object {
        const val VIDEO_COST = 30
        val DURATIONS = listOf("5s", "10s")
        val RESOLUTIONS = listOf("720p", "1080p")
    }
}
