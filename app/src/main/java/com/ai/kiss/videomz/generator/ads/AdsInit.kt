package com.ai.kiss.videomz.generator.ads

import android.app.Application
import com.ads.module.admob.Admob
import com.ads.module.admob.AppOpenManager
import com.ads.module.ads.ERainAd
import com.ads.module.config.AdjustConfig
import com.ads.module.config.ERainAdConfig
import com.ai.kiss.videomz.generator.BuildConfig
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.activity.IntroOneActivity
import com.ai.kiss.videomz.generator.activity.IntroThreeActivity
import com.ai.kiss.videomz.generator.activity.IntroTwoActivity
import com.ai.kiss.videomz.generator.activity.LanguageActivity
import com.ai.kiss.videomz.generator.activity.PurchaseActivity
import com.ai.kiss.videomz.generator.activity.SplashActivity
import com.google.android.gms.ads.MobileAds
import com.itg.devconfig.DevConfig

/**
 * The one place that starts the ads. App extends AdsMultiDexApplication and calls in onCreate:
 *
 *     mERainAdConfig = AdsInit.buildConfig(this)
 *     AdsInit.init(this, mERainAdConfig)
 */
object AdsInit {

    fun buildConfig(app: Application): ERainAdConfig {
        val environment =
            if (BuildConfig.DEBUG) ERainAdConfig.ENVIRONMENT_DEVELOP else ERainAdConfig.ENVIRONMENT_PRODUCTION
        return ERainAdConfig(app, environment).apply {
            adjustConfig = AdjustConfig(true, app.resources.getString(R.string.adjust_token))
            facebookClientToken = app.resources.getString(R.string.facebook_client_token)
            adjustTokenTiktok = app.resources.getString(R.string.event_token)
            // minimum seconds between two interstitials: 0 so the "every 5th tap / screen" interstitial is never skipped by the library
            intervalInterstitialAd = 0
            idAdResume = ""
        }
    }

    fun init(app: Application, config: ERainAdConfig) {
        AdsHost.app = app
        MobileAds.initialize(app) {}
        DevConfig.init(
            context = app,
            nkhStudioVersion = BuildConfig.ERAIN_STUDIO_VERSION,
            playServicesAdsVersion = BuildConfig.PLAY_SERVICES_ADS_VERSION,
            gdprModuleVersion = BuildConfig.GDPR_MODULE_VERSION
        )
        AdRemoteConfig.initializeFromAssets(app)

        ERainAd.getInstance().init(app, config)
        Admob.getInstance().setDisableAdResumeWhenClickAds(true)
        Admob.getInstance().setOpenActivityAfterShowInterAds(false)
        AppOpenManager.getInstance().disableAppResumeWithActivity(SplashActivity::class.java)
        AppOpenManager.getInstance().disableAppResumeWithActivity(LanguageActivity::class.java)
        AppOpenManager.getInstance().disableAppResumeWithActivity(IntroOneActivity::class.java)
        AppOpenManager.getInstance().disableAppResumeWithActivity(IntroTwoActivity::class.java)
        AppOpenManager.getInstance().disableAppResumeWithActivity(IntroThreeActivity::class.java)
        AppOpenManager.getInstance().disableAppResumeWithActivity(PurchaseActivity::class.java)

        AppOpenLimiter.start(app)
        app.registerActivityLifecycleCallbacks(AdsActivityCallbacks())
    }
}
