package com.ai.kiss.videomz.generator

import com.ads.module.application.AdsMultiDexApplication
import com.ai.kiss.videomz.generator.ads.AdsInit
import com.ai.kiss.videomz.generator.repo.BillingRepo
import com.ai.kiss.videomz.generator.repo.CreditsRepo
import com.ai.kiss.videomz.generator.repo.ThemeRepo
import com.ai.kiss.videomz.generator.utils.NavigationBarHider

/** Applies the saved theme before any screen is created. */
class KissApp : AdsMultiDexApplication() {
    override fun onCreate() {
        super.onCreate()
        mERainAdConfig = AdsInit.buildConfig(this)
        AdsInit.init(this, mERainAdConfig)
        com.ai.kiss.videomz.generator.analytics.Track.init(this)
        com.ai.kiss.videomz.generator.notify.ExitNotification.init(this)
        registerActivityLifecycleCallbacks(NavigationBarHider) // no system navigation bar on any screen
        ThemeRepo.apply(this)
        CreditsRepo.init(this)
        com.ai.kiss.videomz.generator.repo.RewardRepo.init(this)
        // Registers the device on our server (welcome coins) and loads the balance and tool prices
        com.ai.kiss.videomz.generator.repo.ToolCatalog.init(this)
        com.ai.kiss.videomz.generator.repo.ToolCatalog.refreshAsync(this)
        BillingRepo.init(this)
    }
}
