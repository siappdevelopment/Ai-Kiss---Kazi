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
import com.ai.kiss.videomz.generator.ads.RemoteConfigUtils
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
            v.updatePadding(left = bars.left, top = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars()).top, right = bars.right)
            binding.scroll.updatePadding(bottom = bars.bottom + listBottom)
            insets
        }

        binding.btnBack.setOnClickListener { requireActivity().onBackPressedDispatcher.onBackPressed() }

        bindRow(binding.rowMyWork, R.drawable.ic_d_folder, R.string.my_works_title) {
            startActivity(Intent(requireContext(), MyWorkActivity::class.java))
        }

        // Theme: title shows the current theme, the right side offers the other one (no chevron)
        bindRow(binding.rowTheme, R.drawable.ic_d_layers, R.string.setting_theme_light) { toggleTheme() }
        binding.rowTheme.ivChevron.visibility = View.GONE
        binding.rowTheme.tvValue.visibility = View.VISIBLE
        renderTheme()

        bindRow(binding.rowLanguage, R.drawable.ic_d_globe, R.string.setting_change_language) {
            openLanguage()
        }
        bindRow(binding.rowPrivacy, R.drawable.ic_d_shield, R.string.setting_privacy_policy) {
            openLink(com.ai.kiss.videomz.generator.ads.RemoteConfigUtils.getPrivacyPolicyUrl())
        }
        bindRow(binding.rowRate, R.drawable.ic_d_star, R.string.setting_rate_us) { openRateUs() }

        // App version is read from the installed package, never hardcoded
        bindRow(binding.rowVersion, R.drawable.ic_d_info, R.string.setting_app_version, onClick = null)
        binding.rowVersion.ivChevron.visibility = View.GONE
        binding.rowVersion.tvValue.visibility = View.VISIBLE
        binding.rowVersion.tvValue.text = appVersionName()

        binding.btnJoinPro.setOnClickListener { watchAd() }
        // the reward card is always in English, whatever the app language
        binding.tvProTitle.text = enRes.getString(R.string.setting_reward_title)
        binding.tvProDesc.text = ""
        binding.btnJoinPro.text = enRes.getString(R.string.setting_reward_watch)
        com.ai.kiss.videomz.generator.repo.RewardRepo.state.observe(viewLifecycleOwner) { renderReward(it) }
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

    /** English resources for the reward card (default strings.xml). */
    private val enRes by lazy {
        val config = Configuration(resources.configuration).apply { setLocale(java.util.Locale.ENGLISH) }
        requireContext().createConfigurationContext(config).resources
    }

    private var rewardLoading = false
    private val tick = object : Runnable {
        override fun run() {
            if (!isAdded || _binding == null) return
            renderReward(com.ai.kiss.videomz.generator.repo.RewardRepo.state.value)
            binding.root.postDelayed(this, 30_000)
        }
    }

    private fun renderReward(s: com.ai.kiss.videomz.generator.repo.RewardRepo.State?) {
        val repo = com.ai.kiss.videomz.generator.repo.RewardRepo
        s ?: return
        binding.tvProDesc.text = enRes.getString(R.string.setting_reward_desc, s.coins, s.watched, s.limit)
        val done = s.loaded && s.remaining <= 0 && s.resetsInSeconds() > 0
        binding.btnJoinPro.text = if (done) enRes.getString(R.string.setting_reward_done, repo.formatWait(s.resetsInSeconds())) else enRes.getString(R.string.setting_reward_watch)
        binding.btnJoinPro.alpha = if (done || rewardLoading) 0.5f else 1f
    }

    override fun onResume() {
        super.onResume()
        com.ai.kiss.videomz.generator.repo.RewardRepo.refresh() // the server knows the day and the count
        binding.root.removeCallbacks(tick)
        binding.root.post(tick)
    }

    override fun onPause() {
        super.onPause()
        if (_binding != null) binding.root.removeCallbacks(tick)
    }

    /** Opens the Watch & Earn Coins screen (ads list); the ad itself is watched from there. */
    private fun watchAd() {
        com.ai.kiss.videomz.generator.view.GetCoinsDialog.show(requireActivity())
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

}
