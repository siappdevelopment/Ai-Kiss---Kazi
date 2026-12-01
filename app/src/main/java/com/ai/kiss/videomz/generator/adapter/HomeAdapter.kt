package com.ai.kiss.videomz.generator.adapter

import android.os.Parcelable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.ai.kiss.videomz.generator.databinding.ItemHomeCategoryBinding
import com.ai.kiss.videomz.generator.databinding.ItemHomeHeaderBinding
import com.ai.kiss.videomz.generator.databinding.ItemHomeHeroBinding
import com.ai.kiss.videomz.generator.databinding.ItemHomeQuickActionsBinding
import com.ai.kiss.videomz.generator.model.HomeItem
import com.ai.kiss.videomz.generator.model.QuickAction
import com.ai.kiss.videomz.generator.model.Template
import com.ai.kiss.videomz.generator.model.TemplateCategory

/**
 * Outer (vertical) Home list, in the order of the design: header, hero banner, the three tool tiles,
 * then one row per category. Each category row owns a horizontal RecyclerView (nested) with its
 * template cards.
 *
 * Nested-list optimisations: one shared RecycledViewPool for all inner lists, one reusable inner
 * adapter per row holder, prefetching, and each row's horizontal scroll position is saved when the
 * row is recycled and restored when it comes back.
 */
class HomeAdapter(
    private val onCredits: () -> Unit,
    private val onPremium: () -> Unit,
    private val onTryNow: () -> Unit,
    private val onQuickAction: (QuickAction) -> Unit,
    private val onSeeAll: (TemplateCategory) -> Unit,
    private val onTemplate: (TemplateCategory, Template) -> Unit
) : ListAdapter<HomeItem, RecyclerView.ViewHolder>(Diff) {

    private val templatePool = RecyclerView.RecycledViewPool()
    private val scrollStates = HashMap<String, Parcelable?>()

    /** Which hero slide is showing; kept here so it survives the hero row being recycled. */
    private var heroIndex = 0

    override fun getItemViewType(position: Int) = when (getItem(position)) {
        HomeItem.Header -> TYPE_HEADER
        is HomeItem.Hero -> TYPE_HERO
        is HomeItem.QuickActions -> TYPE_QUICK
        is HomeItem.Category -> TYPE_CATEGORY
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_HEADER -> HeaderHolder(ItemHomeHeaderBinding.inflate(inflater, parent, false))
            TYPE_HERO -> HeroHolder(ItemHomeHeroBinding.inflate(inflater, parent, false))
            TYPE_QUICK -> QuickHolder(ItemHomeQuickActionsBinding.inflate(inflater, parent, false))
            else -> CategoryHolder(ItemHomeCategoryBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            HomeItem.Header -> Unit
            is HomeItem.Hero -> (holder as HeroHolder).bind(item)
            is HomeItem.QuickActions -> (holder as QuickHolder).bind(item)
            is HomeItem.Category -> (holder as CategoryHolder).bind(item.category)
        }
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        if (holder is CategoryHolder) holder.saveScroll()
        super.onViewRecycled(holder)
    }

    private inner class HeaderHolder(b: ItemHomeHeaderBinding) : RecyclerView.ViewHolder(b.root) {
        init {
            b.btnCredits.setOnClickListener { onCredits() }
            b.btnPremium.setOnClickListener { onPremium() }
        }
    }

    /** Hero banner: tap anywhere (or a dot) to change the slide; "Try Now" opens the create flow. */
    private inner class HeroHolder(private val b: ItemHomeHeroBinding) : RecyclerView.ViewHolder(b.root) {
        private var banners: List<com.ai.kiss.videomz.generator.model.HeroBanner> = emptyList()
        private val dots = listOf(b.dotOne, b.dotTwo, b.dotThree)

        init {
            b.heroCard.setOnClickListener { show((heroIndex + 1) % banners.size.coerceAtLeast(1)) }
            b.btnTryNow.setOnClickListener { onTryNow() }
            dots.forEachIndexed { i, dot -> dot.setOnClickListener { show(i) } }
        }

        fun bind(item: HomeItem.Hero) {
            banners = item.banners
            show(heroIndex.coerceIn(0, banners.lastIndex))
        }

        private fun show(index: Int) {
            if (banners.isEmpty()) return
            heroIndex = index
            b.tvHeroTitle.setText(banners[index].titleRes)
            b.tvHeroDesc.setText(banners[index].descriptionRes)
            val density = b.root.resources.displayMetrics.density
            dots.forEachIndexed { i, dot ->
                dot.visibility = if (i < banners.size) View.VISIBLE else View.GONE
                dot.isSelected = i == index
                // Active dot is a 20dp pill, the others 6dp circles
                dot.layoutParams = dot.layoutParams.also { it.width = ((if (i == index) 20 else 6) * density).toInt() }
            }
        }
    }

    private inner class QuickHolder(private val b: ItemHomeQuickActionsBinding) :
        RecyclerView.ViewHolder(b.root) {

        fun bind(item: HomeItem.QuickActions) {
            val tiles = listOf(
                Triple(b.tileOne, b.ivIconOne, b.tvLabelOne),
                Triple(b.tileTwo, b.ivIconTwo, b.tvLabelTwo),
                Triple(b.tileThree, b.ivIconThree, b.tvLabelThree)
            )
            item.actions.zip(tiles).forEach { (action, tile) ->
                tile.second.setImageResource(action.iconRes)
                tile.third.setText(action.labelRes)
                tile.first.setOnClickListener { onQuickAction(action) }
            }
        }
    }

    private inner class CategoryHolder(private val b: ItemHomeCategoryBinding) :
        RecyclerView.ViewHolder(b.root) {

        private var category: TemplateCategory? = null
        private val layoutManager =
            LinearLayoutManager(b.root.context, LinearLayoutManager.HORIZONTAL, false).apply {
                initialPrefetchItemCount = 4
            }
        private val templateAdapter = TemplateAdapter { template ->
            category?.let { onTemplate(it, template) }
        }

        init {
            b.rvTemplates.layoutManager = layoutManager
            b.rvTemplates.adapter = templateAdapter
            b.rvTemplates.setRecycledViewPool(templatePool)
            b.rvTemplates.setHasFixedSize(true)
            b.rvTemplates.itemAnimator = null
            b.btnSeeAll.setOnClickListener { category?.let(onSeeAll) }
        }

        fun bind(data: TemplateCategory) {
            category = data
            b.tvTitle.text = data.title
            // Restore this row's horizontal position once its list is in place
            templateAdapter.submitList(data.templates) {
                layoutManager.onRestoreInstanceState(scrollStates[data.id])
            }
        }

        fun saveScroll() {
            category?.let { scrollStates[it.id] = layoutManager.onSaveInstanceState() }
        }
    }

    private object Diff : DiffUtil.ItemCallback<HomeItem>() {
        override fun areItemsTheSame(a: HomeItem, b: HomeItem) = a.key == b.key
        override fun areContentsTheSame(a: HomeItem, b: HomeItem) = a == b
    }

    private companion object {
        const val TYPE_HEADER = 0
        const val TYPE_HERO = 1
        const val TYPE_QUICK = 2
        const val TYPE_CATEGORY = 3
    }
}
