package com.ai.kiss.videomz.generator.view

import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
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
        slot.ivBlur.visibility = if (filled) View.VISIBLE else View.GONE
        if (filled) {
            // the whole photo, centred; a blurred copy of it fills the space left on the sides
            slot.ivPhoto.scaleType = ImageView.ScaleType.FIT_CENTER
            slot.ivPhoto.setImageURI(uri)
            slot.ivBlur.setImageBitmap(blurSource(slot.ivBlur, uri!!))
        } else {
            slot.ivPhoto.setImageDrawable(null)
            slot.ivBlur.setImageDrawable(null)
        }
        val emptyState = if (filled) View.GONE else View.VISIBLE
        slot.ivPlus.visibility = emptyState
        slot.tvLabel.visibility = emptyState
        slot.tvSub.visibility = emptyState
        val buttons = if (filled) View.VISIBLE else View.GONE
        slot.btnReplace.visibility = buttons
        slot.btnRemove.visibility = buttons
    }

    /**
     * A tiny copy of the photo (scaled up by centerCrop it is already soft); Android 12+ also blurs the view.
     * Null when the photo cannot be read: the blurred background is just left empty.
     */
    fun blurSource(view: ImageView, uri: Uri): android.graphics.Bitmap? {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            view.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(30f, 30f, android.graphics.Shader.TileMode.CLAMP))
        }
        return runCatching {
            val source = android.graphics.ImageDecoder.createSource(view.context.contentResolver, uri)
            android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val w = 48
                decoder.setTargetSize(w, maxOf(1, w * info.size.height / maxOf(1, info.size.width)))
            }
        }.getOrNull()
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
