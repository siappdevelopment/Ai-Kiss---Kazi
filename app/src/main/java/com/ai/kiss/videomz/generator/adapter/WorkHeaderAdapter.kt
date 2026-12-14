package com.ai.kiss.videomz.generator.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.ai.kiss.videomz.generator.databinding.ItemWorkHeaderBinding
import com.ai.kiss.videomz.generator.viewmodel.MyWorkViewModel

/**
 * The single top row of My Works (title + credits chip, filter chips, info banner, empty state).
 * It sits in front of the grid inside one ConcatAdapter so the whole page scrolls together.
 */
class WorkHeaderAdapter(
    private val onBack: () -> Unit,
    private val onCredits: () -> Unit,
    private val onFilter: (Int) -> Unit,
    private val onCreateNow: () -> Unit
) : RecyclerView.Adapter<WorkHeaderAdapter.Holder>() {

    private var filter = MyWorkViewModel.FILTER_ALL
    private var showEmpty = false

    /** Updates the selected chip and whether the empty state is shown. */
    fun update(filter: Int, showEmpty: Boolean) {
        if (this.filter == filter && this.showEmpty == showEmpty) return
        this.filter = filter
        this.showEmpty = showEmpty
        notifyItemChanged(0)
    }

    override fun getItemCount() = 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemWorkHeaderBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind()

    inner class Holder(private val b: ItemWorkHeaderBinding) : RecyclerView.ViewHolder(b.root) {
        init {
            com.ai.kiss.videomz.generator.view.CoinBadge.bind(b.tvCredits)
            b.btnBack.setOnClickListener { onBack() }
            b.btnCredits.setOnClickListener { onCredits() }
            b.btnCreateNow.setOnClickListener { onCreateNow() }
            b.chipAll.setOnClickListener { onFilter(MyWorkViewModel.FILTER_ALL) }
            b.chipVideos.setOnClickListener { onFilter(MyWorkViewModel.FILTER_VIDEOS) }
            b.chipPhotos.setOnClickListener { onFilter(MyWorkViewModel.FILTER_PHOTOS) }
        }

        fun bind() {
            b.chipAll.isSelected = filter == MyWorkViewModel.FILTER_ALL
            b.chipVideos.isSelected = filter == MyWorkViewModel.FILTER_VIDEOS
            b.chipPhotos.isSelected = filter == MyWorkViewModel.FILTER_PHOTOS
            b.groupEmpty.visibility = if (showEmpty) View.VISIBLE else View.GONE
        }
    }
}
