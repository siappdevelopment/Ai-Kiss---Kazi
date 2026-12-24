package com.ai.kiss.videomz.generator.activity

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.CompositePageTransformer
import androidx.viewpager2.widget.MarginPageTransformer
import androidx.viewpager2.widget.ViewPager2
import com.ai.kiss.videomz.generator.adapter.CarouselCardAdapter
import com.ai.kiss.videomz.generator.adapter.CarouselPage
import com.ai.kiss.videomz.generator.ads.ReelAdLoader
import com.ai.kiss.videomz.generator.ads.AdScreenActivity
import com.ai.kiss.videomz.generator.databinding.ActivityCarouselCategoryBinding
import com.ai.kiss.videomz.generator.model.Template
import com.ai.kiss.videomz.generator.model.TemplateCategory
import com.ai.kiss.videomz.generator.repo.HomeRepo
import com.ai.kiss.videomz.generator.view.EarnChip
import com.ai.kiss.videomz.generator.view.PreviewCache
import kotlin.math.abs

class CarouselCategoryActivity : AdScreenActivity() {
    override val adKey: String? = null // no bottom ad on the carousel
    override val interScreen = true

    private lateinit var binding: ActivityCarouselCategoryBinding
    private lateinit var cardAdapter: CarouselCardAdapter
    private var adLoader: ReelAdLoader? = null
    private var pages: MutableList<CarouselPage> = mutableListOf()

    private var templates: List<Template> = emptyList()
    private var currentPosition = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityCarouselCategoryBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val density = resources.displayMetrics.density
        ViewCompat.setOnApplyWindowInsetsListener(binding.carouselRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(left = bars.left, right = bars.right)
            binding.topBar.updatePadding(top = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars()).top + (8 * density).toInt())
            binding.viewPager.updatePadding(bottom = bars.bottom)
            insets
        }

        binding.btnBack.setOnClickListener { finish() }
        EarnChip.bind(binding.btnCredits, binding.tvCredits, binding.tvEarn)

        val category = loadCategory()
        binding.tvTitle.text = category?.let { if (it.title.isEmpty() && it.titleRes != 0) getString(it.titleRes) else it.title }.orEmpty()
        templates = category?.templates.orEmpty()

        val initialTemplateId = intent.getStringExtra(EXTRA_INITIAL_TEMPLATE_ID)
        val initialIndex = if (!initialTemplateId.isNullOrEmpty()) {
            templates.indexOfFirst { it.id == initialTemplateId }.coerceAtLeast(0)
        } else 0

        setupCoverflowViewPager(initialIndex)
    }

    private fun loadCategory(): TemplateCategory? {
        val id = intent.getStringExtra(EXTRA_CATEGORY_ID) ?: DEFAULT_CATEGORY_ID
        return runCatching { HomeRepo.cachedCategories().firstOrNull { it.id == id } }.getOrNull()
    }

    private fun setupCoverflowViewPager(initialIndex: Int) {
        // a native ad page after every N templates (Carousel_Screen "every_count" in the ads config / Remote Config)
        val loader = ReelAdLoader(this, "Carousel_Screen", cardLook = true).also { adLoader = it }
        pages = CarouselPage.build(templates.size, if (loader.enabled) loader.every else 0).toMutableList()
        cardAdapter = CarouselCardAdapter(templates, pages, { template -> openTemplate(template) }) { frame, slot ->
            loader.bind(frame, slot) { cardAdapter.removeAd(slot) }
        }

        val vp = binding.viewPager
        vp.adapter = cardAdapter
        vp.offscreenPageLimit = 3
        vp.clipToPadding = false
        vp.clipChildren = false

        // Padding to show side cards in 3D coverflow
        val paddingHorizontal = (20 * resources.displayMetrics.density).toInt()
        vp.setPadding(paddingHorizontal, 0, paddingHorizontal, 0)

        vp.setPageTransformer(CompositePageTransformer().apply {
            addTransformer(MarginPageTransformer((10 * resources.displayMetrics.density).toInt()))
            addTransformer(CoverFlowTransformer())
        })

        vp.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) = updateSelectedPosition(position)
        })

        val start = pages.indexOfFirst { it is CarouselPage.Item && it.index == initialIndex }.coerceAtLeast(0)
        if (pages.isNotEmpty()) {
            vp.setCurrentItem(start, false)
            updateSelectedPosition(start)
        }
        // the first ads are requested now so they are ready when the user swipes to them
        if (loader.enabled) pages.filterIsInstance<CarouselPage.Ad>().take(2).forEach { loader.preload(it.slot) }
    }

    private fun updateSelectedPosition(position: Int) {
        when (val page = pages.getOrNull(position)) {
            is CarouselPage.Item -> {
                currentPosition = page.index
            }
            is CarouselPage.Ad -> {
                adLoader?.load(page.slot)
                // the ad after this one is requested ahead (no-op in "load" mode)
                pages.getOrNull(position + 2)?.let { (it as? CarouselPage.Ad)?.let { n -> adLoader?.preload(n.slot) } }
            }
            null -> Unit
        }
    }

    private fun openTemplate(template: Template) {
        PreviewCache.prefetch(this, template.videoUrl)
        startActivity(OpenTemplateActivity.newIntent(this, template))
    }

    override fun onDestroy() {
        adLoader?.clear()
        super.onDestroy()
    }

    private class CoverFlowTransformer : ViewPager2.PageTransformer {
        override fun transformPage(page: View, position: Float) {
            val absPos = abs(position)
            if (absPos >= 3) {
                page.alpha = 0f
            } else {
                page.alpha = 1f
                page.scaleY = 1f - 0.12f * absPos.coerceAtMost(1f)
            }
        }
    }

    companion object {
        private const val EXTRA_CATEGORY_ID = "extra_category_id"
        private const val EXTRA_INITIAL_TEMPLATE_ID = "extra_initial_template_id"
        private const val DEFAULT_CATEGORY_ID = "kissing_videos"

        fun newIntent(context: Context, categoryId: String, initialTemplateId: String? = null): Intent =
            Intent(context, CarouselCategoryActivity::class.java)
                .putExtra(EXTRA_CATEGORY_ID, categoryId)
                .putExtra(EXTRA_INITIAL_TEMPLATE_ID, initialTemplateId)
    }
}
