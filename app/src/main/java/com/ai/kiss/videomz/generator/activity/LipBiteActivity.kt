package com.ai.kiss.videomz.generator.activity

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.ai.kiss.videomz.generator.ads.AdScreenActivity
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.databinding.ActivityLipBiteBinding
import com.ai.kiss.videomz.generator.repo.ToolRequest
import com.ai.kiss.videomz.generator.view.ConfirmSheet
import com.ai.kiss.videomz.generator.view.CreateForm
import com.ai.kiss.videomz.generator.view.FaceCheck
import com.ai.kiss.videomz.generator.view.SheetOption
import com.ai.kiss.videomz.generator.viewmodel.LipBiteViewModel
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File
import java.io.IOException

/**
 * AI Lip Bite Expressions: one portrait, a panel count (1/4/6/9) and an aspect ratio. Generate
 * opens the generation flow, which calls the AILabTools API (dummy data while
 * LipBiteApiConfig.USE_DUMMY is true).
 */
class LipBiteActivity : AdScreenActivity() {
    override val adKey = "Lip_Bite_Screen"
    override val interScreen = true


    private lateinit var binding: ActivityLipBiteBinding
    private val viewModel: LipBiteViewModel by viewModels()

    private val pickPhoto = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) checkAndSet(uri)
    }

    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = viewModel.cameraUri
        viewModel.cameraUri = null
        if (saved && uri != null) checkAndSet(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityLipBiteBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val density = resources.displayMetrics.density
        ViewCompat.setOnApplyWindowInsetsListener(binding.lipRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(left = bars.left, right = bars.right)
            binding.topBar.updatePadding(top = bars.top + (8 * density).toInt())
            binding.ctaBar.updatePadding(bottom = bars.bottom + (16 * density).toInt())
            insets
        }

        com.ai.kiss.videomz.generator.view.CoinBadge.bind(binding.tvCredits)
        binding.btnBack.setOnClickListener { finish() }
        binding.btnGuidelines.setOnClickListener { showGuidelines() }

        binding.slotMain.tvLabel.setText(R.string.ai_photo_main_label)
        binding.slotMain.tvSub.setText(R.string.tpl_tap_upload)
        binding.slotMain.root.setOnClickListener { if (viewModel.photo == null) pick() }
        binding.slotMain.btnReplace.setOnClickListener { pick() }
        binding.slotMain.btnRemove.setOnClickListener { setPhoto(null) }
        CreateForm.renderSlot(binding.slotMain, viewModel.photo)

        CreateForm.buildOptions(binding.rowGrid, LipBiteViewModel.GRIDS.map { it.toString() }, viewModel.gridIndex) {
            viewModel.gridIndex = it
            renderCta()
        }
        CreateForm.buildOptions(binding.rowAspect, LipBiteViewModel.ASPECTS, viewModel.aspectIndex) {
            viewModel.aspectIndex = it
        }

        renderCta()
        binding.btnGenerate.setOnClickListener { onGenerate() }
    }

    private fun checkAndSet(uri: Uri) = FaceCheck.verify(this, uri, { setPhoto(uri) }, { pick() })

    private fun setPhoto(uri: Uri?) {
        viewModel.photo = uri
        CreateForm.renderSlot(binding.slotMain, uri)
        renderCta()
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

    private fun renderCta() {
        binding.btnGenerate.isSelected = viewModel.isValid
        binding.tvCost.text = viewModel.cost.toString()
    }

    private fun onGenerate() {
        val photo = viewModel.photo
        val cost = viewModel.cost
        when {
            photo == null -> Toast.makeText(this, R.string.ai_photo_need_photo, Toast.LENGTH_SHORT).show()
            viewModel.credits < cost -> showNotEnoughCredits(cost)
            else -> ConfirmSheet.confirmGenerate(this, cost, viewModel.credits) {
                val request = ToolRequest(
                    toolId = "lip_bite_expressions",
                    endpoint = "/api/lip-bite-expressions",
                    files = hashMapOf("image" to photo.toString()),
                    fields = hashMapOf("grid_count" to viewModel.gridCount.toString(), "aspect_ratio" to viewModel.aspect),
                    cost = cost
                )
                startActivity(GenerationActivity.newToolIntent(this, request, photo))
            }
        }
    }

    private fun showNotEnoughCredits(cost: Int) {
        com.ai.kiss.videomz.generator.analytics.Track.notEnoughCredits(cost, viewModel.credits)
        ConfirmSheet.show(
            context = this,
            icon = R.drawable.ic_d_coin,
            title = R.string.tpl_no_credits_title,
            messageText = getString(R.string.tpl_no_credits_body, cost, viewModel.credits),
            secondary = R.string.tpl_upgrade_pro,
            onSecondary = {
                startActivity(
                    Intent(this, PurchaseActivity::class.java)
                        .putExtra(PurchaseActivity.EXTRA_FROM_HOME, true)
                        .putExtra(PurchaseActivity.EXTRA_NEEDED_CREDITS, cost)
                        .putExtra(PurchaseActivity.EXTRA_CURRENT_CREDITS, viewModel.credits)
                )
            }
        )
    }

}
