package com.ai.kiss.videomz.generator.ads

import android.app.Activity
import android.os.Handler
import android.os.Looper
import com.ai.kiss.videomz.generator.BuildConfig
import com.google.android.ump.ConsentInformation
import com.google.android.ump.FormError
import com.itg.iaumodule.IAdConsentCallBack
import com.itg.iaumodule.ITGAdConsent

/** GDPR / UMP consent step shown once before the first ad is requested. */
class ConsentHandler(
    private val activity: Activity,
    private val onConsentFlowCompleted: (canPersonalized: Boolean) -> Unit,
    private val onConsentSuccess: ((canPersonalized: Boolean) -> Unit)? = null,
    private val onNotUsingAdConsent: (() -> Unit)? = null
) : IAdConsentCallBack {
    private var canPersonalized = true
    private var consentCallbackHandled = false
    private val timeoutHandler = Handler(Looper.getMainLooper())
    private val timeoutRunnable = Runnable {
        if (consentCallbackHandled) return@Runnable
        consentCallbackHandled = true
        onConsentFlowCompleted(true)
    }

    private var requested = false
    private var answered = false

    /** Consent asked and the library has not answered yet (the GDPR form may be on screen); the timeout does not count as an answer. */
    val isAsking: Boolean
        get() = requested && !answered

    /** Called once the library answers (the GDPR form, if shown, is closed). */
    var onAnswered: (() -> Unit)? = null

    private fun markAnswered() {
        answered = true
        onAnswered?.invoke()
    }

    fun requestConsent() {
        requested = true
        answered = false
        consentCallbackHandled = false
        timeoutHandler.postDelayed(timeoutRunnable, AdsConstants.DEFAULT_TIME_OUT_GDPR)
        ITGAdConsent.loadAndShowConsent(true, this)
    }

    fun clear() {
        timeoutHandler.removeCallbacks(timeoutRunnable)
    }

    override fun getCurrentActivity(): Activity = activity

    override fun isDebug(): Boolean = BuildConfig.DEBUG

    override fun isUnderAgeAd(): Boolean = false

    override fun onConsentError(formError: FormError) {
        markAnswered()
        if (consentCallbackHandled) return
        consentCallbackHandled = true
        clear()
        canPersonalized = true
        onConsentFlowCompleted(canPersonalized)
    }

    override fun onConsentStatus(consentStatus: Int) {
        canPersonalized = consentStatus != ConsentInformation.ConsentStatus.REQUIRED
    }

    override fun onConsentSuccess(consentAccepted: Boolean) {
        markAnswered()
        if (consentCallbackHandled) return
        consentCallbackHandled = true
        clear()
        canPersonalized = consentAccepted
        if (canPersonalized) AdsPrefs.isConfirmConsent = true else ITGAdConsent.resetConsentDialog()
        onConsentSuccess?.invoke(canPersonalized) ?: onConsentFlowCompleted(canPersonalized)
    }

    override fun onNotUsingAdConsent() {
        markAnswered()
        if (consentCallbackHandled) return
        consentCallbackHandled = true
        clear()
        canPersonalized = true
        onNotUsingAdConsent?.invoke()
        onConsentFlowCompleted(canPersonalized)
    }

    override fun onRequestShowDialog() {}

    /** Add your own device id here to test the consent form. */
    override fun testDeviceID(): String = "ED3576D8FCF2F8C52AD8E98B4CFA4005"
}
