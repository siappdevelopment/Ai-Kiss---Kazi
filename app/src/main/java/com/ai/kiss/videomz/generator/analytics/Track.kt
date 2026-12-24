package com.ai.kiss.videomz.generator.analytics

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.util.Log
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import com.ai.kiss.videomz.generator.BuildConfig
import com.ai.kiss.videomz.generator.ads.AdRemoteConfig
import com.ai.kiss.videomz.generator.ads.AdsPrefs
import com.google.android.gms.ads.AdValue
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics

/**
 * One place for Firebase Analytics events (the list is in analytics_events.xlsx, adapted to this app).
 *
 * Debug builds also print every event to Logcat: filter by tag "KissTrack" (e.g. `adb logcat -s KissTrack`).
 * Privacy: events carry only counts, names of screens / switches / templates and results. Never a photo,
 * file name, prompt text or anything else the user typed or picked.
 */
object Track : Application.ActivityLifecycleCallbacks {
    const val TAG = "KissTrack"
    private var analytics: FirebaseAnalytics? = null

    fun init(app: Application) {
        analytics = FirebaseAnalytics.getInstance(app)
        app.registerActivityLifecycleCallbacks(this)
        runCatching {
            val info = app.packageManager.getPackageInfo(app.packageName, 0)
            FirebaseCrashlytics.getInstance().setCustomKey("version", info.versionName ?: "")
        }
        // Firebase Messaging: channel for console messages + topic "all_users"
        com.ai.kiss.videomz.generator.services.PushService.ensureChannel(app)
        com.ai.kiss.videomz.generator.services.PushService.subscribe()
        if (BuildConfig.DEBUG) Log.i(TAG, "analytics ready (debug: every event is printed here)")
    }

    fun event(name: String, vararg params: Pair<String, Any>) {
        val clean = name.take(40)
        val b = Bundle()
        params.forEach { (k, v) ->
            when (v) {
                is Int -> b.putLong(k, v.toLong())
                is Long -> b.putLong(k, v)
                is Double -> b.putDouble(k, v)
                is Boolean -> b.putString(k, v.toString())
                else -> b.putString(k, v.toString().take(40))
            }
        }
        if (BuildConfig.DEBUG) Log.d(TAG, "$clean ${params.joinToString(", ", "{", "}") { "${it.first}=${it.second}" }}")
        analytics?.logEvent(clean, b)
    }

    // ---- user events (see UserEvents) ----

    fun userEvent(name: String, paid: Boolean, launches: Int) = event(name, "user_type" to userType(paid), "launches" to launches)
    fun dayEvent(n: Int, paid: Boolean) = event("day_$n", "user_type" to userType(paid))
    fun sessionEvent(n: Int, paid: Boolean, day: Int) = event("session_$n", "user_type" to userType(paid), "day" to day)
    private fun userType(paid: Boolean) = if (paid) "paid" else "normal"

    // ---- splash / Remote Config ----

    fun splashDone(ms: Long, ad: String) = event("splash_done", "ms" to ms, "ad" to ad)
    fun splashExit(reason: String, stage: String, ms: Long, online: Boolean) =
        event("splash_exit", "reason" to reason, "stage" to stage, "ms" to ms, "online" to online)
    fun splashNotCompleted(stage: String) = event("splash_not_completed", "stage" to stage)
    fun rcFetchSuccess(key: String, source: String, activated: Boolean, ms: Long) =
        event("rc_fetch_success", "key" to key, "source" to source, "activated" to activated, "ms" to ms)
    fun rcFetchFailed(key: String, reason: String, ms: Long) = event("rc_fetch_failed", "key" to key, "reason" to reason, "ms" to ms)
    fun rcFetchTimeout(key: String, ms: Long) = event("rc_fetch_timeout", "key" to key, "ms" to ms)

    // ---- permissions ----

    fun permissionAsked(permission: String, source: String) = event("permission_asked", "permission" to permName(permission), "source" to source)

