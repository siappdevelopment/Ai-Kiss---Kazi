package com.ai.kiss.videomz.generator.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.databinding.ItemTemplateBinding
import com.ai.kiss.videomz.generator.model.Template
import kotlin.math.abs

/** Inner (horizontal) list: the template cards of one category. */
class TemplateAdapter(
    private val onClick: (Template) -> Unit
) : ListAdapter<Template, TemplateAdapter.Holder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemTemplateBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(private val b: ItemTemplateBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(template: Template) {
            b.tvName.text = template.name
            b.tvPro.visibility = if (template.isPro) View.VISIBLE else View.GONE
            b.ivPlay.visibility = if (template.isVideo) View.VISIBLE else View.GONE
            // Placeholder artwork until real thumbnails are loaded (3 variants so rows are not identical)
            val local = if (template.remote) com.ai.kiss.videomz.generator.view.RemoteImage.localThumb(b.root.context, template.id) else 0
            val placeholder = if (local != 0) local
            else if (template.thumbRes != 0) template.thumbRes
            else PLACEHOLDERS[abs(template.id.hashCode()) % PLACEHOLDERS.size]
            if (template.remote || template.thumbnailUrl != null) {
                com.ai.kiss.videomz.generator.view.RemoteImage.load(b.ivThumb, template.thumbnailUrl, template.videoUrl, placeholder)
            } else {
                b.ivThumb.setImageResource(placeholder)
            }
            b.root.setOnClickListener { onClick(template) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<Template>() {
        override fun areItemsTheSame(a: Template, b: Template) = a.id == b.id
        override fun areContentsTheSame(a: Template, b: Template) = a == b
    }

    private companion object {
        val PLACEHOLDERS = intArrayOf(
            R.drawable.template_thumb_1,
            R.drawable.template_thumb_2,
            R.drawable.template_thumb_3
        )
    }
}
