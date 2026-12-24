package com.ai.kiss.videomz.generator.activity

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.ads.AdScreenActivity
import com.ai.kiss.videomz.generator.ads.AdsManager
import com.ai.kiss.videomz.generator.ads.BannerController
import com.ai.kiss.videomz.generator.ads.NativeRefresher
import com.ai.kiss.videomz.generator.fragment.SettingFragment

/** The Settings screen: opened from the bottom bar as its own screen, with the collapsible native ad at the bottom. */
class SettingsActivity : AdScreenActivity() {

    override val interScreen = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_settings)
        val frame = findViewById<android.widget.FrameLayout>(R.id.fr_coll_native)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.settingsHost)) { _, insets ->
            // the ad reaches the screen edge: the navigation bar room goes under it
            frame.updatePadding(bottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom)
            insets
        }
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction().replace(R.id.settingsContainer, SettingFragment()).commit()
        }
        val cfg = bottomConfig("native_settings")
        val refresh = NativeRefresher(this, frame)
        when {
            cfg == null -> frame.visibility = android.view.View.GONE
            cfg.type == "native_coll" -> {
                val load = { AdsManager.loadNativeCollapsible(this, frame, cfg) { frame.visibility = android.view.View.GONE } }
                load()
                refresh.start(cfg) { load() }
            }
            cfg.type.startsWith("native") -> {
                val load = { AdsManager.loadNativeBottom(this, frame, cfg, cfg.type) }
                load()
                refresh.start(cfg) { load() }
            }
            else -> BannerController.attach(this, cfg, R.id.fr_coll_native)
        }
    }

    /**
     * A language change does not recreate this screen (no black flash): the Settings content is simply built again,
     * and it reads the new language. The ad below stays as it is.
     */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        if (isFinishing || isDestroyed) return
        supportFragmentManager.beginTransaction().replace(R.id.settingsContainer, SettingFragment()).commitAllowingStateLoss()
    }
}