    fun permissionResult(permission: String, granted: Boolean, source: String) {
        event(if (granted) "permission_allowed" else "permission_denied", "permission" to permName(permission), "source" to source)
        when (permName(permission)) {
            "camera" -> event(if (granted) "camera_permission_Allow" else "Camera_permission_Denial", "source" to source)
            "notifications" -> event(if (granted) "Notifcation_permission_allow" else "Notication_permission_Denial", "source" to source)
        }
    }

    private fun permName(p: String) = when (p) {
        "android.permission.CAMERA" -> "camera"
        "android.permission.POST_NOTIFICATIONS" -> "notifications"
        else -> p.substringAfterLast('.').lowercase()
    }

    // ---- onboarding / language / settings ----

    fun introView(page: Int) = event("intro_${page}_view")
    fun introComplete() = event("intro_complete")
    fun languageSelected(code: String) = event("language_selected_" + code.lowercase().replace(Regex("[^a-z0-9]+"), "_"))
    fun setting(name: String, value: Any) = event("setting_changed", "name" to name, "value" to value)

    // ---- popups and ads ----

    /** A button of a popup / sheet: positive (main action), negative (cancel / secondary), neutral (close). */
    fun dialogButton(screen: String, button: String) = event("dialog_button", "screen" to screen, "button" to button)

    /** Revenue of one shown ad: format = banner / rewarded, value in currency units. */
    fun adImpression(format: String, unit: String, value: AdValue, source: String?) = event(
        "ad_impression",
        "ad_platform" to "admob",
        "ad_source" to (source ?: "unknown"),
        "ad_format" to format,
        "ad_unit_name" to unit,
        "value" to value.valueMicros / 1_000_000.0,
        "currency" to value.currencyCode
    )

    // ---- this app: templates, generation, credits, purchase ----

    fun templateOpen(name: String, video: Boolean) = event("template_open", "name" to name, "video" to video)
    fun aiToolOpen(tool: String) = event("ai_tool_open", "tool" to tool)
    fun faceInvalid() = event("face_invalid")
    fun notEnoughCredits(cost: Int, have: Int) = event("not_enough_credits", "cost" to cost, "have" to have)
    fun generationStart(kind: String, cost: Int) = event("generation_start", "kind" to kind, "cost" to cost)
    fun generationResult(kind: String, ok: Boolean) = event(if (ok) "generation_done" else "generation_failed", "kind" to kind)
    fun purchaseResult(message: String) = event("purchase_result", "result" to message.lowercase())
    fun exitNotificationShown() = event("exit_notification_shown")

    fun nonFatal(what: String, e: Throwable? = null) {
        val c = FirebaseCrashlytics.getInstance()
        c.log(what)
        c.recordException(e ?: IllegalStateException(what))
    }

    // ---- every screen: screen_view, <screen>_view, <screen>_back, ui_click ----

    /** The screen on top now; a screen that opens takes it as "from". */
    @Volatile
    var currentScreen = ""

    /** "IntroOneActivity" -> "intro_1", "TempCategoryActivity" -> "temp_category". */
    fun screenName(a: Activity): String {
        val n = a.javaClass.simpleName.removeSuffix("Activity")
        return when (n) {
            "IntroOne" -> "intro_1"
            "IntroTwo" -> "intro_2"
            "IntroThree" -> "intro_3"
            else -> n.replace(Regex("([a-z0-9])([A-Z])"), "$1_$2").lowercase()
        }
    }

