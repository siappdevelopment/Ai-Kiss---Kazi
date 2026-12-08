package com.ai.kiss.videomz.generator.activity

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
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
import com.ai.kiss.videomz.generator.databinding.ActivityAiPhotoBinding
import com.ai.kiss.videomz.generator.databinding.ItemStyleChipBinding
import com.ai.kiss.videomz.generator.databinding.ViewPhotoSlotBinding
import com.ai.kiss.videomz.generator.view.ConfirmSheet
import com.ai.kiss.videomz.generator.view.CreateForm
import com.ai.kiss.videomz.generator.view.SheetOption
import com.ai.kiss.videomz.generator.viewmodel.AiPhotoViewModel
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File
import java.io.IOException

/**
 * AI Photo form, as in the design: up to 3 reference photos (the first is required), Creative
 * Direction with Suggest, Style chips, Aspect ratio and Generate. Generate opens the generation
 * flow (simulated for now, see GenerationViewModel).
 */
class AiPhotoActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAiPhotoBinding
    private val viewModel: AiPhotoViewModel by viewModels()
    private lateinit var slots: List<ViewPhotoSlotBinding>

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
        binding = ActivityAiPhotoBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val density = resources.displayMetrics.density
        ViewCompat.setOnApplyWindowInsetsListener(binding.aiRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.updatePadding(left = bars.left, right = bars.right)
            binding.topBar.updatePadding(top = bars.top + (8 * density).toInt())
            binding.ctaBar.updatePadding(bottom = maxOf(bars.bottom, ime.bottom) + (16 * density).toInt())
            insets
        }

        binding.tvCredits.text = viewModel.credits.toString()
        binding.btnBack.setOnClickListener { finish() }
        binding.btnCredits.setOnClickListener { openCredits() }
        binding.btnGuidelines.setOnClickListener { showGuidelines() }

        slots = listOf(binding.slotMain, binding.slotB, binding.slotC)
        slots.forEachIndexed { index, slot -> bindSlot(slot, index) }
        renderSlots()

        setupPrompt()
        setupStyles()
        CreateForm.buildOptions(binding.rowAspect, ASPECTS, viewModel.aspectIndex) { viewModel.aspectIndex = it }

        renderCta()
        binding.btnGenerate.setOnClickListener { onGenerate() }
    }

    // ---- photo slots -------------------------------------------------------------------------

    private fun bindSlot(slot: ViewPhotoSlotBinding, index: Int) {
        if (index == 0) {
            slot.tvLabel.setText(R.string.ai_photo_main_label)
            slot.tvSub.setText(R.string.tpl_tap_upload)
        } else {
            slot.tvLabel.setText(R.string.ai_photo_optional)
            slot.tvSub.setText(R.string.ai_photo_add_photo)
        }
        slot.root.setOnClickListener { if (viewModel.photos[index] == null) pick(index) }
        slot.btnReplace.setOnClickListener { pick(index) }
        slot.btnRemove.setOnClickListener { setPhoto(index, null) }
    }

    /** A photo is only accepted when a face is found; otherwise the Invalid Photo sheet opens. */
    private fun checkAndSet(slot: Int, uri: android.net.Uri) =
        com.ai.kiss.videomz.generator.view.FaceCheck.verify(this, uri, { setPhoto(slot, uri) }, { pick(slot) })

    private fun setPhoto(index: Int, uri: Uri?) {
        viewModel.photos[index] = uri
        renderSlots()
        renderCta()
    }

    private fun renderSlots() {
        slots.forEachIndexed { i, slot -> CreateForm.renderSlot(slot, viewModel.photos[i]) }
    }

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

    // ---- creative direction + style ----------------------------------------------------------

    private fun setupPrompt() {
        // Set the saved text BEFORE the listener exists, so restoring it does not count as typing
        binding.etPrompt.setText(viewModel.prompt)
        renderCount()
        binding.etPrompt.doAfterTextChanged {
            viewModel.prompt = it?.toString().orEmpty()
            renderCount()
        }
        binding.btnSuggest.setOnClickListener {
            val text = getString(SUGGESTIONS[viewModel.suggestionIndex % SUGGESTIONS.size])
            viewModel.suggestionIndex++
            binding.etPrompt.setText(text)
            binding.etPrompt.setSelection(binding.etPrompt.length())
        }
    }

    private fun renderCount() {
        binding.tvPromptCount.text = getString(R.string.t2v_prompt_count, viewModel.prompt.length)
    }

    private fun setupStyles() {
        val inflater = LayoutInflater.from(this)
        val chips = ArrayList<View>()
        STYLES.forEachIndexed { index, res ->
            val chip = ItemStyleChipBinding.inflate(inflater, binding.styleContainer, false).root
            chip.id = View.generateViewId()
            chip.setText(res)
            chip.isSelected = index == viewModel.styleIndex
            chip.setOnClickListener {
                viewModel.styleIndex = index
                chips.forEachIndexed { i, c -> c.isSelected = i == index }
            }
            binding.styleContainer.addView(chip)
            chips.add(chip)
        }
        binding.styleFlow.referencedIds = chips.map { it.id }.toIntArray()
    }

    // ---- generate ----------------------------------------------------------------------------

    private fun renderCta() {
        binding.btnGenerate.isSelected = viewModel.isValid
        binding.tvCost.text = PHOTO_COST.toString()
    }

    private fun onGenerate() {
        when {
            !viewModel.isValid -> Toast.makeText(this, R.string.ai_photo_need_photo, Toast.LENGTH_SHORT).show()
            viewModel.credits < PHOTO_COST -> showNotEnoughCredits()
            else -> ConfirmSheet.confirmGenerate(this, PHOTO_COST, viewModel.credits) {
                startActivity(GenerationActivity.newIntent(this, isVideo = false, input = viewModel.photos[0]))
            }
        }
    }

    private fun showNotEnoughCredits() {
        ConfirmSheet.show(
            context = this,
            icon = R.drawable.ic_d_coin,
            title = R.string.tpl_no_credits_title,
            messageText = getString(R.string.tpl_no_credits_body, PHOTO_COST, viewModel.credits),
            primary = R.string.tpl_get_credits,
            onPrimary = { openCredits() },
            secondary = R.string.tpl_upgrade_pro,
            onSecondary = {
                startActivity(
                    Intent(this, PurchaseActivity::class.java)
                        .putExtra(PurchaseActivity.EXTRA_FROM_HOME, true)
                        .putExtra(PurchaseActivity.EXTRA_NEEDED_CREDITS, PHOTO_COST)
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
        const val PHOTO_COST = 20
        val ASPECTS = listOf("9:16", "1:1", "16:9")
        val STYLES = intArrayOf(
            R.string.ai_style_vintage, R.string.ai_style_dreamy, R.string.ai_style_cinematic,
            R.string.ai_style_realistic, R.string.ai_style_anime, R.string.ai_style_fashion
        )
        val SUGGESTIONS = intArrayOf(
            R.string.ai_photo_suggestion_1, R.string.ai_photo_suggestion_2,
            R.string.ai_photo_suggestion_3, R.string.ai_photo_suggestion_4
        )
    }
}
