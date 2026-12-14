package com.ai.kiss.videomz.generator.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.databinding.ItemWorkPendingBinding
import com.ai.kiss.videomz.generator.repo.PendingJob

/** "Creating your video" cards shown first in My Works until the file is ready. */
class PendingWorkAdapter(
    private val onDismiss: (PendingJob) -> Unit
) : ListAdapter<PendingJob, PendingWorkAdapter.Holder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemWorkPendingBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(private val b: ItemWorkPendingBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(job: PendingJob) {
            val ctx = b.root.context
            b.spinner.visibility = if (job.failed) View.GONE else View.VISIBLE
            b.ivFailed.visibility = if (job.failed) View.VISIBLE else View.GONE
            b.btnDismiss.visibility = if (job.failed) View.VISIBLE else View.INVISIBLE
            b.tvStatus.text = when {
                job.failed -> job.message?.takeIf { it.isNotBlank() } ?: ctx.getString(R.string.gen_failed_title)
                job.progress > 0 -> ctx.getString(R.string.my_works_processing_percent, job.progress)
                else -> ctx.getString(R.string.my_works_processing)
            }
            b.tvDate.setText(if (job.isVideo) R.string.my_works_type_video else R.string.my_works_type_photo)
            b.btnDismiss.setOnClickListener { onDismiss(job) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<PendingJob>() {
        override fun areItemsTheSame(a: PendingJob, b: PendingJob) = a.id == b.id
        override fun areContentsTheSame(a: PendingJob, b: PendingJob) = a == b
    }
}
