package com.ai.kiss.videomz.generator.adapter

import android.graphics.Color
import android.graphics.Matrix
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import androidx.core.content.res.ResourcesCompat
import com.ai.kiss.videomz.generator.R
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
            bindPhoto(banner)
        }

        private fun bindPhoto(banner: HeroBanner) {
            val hasPhoto = banner.photoRes != 0
            val vis = if (hasPhoto) View.VISIBLE else View.GONE
            val plain = if (hasPhoto) View.GONE else View.VISIBLE
            b.ivHeroPhoto.visibility = vis
            b.heroScrim.visibility = vis
            b.avatarLeft.visibility = plain
            b.avatarRight.visibility = plain
            b.ivHeroPlay.visibility = plain
            val res = b.root.resources
            if (hasPhoto) {
                b.tvHeroTitle.setTextColor(Color.WHITE)
                b.tvHeroDesc.setTextColor(0xE6FFFFFF.toInt())
            } else {
                b.tvHeroTitle.setTextColor(ResourcesCompat.getColor(res, R.color.app_fg, b.root.context.theme))
                b.tvHeroDesc.setTextColor(ResourcesCompat.getColor(res, R.color.app_text_secondary2, b.root.context.theme))
            }
            if (!hasPhoto) return
            b.ivHeroPhoto.setImageResource(banner.photoRes)
            b.ivHeroPhoto.addOnLayoutChangeListener { v, l, t, r, bt, _, _, _, _ ->
                val d = (v as ImageView).drawable ?: return@addOnLayoutChangeListener
                val vw = (r - l).toFloat(); val vh = (bt - t).toFloat()
                if (vw <= 0f || vh <= 0f || d.intrinsicWidth <= 0) return@addOnLayoutChangeListener
                val scale = maxOf(vw / d.intrinsicWidth, vh / d.intrinsicHeight)
                val dy = (vh / 2 - banner.focusY * d.intrinsicHeight * scale).coerceIn(vh - d.intrinsicHeight * scale, 0f)
                v.imageMatrix = Matrix().apply {
                    postScale(scale, scale); postTranslate((vw - d.intrinsicWidth * scale) / 2, dy)
                }
            }
        }
    }

    private companion object {
        const val LOOP_COUNT = 30_000
    }
}
