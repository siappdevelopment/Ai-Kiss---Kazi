package com.ai.kiss.videomz.generator.fragment

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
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
import com.ai.kiss.videomz.generator.activity.MyWorkActivity
import com.ai.kiss.videomz.generator.activity.PurchaseActivity
import com.ai.kiss.videomz.generator.databinding.FragmentSettingBinding
import com.ai.kiss.videomz.generator.databinding.ItemSettingRowBinding
import com.ai.kiss.videomz.generator.repo.ThemeRepo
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

        val listBottom = (96 * resources.displayMetrics.density).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(binding.settingRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(left = bars.left, top = bars.top, right = bars.right)
            binding.scroll.updatePadding(bottom = bars.bottom + listBottom)
            insets
        }

        bindRow(binding.rowMyWork, R.drawable.ic_d_folder, R.string.my_works_title) {
            startActivity(Intent(requireContext(), MyWorkActivity::class.java))
        }

        // Theme: title shows the current theme, the right side offers the other one (no chevron)
        bindRow(binding.rowTheme, R.drawable.ic_d_layers, R.string.setting_theme_light) { toggleTheme() }
        binding.rowTheme.ivChevron.visibility = View.GONE
        binding.rowTheme.tvValue.visibility = View.VISIBLE
        renderTheme()

        bindRow(binding.rowLanguage, R.drawable.ic_d_globe, R.string.setting_change_language) { openLanguage() }
        bindRow(binding.rowRestore, R.drawable.ic_d_refresh, R.string.setting_restore_purchases) {
            // Same behaviour as Restore on the purchase screen (billing is not connected yet)
            toast(R.string.purchase_nothing_to_restore)
        }
        bindRow(binding.rowRedeem, R.drawable.ic_d_gift, R.string.setting_redeem_code) { showRedeemDialog() }
        bindRow(binding.rowPrivacy, R.drawable.ic_d_shield, R.string.setting_privacy_policy) {
            openLink(PRIVACY_POLICY_URL)
        }
        bindRow(binding.rowTerms, R.drawable.ic_d_file, R.string.purchase_terms) { openLink(TERMS_URL) }
        bindRow(binding.rowRate, R.drawable.ic_d_star, R.string.setting_rate_us) { openRateUs() }

        // App version is read from the installed package, never hardcoded
        bindRow(binding.rowVersion, R.drawable.ic_d_info, R.string.setting_app_version, onClick = null)
        binding.rowVersion.ivChevron.visibility = View.GONE
        binding.rowVersion.tvValue.visibility = View.VISIBLE
        binding.rowVersion.tvValue.text = appVersionName()

        binding.btnJoinPro.setOnClickListener { openPurchase() }
    }

    private fun bindRow(row: ItemSettingRowBinding, iconRes: Int, titleRes: Int, onClick: (() -> Unit)?) {
        row.ivIcon.setImageResource(iconRes)
        row.tvTitle.setText(titleRes)
        if (onClick == null) {
            row.root.isClickable = false
            row.root.background = null
        } else {
            row.root.setOnClickListener { onClick() }
        }
    }

    private fun isDarkNow(): Boolean =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    private fun renderTheme() {
        val dark = isDarkNow()
        binding.rowTheme.tvTitle.setText(if (dark) R.string.setting_theme_dark else R.string.setting_theme_light)
        binding.rowTheme.tvValue.setText(
            if (dark) R.string.setting_switch_to_light else R.string.setting_switch_to_dark
        )
    }

    /** Saves the other theme; AppCompat recreates the screens, so the row is redrawn with it. */
    private fun toggleTheme() {
        com.ai.kiss.videomz.generator.analytics.Track.setting("theme", if (isDarkNow()) "light" else "dark")
        ThemeRepo.setDark(requireContext(), !isDarkNow())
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

    /** Opens [url] in the browser; while it is still blank the row says "Link not available yet". */
    private fun openLink(url: String) {
        if (url.isBlank()) {
            toast(R.string.purchase_link_unavailable)
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            toast(R.string.purchase_link_unavailable)
        }
    }

    /** Opens this app's Google Play page (Play Store app first, the web page as fallback). */
    private fun openRateUs() {
        val id = requireContext().packageName
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$id")))
        } catch (e: ActivityNotFoundException) {
            openLink("https://play.google.com/store/apps/details?id=$id")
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

        /** TODO: set the real Terms of Use link; while empty the row shows "Link not available yet". */
        const val TERMS_URL = ""
    }
}
