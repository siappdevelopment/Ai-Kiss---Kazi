package com.ai.kiss.videomz.generator.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.ai.kiss.videomz.generator.databinding.ItemReelBinding
import com.ai.kiss.videomz.generator.model.Reel

/** One full-screen page per reel. A tap on a page toggles play / pause. */
class ReelAdapter(
    private val reels: List<Reel>,
    private val onTap: () -> Unit
) : RecyclerView.Adapter<ReelAdapter.Holder>() {

    class Holder(val binding: ItemReelBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemReelBinding.inflate(LayoutInflater.from(parent.context), parent, false))
            .also { holder -> holder.itemView.setOnClickListener { onTap() } }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.binding.ivReel.setImageResource(reels[position].thumbRes)
    }

    override fun getItemCount() = reels.size
}
