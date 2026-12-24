package com.ai.kiss.videomz.generator.view

import android.content.Context
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.ai.kiss.videomz.generator.analytics.Track
import com.ai.kiss.videomz.generator.databinding.DialogConfirmSheetBinding
import com.ai.kiss.videomz.generator.databinding.ItemSheetOptionBinding
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog

/** One tappable row of a sheet (icon + label). */
data class SheetOption(
    @DrawableRes val icon: Int,
    @StringRes val label: Int,
    val onClick: () -> Unit
)

/**
 * The design's bottom sheet: handle, icon + title, message, optional option rows, an optional
 * primary button and a secondary (cancel) button. Used for the consent and photo-source dialogs.
 */
object ConfirmSheet {

    /** The design's "Generate this creation?" sheet; [onConfirm] runs only on the primary button. */
    fun confirmGenerate(
        context: Context, cost: Int, balance: Int, onDismiss: (() -> Unit)? = null,
        /** true = the server does not charge this job (mytrend), the coins are taken in the app only. */
        localOnly: Boolean = false, onConfirm: () -> Unit
    ) {
        show(
            context = context,
            icon = com.ai.kiss.videomz.generator.R.drawable.ic_d_sparkles,
            title = com.ai.kiss.videomz.generator.R.string.generate_confirm_title,
            messageText = context.getString(
                com.ai.kiss.videomz.generator.R.string.generate_confirm_body, cost, balance - cost
            ),
            primaryText = context.getString(com.ai.kiss.videomz.generator.R.string.generate_confirm_button, cost),
            // The credits are taken when the user confirms; generation starts only if they were paid
            onPrimary = {
                val paid = if (localOnly) com.ai.kiss.videomz.generator.repo.CreditsRepo.spendLocal(cost) else com.ai.kiss.videomz.generator.repo.CreditsRepo.spend(cost)
                if (paid) onConfirm()
            },
            secondary = com.ai.kiss.videomz.generator.R.string.setting_cancel,
            onDismiss = onDismiss
        )
    }

    fun show(
        context: Context,
        @DrawableRes icon: Int,
        @StringRes title: Int,
        @StringRes message: Int = 0,
        /** Ready-made message text (with formatted values); used instead of [message] when given. */
        messageText: CharSequence? = null,
        @StringRes primary: Int? = null,
        /** Ready-made primary button text (with formatted values); used instead of [primary]. */
        primaryText: CharSequence? = null,
        onPrimary: () -> Unit = {},
        @StringRes secondary: Int,
        /** Extra action of the secondary button (it always closes the sheet first). */
        onSecondary: (() -> Unit)? = null,
        options: List<SheetOption> = emptyList(),
        onDismiss: (() -> Unit)? = null,
        /** Optional color for the icon (and its soft round background), e.g. green for a success. */
        @androidx.annotation.ColorInt iconColor: Int? = null
    ): BottomSheetDialog {
        val dialog = BottomSheetDialog(context)
        val inflater = LayoutInflater.from(context)
        val b = DialogConfirmSheetBinding.inflate(inflater)
        b.ivIcon.setImageResource(icon)
        if (iconColor != null) {
            b.ivIcon.imageTintList = android.content.res.ColorStateList.valueOf(iconColor)
            b.ivIcon.backgroundTintList = android.content.res.ColorStateList.valueOf(
                androidx.core.graphics.ColorUtils.setAlphaComponent(iconColor, 40)
            )
        }
        b.tvTitle.setText(title)
        if (messageText != null) b.tvMessage.text = messageText else b.tvMessage.setText(message)
        b.btnSecondary.setText(secondary)
        b.btnSecondary.setOnClickListener {
            Track.dialogButton(Track.currentScreen, "negative")
            dialog.dismiss()
            onSecondary?.invoke()
        }

        // Primary button is optional (the photo-source sheet only has options + cancel)
        if (primary == null && primaryText == null) {
            b.btnPrimary.visibility = View.GONE
        } else {
            if (primaryText != null) b.btnPrimary.text = primaryText else b.btnPrimary.setText(primary!!)
            b.btnPrimary.setOnClickListener {
                Track.dialogButton(Track.currentScreen, "positive")
                dialog.dismiss()
                onPrimary()
            }
        }

        // Option rows: 6dp apart
        if (options.isNotEmpty()) {
            b.optionsContainer.visibility = View.VISIBLE
            val gap = (6 * context.resources.displayMetrics.density).toInt()
            options.forEachIndexed { index, option ->
                val row = ItemSheetOptionBinding.inflate(inflater, b.optionsContainer, false)
                row.ivIcon.setImageResource(option.icon)
                row.tvLabel.setText(option.label)
                row.root.setOnClickListener {
                    dialog.dismiss()
                    option.onClick()
                }
                (row.root.layoutParams as android.widget.LinearLayout.LayoutParams).topMargin =
                    if (index == 0) 0 else gap
                b.optionsContainer.addView(row.root)
            }
        }

        dialog.setContentView(b.root)
        // The layout draws the rounded sheet itself; dim the screen like the design (65% black)
        dialog.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)
            ?.setBackgroundColor(Color.TRANSPARENT)
        dialog.window?.setDimAmount(0.65f)
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true
        onDismiss?.let { callback -> dialog.setOnDismissListener { callback() } }
        dialog.show()
        // a dialog brings the navigation bar back, which pushes the screen behind it (its Generate button) up
        dialog.window?.let { com.ai.kiss.videomz.generator.utils.NavigationBarHider.hide(it) }
        return dialog
    }
}
