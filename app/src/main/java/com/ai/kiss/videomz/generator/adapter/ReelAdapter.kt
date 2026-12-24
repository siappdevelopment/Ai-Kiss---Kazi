package com.ai.kiss.videomz.generator.adapter

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.recyclerview.widget.RecyclerView
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.databinding.ItemReelBinding
import com.ai.kiss.videomz.generator.model.Reel
import com.ai.kiss.videomz.generator.view.PreviewCache
import com.ai.kiss.videomz.generator.view.ReelPlayerView
import com.ai.kiss.videomz.generator.view.RemoteImage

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

/**
 * One full-screen page per reel (or ad). A tap on a reel toggles play / pause. Only the page that is [activate]d plays its real preview
 * video (from the cache, downloaded first when needed); the picture stays on top until the first frame is there.
 */
class ReelAdapter(
    private val reels: List<Reel>,
    private val pages: List<ReelPage>,
    private val onTap: () -> Unit,
    private val onCompleted: () -> Unit,
    private val bindAd: (FrameLayout, Int) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    inner class Holder(val binding: ItemReelBinding) : RecyclerView.ViewHolder(binding.root) {
        var player: ReelPlayerView? = null
        var url: String? = null

        fun showPicture() {
            binding.ivReel.visibility = View.VISIBLE
        }

        /** Plays this reel's video (cached file first; it is downloaded when it is not on the phone yet). */
        fun start() {
            val u = url ?: return
            val ctx = binding.root.context
            fun play(path: String) {
                if (bindingAdapterPosition != activePos) return
                val p = player ?: ReelPlayerView(ctx).also {
                    player = it
                    binding.playerHost.addView(it, FrameLayout.LayoutParams(-1, -1))
                }
                p.muted = muted
                p.wantPlay = playing
                p.onFirstFrame = { binding.ivReel.visibility = View.GONE }
                p.onCompleted = onCompleted
                p.load(path)
            }
            PreviewCache.cached(ctx, u)?.let { play(it.path); return }
            PreviewCache.fetch(ctx, u) { f -> if (f != null && url == u) play(f.path) }
        }

        fun stop() {
            player?.let { binding.playerHost.removeView(it); it.release() }
            player = null
            showPicture()
        }
    }

    class AdHolder(val frame: FrameLayout, root: View) : RecyclerView.ViewHolder(root)

    private val holders = HashSet<Holder>()
    private var activePos = -1
    private var playing = true
    private var muted = true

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
            is ReelPage.Item -> {
                val h = holder as Holder
                holders.add(h)
                val t = reels[page.index].template
                h.stop()
                h.url = t.videoUrl
                if (t.thumbRes != 0) h.binding.ivReel.setImageResource(t.thumbRes)
                else RemoteImage.load(h.binding.ivReel, t.thumbnailUrl, t.videoUrl, android.R.color.black, dark = true)
                if (position == activePos) h.start()
            }
            is ReelPage.Ad -> bindAd((holder as AdHolder).frame, page.slot)
        }
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        (holder as? Holder)?.let { it.stop(); it.url = null; holders.remove(it) }
        super.onViewRecycled(holder)
    }

    /** [position] is the page on screen: its video plays, the others stop. Also fetches the next reels' videos in the background. */
    fun activate(context: Context, position: Int) {
        activePos = position
        holders.forEach { if (it.bindingAdapterPosition == position) it.start() else it.stop() }
        for (i in position + 1..position + 2) (pages.getOrNull(i) as? ReelPage.Item)?.let {
            PreviewCache.prefetch(context, reels[it.index].videoUrl)
        }
    }

    fun setPlaying(on: Boolean) {
        playing = on
        holders.forEach { it.player?.wantPlay = on }
    }

    fun setMuted(on: Boolean) {
        muted = on
        holders.forEach { it.player?.muted = on }
    }

    /** Playback of the page on screen, 0..100; null while the video is not playing yet. */
    fun progress(): Float? = holders.firstOrNull { it.bindingAdapterPosition == activePos }?.player?.progress()

    fun restartActive() {
        holders.firstOrNull { it.bindingAdapterPosition == activePos }?.player?.restart()
    }

    override fun getItemCount() = pages.size
}
