package com.ai.kiss.videomz.generator.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.databinding.ItemCategoryTemplateBinding
import com.ai.kiss.videomz.generator.model.Template
import kotlin.math.abs

enum class CategoryBadge { FREE, NEW, PRO }

data class CategoryItem(val template: Template, val badge: CategoryBadge)

class CategoryGridAdapter(
    private val onClick: (Template) -> Unit
) : ListAdapter<CategoryItem, CategoryGridAdapter.Holder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemCategoryTemplateBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(private val b: ItemCategoryTemplateBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: CategoryItem) {
            val template = item.template
            val context = b.root.context
            b.tvName.text = template.name
            b.ivPlay.visibility = if (template.isVideo) View.VISIBLE else View.GONE
            val local = if (template.remote) com.ai.kiss.videomz.generator.view.RemoteImage.localThumb(b.root.context, template.id) else 0
            val placeholder = if (local != 0) local
            else if (template.thumbRes != 0) template.thumbRes
            else PLACEHOLDERS[abs(template.id.hashCode()) % PLACEHOLDERS.size]
            if (template.remote || template.thumbnailUrl != null) {
                com.ai.kiss.videomz.generator.view.RemoteImage.load(b.ivThumb, template.thumbnailUrl, template.videoUrl, placeholder)
            } else {
                b.ivThumb.setImageResource(placeholder)
            }
            when (item.badge) {
                CategoryBadge.FREE -> {
                    b.tvBadge.setText(R.string.category_badge_free)
                    b.tvBadge.setBackgroundResource(R.drawable.bg_category_badge_dark)
                    b.tvBadge.setTextColor(ContextCompat.getColor(context, R.color.white))
                }
                CategoryBadge.NEW -> {
                    b.tvBadge.setText(R.string.category_badge_new)
                    b.tvBadge.setBackgroundResource(R.drawable.bg_category_badge_new)
                    b.tvBadge.setTextColor(ContextCompat.getColor(context, R.color.app_chip_on))
                }
                CategoryBadge.PRO -> {
                    b.tvBadge.setText(R.string.home_badge_pro)
                    b.tvBadge.setBackgroundResource(R.drawable.bg_category_badge_white)
                    // The PRO pill is white in light and dark, so its text stays dark too
                    b.tvBadge.setTextColor(ContextCompat.getColor(context, R.color.app_chip_on))
                }
            }
            b.root.setOnClickListener { onClick(template) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<CategoryItem>() {
        override fun areItemsTheSame(a: CategoryItem, b: CategoryItem) = a.template.id == b.template.id
        override fun areContentsTheSame(a: CategoryItem, b: CategoryItem) = a == b
    }

    private companion object {
        val PLACEHOLDERS = intArrayOf(
            R.drawable.template_thumb_1,
            R.drawable.template_thumb_2,
            R.drawable.template_thumb_3
        )
    }
}
