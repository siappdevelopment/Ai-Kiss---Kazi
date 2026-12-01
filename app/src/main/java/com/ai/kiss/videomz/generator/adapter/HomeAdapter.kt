package com.ai.kiss.videomz.generator.adapter

import android.os.Parcelable
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.ai.kiss.videomz.generator.databinding.ItemHomeCategoryBinding
import com.ai.kiss.videomz.generator.databinding.ItemHomeQuickActionsBinding
import com.ai.kiss.videomz.generator.model.HomeItem
import com.ai.kiss.videomz.generator.model.QuickAction
import com.ai.kiss.videomz.generator.model.Template
import com.ai.kiss.videomz.generator.model.TemplateCategory

/**
 * Outer (vertical) Home list: the quick-action tiles, then one row per category. Each category row
 * owns a horizontal RecyclerView (nested) that shows its templates.
 *
 * Nested-list optimisations: one shared RecycledViewPool for all inner lists, one reusable inner
 * adapter per row holder, prefetching, and each row's horizontal scroll position is saved when the
 * row is recycled and restored when it comes back.
 */
class HomeAdapter(
    private val onQuickAction: (QuickAction) -> Unit,
    private val onSeeAll: (TemplateCategory) -> Unit,
    private val onTemplate: (TemplateCategory, Template) -> Unit
) : ListAdapter<HomeItem, RecyclerView.ViewHolder>(Diff) {

    private val templatePool = RecyclerView.RecycledViewPool()
    private val scrollStates = HashMap<String, Parcelable?>()

    override fun getItemViewType(position: Int) = when (getItem(position)) {
        is HomeItem.QuickActions -> TYPE_QUICK
        is HomeItem.Category -> TYPE_CATEGORY
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_QUICK) {
            QuickHolder(ItemHomeQuickActionsBinding.inflate(inflater, parent, false))
        } else {
            CategoryHolder(ItemHomeCategoryBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            is HomeItem.QuickActions -> (holder as QuickHolder).bind(item)
            is HomeItem.Category -> (holder as CategoryHolder).bind(item.category)
        }
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        if (holder is CategoryHolder) holder.saveScroll()
        super.onViewRecycled(holder)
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
        const val TYPE_QUICK = 0
        const val TYPE_CATEGORY = 1
    }
}
