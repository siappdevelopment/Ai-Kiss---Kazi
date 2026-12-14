package com.ai.kiss.videomz.generator.adapter

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.ai.kiss.videomz.generator.databinding.ItemAiToolCardBinding

/** One AI tool card. [full] cards span the whole row (shorter), the others take half. */
data class AiTool(
    val titleRes: Int,
    val subRes: Int,
    val iconRes: Int,
    val colorTop: Int,
    val colorBottom: Int,
    val full: Boolean,
    /** Photo behind the card (0 = gradient only) and the height point of it (0..1) kept in view when it is cropped. */
    val photoRes: Int = 0,
    val focusY: Float = 0.35f
)

class AiToolAdapter(
    private val tools: List<AiTool>,
    private val onClick: (AiTool) -> Unit
) : RecyclerView.Adapter<AiToolAdapter.Holder>() {

    class Holder(val b: ItemAiToolCardBinding) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemAiToolCardBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun getItemCount() = tools.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val tool = tools[position]
        val b = holder.b
        val density = b.root.resources.displayMetrics.density
        b.tvTitle.setText(tool.titleRes)
        b.tvSub.visibility = android.view.View.GONE
        b.cardRoot.layoutParams = b.cardRoot.layoutParams.apply {
            height = (200 * density).toInt()
        }
        b.cardRoot.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR, intArrayOf(tool.colorTop, tool.colorBottom)
        ).apply { cornerRadius = 24 * density }
        b.ivPhoto.setImageResource(tool.photoRes)
        b.ivPhoto.visibility = if (tool.photoRes == 0) android.view.View.GONE else android.view.View.VISIBLE
        b.ivPhoto.addOnLayoutChangeListener { v, l, t, r, bt, _, _, _, _ ->
            val d = (v as android.widget.ImageView).drawable ?: return@addOnLayoutChangeListener
            val vw = (r - l).toFloat(); val vh = (bt - t).toFloat()
            if (vw <= 0f || vh <= 0f || d.intrinsicWidth <= 0) return@addOnLayoutChangeListener
            // fill the card, keep the face area (focusY) in view
            val scale = maxOf(vw / d.intrinsicWidth, vh / d.intrinsicHeight)
            val dy = (vh / 2 - tool.focusY * d.intrinsicHeight * scale).coerceIn(vh - d.intrinsicHeight * scale, 0f)
            v.imageMatrix = android.graphics.Matrix().apply {
                postScale(scale, scale); postTranslate((vw - d.intrinsicWidth * scale) / 2, dy)
            }
        }
        b.cardRoot.setOnClickListener { onClick(tool) }
    }
}
