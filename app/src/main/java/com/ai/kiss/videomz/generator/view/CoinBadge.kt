package com.ai.kiss.videomz.generator.view

import android.view.View
import android.widget.TextView
import androidx.lifecycle.Observer
import com.ai.kiss.videomz.generator.repo.CreditsRepo

/** Keeps a TextView showing the live coin balance while it is on screen (also inside RecyclerView rows). */
object CoinBadge {
    fun bind(view: TextView) {
        val observer = Observer<Int> { view.text = it.toString() }
        val attach = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                CreditsRepo.live.observeForever(observer)
                view.text = CreditsRepo.balance.toString()
            }

            override fun onViewDetachedFromWindow(v: View) {
                CreditsRepo.live.removeObserver(observer)
            }
        }
        view.addOnAttachStateChangeListener(attach)
        if (view.isAttachedToWindow) attach.onViewAttachedToWindow(view)
        else view.text = CreditsRepo.balance.toString()
    }
}
