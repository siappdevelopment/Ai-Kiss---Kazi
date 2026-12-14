package com.ai.kiss.videomz.generator.fragment

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.activity.OpenTemplateActivity
import com.ai.kiss.videomz.generator.activity.PurchaseActivity
import com.ai.kiss.videomz.generator.activity.TempCategoryActivity
import com.ai.kiss.videomz.generator.adapter.HomeAdapter
import com.ai.kiss.videomz.generator.databinding.FragmentHomeBinding
import com.ai.kiss.videomz.generator.model.HomeUiState
import com.ai.kiss.videomz.generator.viewmodel.HomeViewModel


class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    private lateinit var viewModel: HomeViewModel
    private var homeAdapter: HomeAdapter? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel = ViewModelProvider(this)[HomeViewModel::class.java]
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Design: page padding-bottom 96 (the bottom bar is 74 high and overlaps the end of the list)
        val listBottom = (96 * resources.displayMetrics.density).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(binding.homeRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(left = bars.left, top = bars.top, right = bars.right)
            binding.rvHome.updatePadding(bottom = bars.bottom + listBottom)
            insets
        }

        val adapter = HomeAdapter(
            onCredits = { },
            onEarn = {
                // interstitial first ("interads" mode + inter_interval_by_day decide), then Watch & Earn opens
                com.ai.kiss.videomz.generator.ads.AdsManager.onAction(requireActivity(), "inter_home_earn") {
                    if (isAdded) startActivity(Intent(requireContext(), com.ai.kiss.videomz.generator.activity.WatchEarnActivity::class.java))
                }
            },
            onPremium = { openPurchase() },
            onTryNow = { openTool(it) },
            onQuickAction = { },
            onSeeAll = { category ->
                com.ai.kiss.videomz.generator.ads.AdsManager.onAction(requireActivity(), "inter_home_seeall") {
                    if (isAdded) startActivity(TempCategoryActivity.newIntent(requireContext(), category.id))
                }
            },
            onTemplate = { _, template ->
                com.ai.kiss.videomz.generator.view.PreviewCache.prefetch(requireContext(), template.videoUrl)
                startActivity(OpenTemplateActivity.newIntent(requireContext(), template))
            }
        )
        binding.rvHome.layoutManager = LinearLayoutManager(requireContext())
        binding.rvHome.adapter = adapter
        homeAdapter = adapter
        binding.rvHome.setHasFixedSize(true)
        // Keep a few off-screen rows (hero, tools, categories) alive so scrolling back is instant
        binding.rvHome.setItemViewCacheSize(6)

        binding.btnRetry.setOnClickListener { viewModel.load() }

        viewModel.state.observe(viewLifecycleOwner) { render(it, adapter) }
    }

    private fun render(state: HomeUiState, adapter: HomeAdapter) {
        binding.progress.visibility = if (state is HomeUiState.Loading) View.VISIBLE else View.GONE
        binding.rvHome.visibility = if (state is HomeUiState.Success) View.VISIBLE else View.INVISIBLE
        val showMessage = state is HomeUiState.Empty || state is HomeUiState.Error
        binding.messageGroup.visibility = if (showMessage) View.VISIBLE else View.GONE
        binding.btnRetry.visibility = if (state is HomeUiState.Error) View.VISIBLE else View.GONE
        when (state) {
            is HomeUiState.Success -> adapter.submitList(state.items)
            HomeUiState.Empty -> binding.tvMessage.setText(R.string.home_empty)
            HomeUiState.Error -> binding.tvMessage.setText(R.string.home_error)
            HomeUiState.Loading -> Unit
        }
    }

    /** The crown opens the Premium screen (it returns here when closed). */
    private fun openPurchase() {
        startActivity(
            Intent(requireContext(), PurchaseActivity::class.java)
                .putExtra(PurchaseActivity.EXTRA_FROM_HOME, true)
        )
    }

    /** Hero "Try Now": opens the AI tool of the slide (the other tool screens are not built yet). */
    private fun openTool(banner: com.ai.kiss.videomz.generator.model.HeroBanner) {
        com.ai.kiss.videomz.generator.activity.ToolLauncher.open(requireContext(), banner.toolRes)
    }

    private fun showComingSoon() {
        Toast.makeText(requireContext(), R.string.home_coming_soon, Toast.LENGTH_SHORT).show()
    }

    // Auto-slide only runs while Home is really visible: resumed AND not hidden by another tab
    override fun onResume() {
        super.onResume()
        // fresh install: show the day's reward ads once, on the main screen
        if (!isHidden && com.ai.kiss.videomz.generator.view.EarnSheet.shouldShow(requireContext())) {
            view?.postDelayed({
                if (isAdded && !isHidden && isResumed) com.ai.kiss.videomz.generator.view.EarnSheet.showOnce(requireActivity())
            }, 900)
        }
        homeAdapter?.setAutoSlide(!isHidden)
    }

    override fun onPause() {
        homeAdapter?.setAutoSlide(false)
        super.onPause()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        homeAdapter?.setAutoSlide(!hidden && isResumed)
    }

    override fun onDestroyView() {
        homeAdapter?.setAutoSlide(false)
        homeAdapter = null
        // Detach the adapter so the nested lists and their listeners are released with the view
        binding.rvHome.adapter = null
        _binding = null
        super.onDestroyView()
    }
}
