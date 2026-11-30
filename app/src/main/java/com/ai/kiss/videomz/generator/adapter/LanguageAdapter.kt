package com.ai.kiss.videomz.generator.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.ai.kiss.videomz.generator.databinding.ItemLanguageBinding
import com.ai.kiss.videomz.generator.model.AppLanguage

class LanguageAdapter(
    private var selectedCode: String,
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
            b.tvFlag.text = language.flag
            b.tvNativeName.text = language.nativeName
            b.tvEnglishName.text = language.englishName
            val selected = language.code == selectedCode
            if (animate && selected && !b.root.isSelected) {
                b.root.animate().scaleX(1.02f).scaleY(1.02f).setDuration(120).withEndAction {
                    b.root.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                }.start()
            }
            b.root.isSelected = selected
            b.ivCheck.isSelected = selected
            b.root.setOnClickListener { onSelected(language) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<AppLanguage>() {
        override fun areItemsTheSame(a: AppLanguage, b: AppLanguage) = a.code == b.code
        override fun areContentsTheSame(a: AppLanguage, b: AppLanguage) = a == b
    }

    private companion object {
        const val PAYLOAD_SELECTION = "selection"
    }
}
