package com.ai.kiss.videomz.generator.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.databinding.ItemTemplateBinding
import com.ai.kiss.videomz.generator.model.Template
import kotlin.math.abs

/** Inner (horizontal) list: the templates of one category. */
class TemplateAdapter(
    private val onClick: (Template) -> Unit
) : ListAdapter<Template, TemplateAdapter.Holder>(Diff) {

    init {
        setHasStableIds(false)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemTemplateBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(private val b: ItemTemplateBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(template: Template) {
            b.tvName.text = template.name
            // Placeholder artwork until real thumbnails are loaded (3 variants so rows are not identical)
            b.ivThumb.setImageResource(PLACEHOLDERS[abs(template.id.hashCode()) % PLACEHOLDERS.size])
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
