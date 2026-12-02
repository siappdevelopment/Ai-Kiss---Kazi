package com.ai.kiss.videomz.generator.view

import android.graphics.Matrix
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.databinding.ItemT2vOptionBinding
import com.ai.kiss.videomz.generator.databinding.ViewPhotoSlotBinding

/** Pieces shared by the "create" forms (Text to Video, Image to Video) so they are not copied. */
object CreateForm {

    /** Equal-width chips in one row (gap 8); exactly one is selected. */
    fun buildOptions(row: LinearLayout, labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
        val inflater = LayoutInflater.from(row.context)
        val gap = (8 * row.resources.displayMetrics.density).toInt()
        val chips = ArrayList<TextView>()
        labels.forEachIndexed { index, label ->
            val chip = ItemT2vOptionBinding.inflate(inflater, row, false).root
            chip.text = label
            chip.isSelected = index == selected
            if (index < labels.size - 1) {
                (chip.layoutParams as LinearLayout.LayoutParams).marginEnd = gap
            }
            chip.setOnClickListener {
                onSelect(index)
                chips.forEachIndexed { i, c -> c.isSelected = i == index }
            }
            row.addView(chip)
            chips.add(chip)
        }
    }

    /** Shows the photo (or the empty "plus" state) in a photo slot, with Replace / Remove when filled. */
    fun renderSlot(slot: ViewPhotoSlotBinding, uri: Uri?) {
        val filled = uri != null
        slot.root.isSelected = filled
        slot.ivPhoto.visibility = if (filled) View.VISIBLE else View.GONE
        if (filled) {
            slot.ivPhoto.setImageURI(uri)
            applyTopCrop(slot.ivPhoto)
        } else {
            slot.ivPhoto.setImageDrawable(null)
        }
        val emptyState = if (filled) View.GONE else View.VISIBLE
        slot.ivPlus.visibility = emptyState
        slot.tvLabel.visibility = emptyState
        slot.tvSub.visibility = emptyState
        val buttons = if (filled) View.VISIBLE else View.GONE
        slot.btnReplace.visibility = buttons
        slot.btnRemove.visibility = buttons
    }

    /** centerCrop that keeps the TOP of the photo (same behaviour as the template detail slots). */
    private fun applyTopCrop(view: ImageView) {
        view.scaleType = ImageView.ScaleType.MATRIX
        val update = {
            val drawable = view.drawable
            val vw = view.width - view.paddingLeft - view.paddingRight
            val vh = view.height - view.paddingTop - view.paddingBottom
            if (drawable != null && vw > 0 && vh > 0 &&
                drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0
            ) {
                val scale = maxOf(vw / drawable.intrinsicWidth.toFloat(), vh / drawable.intrinsicHeight.toFloat())
                view.imageMatrix = Matrix().apply {
                    setScale(scale, scale)
                    postTranslate((vw - drawable.intrinsicWidth * scale) / 2f, 0f)
                }
            }
        }
        update()
        if (view.getTag(R.id.ivPhoto) == null) {
            view.setTag(R.id.ivPhoto, true)
            view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> update() }
        }
    }

    /** Sound switch: the knob travels 20dp (3dp -> 23dp inside the 48dp track). */
    fun renderSwitch(track: View, knob: View, on: Boolean, animate: Boolean) {
        track.isSelected = on
        knob.isSelected = on
        val target = if (on) 20 * knob.resources.displayMetrics.density else 0f
        if (animate) knob.animate().translationX(target).setDuration(200).start()
        else knob.translationX = target
    }
}
