package com.ai.kiss.videomz.generator.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.ai.kiss.videomz.generator.databinding.ItemHeroSlideBinding
import com.ai.kiss.videomz.generator.model.HeroBanner

/**
 * Pages of the hero carousel (the big suggestion cards at the top of Home).
 *
 * With more than one banner the list is "virtually endless": it reports a huge item count and
 * shows banner `position % size`. Moving forward from the last card therefore lands on the first
 * card as the very next page (no sliding back through the middle cards), while the carousel
 * itself stays a normal snapping list.
 */
class HeroSlideAdapter(
    private val onTryNow: (HeroBanner) -> Unit
) : RecyclerView.Adapter<HeroSlideAdapter.Holder>() {

    private var banners: List<HeroBanner> = emptyList()

    /** Number of real banners. */
    val size: Int get() = banners.size

    fun setBanners(list: List<HeroBanner>) {
        if (banners == list) return
        banners = list
        notifyDataSetChanged()
    }

    /** Position in the virtual list that shows [page] and sits in the middle, so both directions have room. */
    fun startPositionFor(page: Int): Int {
        if (banners.size <= 1) return 0
        val middle = LOOP_COUNT / 2
        return middle - middle % banners.size + page
    }

    override fun getItemCount() = if (banners.size > 1) LOOP_COUNT else banners.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemHeroSlideBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(banners[position % banners.size])

    inner class Holder(private val b: ItemHeroSlideBinding) : RecyclerView.ViewHolder(b.root) {
        private var current: HeroBanner? = null

        init {
            b.btnTryNow.setOnClickListener { current?.let(onTryNow) }
        }

        fun bind(banner: HeroBanner) {
            current = banner
            b.tvHeroTitle.setText(banner.titleRes)
            b.tvHeroDesc.setText(banner.descriptionRes)
        }
    }

    private companion object {
        const val LOOP_COUNT = 30_000
    }
}
