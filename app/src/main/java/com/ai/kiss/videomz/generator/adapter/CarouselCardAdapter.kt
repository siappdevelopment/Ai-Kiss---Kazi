package com.ai.kiss.videomz.generator.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import android.widget.FrameLayout
import androidx.recyclerview.widget.RecyclerView
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.databinding.ItemCarouselCardBinding
import com.ai.kiss.videomz.generator.model.Template
import com.ai.kiss.videomz.generator.view.RemoteImage
import kotlin.math.abs

/** One page of the carousel: a template, or a native ad page ([slot] = the n-th ad). */
sealed class CarouselPage {
    data class Item(val index: Int) : CarouselPage()
    data class Ad(val slot: Int) : CarouselPage()

    companion object {
        /** The templates with an ad page after every [every] templates (not after the last one); [every] <= 0 = no ads. */
        fun build(count: Int, every: Int): List<CarouselPage> {
            val out = ArrayList<CarouselPage>()
            var slot = 0
            for (i in 0 until count) {
                out.add(Item(i))
                if (every > 0 && (i + 1) % every == 0 && i < count - 1) out.add(Ad(slot++))
            }
            return out
        }
    }
}

class CarouselCardAdapter(
    private val templates: List<Template>,
    private val pages: MutableList<CarouselPage>,
    private val onClick: (Template) -> Unit,
    private val bindAd: (FrameLayout, Int) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    class AdHolder(val frame: FrameLayout, root: View) : RecyclerView.ViewHolder(root)

    override fun getItemCount() = pages.size

    /** Drops the ad page of [slot] (its ad did not load): no empty card is left in the carousel. */
    fun removeAd(slot: Int) {
        val i = pages.indexOfFirst { it is CarouselPage.Ad && it.slot == slot }
        if (i >= 0) { pages.removeAt(i); notifyItemRemoved(i) }
    }

    override fun getItemViewType(position: Int) = if (pages[position] is CarouselPage.Ad) 1 else 0

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        if (viewType == 1) {
            val v = inflater.inflate(R.layout.item_carousel_ad, parent, false)
            return AdHolder(v.findViewById(R.id.adFrame), v)
        }
        return Holder(ItemCarouselCardBinding.inflate(inflater, parent, false))
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val page = pages[position]) {
            is CarouselPage.Item -> (holder as Holder).bind(templates[page.index], page.index)
            is CarouselPage.Ad -> bindAd((holder as AdHolder).frame, page.slot)
        }
    }

    inner class Holder(private val b: ItemCarouselCardBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(template: Template, position: Int) {
            val context = b.root.context
            b.ivPlay.visibility = if (template.isVideo) View.VISIBLE else View.GONE
            val local = if (template.remote) RemoteImage.localThumb(context, template.id) else 0
            val placeholder = if (local != 0) local
            else if (template.thumbRes != 0) template.thumbRes
            else PLACEHOLDERS[abs(template.id.hashCode()) % PLACEHOLDERS.size]

            if (template.remote || template.thumbnailUrl != null) {
                RemoteImage.load(b.ivThumb, template.thumbnailUrl, template.videoUrl, placeholder)
            } else {
                b.ivThumb.setImageResource(placeholder)
            }

            val badge = when {
                template.isPro -> CategoryBadge.PRO
                position == 1 -> CategoryBadge.NEW
                else -> CategoryBadge.FREE
            }

            if (badge != CategoryBadge.FREE) b.tvBadge.visibility = View.VISIBLE
            when (badge) {
                CategoryBadge.FREE -> b.tvBadge.visibility = View.GONE
                CategoryBadge.NEW -> {
                    b.tvBadge.setText(R.string.category_badge_new)
                    b.tvBadge.setBackgroundResource(R.drawable.bg_category_badge_new)
                    b.tvBadge.setTextColor(ContextCompat.getColor(context, R.color.app_chip_on))
                }
                CategoryBadge.PRO -> {
                    b.tvBadge.setText(R.string.home_badge_pro)
                    b.tvBadge.setBackgroundResource(R.drawable.bg_category_badge_white)
                    b.tvBadge.setTextColor(ContextCompat.getColor(context, R.color.app_chip_on))
                }
            }

            b.root.setOnClickListener { onClick(template) }
            b.btnTry.setOnClickListener { onClick(template) }
        }
    }

    private companion object {
        val PLACEHOLDERS = intArrayOf(
            R.drawable.template_thumb_1,
            R.drawable.template_thumb_2,
            R.drawable.template_thumb_3
        )
    }
}
