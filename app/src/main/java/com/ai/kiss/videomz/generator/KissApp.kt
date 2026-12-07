package com.ai.kiss.videomz.generator

import android.app.Application
import android.content.pm.ApplicationInfo
import com.ai.kiss.videomz.generator.repo.CreditsRepo
import com.ai.kiss.videomz.generator.repo.ThemeRepo

/** Applies the saved theme before any screen is created. */
class KissApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ThemeRepo.apply(this)
        // Demo balance in debug builds only, so the generation flow can be tried (no billing yet)
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) CreditsRepo.balance = 200
    }
}
