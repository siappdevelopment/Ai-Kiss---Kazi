package com.ai.kiss.videomz.generator.fragment

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.viewpager2.widget.ViewPager2
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.activity.OpenTemplateActivity
import com.ai.kiss.videomz.generator.adapter.ReelAdapter
import com.ai.kiss.videomz.generator.adapter.ReelPage
import com.ai.kiss.videomz.generator.ads.ReelAdLoader
import com.ai.kiss.videomz.generator.databinding.FragmentReelsBinding
import com.ai.kiss.videomz.generator.model.Reel
import com.ai.kiss.videomz.generator.viewmodel.ReelsViewModel

/**
 * The Reels tab (design): a vertical pager of reels. Tap = play / pause, swipe = next / previous,
 * the progress bar fills while playing and moves on to the next reel when it is full.
 * Like, Save and Mute are toggles; Remix opens the template; Share opens the share sheet.
 */
class ReelsFragment : Fragment() {

    private var _binding: FragmentReelsBinding? = null
    private val binding get() = _binding!!
    private lateinit var viewModel: ReelsViewModel

    private val handler = Handler(Looper.getMainLooper())
    private var adLoader: ReelAdLoader? = null
    private var pages: List<ReelPage> = emptyList()
    private var lightStatusIcons: Boolean? = null

    /** The progress bar follows the real video (every 70 ms); when it ends the next reel comes ([advance]). */
    private val tick = object : Runnable {
        override fun run() {
            if (!isPlaying()) return
            adapter?.progress()?.let { viewModel.progress = it }
            renderProgress()
            handler.postDelayed(this, TICK_MS)
        }
    }

    private var adapter: ReelAdapter? = null

