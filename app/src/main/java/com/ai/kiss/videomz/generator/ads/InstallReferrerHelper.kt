package com.ai.kiss.videomz.generator.ads

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.android.installreferrer.api.InstallReferrerClient
import com.android.installreferrer.api.InstallReferrerStateListener

/**
 * Reads the Google Play install referrer once (the first time the app runs) and keeps the result in [AdsPrefs.userType]:
 * "paid" for an install that came from a campaign (ad click, utm source other than Play), "normal" for everyone else
 * (found in the Play Store by search / browse, or no referrer). The ad config then uses its Normal_User or Paid_User part.
 */
object InstallReferrerHelper {
    private const val TAG = "InstallReferrer"
    private const val TIMEOUT_MS = 1000L
    private val main = Handler(Looper.getMainLooper())
    private var started = false
    private var done = false
    private val waiting = mutableListOf<() -> Unit>()

    /** Starts reading the referrer; it is a no-op when the user type is already known or a read is running. */
    fun start(context: Context) {
        if (started) return
        started = true
        // MANUAL SWITCH: open ONE line to force a type for every user (no referrer is read); both commented = the real Play referrer decides
        // (a campaign install = paid, a normal Play Store install = normal)
//         AdsPrefs.userType = "paid"; finish(); return
//         AdsPrefs.userType = "normal"; finish(); return
        if (AdsPrefs.userType.isNotEmpty()) { finish(); return }
        val client = InstallReferrerClient.newBuilder(context.applicationContext).build()
        // never hold the splash for long: after the timeout the app goes on as a normal user, and asks again next time
        main.postDelayed({ finish() }, TIMEOUT_MS)
        try {
            client.startConnection(object : InstallReferrerStateListener {
                override fun onInstallReferrerSetupFinished(responseCode: Int) {
                    when (responseCode) {
                        InstallReferrerClient.InstallReferrerResponse.OK -> {
                            val ref = runCatching { client.installReferrer.installReferrer.orEmpty() }.getOrDefault("")
                            AdsPrefs.userType = classify(ref)
                        }
                        // not a Play install (sideload, debug build): a normal user for good
                        InstallReferrerClient.InstallReferrerResponse.FEATURE_NOT_SUPPORTED -> AdsPrefs.userType = "normal"
                        else -> Unit // try again next launch
                    }
                    runCatching { client.endConnection() }
                    main.post { finish() }
                }

                override fun onInstallReferrerServiceDisconnected() {}
            })
        } catch (e: Exception) {
            finish()
        }
    }

    /** Runs [action] when the user type is known, or at once if the read is already over (or failed). */
    fun whenReady(action: () -> Unit) {
        if (done) action() else waiting += action
    }

    private fun finish() {
        if (done) return
        done = true
        val list = waiting.toList()
        waiting.clear()
        list.forEach { it() }
    }

    /** "organic" referrers are the normal Play Store ones; a campaign (cpc, gclid, an ad network as utm source) is paid. */
    fun classify(referrer: String): String {
        val r = referrer.lowercase()
        val organic = r.isBlank() || "utm_medium=organic" in r || "utm_source=google-play" in r || "(not%20set)" in r || "(not set)" in r
        return if (organic) "normal" else "paid"
    }
}
