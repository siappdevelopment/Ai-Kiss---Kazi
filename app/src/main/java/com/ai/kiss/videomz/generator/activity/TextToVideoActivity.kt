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
import com.ai.kiss.videomz.generator.databinding.ActivityTextToVideoBinding
import com.ai.kiss.videomz.generator.databinding.ItemT2vSuggestionBinding
import com.ai.kiss.videomz.generator.view.ConfirmSheet
import com.ai.kiss.videomz.generator.view.CreateForm
import com.ai.kiss.videomz.generator.view.SheetOption
import com.ai.kiss.videomz.generator.viewmodel.TextToVideoViewModel
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File
import java.io.IOException

/**
 * Text to Video form, laid out exactly like the design: prompt + suggestions, optional reference
 * image, Duration / Resolution / Aspect ratio options, Sound switch and the Generate button.
 * Generation itself is not built yet, so the button only validates.
 */
class TextToVideoActivity : AppCompatActivity() {

    private lateinit var binding: ActivityTextToVideoBinding
    private val viewModel: TextToVideoViewModel by viewModels()

    private val pickPhoto = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) setReference(uri)
    }

    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = viewModel.cameraUri
        viewModel.cameraUri = null
        if (saved && uri != null) setReference(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityTextToVideoBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val density = resources.displayMetrics.density
        ViewCompat.setOnApplyWindowInsetsListener(binding.t2vRoot) { v, insets ->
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

        setupPrompt()
        setupSuggestions()
        setupReference()
        setupOptions()
        setupSound()
        renderCta()
        binding.btnGenerate.setOnClickListener { onGenerate() }
    }

    // ---- prompt ------------------------------------------------------------------------------

    private fun setupPrompt() {
        // Set the saved text BEFORE the listener exists, so restoring it does not count as typing
        binding.etPrompt.setText(viewModel.prompt)
        renderCount()
        binding.etPrompt.doAfterTextChanged {
            viewModel.prompt = it?.toString().orEmpty()
            renderCount()
            renderCta()
        }
    }

    private fun renderCount() {
        binding.tvPromptCount.text = getString(R.string.t2v_prompt_count, viewModel.prompt.length)
    }

    private fun setupSuggestions() {
        val inflater = LayoutInflater.from(this)
        val ids = ArrayList<Int>()
        intArrayOf(
            R.string.t2v_suggestion_1, R.string.t2v_suggestion_2,
            R.string.t2v_suggestion_3, R.string.t2v_suggestion_4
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

    // ---- reference image ---------------------------------------------------------------------

    private fun setupReference() {
        val slot = binding.slotRef
        slot.tvLabel.setText(R.string.t2v_reference_label)
        slot.tvSub.setText(R.string.t2v_reference_sub)
        slot.root.setOnClickListener { if (viewModel.referenceUri == null) pick() }
        slot.btnReplace.setOnClickListener { pick() }
        slot.btnRemove.setOnClickListener {
            viewModel.referenceUri = null
            renderReference()
        }
        binding.btnGuidelines.setOnClickListener { showGuidelines() }
        renderReference()
    }

    private fun setReference(uri: android.net.Uri) {
        viewModel.referenceUri = uri
        renderReference()
    }

    private fun renderReference() {
        CreateForm.renderSlot(binding.slotRef, viewModel.referenceUri)
    }

    private fun pick() {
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

    // ---- options + sound ---------------------------------------------------------------------

    private fun setupOptions() {
        CreateForm.buildOptions(binding.rowDuration, DURATIONS, viewModel.durationIndex) { viewModel.durationIndex = it }
        CreateForm.buildOptions(binding.rowResolution, RESOLUTIONS, viewModel.resolutionIndex) { viewModel.resolutionIndex = it }
        CreateForm.buildOptions(binding.rowAspect, ASPECTS, viewModel.aspectIndex) { viewModel.aspectIndex = it }
    }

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
            !viewModel.isValid -> Toast.makeText(this, R.string.t2v_need_prompt, Toast.LENGTH_SHORT).show()
            viewModel.credits < VIDEO_COST -> showNotEnoughCredits()
            else -> ConfirmSheet.confirmGenerate(this, VIDEO_COST, viewModel.credits) {
                startActivity(GenerationActivity.newIntent(this, isVideo = true))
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
        val ASPECTS = listOf("9:16", "1:1", "16:9")
    }
}