    /** The video of the reel on screen ended: next reel, or the same one again on the last. */
    private fun advance() {
        if (_binding == null || onAdPage()) return
        if (viewModel.pos < pages.lastIndex) {
            viewModel.progress = 0f
            binding.vpReels.setCurrentItem(viewModel.pos + 1, true)
        } else {
            viewModel.progress = 0f
            adapter?.restartActive()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel = ViewModelProvider(this)[ReelsViewModel::class.java]
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentReelsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val density = resources.displayMetrics.density

        ViewCompat.setOnApplyWindowInsetsListener(binding.reelsRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            // The reel ends where the bottom bar starts (68dp bar + 6dp padding + system bar)
            v.updatePadding(bottom = bars.bottom + (74 * density).toInt())
            binding.tvReelsTitle.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars()).top + (14 * density).toInt()
            }
            binding.reelsBar.updateLayoutParams { height = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars()).top + (56 * density).toInt() }
            insets
        }

        binding.btnLike.setOnClickListener {
            viewModel.toggleLike(current())
            renderActions()
        }
        binding.btnMute.setOnClickListener {
            viewModel.muted = !viewModel.muted
            adapter?.setMuted(viewModel.muted)
            renderMute()
        }
        binding.btnRemix.setOnClickListener { remix(current()) }
        binding.btnGenerate.isSelected = true
        binding.btnGenerate.setOnClickListener { remix(current()) }

        binding.reelsMessage.setOnClickListener {
            binding.reelsMessage.visibility = View.GONE
            binding.reelsProgress.visibility = View.VISIBLE
            viewModel.load()
        }
        viewModel.reelsLive.observe(viewLifecycleOwner) { onReels(it) }
        if (viewModel.reelsLive.value == null) viewModel.load()
    }

    /** The reels arrived (Home's API list): the pager is built once. */
    private fun setupPager() {
        if (adapter != null) return
        // a native ad page after every 2 reels (Reels_Screen in the ads config), preloaded before it is reached
        val loader = ReelAdLoader(requireActivity()).also { adLoader = it }
        pages = ReelPage.build(viewModel.reels.size, if (loader.enabled) loader.every else 0)
        preloadAhead(viewModel.pos)
        val ad = ReelAdapter(viewModel.reels, pages, { togglePlay() }, { advance() }) { frame, slot ->
            loader.bind(frame, slot) {
                // no ad for this slot: go on to the next reel instead of showing an empty page
                val at = pages.indexOfFirst { it is ReelPage.Ad && it.slot == slot }
                if (_binding != null && at >= 0 && viewModel.pos == at && at < pages.lastIndex) binding.vpReels.setCurrentItem(at + 1, true)
            }
        }
        adapter = ad
        binding.vpReels.adapter = ad
        binding.vpReels.offscreenPageLimit = 1
        binding.vpReels.setCurrentItem(viewModel.pos, false)
        loadIfAdPage(viewModel.pos)
        ad.setMuted(viewModel.muted)
        ad.setPlaying(isPlaying())
        ad.activate(requireContext(), viewModel.pos)
        binding.vpReels.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            // the whole card (video + name, actions, Generate...) scrolls with the page, not only the video
            override fun onPageScrolled(position: Int, positionOffset: Float, positionOffsetPixels: Int) {
                val b = _binding ?: return
                val ty = (viewModel.pos - (position + positionOffset)) * b.vpReels.height
                listOf(b.scrimBottom, b.actions, b.btnMute, b.tvReelName, b.reelProgress, b.btnGenerate)
                    .forEach { it.translationY = ty }
            }

            override fun onPageSelected(position: Int) {
                if (position == viewModel.pos) return
                viewModel.pos = position
                (pages[position] as? ReelPage.Item)?.let { viewModel.index = it.index }
                viewModel.progress = 0f
                viewModel.playing = true
                preloadAhead(position)
                loadIfAdPage(position)
                render()
                adapter?.activate(requireContext(), position)
                syncPlayback()
                startTick()
            }
        })
        render()
        startTick()
    }

    private fun onReels(list: List<Reel>?) {
        val b = _binding ?: return
        b.reelsProgress.visibility = if (list == null) View.VISIBLE else View.GONE
        b.reelsMessage.visibility = if (list != null && list.isEmpty()) View.VISIBLE else View.GONE
        if (!list.isNullOrEmpty()) setupPager()
        renderOverlays()
    }

    private fun syncPlayback() { adapter?.setPlaying(isPlaying()) }

    private fun onAdPage() = pages.getOrNull(viewModel.pos) is ReelPage.Ad

    /** "load" mode: the ad is requested now that its page is on screen (in "preload" mode it is already requested). */
    private fun loadIfAdPage(position: Int) {
        (pages.getOrNull(position) as? ReelPage.Ad)?.let { adLoader?.load(it.slot) }
    }

    /**
     * Requests the ad of the next ad page only when the user is one reel before the last reel of its group
     * (every_count 3: the ad comes after reel 3, so it is requested on reel 2 and shows straight away after reel 3).
     */
    private fun preloadAhead(position: Int) {
        val loader = adLoader ?: return
        val adAt = (position until pages.size).firstOrNull { pages[it] is ReelPage.Ad } ?: return
        if (adAt - position <= 2) loader.preload((pages[adAt] as ReelPage.Ad).slot)
    }

    /** The reel overlays (actions, name, progress, Generate, ...) are hidden on an ad page. */
    private fun renderOverlays() {
        val vis = if (onAdPage() || viewModel.reels.isEmpty()) View.GONE else View.VISIBLE
        listOf(
            binding.scrimBottom, binding.actions, binding.btnMute, binding.tvReelName,
            binding.reelProgress, binding.btnGenerate
        ).forEach { it.visibility = vis }
        // a photo has no seekbar, title or sound
        if (vis == View.VISIBLE && current().videoUrl.isNullOrBlank()) {
            binding.tvReelName.visibility = View.GONE
            binding.reelProgress.visibility = View.GONE
            binding.btnMute.visibility = View.GONE
        }
    }

    private fun current(): Reel = viewModel.reels[viewModel.index]

    private fun isPlaying() = viewModel.playing && isResumed && !isHidden && !onAdPage()

    private fun togglePlay() {
        viewModel.playing = !viewModel.playing
        syncPlayback()
        renderPlay()
        if (viewModel.playing) startTick() else handler.removeCallbacks(tick)
    }

    private fun startTick() {
        handler.removeCallbacks(tick)
        if (isPlaying()) handler.postDelayed(tick, TICK_MS)
    }

    private fun render() {
        renderOverlays()
        if (viewModel.reels.isEmpty()) return
        val reel = current()
        binding.tvReelName.text = reel.name
        renderActions()
        renderMute()
        renderPlay()
        renderProgress()
    }

    private fun renderActions() {
        val reel = current()
        binding.ivLike.setImageResource(
            if (viewModel.isLiked(reel)) R.drawable.ic_reel_heart_filled else R.drawable.ic_reel_heart
        )
        binding.tvLikes.text = formatCount(viewModel.likeCount(reel))
    }

    /** 950 -> "950", 12400 -> "12.4K", 1250000 -> "1.3M" */
    private fun formatCount(n: Int): String = when {
        n >= 1_000_000 -> String.format(java.util.Locale.US, "%.1fM", n / 1_000_000f)
        n >= 1_000 -> String.format(java.util.Locale.US, "%.1fK", n / 1_000f)
        else -> n.toString()
    }

    private fun renderMute() {
        binding.btnMute.setImageResource(if (viewModel.muted) R.drawable.ic_reel_mute else R.drawable.ic_reel_vol)
        binding.btnMute.contentDescription =
            getString(if (viewModel.muted) R.string.reels_unmute else R.string.reels_mute)
    }

    private fun renderPlay() {
        val photo = viewModel.reels.isNotEmpty() && current().videoUrl.isNullOrBlank()
        binding.ivPlay.visibility = if (viewModel.playing || onAdPage() || photo) View.GONE else View.VISIBLE
    }

    private fun renderProgress() {
        binding.reelProgress.progress = (viewModel.progress * 10).toInt()
    }

    private fun remix(reel: Reel) {
        startActivity(OpenTemplateActivity.newIntent(requireContext(), reel.template))
    }

    /** The reel is dark: white status bar icons while this tab is visible. */
    private fun applyStatusBar(onReels: Boolean) {
        val controller = WindowCompat.getInsetsController(requireActivity().window, binding.root)
        if (onReels) {
            if (lightStatusIcons == null) lightStatusIcons = controller.isAppearanceLightStatusBars
            controller.isAppearanceLightStatusBars = false
        } else {
            lightStatusIcons?.let { controller.isAppearanceLightStatusBars = it }
            lightStatusIcons = null
        }
    }

    override fun onResume() {
        super.onResume()
        if (!isHidden) {
            applyStatusBar(true)
            syncPlayback()
            startTick()
        }
    }

    override fun onPause() {
        adapter?.setPlaying(false)
        handler.removeCallbacks(tick)
        applyStatusBar(false)
        super.onPause()
    }

    /** The tab is hidden/shown (not recreated) by HomeActivity. */
    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (hidden) {
            adapter?.setPlaying(false)
            handler.removeCallbacks(tick)
            applyStatusBar(false)
        } else {
            applyStatusBar(true)
            syncPlayback()
            startTick()
        }
    }

    override fun onDestroyView() {
        handler.removeCallbacks(tick)
        adLoader?.clear()
        adLoader = null
        binding.vpReels.adapter = null
        adapter = null
        _binding = null
        super.onDestroyView()
    }

    private companion object {
        const val TICK_MS = 70L
    }
}
