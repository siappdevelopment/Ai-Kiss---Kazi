package com.ai.kiss.videomz.generator.ads

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/** Holds the Application and the visible Activity for the ads code. Set once in App.onCreate. */
@SuppressLint("StaticFieldLeak")
object AdsHost {
    lateinit var app: Application
    var currentActivity: Activity? = null
}

object AdsConstants {
    const val DEFAULT_TIME_SPLASH: Long = 4000
    const val DEFAULT_TIME_OUT_GDPR: Long = 20000
    const val DEFAULT_LIMIT_TIME_SPLASH: Long = 2500
    const val DEFAULT_TIME_DELAY_SHOW_LANGUAGE_DONE_BUTTON = 2000L
    const val DEFAULT_TIME_DELAY_LOAD_INTER_WELCOME = 500L
}

fun Context.isNetworkConnected(): Boolean {
    val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
    return caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
}

/** The small flags the ads flow keeps between runs (first language screen, first onboarding, consent). */
object AdsPrefs {
    private const val FILE = "ads_prefs"
    private fun sp() = AdsHost.app.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    var firstLanguage: Boolean
        get() = sp().getBoolean("first_language", true)
        set(v) = sp().edit().putBoolean("first_language", v).apply()
    var firstOnBoarding: Boolean
        get() = sp().getBoolean("first_onboarding", true)
        set(v) = sp().edit().putBoolean("first_onboarding", v).apply()
    var isConfirmConsent: Boolean
        get() = sp().getBoolean("confirm_consent", false)
        set(v) = sp().edit().putBoolean("confirm_consent", v).apply()
    /** "paid" (install from an ad campaign), "normal" (everyone else) or "" while the install referrer is not read yet. */
    var userType: String
        get() = sp().getString("user_type", "") ?: ""
        set(v) = sp().edit().putString("user_type", v).apply()
    val isPaidUser: Boolean get() = userType == "paid"
    /** The first-open event (normal_user / paid_user) and the first main screen event were sent; after that it is repeat_user. */
    var firstOpenLogged: Boolean
        get() = sp().getBoolean("first_open_logged", false)
        set(v) = sp().edit().putBoolean("first_open_logged", v).apply()
    var firstMainLogged: Boolean
        get() = sp().getBoolean("first_main_logged", false)
        set(v) = sp().edit().putBoolean("first_main_logged", v).apply()
    /** The step the splash reached in the last run; "" once it went on to the next screen. A value left over on the next start = that run never got past the splash. */
    var splashStage: String
        get() = sp().getString("splash_stage", "") ?: ""
        set(v) = sp().edit().putString("splash_stage", v).commit().let { }
    /** How many times the app was opened (cold starts). */
    var launches: Int
        get() = sp().getInt("launches", 0)
        set(v) = sp().edit().putInt("launches", v).apply()
    /** How many different days the app was opened on (day_N event), and the last such day as yyyyMMdd. */
    var openDays: Int
        get() = sp().getInt("open_days", 0)
        set(v) = sp().edit().putInt("open_days", v).apply()
    var lastOpenDay: String
        get() = sp().getString("last_open_day", "") ?: ""
        set(v) = sp().edit().putString("last_open_day", v).apply()
    var isUserGlobal: Boolean
        get() = sp().getBoolean("user_global", false)
        set(v) = sp().edit().putBoolean("user_global", v).apply()
}
