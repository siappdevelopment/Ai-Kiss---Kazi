package com.ai.kiss.videomz.generator.adapter

import android.text.format.DateUtils
import android.util.Size
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.databinding.ItemWorkBinding
import com.ai.kiss.videomz.generator.model.WorkItem
import com.ai.kiss.videomz.generator.repo.WorkThumbnails

/** Grid of saved creations. Thumbnails load asynchronously; a failed one shows a broken-media icon. */
class WorkAdapter(
    private val onClick: (WorkItem) -> Unit,
    private val onDownload: (WorkItem) -> Unit,
    private val onDelete: (WorkItem) -> Unit
) : ListAdapter<WorkItem, WorkAdapter.Holder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemWorkBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    override fun onViewRecycled(holder: Holder) {
        holder.clear()
        super.onViewRecycled(holder)
    }

    inner class Holder(private val b: ItemWorkBinding) : RecyclerView.ViewHolder(b.root) {

        fun bind(item: WorkItem) {
            b.ivThumb.setImageDrawable(com.ai.kiss.videomz.generator.view.RemoteImage.shimmer())
            b.ivBroken.visibility = View.GONE
            b.ivType.setImageResource(if (item.isVideo) R.drawable.ic_d_video else R.drawable.ic_d_image)
            b.tvType.setText(if (item.isVideo) R.string.my_works_type_video else R.string.my_works_type_photo)
            // "Today", "Yesterday", "3 days ago" ...
            b.tvDate.text = DateUtils.getRelativeTimeSpanString(
                item.createdAt, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS
            )
            b.root.setOnClickListener { onClick(item) }
            b.btnDelete.setOnClickListener { onDelete(item) }

            // The tag guards against a recycled holder receiving a result meant for its old item
            b.ivThumb.tag = item.path
            val density = b.root.resources.displayMetrics.density
            WorkThumbnails.load(item, Size((180 * density).toInt(), (170 * density).toInt())) { bitmap ->
                if (b.ivThumb.tag != item.path) return@load
                if (bitmap != null) com.ai.kiss.videomz.generator.view.RemoteImage.setBitmap(b.ivThumb, bitmap)
                else {
                    b.ivThumb.setImageDrawable(null)
                    b.ivBroken.visibility = View.VISIBLE
                }
            }
        }

        fun clear() {
            b.ivThumb.tag = null
            (b.ivThumb.drawable as? com.facebook.shimmer.ShimmerDrawable)?.stopShimmer()
            b.ivThumb.setImageDrawable(null)
        }
    }

    private object Diff : DiffUtil.ItemCallback<WorkItem>() {
        override fun areItemsTheSame(a: WorkItem, b: WorkItem) = a.path == b.path
        override fun areContentsTheSame(a: WorkItem, b: WorkItem) = a == b
    }
}
