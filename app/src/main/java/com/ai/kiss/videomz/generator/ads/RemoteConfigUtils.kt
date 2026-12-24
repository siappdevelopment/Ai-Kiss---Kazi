package com.ai.kiss.videomz.generator.ads

import android.content.Context
import com.ai.kiss.videomz.generator.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.remoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings

/** Firebase Remote Config for the ads: the whole ad list ("ad_remote_config") and a few switches. */
object RemoteConfigUtils {
    var completed = false
    private const val TAG = "AdsRemoteConfig"
    private const val ON_SHOW_DIALOG_CONSENT = "on_show_dialog_consent"
    private const val REWARD_WATCH_ANOTHER_DELAY_SEC = "reward_watch_another_delay_sec"
    private const val DELAY_SHOW_LANGUAGE_DONE_BUTTON = "delay_button_done_language"
    private const val TIME_DELAY_SHOW_LANGUAGE_DONE_BUTTON = "time_delay_show_language_done_button"
    private const val PRIVACY_POLICY_URL = "privacy_policy_url"
    private const val TERMS_OF_USE_URL = "terms_of_use_url"
    // the ad list: one Remote Config parameter per version code (release versionCode 1 = KissVideo_1)
    private val AD_REMOTE_CONFIG = "KissVideo_${BuildConfig.VERSION_CODE}"

    private val defaultsForSwitches: HashMap<String, Any> = hashMapOf(
        ON_SHOW_DIALOG_CONSENT to true,
        REWARD_WATCH_ANOTHER_DELAY_SEC to 30L,
        DELAY_SHOW_LANGUAGE_DONE_BUTTON to true,
        TIME_DELAY_SHOW_LANGUAGE_DONE_BUTTON to AdsConstants.DEFAULT_TIME_DELAY_SHOW_LANGUAGE_DONE_BUTTON,
        PRIVACY_POLICY_URL to "",
        TERMS_OF_USE_URL to "",
    )

    private const val AD_REMOTE_CONFIG_FILE = "ad_config.json"

    /** The Remote Config parameter of the ad list (for the events). */
    val adKey: String get() = AD_REMOTE_CONFIG

    interface Listener {
        fun loadSuccess()
    }

    private var listener: Listener? = null
    private var remoteConfig: FirebaseRemoteConfig? = null

    fun init(context: Context, mListener: Listener) {
        listener = mListener
        remoteConfig = createRemoteConfig(context)
    }

    private fun createRemoteConfig(context: Context): FirebaseRemoteConfig {
        val rc = Firebase.remoteConfig
        val settings = remoteConfigSettings {
            minimumFetchIntervalInSeconds = if (BuildConfig.DEBUG) 0 else 60 * 60
        }
        val defaults = mutableMapOf<String, Any>(AD_REMOTE_CONFIG to loadDefaultAdRemoteConfig())
        defaults.putAll(defaultsForSwitches)
        rc.setConfigSettingsAsync(settings)
        rc.setDefaultsAsync(defaults)
        val started = android.os.SystemClock.elapsedRealtime()
        rc.fetchAndActivate().addOnCompleteListener { task ->
            completed = true
            val ms = android.os.SystemClock.elapsedRealtime() - started
            if (task.isSuccessful) {
                // source of the ad list: "remote" = the server value, "default" = nothing published for this key (the bundled JSON is used)
                val source = when (runCatching { rc.getValue(AD_REMOTE_CONFIG).source }.getOrDefault(-1)) {
                    FirebaseRemoteConfig.VALUE_SOURCE_REMOTE -> "remote"
                    FirebaseRemoteConfig.VALUE_SOURCE_DEFAULT -> "default"
                    else -> "static"
                }
                // debug check: "remote" = the ad list came from Firebase, "default" = the Firebase key is empty / missing, so assets/ad_config.json is used
                com.ai.kiss.videomz.generator.analytics.Track.rcFetchSuccess(AD_REMOTE_CONFIG, source, task.result == true, ms)
                if (BuildConfig.DEBUG) android.util.Log.i(TAG, "fetch ok key=$AD_REMOTE_CONFIG source=$source updated=${task.result} in ${ms}ms")
            } else {
                com.ai.kiss.videomz.generator.analytics.Track.rcFetchFailed(AD_REMOTE_CONFIG, task.exception?.javaClass?.simpleName ?: "unknown", ms)
                if (BuildConfig.DEBUG) android.util.Log.w(TAG, "fetch failed key=$AD_REMOTE_CONFIG in ${ms}ms (bundled ad_config.json is used)", task.exception)
            }
            listener?.loadSuccess()
        }
        return rc
    }

    private fun getBoolean(key: String, defaultValue: Boolean = false): Boolean = try {
        if (!completed) defaultValue else remoteConfig?.getBoolean(key) ?: defaultValue
    } catch (ex: Exception) {
        defaultValue
    }

    private fun getString(key: String): String = try {
        if (!completed) "" else remoteConfig?.getString(key).orEmpty()
    } catch (ex: Exception) {
        ""
    }

    /**
     * Settings → Privacy Policy link from Firebase Remote Config ("" = not set yet). The value is "privacy_policy_url" in the
     * ad list JSON (KissVideo_N); the separate Remote Config key of the same name is the fallback.
     */
    fun getPrivacyPolicyUrl(): String {
        val fromAdList = runCatching { AdRemoteConfig.getInstance().privacyPolicyUrl }.getOrNull()?.trim().orEmpty()
        return fromAdList.ifBlank { getString(PRIVACY_POLICY_URL).trim() }
    }

    /** Settings → Terms of Use link from Firebase Remote Config ("" = not set yet). */
    fun getTermsOfUseUrl(): String = getString(TERMS_OF_USE_URL).trim()

    private fun getLong(key: String, defaultValue: Long = 0): Long = try {
        if (!completed) defaultValue else remoteConfig?.getLong(key) ?: defaultValue
    } catch (ex: Exception) {
        defaultValue
    }

    /** Seconds the "Watch another ad" button stays locked in the Reward Claimed dialog (0 = no wait). */
    fun getRewardWatchAnotherDelaySec(): Long = getLong(REWARD_WATCH_ANOTHER_DELAY_SEC, 30L).coerceAtLeast(0L)

    fun getOnShowDialogConsent(): Boolean = getBoolean(ON_SHOW_DIALOG_CONSENT, true)

    /** The ad list as JSON: the server value, or the bundled asset when the server has none. */
    fun getAdRemoteConfig(): String {
        val default = loadDefaultAdRemoteConfig()
        if (!completed) return default
        val value = remoteConfig?.getString(AD_REMOTE_CONFIG).orEmpty()
        return value.ifBlank { default }
    }

    private fun loadDefaultAdRemoteConfig(): String {
        return try {
            AdsHost.app.assets.open(AD_REMOTE_CONFIG_FILE).bufferedReader().use { it.readText() }
        } catch (ex: Exception) {
            "{}"
        }
    }

    fun shouldDelayLanguageDoneButton(): Boolean = getBoolean(DELAY_SHOW_LANGUAGE_DONE_BUTTON, true)
    fun getTimeDelayButtonDoneLanguage(): Long = getLong(
        TIME_DELAY_SHOW_LANGUAGE_DONE_BUTTON,
        AdsConstants.DEFAULT_TIME_DELAY_SHOW_LANGUAGE_DONE_BUTTON
    )
}
