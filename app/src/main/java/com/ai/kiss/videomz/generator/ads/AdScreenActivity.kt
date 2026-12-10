package com.ai.kiss.videomz.generator.ads

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.ai.kiss.videomz.generator.R

/**
 * Base of every screen that has a bottom ad and / or counts for the app-wide interstitial.
 *
 *  - [adKey]: the screen's object in assets/ad_config.json ("<Screen_Name>_Screen"). Its "type" is a banner
 *    ("banner", "banner_100", "banner_250", "banner_adp", "banner_coll") or a native ("native_50" .. "native_300");
 *    "isEnable" switches it, so both can change from Remote Config without an app update. null = no bottom ad.
 *  - [interScreen]: opening this screen is +1 on the interstitial count ("interads": "open"), leaving it is +1 for "back".
 *
 * The bottom ad frame is added around the screen's root in [setContentView]; it stays GONE until an ad is ready.
 */
abstract class AdScreenActivity : AppCompatActivity() {

    protected open val adKey: String? = null
    protected open val interScreen: Boolean = false

    private var adFrame: FrameLayout? = null
    private var contentRoot: View? = null
    private var barsBottom = 0
    private var leaveCounted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && interScreen) {
            window.decorView.post { AdsManager.onScreenOpened(this) }
        }
    }

    /** Home button / recents: the user leaves the app, so the "come back" notification goes out at once. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        com.ai.kiss.videomz.generator.notify.ExitNotification.show(this)
    }

    override fun onResume() {
        super.onResume()
        com.ai.kiss.videomz.generator.notify.ExitNotification.clear(this)
    }

    override fun setContentView(view: View?) {
        super.setContentView(view)
        if (view != null) installBottomAd(view)
    }

    override fun setContentView(layoutResID: Int) {
        super.setContentView(layoutResID)
        findViewById<ViewGroup>(android.R.id.content)?.getChildAt(0)?.let { installBottomAd(it) }
    }

    /** Leaving a counted screen: with "interads" = "back" the interstitial shows first and the screen closes after it. */
    override fun finish() {
        if (interScreen && !leaveCounted && !isFinishing) {
            leaveCounted = true
            if (AdsManager.onScreenBack(this) { super.finish() }) return
        }
        super.finish()
    }

    private fun installBottomAd(root: View) {
        val key = adKey ?: return
        if (adFrame != null) return
        val config = bottomConfig(key) ?: return
        val parent = root.parent as? ViewGroup ?: return
        val index = parent.indexOfChild(root)
        val lp = root.layoutParams
        parent.removeViewAt(index)
        val wrapper = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        wrapper.addView(root, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val frame = FrameLayout(this).apply {
            id = R.id.fr_banner
            visibility = View.GONE
            background = root.background?.constantState?.newDrawable()?.mutate()
        }
        wrapper.addView(frame, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        parent.addView(wrapper, index, lp)
        adFrame = frame
        contentRoot = root

        // the navigation bar room goes under the ad while it shows, so the ad reaches the screen edge
        ViewCompat.setOnApplyWindowInsetsListener(frame) { _, insets ->
            barsBottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
            syncBottomPadding()
            insets
        }
        frame.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> syncBottomPadding() }
        root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> syncBottomPadding() }

        if (config.type.startsWith("native")) AdsManager.loadNativeBottom(this, frame, config, config.type)
        else BannerController.attach(this, config, R.id.fr_banner)
    }

    private fun syncBottomPadding() {
        val root = contentRoot ?: return
        val frame = adFrame ?: return
        val shown = frame.visibility == View.VISIBLE
        val rootBottom = if (shown) 0 else barsBottom
        if (root.paddingBottom != rootBottom) root.setPadding(root.paddingLeft, root.paddingTop, root.paddingRight, rootBottom)
        val frameBottom = if (shown) barsBottom else 0
        if (frame.paddingBottom != frameBottom) frame.setPadding(0, 0, 0, frameBottom)
    }

    companion object {
        /** The bottom ad of the screen [key] (banner or native), ids and reload time filled from the common ones; null when it is off. */
        fun bottomConfig(key: String): AdUnitConfig? {
            val cfg = runCatching { AdRemoteConfig.getInstance() }.getOrNull() ?: return null
            val unit = cfg.unit(key)
            val base = cfg.unit("bottom_default")
            val type = unit.type.ifEmpty { "banner" }
            if (!unit.isEnable || type !in AdsManager.BANNER_TYPES + setOf("native", "native_50", "native_100", "native_200", "native_300")) return null
            val isNative = type.startsWith("native")
            val id = if (isNative) unit.nativeId.ifEmpty { base.nativeId } else unit.bannerId.ifEmpty { base.bannerId }
            if (id.isBlank()) return null
            return unit.copy(type = type, id = id, reloadIntervalSeconds = 0) // only the main (Home) screen banner refreshes
        }
    }
}
