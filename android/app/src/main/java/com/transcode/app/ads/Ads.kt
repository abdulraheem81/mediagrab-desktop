package com.transcode.app.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.ads.MobileAds
import com.google.android.ump.ConsentDebugSettings
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Handles the GDPR/consent gate and one-time Mobile Ads initialization.
 *
 * Flow: on launch we ask UMP whether a consent form is required (it is only for EEA/UK users),
 * show it if so, and once consent allows it, initialize the ads SDK. [canRequestAds] drives
 * whether any ad is loaded at all.
 */
object Ads {

    private const val TAG = "Ads"

    private val initialized = AtomicBoolean(false)
    private lateinit var consentInformation: ConsentInformation

    private val _canRequestAds = MutableStateFlow(false)
    val canRequestAds: StateFlow<Boolean> = _canRequestAds.asStateFlow()

    private val _privacyOptionsRequired = MutableStateFlow(false)
    val privacyOptionsRequired: StateFlow<Boolean> = _privacyOptionsRequired.asStateFlow()

    /** Call from the main Activity's onCreate. */
    fun gatherConsentAndInit(activity: Activity) {
        consentInformation = UserMessagingPlatform.getConsentInformation(activity)

        val params = ConsentRequestParameters.Builder()
            .setConsentDebugSettings(debugSettings(activity))
            .build()

        consentInformation.requestConsentInfoUpdate(
            activity,
            params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                    if (formError != null) Log.w(TAG, "consent form: ${formError.message}")
                    refreshState()
                    initializeOnce(activity)
                }
            },
            { error ->
                Log.w(TAG, "consent update failed: ${error.message}")
                // Can't reach the consent service; behave as if consent isn't established.
                refreshState()
                initializeOnce(activity)
            },
        )

        // If consent was already resolved on a previous run, we can init immediately.
        refreshState()
        if (consentInformation.canRequestAds()) initializeOnce(activity)
    }

    fun showPrivacyOptions(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { error ->
            if (error != null) Log.w(TAG, "privacy options: ${error.message}")
            refreshState()
        }
    }

    private fun refreshState() {
        if (!::consentInformation.isInitialized) return
        _canRequestAds.value = consentInformation.canRequestAds()
        _privacyOptionsRequired.value =
            consentInformation.privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
    }

    private fun initializeOnce(context: Context) {
        if (!consentInformation.canRequestAds()) return
        if (!initialized.compareAndSet(false, true)) return
        MobileAds.initialize(context.applicationContext) {
            Log.d(TAG, "MobileAds initialized")
            _canRequestAds.value = true
        }
    }

    private fun debugSettings(context: Context): ConsentDebugSettings =
        ConsentDebugSettings.Builder(context)
            // Set to DEBUG_GEOGRAPHY_EEA (plus addTestDeviceHashedId) to preview the GDPR form.
            .setDebugGeography(ConsentDebugSettings.DebugGeography.DEBUG_GEOGRAPHY_DISABLED)
            .build()
}
