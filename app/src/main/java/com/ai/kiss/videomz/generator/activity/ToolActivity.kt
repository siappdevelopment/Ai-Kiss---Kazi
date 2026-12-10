package com.ai.kiss.videomz.generator.activity

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.ads.AdScreenActivity
import com.ai.kiss.videomz.generator.databinding.ActivityToolBinding
import com.ai.kiss.videomz.generator.databinding.ViewPhotoSlotBinding
import com.ai.kiss.videomz.generator.repo.ToolCatalog
import com.ai.kiss.videomz.generator.repo.ToolRequest
import com.ai.kiss.videomz.generator.view.ConfirmSheet
import com.ai.kiss.videomz.generator.view.CreateForm
import com.ai.kiss.videomz.generator.view.FaceCheck
import com.ai.kiss.videomz.generator.view.SheetOption
import com.ai.kiss.videomz.generator.viewmodel.ToolViewModel
import com.ai.kiss.videomz.generator.viewmodel.ToolViewModel.Slot
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File
import java.io.IOException

/**
 * One screen for the API tools without extra options: Red Lip Gloss and Waist Slimming (one photo)
 * and Try on Clothes Pro (person + top and/or bottom garment). The tool is chosen by [EXTRA_TOOL].
 */
class ToolActivity : AdScreenActivity() {
    override val adKey = "Lip_Bite_Screen"
    override val interScreen = true

    private lateinit var binding: ActivityToolBinding
    private val viewModel: ToolViewModel by viewModels()

    private enum class Tool(
        val id: String,
        val endpoint: String,
        val title: Int,
        val subtitle: Int,
        val tryOn: Boolean = false,
        /** Portrait tools need a clear face; body tools (waist, try-on, butt, breast) often have a small or cropped one. */
        val needsFace: Boolean = false
    ) {
        GLOSS("red_lip_gloss", "/api/red-lip-gloss", R.string.ai_tool_gloss, R.string.tool_sub_gloss, needsFace = true),
        WAIST("waist_slimming", "/api/waist-slimming", R.string.ai_tool_waist, R.string.tool_sub_waist),
        TRY_ON("try_on_clothes_pro", "/api/try-on-clothes-pro", R.string.ai_tool_try_on, R.string.tool_sub_try_on, true),
        BUTT("butt_enhancement", "/api/butt-enhancement", R.string.ai_tool_butt, R.string.tool_sub_butt),
        BREAST("breast_expansion", "/api/breast-expansion", R.string.ai_tool_breast, R.string.tool_sub_breast)
    }

    private val tool by lazy { Tool.values().firstOrNull { it.id == intent.getStringExtra(EXTRA_TOOL) } ?: Tool.GLOSS }
    private val cost get() = ToolCatalog.cost(tool.id)

