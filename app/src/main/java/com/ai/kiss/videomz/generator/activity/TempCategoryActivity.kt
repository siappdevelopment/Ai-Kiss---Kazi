package com.ai.kiss.videomz.generator.activity

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.GridLayoutManager
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.adapter.CategoryBadge
import com.ai.kiss.videomz.generator.adapter.CategoryGridAdapter
import com.ai.kiss.videomz.generator.adapter.CategoryItem
import com.ai.kiss.videomz.generator.databinding.ActivityTempCategoryBinding
import com.ai.kiss.videomz.generator.databinding.ItemCategoryChipBinding
import com.ai.kiss.videomz.generator.model.TemplateCategory
import com.ai.kiss.videomz.generator.repo.HomeRepo

/**
 * One category as a full screen: title, search, filter chips (All / Popular / New / Free / Pro)
 * and a two-column grid of its templates. Data comes from [HomeRepo] (demo data for now).
 */
class TempCategoryActivity : AppCompatActivity() {

    private enum class Filter(val labelRes: Int) {
        ALL(R.string.category_filter_all),
        POPULAR(R.string.category_filter_popular),
        NEW(R.string.category_filter_new),
        FREE(R.string.category_filter_free),
        PRO(R.string.category_filter_pro)
    }

    private lateinit var binding: ActivityTempCategoryBinding
    private lateinit var adapter: CategoryGridAdapter
    private val chips = mutableMapOf<Filter, TextView>()

    private var items: List<CategoryItem> = emptyList()
    private var filter = Filter.ALL
    private var query = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityTempCategoryBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val density = resources.displayMetrics.density
        ViewCompat.setOnApplyWindowInsetsListener(binding.categoryRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(left = bars.left, right = bars.right)
            binding.topBar.updatePadding(top = bars.top + (8 * density).toInt())
            binding.rvTemplates.updatePadding(bottom = bars.bottom + (11 * density).toInt())
            insets
        }

        val category = loadCategory()
        binding.tvTitle.text = category?.title.orEmpty()
        binding.tvCredits.text = getString(R.string.home_credits_zero)
        items = category?.templates.orEmpty().mapIndexed { index, template ->
            val badge = when {
                template.isPro -> CategoryBadge.PRO
                index == 1 -> CategoryBadge.NEW
                else -> CategoryBadge.FREE
            }
            CategoryItem(template, badge)
        }

        binding.btnBack.setOnClickListener { finish() }
        binding.btnCredits.setOnClickListener {
            startActivity(
                Intent(this, PurchaseCreditActivity::class.java)
                    .putExtra(PurchaseCreditActivity.EXTRA_CURRENT_CREDITS, 0)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }

        adapter = CategoryGridAdapter { template ->
            startActivity(OpenTemplateActivity.newIntent(this, template))
        }
        binding.rvTemplates.layoutManager = GridLayoutManager(this, 2)
        binding.rvTemplates.adapter = adapter
        binding.rvTemplates.setHasFixedSize(true)

        setupChips()
        binding.etSearch.doAfterTextChanged {
            query = it?.toString().orEmpty().trim()
            render()
        }
        render()
    }

    private fun loadCategory(): TemplateCategory? {
        val id = intent.getStringExtra(EXTRA_CATEGORY_ID) ?: DEFAULT_CATEGORY_ID
        return runCatching { HomeRepo.loadCategories().firstOrNull { it.id == id } }.getOrNull()
    }

    private fun setupChips() {
        val inflater = LayoutInflater.from(this)
        val gap = (8 * resources.displayMetrics.density).toInt()
        Filter.entries.forEachIndexed { index, f ->
            val chip = ItemCategoryChipBinding.inflate(inflater, binding.chipContainer, false).root
            chip.setText(f.labelRes)
            chip.setOnClickListener {
                filter = f
                render()
            }
            (chip.layoutParams as android.widget.LinearLayout.LayoutParams).apply {
                if (index < Filter.entries.size - 1) marginEnd = gap
            }
            binding.chipContainer.addView(chip)
            chips[f] = chip
        }
    }

    private fun render() {
        chips.forEach { (f, chip) -> chip.isSelected = f == filter }
        val filtered = items.filterIndexed { index, item ->
            val matchesFilter = when (filter) {
                Filter.ALL -> true
                Filter.POPULAR -> index < POPULAR_COUNT
                Filter.NEW -> item.badge == CategoryBadge.NEW
                Filter.FREE -> item.badge != CategoryBadge.PRO
                Filter.PRO -> item.badge == CategoryBadge.PRO
            }
            matchesFilter && item.template.name.contains(query, ignoreCase = true)
        }
        adapter.submitList(filtered)
        binding.tvEmpty.isVisible = filtered.isEmpty()
    }

    companion object {
        private const val EXTRA_CATEGORY_ID = "extra_category_id"
        private const val DEFAULT_CATEGORY_ID = "kissing_videos"
        /** Demo rule until the API reports popularity: the first templates of the category. */
        private const val POPULAR_COUNT = 4

        fun newIntent(context: Context, categoryId: String): Intent =
            Intent(context, TempCategoryActivity::class.java).putExtra(EXTRA_CATEGORY_ID, categoryId)
    }
}