    override fun onActivityCreated(a: Activity, savedInstanceState: Bundle?) {
        if (savedInstanceState != null) return
        val name = screenName(a)
        event("${name}_view", "from" to currentScreen.ifEmpty { "app" })
        // the user pressed back on this screen: "<screen>_back", then back goes on as usual
        (a as? ComponentActivity)?.onBackPressedDispatcher?.addCallback(object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                event("${name}_back")
                remove()
                a.onBackPressedDispatcher.onBackPressed()
            }
        })
    }

    override fun onActivityResumed(a: Activity) {
        currentScreen = screenName(a)
        event(
            FirebaseAnalytics.Event.SCREEN_VIEW,
            FirebaseAnalytics.Param.SCREEN_NAME to currentScreen,
            FirebaseAnalytics.Param.SCREEN_CLASS to a.javaClass.simpleName
        )
    }

    override fun onActivityStarted(a: Activity) {
        val w = a.window
        if (w.callback !is ClickCallback) w.callback = ClickCallback(a, w.callback)
    }

    override fun onActivityPaused(a: Activity) {}
    override fun onActivityStopped(a: Activity) {}
    override fun onActivitySaveInstanceState(a: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(a: Activity) {}

    /** "ui_click" for every tap on a button / row / icon: the screen and the view's layout id name (never any text). */
    @android.annotation.SuppressLint("RestrictedApi")
    private class ClickCallback(private val a: Activity, base: android.view.Window.Callback) :
        androidx.appcompat.view.WindowCallbackWrapper(base) {
        private var dx = 0f
        private var dy = 0f
        private var t = 0L
        private val slop = android.view.ViewConfiguration.get(a).scaledTouchSlop

        override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
            runCatching {
                when (ev.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> { dx = ev.rawX; dy = ev.rawY; t = ev.eventTime }
                    android.view.MotionEvent.ACTION_UP ->
                        if (Math.abs(ev.rawX - dx) < slop && Math.abs(ev.rawY - dy) < slop && ev.eventTime - t < 600) log(ev.rawX.toInt(), ev.rawY.toInt())
                }
            }
            return super.dispatchTouchEvent(ev)
        }

        private fun log(x: Int, y: Int) {
            var v: View? = hit(a.window.decorView, x, y) ?: return
            var up = 0
            while (v != null && v.id == View.NO_ID && up < 3) { v = v.parent as? View; up++ }
            if (v == null || v.id == View.NO_ID) return
            val name = runCatching { a.resources.getResourceEntryName(v.id) }.getOrNull() ?: return
            event("ui_click", "screen" to screenName(a), "element" to name)
        }

        private fun hit(v: View, x: Int, y: Int): View? {
            if (v.visibility != View.VISIBLE) return null
            val at = IntArray(2)
            v.getLocationOnScreen(at)
            if (x < at[0] || x > at[0] + v.width || y < at[1] || y > at[1] + v.height) return null
            if (v is android.view.ViewGroup) {
                for (i in v.childCount - 1 downTo 0) hit(v.getChildAt(i), x, y)?.let { return it }
            }
            return if (v.isClickable && v !is android.widget.EditText) v else null
        }
    }
}

/**
 * The six user events: on opening the app (first time ever: normal_user / paid_user, later: repeat_user) and on reaching
 * Home (mainscreen_normal_user / mainscreen_paid_user the first time, mainscreen_repeat_user later), plus day_N / session_N.
 * Each is sent once per app start. To see them again on a test phone clear the app data.
 */
object UserEvents {
    private var openLogged = false
    private var mainLogged = false

    fun onOpen() {
        if (openLogged) return
        openLogged = true
        val paid = AdRemoteConfig.userIsPaid
        val launches = AdsPrefs.launches + 1
        AdsPrefs.launches = launches
        val first = !AdsPrefs.firstOpenLogged
        AdsPrefs.firstOpenLogged = true
        Track.userEvent(if (!first) "repeat_user" else if (paid) "paid_user" else "normal_user", paid, launches)

        // day_N: first open of a calendar day; N counts the days the app was opened on
        val today = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date())
        if (AdsPrefs.lastOpenDay != today) {
            AdsPrefs.lastOpenDay = today
            AdsPrefs.openDays += 1
            Track.dayEvent(AdsPrefs.openDays, paid)
        }
        Track.sessionEvent(launches, paid, AdsPrefs.openDays)
    }

    fun onMainScreen() {
        if (mainLogged) return
        mainLogged = true
        val paid = AdRemoteConfig.userIsPaid
        val first = !AdsPrefs.firstMainLogged
        AdsPrefs.firstMainLogged = true
        Track.userEvent(if (!first) "mainscreen_repeat_user" else if (paid) "mainscreen_paid_user" else "mainscreen_normal_user", paid, AdsPrefs.launches)
    }
}