    private val pickPhoto = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) accept(uri)
    }

    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = viewModel.cameraUri
        viewModel.cameraUri = null
        if (saved && uri != null) accept(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityToolBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val density = resources.displayMetrics.density
        ViewCompat.setOnApplyWindowInsetsListener(binding.toolRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(left = bars.left, right = bars.right)
            binding.topBar.updatePadding(top = bars.top + (8 * density).toInt())
            binding.ctaBar.updatePadding(bottom = bars.bottom + (16 * density).toInt())
            insets
        }

        binding.tvTitle.setText(tool.title)
        binding.tvSubtitle.setText(tool.subtitle)
        binding.tvGenerate.setText(R.string.tool_generate)
        binding.tvCost.text = cost.toString()
        com.ai.kiss.videomz.generator.view.CoinBadge.bind(binding.tvCredits)
        binding.btnBack.setOnClickListener { finish() }
        binding.btnGuidelines.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.tpl_guidelines_title)
                .setMessage(R.string.tpl_guidelines_body)
                .setPositiveButton(R.string.tpl_got_it, null)
                .show()
        }

        val garmentVis = if (tool.tryOn) View.VISIBLE else View.GONE
        listOf(
            binding.tvTopHead, binding.slotTop.root, binding.tvBottomHead, binding.slotBottom.root,
            binding.tvResLabel, binding.rowRes, binding.tvRestoreLabel, binding.rowRestore
        ).forEach { it.visibility = garmentVis }
        if (tool.tryOn) {
            CreateForm.buildOptions(binding.rowRes, ToolViewModel.RES_LABELS, viewModel.resIndex) { viewModel.resIndex = it }
            CreateForm.buildOptions(binding.rowRestore, listOf(getString(R.string.tool_on), getString(R.string.tool_off)), if (viewModel.restoreFace) 0 else 1) {
                viewModel.restoreFace = it == 0
            }
        }

        setupSlot(binding.slotMain, Slot.PERSON)
        setupSlot(binding.slotTop, Slot.TOP)
        setupSlot(binding.slotBottom, Slot.BOTTOM)
        binding.btnGenerate.isSelected = true
        binding.btnGenerate.setOnClickListener { onGenerate() }
    }

    override fun onResume() {
        super.onResume()
    }

    private fun setupSlot(slot: ViewPhotoSlotBinding, which: Slot) {
        slot.tvLabel.setText(if (which == Slot.PERSON) R.string.ai_photo_main_label else R.string.tpl_tap_upload)
        slot.tvSub.setText(R.string.tpl_tap_upload)
        slot.root.setOnClickListener { if (viewModel.get(which) == null) pick(which) }
        slot.btnReplace.setOnClickListener { pick(which) }
        slot.btnRemove.setOnClickListener { setPhoto(which, null) }
        CreateForm.renderSlot(slot, viewModel.get(which))
    }

    private fun slotView(which: Slot) = when (which) {
        Slot.PERSON -> binding.slotMain
        Slot.TOP -> binding.slotTop
        Slot.BOTTOM -> binding.slotBottom
    }

    private fun accept(uri: Uri) {
        val which = viewModel.target
        // Only portrait tools check for a face; body photos and garments are accepted as they are
        if (which == Slot.PERSON && tool.needsFace) FaceCheck.verify(this, uri, { setPhoto(which, uri) }, { pick(which) })
        else setPhoto(which, uri)
    }

    private fun setPhoto(which: Slot, uri: Uri?) {
        viewModel.set(which, uri)
        CreateForm.renderSlot(slotView(which), uri)
    }

    private fun pick(which: Slot) {
        viewModel.target = which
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

    private fun onGenerate() {
        val person = viewModel.person
        val credits = com.ai.kiss.videomz.generator.repo.CreditsRepo.balance
        when {
            person == null -> Toast.makeText(this, R.string.ai_photo_need_photo, Toast.LENGTH_SHORT).show()
            tool.tryOn && viewModel.top == null && viewModel.bottom == null ->
                Toast.makeText(this, R.string.tool_need_garment, Toast.LENGTH_SHORT).show()
            credits < cost -> showNotEnoughCredits(credits)
            else -> ConfirmSheet.confirmGenerate(this, cost, credits) {
                val files = HashMap<String, String>()
                if (tool.tryOn) {
                    files["person_image"] = person.toString()
                    viewModel.top?.let { files["top_garment"] = it.toString() }
                    viewModel.bottom?.let { files["bottom_garment"] = it.toString() }
                } else {
                    files["image"] = person.toString()
                }
                val fields = HashMap<String, String>()
                if (tool.tryOn) {
                    fields["resolution"] = ToolViewModel.RES_VALUES[viewModel.resIndex]
                    fields["restore_face"] = viewModel.restoreFace.toString()
                }
                val request = ToolRequest(tool.id, tool.endpoint, files, fields, cost)
                startActivity(GenerationActivity.newToolIntent(this, request, person))
            }
        }
    }

    private fun showNotEnoughCredits(credits: Int) {
        com.ai.kiss.videomz.generator.analytics.Track.notEnoughCredits(cost, credits)
        ConfirmSheet.show(
            context = this,
            icon = R.drawable.ic_d_coin,
            title = R.string.tpl_no_credits_title,
            messageText = getString(R.string.tpl_no_credits_body, cost, credits),
            secondary = R.string.tpl_upgrade_pro,
            onSecondary = {
                startActivity(
                    Intent(this, PurchaseActivity::class.java)
                        .putExtra(PurchaseActivity.EXTRA_FROM_HOME, true)
                        .putExtra(PurchaseActivity.EXTRA_NEEDED_CREDITS, cost)
                        .putExtra(PurchaseActivity.EXTRA_CURRENT_CREDITS, credits)
                )
            }
        )
    }


    companion object {
        const val EXTRA_TOOL = "tool"
    }
}
