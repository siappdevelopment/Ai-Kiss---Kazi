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
import com.ai.kiss.videomz.generator.model.Template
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

    /** Same pace as the design: +0.7% every 70ms (about 10 seconds per reel). */
    private val tick = object : Runnable {
        override fun run() {
            if (!isPlaying()) return
            viewModel.progress += STEP
            if (viewModel.progress >= 100f) {
                if (viewModel.pos < pages.lastIndex) {
                    viewModel.progress = 0f
                    binding.vpReels.setCurrentItem(viewModel.pos + 1, true)
                } else {
                    viewModel.progress = 0f
                }
            }
            renderProgress()
            handler.postDelayed(this, TICK_MS)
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
                topMargin = bars.top + (14 * density).toInt()
            }
            binding.scrimTop.updateLayoutParams { height = bars.top + (120 * density).toInt() }
            insets
        }

        // a native ad page after every 2 reels (Reels_Screen in the ads config), preloaded before it is reached
        val loader = ReelAdLoader(requireActivity()).also { adLoader = it }
        pages = ReelPage.build(viewModel.reels.size, if (loader.enabled) loader.every else 0)
        preloadAhead(viewModel.pos)
        binding.vpReels.adapter = ReelAdapter(viewModel.reels, pages, { togglePlay() }) { frame, slot ->
            loader.bind(frame, slot) {
                // no ad for this slot: go on to the next reel instead of showing an empty page
                val at = pages.indexOfFirst { it is ReelPage.Ad && it.slot == slot }
                if (_binding != null && at >= 0 && viewModel.pos == at && at < pages.lastIndex) binding.vpReels.setCurrentItem(at + 1, true)
            }
        }
        binding.vpReels.offscreenPageLimit = 1
        binding.vpReels.setCurrentItem(viewModel.pos, false)
        loadIfAdPage(viewModel.pos)
        binding.vpReels.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                if (position == viewModel.pos) return
                viewModel.pos = position
                (pages[position] as? ReelPage.Item)?.let { viewModel.index = it.index }
                viewModel.progress = 0f
                viewModel.playing = true
                preloadAhead(position)
                loadIfAdPage(position)
                render()
                startTick()
            }
        })

        binding.btnLike.setOnClickListener {
            viewModel.toggleLike(current())
            renderActions()
        }
        binding.btnSave.setOnClickListener {
            viewModel.toggleSave(current())
            renderActions()
        }
        binding.btnMute.setOnClickListener {
            viewModel.muted = !viewModel.muted
            renderMute()
        }
        binding.btnRemix.setOnClickListener { remix(current()) }
        binding.btnGenerate.isSelected = true
        binding.btnGenerate.setOnClickListener { remix(current()) }
        binding.btnShare.setOnClickListener { share(current()) }

        buildDots()
        render()
    }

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
        val vis = if (onAdPage()) View.GONE else View.VISIBLE
        listOf(
            binding.scrimBottom, binding.actions, binding.btnMute, binding.tvReelName, binding.tvReelCategory,
            binding.reelProgress, binding.btnGenerate, binding.dots
        ).forEach { it.visibility = vis }
    }

    private fun current(): Reel = viewModel.reels[viewModel.index]

    private fun isPlaying() = viewModel.playing && isResumed && !isHidden && !onAdPage()

    private fun togglePlay() {
        viewModel.playing = !viewModel.playing
        renderPlay()
        if (viewModel.playing) startTick() else handler.removeCallbacks(tick)
    }

    private fun startTick() {
        handler.removeCallbacks(tick)
        if (isPlaying()) handler.postDelayed(tick, TICK_MS)
    }

    private fun render() {
        renderOverlays()
        val reel = current()
        binding.tvReelName.text = reel.name
        binding.tvReelCategory.text = reel.category
        binding.tvShares.text = reel.shares.toString()
        renderActions()
        renderMute()
        renderPlay()
        renderProgress()
        renderDots()
    }

    private fun renderActions() {
        val reel = current()
        binding.ivLike.setImageResource(
            if (viewModel.isLiked(reel)) R.drawable.ic_reel_heart_filled else R.drawable.ic_reel_heart
        )
        binding.tvLikes.text = viewModel.likeCount(reel).toString()
        binding.ivSave.setImageResource(
            if (viewModel.isSaved(reel)) R.drawable.ic_reel_bookmark_filled else R.drawable.ic_reel_bookmark
        )
    }

    private fun renderMute() {
        binding.btnMute.setImageResource(if (viewModel.muted) R.drawable.ic_reel_mute else R.drawable.ic_reel_vol)
        binding.btnMute.contentDescription =
            getString(if (viewModel.muted) R.string.reels_unmute else R.string.reels_mute)
    }

    private fun renderPlay() {
        binding.ivPlay.visibility = if (viewModel.playing || onAdPage()) View.GONE else View.VISIBLE
    }

    private fun renderProgress() {
        binding.reelProgress.progress = (viewModel.progress * 10).toInt()
    }

    private fun buildDots() {
        val density = resources.displayMetrics.density
        binding.dots.removeAllViews()
        repeat(viewModel.reels.size) {
            val dot = View(requireContext()).apply { setBackgroundResource(R.drawable.bg_reel_dot) }
            binding.dots.addView(
                dot,
                LinearLayout.LayoutParams((4 * density).toInt(), (4 * density).toInt()).apply {
                    topMargin = (3 * density).toInt()
                    bottomMargin = (3 * density).toInt()
                }
            )
        }
    }

    private fun renderDots() {
        val density = resources.displayMetrics.density
        for (i in 0 until binding.dots.childCount) {
            val dot = binding.dots.getChildAt(i)
            val active = i == viewModel.index
            dot.alpha = if (active) 1f else 0.35f
            dot.updateLayoutParams { height = ((if (active) 16 else 4) * density).toInt() }
        }
    }

    private fun remix(reel: Reel) {
        val template = Template(
            id = "reel_${reel.id}", name = reel.name, isVideo = reel.isVideo,
            thumbRes = reel.thumbRes, twoPhotos = reel.twoPhotos
        )
        startActivity(OpenTemplateActivity.newIntent(requireContext(), template))
    }

    private fun share(reel: Reel) {
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, getString(R.string.reels_share_text, reel.name))
        startActivity(Intent.createChooser(send, getString(R.string.reels_share)))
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
            startTick()
        }
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        applyStatusBar(false)
        super.onPause()
    }

    /** The tab is hidden/shown (not recreated) by HomeActivity. */
    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (hidden) {
            handler.removeCallbacks(tick)
            applyStatusBar(false)
        } else {
            applyStatusBar(true)
            startTick()
        }
    }

    override fun onDestroyView() {
        handler.removeCallbacks(tick)
        adLoader?.clear()
        adLoader = null
        binding.vpReels.adapter = null
        _binding = null
        super.onDestroyView()
    }

    private companion object {
        const val TICK_MS = 70L
        const val STEP = 0.7f
    }
}
