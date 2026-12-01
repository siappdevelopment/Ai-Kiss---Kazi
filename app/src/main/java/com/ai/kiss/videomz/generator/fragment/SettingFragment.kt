package com.ai.kiss.videomz.generator.fragment

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.activity.LanguageActivity
import com.ai.kiss.videomz.generator.activity.PurchaseActivity
import com.ai.kiss.videomz.generator.databinding.FragmentSettingBinding
import com.ai.kiss.videomz.generator.databinding.ItemSettingRowBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** The Settings tab: Unlock Pro card, GENERAL actions and About info. */
class SettingFragment : Fragment() {

    private var _binding: FragmentSettingBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val listBottom = (104 * resources.displayMetrics.density).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(binding.settingRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(left = bars.left, top = bars.top, right = bars.right)
            binding.scroll.updatePadding(bottom = bars.bottom + listBottom)
            insets
        }

        bindRow(binding.rowLanguage, R.string.setting_change_language) { openLanguage() }
        bindRow(binding.rowRestore, R.string.setting_restore_purchases) {
            // Same behaviour as Restore on the purchase screen (billing is not connected yet)
            toast(R.string.purchase_nothing_to_restore)
        }
        bindRow(binding.rowRedeem, R.string.setting_redeem_code) { showRedeemDialog() }
        bindRow(binding.rowPrivacy, R.string.setting_privacy_policy) { openPrivacyPolicy() }

        // App version is read from the installed package, never hardcoded
        bindRow(binding.rowVersion, R.string.setting_app_version, onClick = null)
        binding.rowVersion.ivChevron.visibility = View.GONE
        binding.rowVersion.tvValue.visibility = View.VISIBLE
        binding.rowVersion.tvValue.text = getString(R.string.setting_version_format, appVersionName())

        binding.btnJoinPro.setOnClickListener { openPurchase() }
    }

    private fun bindRow(row: ItemSettingRowBinding, titleRes: Int, onClick: (() -> Unit)?) {
        row.tvTitle.setText(titleRes)
        if (onClick == null) {
            row.root.isClickable = false
            row.root.background = null
        } else {
            row.root.setOnClickListener { onClick() }
        }
    }

    private fun openPurchase() {
        startActivity(
            Intent(requireContext(), PurchaseActivity::class.java)
                .putExtra(PurchaseActivity.EXTRA_FROM_HOME, true)
        )
    }

    private fun openLanguage() {
        startActivity(
            Intent(requireContext(), LanguageActivity::class.java)
                .putExtra(LanguageActivity.EXTRA_FROM_SETTINGS, true)
        )
    }

    private fun openPrivacyPolicy() {
        if (PRIVACY_POLICY_URL.isBlank()) {
            toast(R.string.purchase_link_unavailable)
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY_URL)))
        } catch (e: ActivityNotFoundException) {
            toast(R.string.purchase_link_unavailable)
        }
    }

    private fun showRedeemDialog() {
        val context = requireContext()
        val pad = (24 * resources.displayMetrics.density).toInt()
        val input = EditText(context).apply {
            setHint(R.string.setting_redeem_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            setSingleLine()
        }
        val holder = FrameLayout(context).apply {
            setPadding(pad, pad / 2, pad, 0)
            addView(input)
        }
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.setting_redeem_code)
            .setView(holder)
            .setPositiveButton(R.string.setting_redeem_action) { _, _ ->
                // No redeem backend yet: validate input and tell the user
                if (input.text.isNullOrBlank()) toast(R.string.setting_redeem_empty)
                else toast(R.string.setting_redeem_unavailable)
            }
            .setNegativeButton(R.string.setting_cancel, null)
            .show()
    }

    @Suppress("DEPRECATION")
    private fun appVersionName(): String {
        val context = requireContext()
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName, PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            info.versionName ?: ""
        } catch (e: PackageManager.NameNotFoundException) {
            ""
        }
    }

    private fun toast(resId: Int) {
        Toast.makeText(requireContext(), resId, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    private companion object {
        /** TODO: set the real privacy policy link; while empty the row shows "Link not available yet". */
        const val PRIVACY_POLICY_URL = ""
    }
}
