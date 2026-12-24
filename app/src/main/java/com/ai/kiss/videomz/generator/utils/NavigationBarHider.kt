package com.ai.kiss.videomz.generator.utils

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.view.ViewTreeObserver
import android.view.Window
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Hides the system navigation bar (the 3 buttons or the gesture line) on every screen of the app.
 * A swipe from the bottom edge shows it for a moment and it hides again by itself.
 * Registered once in [com.ai.kiss.videomz.generator.KissApp], so no screen has to remember to do it.
 */
object NavigationBarHider : Application.ActivityLifecycleCallbacks {

    /** Hides the navigation bar of one window. Also used for dialog windows, which bring the bar back when they open. */
    fun hide(window: Window) {
        try {
            WindowInsetsControllerCompat(window, window.decorView).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.navigationBars())
            }
        } catch (_: Exception) {
            // the window is not ready yet; it is tried again when the screen comes to the front
        }
    }

    /**
     * A popup menu takes the window focus, and the system then brings the navigation bar back, so the screen behind
     * it changes height (a bottom button jumps up and down). Keep the bar hidden for the popup as well.
     */
    fun hide(popup: android.widget.PopupWindow) {
        val v = popup.contentView ?: return
        v.post {
            try {
                androidx.core.view.ViewCompat.getWindowInsetsController(v)?.apply {
                    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    hide(WindowInsetsCompat.Type.navigationBars())
                }
            } catch (_: Exception) {}
        }
    }

    /**
     * Full-screen ads (rewarded, interstitial, app open) run in the ad SDK's own translucent activity. By default such a window
     * stops below the status bar / camera cutout, and the screen behind it shows through there as a bright strip.
     * Letting every window that is not ours reach into the cutout makes the ad cover the whole screen.
     */
    private fun fillCutout(a: Activity) {
        if (a.javaClass.name.startsWith("com.ai.kiss.videomz.generator")) return
        try {
            val lp = a.window.attributes
            if (lp.layoutInDisplayCutoutMode != android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS) {
                lp.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                a.window.attributes = lp
            }
        } catch (_: Exception) {}
    }

    override fun onActivityPreCreated(a: Activity, savedInstanceState: Bundle?) = fillCutout(a)

    override fun onActivityCreated(a: Activity, savedInstanceState: Bundle?) {
        fillCutout(a)
        // the bar comes back after the keyboard, a dialog or the share sheet: hide it again whenever the screen gets focus
        a.window.decorView.viewTreeObserver.addOnWindowFocusChangeListener(object : ViewTreeObserver.OnWindowFocusChangeListener {
            override fun onWindowFocusChanged(hasFocus: Boolean) {
                if (hasFocus) hide(a.window)
            }
        })
    }

    override fun onActivityResumed(a: Activity) {
        fillCutout(a)
        hide(a.window)
    }

    override fun onActivityStarted(a: Activity) {}
    override fun onActivityPaused(a: Activity) {}
    override fun onActivityStopped(a: Activity) {}
    override fun onActivitySaveInstanceState(a: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(a: Activity) {}
}
