package com.ai.kiss.videomz.generator.fragment

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
            com.ai.kiss.videomz.generator.ads.AdsManager.onAction(requireActivity(), "inter_setting_mywork") {
                if (isAdded) startActivity(Intent(requireContext(), MyWorkActivity::class.java))
            }
        }

        // Theme: title shows the current theme, the right side offers the other one (no chevron)
        bindRow(binding.rowTheme, R.drawable.ic_d_layers, R.string.setting_theme_light) { toggleTheme() }
        binding.rowTheme.ivChevron.visibility = View.GONE
        binding.rowTheme.tvValue.visibility = View.VISIBLE
        renderTheme()

        bindRow(binding.rowLanguage, R.drawable.ic_d_globe, R.string.setting_change_language) {
            com.ai.kiss.videomz.generator.ads.AdsManager.onAction(requireActivity(), "inter_setting_language") { if (isAdded) openLanguage() }
        }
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

        binding.btnJoinPro.setOnClickListener { watchAd() }
        com.ai.kiss.videomz.generator.repo.RewardRepo.watched.observe(viewLifecycleOwner) { renderReward(it) }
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

    private var rewardLoading = false

    private fun renderReward(watched: Int) {
        val max = com.ai.kiss.videomz.generator.repo.RewardRepo.MAX_PER_DAY
        val coins = com.ai.kiss.videomz.generator.repo.RewardRepo.COINS
        binding.tvProDesc.text = getString(R.string.setting_reward_desc, coins, watched, max)
        val done = watched >= max
        binding.btnJoinPro.setText(if (done) R.string.setting_reward_done else R.string.setting_reward_watch)
        binding.btnJoinPro.alpha = if (done || rewardLoading) 0.5f else 1f
    }

    override fun onResume() {
        super.onResume()
        com.ai.kiss.videomz.generator.repo.RewardRepo.refresh() // the day may have changed
    }

    private fun watchAd() {
        val repo = com.ai.kiss.videomz.generator.repo.RewardRepo
        if (rewardLoading) return
        if (!repo.canWatch()) {
            toast(getString(R.string.setting_reward_limit, repo.MAX_PER_DAY))
            return
        }
        com.ai.kiss.videomz.generator.view.NoCoinsSheet.loadRewarded(requireActivity()) { earned ->
            if (earned && repo.claim()) { if (isAdded) com.ai.kiss.videomz.generator.view.CoinEarnedDialog.show(requireActivity(), repo.COINS) }
            else if (!earned && isAdded) toast(R.string.setting_reward_failed)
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

    private fun toast(text: String) {
        Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show()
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
