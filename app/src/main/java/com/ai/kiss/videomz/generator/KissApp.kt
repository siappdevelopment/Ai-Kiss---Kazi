package com.ai.kiss.videomz.generator

import android.app.Application
import com.ai.kiss.videomz.generator.repo.ThemeRepo

/** Applies the saved theme before any screen is created. */
class KissApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ThemeRepo.apply(this)
    }
}
