package com.ai.kiss.videomz.generator.view

import android.app.Dialog

/** Keeps the coin dialogs from stacking: showing one closes the one that is still open. */
object DialogGate {
    private var current: Dialog? = null

    fun show(dialog: Dialog) {
        current?.takeIf { it !== dialog && it.isShowing }?.dismiss()
        current = dialog
        dialog.show()
    }
}
