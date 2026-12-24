package com.ai.kiss.videomz.generator.adapter

import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.databinding.ItemLanguageBinding
import com.ai.kiss.videomz.generator.model.AppLanguage

class LanguageAdapter(
    private var selectedCode: String,
    private val suggestedCode: String?,
    private val onSelected: (AppLanguage) -> Unit
) : ListAdapter<AppLanguage, LanguageAdapter.Holder>(Diff) {

    fun setSelected(code: String) {
        if (code == selectedCode) return
        selectedCode = code
        notifyItemRangeChanged(0, itemCount, PAYLOAD_SELECTION)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemLanguageBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(getItem(position), animate = false)
    }

    override fun onBindViewHolder(holder: Holder, position: Int, payloads: MutableList<Any>) {
        if (payloads.contains(PAYLOAD_SELECTION)) holder.bind(getItem(position), animate = true)
        else super.onBindViewHolder(holder, position, payloads)
    }

    inner class Holder(private val b: ItemLanguageBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(language: AppLanguage, animate: Boolean) {
            b.ivFlag.setImageResource(language.flagRes)
            b.tvNativeName.text = language.nativeName
            b.tvEnglishName.text = secondaryText(language)
            val selected = language.code == selectedCode
            if (animate && selected && !b.root.isSelected) {
                b.root.animate().scaleX(1.02f).scaleY(1.02f).setDuration(120).withEndAction {
                    b.root.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                }.start()
            }
            b.root.isSelected = selected
            b.ivCheck.isSelected = selected
            showHand(selectedCode.isBlank() && bindingAdapterPosition == 0)
            b.root.setOnClickListener { onSelected(language) }
        }

        private var bob: android.animation.ObjectAnimator? = null

        /** The tap-hand under the radio of the first row bobs up and down while nothing is selected. */
        fun showHand(show: Boolean) {
            if (show) {
                b.tvHand.visibility = android.view.View.VISIBLE
                if (bob?.isRunning != true) {
                    val d = b.root.resources.displayMetrics.density
                    bob = android.animation.ObjectAnimator.ofFloat(b.tvHand, android.view.View.TRANSLATION_Y, 24 * d, 16 * d).apply {
                        duration = 500
                        repeatCount = android.animation.ValueAnimator.INFINITE
                        repeatMode = android.animation.ValueAnimator.REVERSE
                        start()
                    }
                }
            } else {
                bob?.cancel(); bob = null
                b.tvHand.translationY = 24 * b.root.resources.displayMetrics.density
                b.tvHand.visibility = android.view.View.GONE
            }
        }

        /** "English" or, for the device-matching language, "English · Suggested" (tag emphasised). */
        private fun secondaryText(language: AppLanguage): CharSequence {
            if (language.code != suggestedCode) return language.englishName
            val context = b.root.context
            val tag = context.getString(R.string.language_suggested)
            return SpannableStringBuilder(language.englishName).append(" · ").apply {
                val start = length
                append(tag)
                setSpan(StyleSpan(Typeface.BOLD), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(
                    ForegroundColorSpan(ContextCompat.getColor(context, R.color.app_text_secondary2)),
                    start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }
    }

    override fun onViewDetachedFromWindow(holder: Holder) {
        holder.showHand(false)
        super.onViewDetachedFromWindow(holder)
    }

    override fun onViewAttachedToWindow(holder: Holder) {
        super.onViewAttachedToWindow(holder)
        holder.showHand(selectedCode.isBlank() && holder.bindingAdapterPosition == 0)
    }

    private object Diff : DiffUtil.ItemCallback<AppLanguage>() {
        override fun areItemsTheSame(a: AppLanguage, b: AppLanguage) = a.code == b.code
        override fun areContentsTheSame(a: AppLanguage, b: AppLanguage) = a == b
    }

    private companion object {
        const val PAYLOAD_SELECTION = "selection"
    }
}
