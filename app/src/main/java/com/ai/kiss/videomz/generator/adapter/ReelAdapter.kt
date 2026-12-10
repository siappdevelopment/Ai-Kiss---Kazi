package com.ai.kiss.videomz.generator.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.recyclerview.widget.RecyclerView
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.databinding.ItemReelBinding
import com.ai.kiss.videomz.generator.model.Reel

/** One page of the pager: a reel, or a native ad page ([slot] = the n-th ad). */
sealed class ReelPage {
    data class Item(val index: Int) : ReelPage()
    data class Ad(val slot: Int) : ReelPage()

    companion object {
        /** The reels with an ad page after every [every] reels (not after the last one); [every] <= 0 = no ads. */
        fun build(count: Int, every: Int): List<ReelPage> {
            val out = ArrayList<ReelPage>()
            var slot = 0
            for (i in 0 until count) {
                out.add(Item(i))
                if (every > 0 && (i + 1) % every == 0 && i < count - 1) out.add(Ad(slot++))
            }
            return out
        }
    }
}

/** One full-screen page per reel (or ad). A tap on a reel toggles play / pause. */
class ReelAdapter(
    private val reels: List<Reel>,
    private val pages: List<ReelPage>,
    private val onTap: () -> Unit,
    private val bindAd: (FrameLayout, Int) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    class Holder(val binding: ItemReelBinding) : RecyclerView.ViewHolder(binding.root)
    class AdHolder(val frame: FrameLayout, root: android.view.View) : RecyclerView.ViewHolder(root)

    override fun getItemViewType(position: Int) = if (pages[position] is ReelPage.Ad) 1 else 0

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        if (viewType == 1) {
            val v = inflater.inflate(R.layout.item_reel_ad, parent, false)
            return AdHolder(v.findViewById(R.id.adFrame), v)
        }
        return Holder(ItemReelBinding.inflate(inflater, parent, false))
            .also { holder -> holder.itemView.setOnClickListener { onTap() } }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val page = pages[position]) {
            is ReelPage.Item -> (holder as Holder).binding.ivReel.setImageResource(reels[page.index].thumbRes)
            is ReelPage.Ad -> bindAd((holder as AdHolder).frame, page.slot)
        }
    }

    override fun getItemCount() = pages.size
}
