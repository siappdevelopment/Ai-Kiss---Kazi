package com.ai.kiss.videomz.generator.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel

/** State of the single-photo / try-on tool screen; it survives rotation. */
class ToolViewModel : ViewModel() {
    var person: Uri? = null
    var top: Uri? = null
    var bottom: Uri? = null
    var cameraUri: Uri? = null

    /** Try-on options: output resolution (-1 = auto) and face restoration. Defaults favour quality. */
    var resIndex = 2
    var restoreFace = true

    /** Which slot the picker / camera is filling. */
    var target = Slot.PERSON

    enum class Slot { PERSON, TOP, BOTTOM }

    companion object {
        val RES_LABELS = listOf("Auto", "1024", "1280")
        val RES_VALUES = listOf("-1", "1024", "1280")
    }

    fun get(slot: Slot) = when (slot) {
        Slot.PERSON -> person
        Slot.TOP -> top
        Slot.BOTTOM -> bottom
    }

    fun set(slot: Slot, uri: Uri?) = when (slot) {
        Slot.PERSON -> person = uri
        Slot.TOP -> top = uri
        Slot.BOTTOM -> bottom = uri
    }
}
