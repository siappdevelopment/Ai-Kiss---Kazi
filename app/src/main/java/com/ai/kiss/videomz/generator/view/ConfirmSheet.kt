package com.ai.kiss.videomz.generator.view

import android.content.Context
import android.graphics.Color
import android.widget.FrameLayout
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.ai.kiss.videomz.generator.databinding.DialogConfirmSheetBinding
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog

/**
 * The design's confirm dialog: a bottom sheet with a handle, an icon + title, a message and a
 * primary and secondary button. Reusable for the other design dialogs (credits, guidelines ...).
 */
object ConfirmSheet {

    fun show(
        context: Context,
        @DrawableRes icon: Int,
        @StringRes title: Int,
        @StringRes message: Int,
        @StringRes primary: Int,
        onPrimary: () -> Unit,
        @StringRes secondary: Int
    ): BottomSheetDialog {
        val dialog = BottomSheetDialog(context)
        val b = DialogConfirmSheetBinding.inflate(android.view.LayoutInflater.from(context))
        b.ivIcon.setImageResource(icon)
        b.tvTitle.setText(title)
        b.tvMessage.setText(message)
        b.btnPrimary.setText(primary)
        b.btnSecondary.setText(secondary)
        b.btnPrimary.setOnClickListener {
            dialog.dismiss()
            onPrimary()
        }
        b.btnSecondary.setOnClickListener { dialog.dismiss() }

        dialog.setContentView(b.root)
        // The layout draws the rounded sheet itself; dim the screen like the design (65% black)
        dialog.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)
            ?.setBackgroundColor(Color.TRANSPARENT)
        dialog.window?.setDimAmount(0.65f)
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true
        dialog.show()
        return dialog
    }
}
