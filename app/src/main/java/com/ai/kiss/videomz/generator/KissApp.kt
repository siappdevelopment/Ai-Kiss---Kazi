package com.ai.kiss.videomz.generator

import android.app.Application
import android.content.pm.ApplicationInfo
import com.ai.kiss.videomz.generator.repo.BillingRepo
import com.ai.kiss.videomz.generator.repo.CreditsRepo
import com.ai.kiss.videomz.generator.repo.ThemeRepo

/** Applies the saved theme before any screen is created. */
class KissApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ThemeRepo.apply(this)
        CreditsRepo.init(this)
        // Demo balance on the first launch of a debug build only, so the generation flow can be tried
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 && CreditsRepo.isFresh()) CreditsRepo.setDemo(200)
        BillingRepo.init(this)
    }
}
