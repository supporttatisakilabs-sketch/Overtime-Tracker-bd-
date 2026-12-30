package com.example.util

import android.app.Activity
import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Google User Messaging Platform (UMP) consent coordinator for Global / EEA / UK compliance.
 *
 * Guarantees:
 * - MobileAds initialization and all ad requests remain strictly gated behind [canRequestAds].
 * - Runs non-blocking AFTER WorkspaceReady (never blocks Stealth Lock, Force Update, or offline usage).
 * - Exposes [privacyOptionsRequired] so Settings shows "Ad Privacy Choices" whenever GDPR/US states require it.
 * - Exposes [isConsentFormShowing] so Banner & full-screen ads pause while the official consent form is open.
 * - Revoking consent clears cached ads immediately via [AdOrchestrator.onConsentRevoked].
 */
object UmpConsentManager {
    private const val TAG = "UmpConsentManager"

    private val isGatheringInFlight = AtomicBoolean(false)

    private val _canRequestAds = MutableStateFlow(false)
    val canRequestAds: StateFlow<Boolean> = _canRequestAds.asStateFlow()

    private val _privacyOptionsRequired = MutableStateFlow(false)
    val privacyOptionsRequired: StateFlow<Boolean> = _privacyOptionsRequired.asStateFlow()

    private val _isConsentFormShowing = MutableStateFlow(false)
    val isConsentFormShowing: StateFlow<Boolean> = _isConsentFormShowing.asStateFlow()

    private val _isConsentResolvedThisSession = MutableStateFlow(false)
    val isConsentResolvedThisSession: StateFlow<Boolean> = _isConsentResolvedThisSession.asStateFlow()

    private fun updateFromConsentInfo(consentInfo: ConsentInformation) {
        val allowed = try {
            consentInfo.canRequestAds()
        } catch (_: Exception) {
            false
        }
        val privacyRequired = try {
            consentInfo.privacyOptionsRequirementStatus ==
                ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
        } catch (_: Exception) {
            false
        }
        val wasAllowed = _canRequestAds.value
        _canRequestAds.value = allowed
        _privacyOptionsRequired.value = privacyRequired
        if (wasAllowed && !allowed) {
            AdOrchestrator.onConsentRevoked()
        }
    }

    /**
     * Reads cached consent state locally with zero network calls.
     * Safe to invoke from Application/Activity hydration or tests.
     */
    fun syncCachedState(context: Context) {
        try {
            val consentInfo = UserMessagingPlatform.getConsentInformation(context.applicationContext)
            updateFromConsentInfo(consentInfo)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read cached UMP consent state: ${e.message}")
        }
    }

    /**
     * Requests updated consent info from Google and displays the official consent form if required.
     * Non-EEA users typically receive `canRequestAds() == true` silently with zero popup.
     *
     * @param onComplete Invoked on the main thread when the check settles with the final `canRequestAds` value.
     */
    fun gatherConsentIfRequired(
        activity: Activity,
        forceRefresh: Boolean = false,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        if (activity.isFinishing || activity.isDestroyed) {
            onComplete?.invoke(_canRequestAds.value)
            return
        }
        if (_isConsentResolvedThisSession.value && !forceRefresh) {
            syncCachedState(activity)
            onComplete?.invoke(_canRequestAds.value)
            return
        }
        if (!isGatheringInFlight.compareAndSet(false, true)) {
            onComplete?.invoke(_canRequestAds.value)
            return
        }

        val consentInfo = try {
            UserMessagingPlatform.getConsentInformation(activity.applicationContext)
        } catch (e: Exception) {
            Log.w(TAG, "UMP ConsentInformation unavailable: ${e.message}")
            isGatheringInFlight.set(false)
            onComplete?.invoke(_canRequestAds.value)
            return
        }

        // Reflect any previously granted state immediately while keeping update strictly single-flight
        updateFromConsentInfo(consentInfo)

        val params = ConsentRequestParameters.Builder().build()
        consentInfo.requestConsentInfoUpdate(
            activity,
            params,
            {
                if (activity.isFinishing || activity.isDestroyed) {
                    isGatheringInFlight.set(false)
                    onComplete?.invoke(_canRequestAds.value)
                    return@requestConsentInfoUpdate
                }
                val formRequired = try {
                    consentInfo.consentStatus == ConsentInformation.ConsentStatus.REQUIRED
                } catch (_: Exception) {
                    false
                }
                if (formRequired) {
                    _isConsentFormShowing.value = true
                }
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { loadAndShowError ->
                    _isConsentFormShowing.value = false
                    if (loadAndShowError != null) {
                        Log.w(
                            TAG,
                            "UMP consent form error (${loadAndShowError.errorCode}): ${loadAndShowError.message}"
                        )
                    }
                    updateFromConsentInfo(consentInfo)
                    _isConsentResolvedThisSession.value = true
                    isGatheringInFlight.set(false)
                    if (BuildConfig.DEBUG) {
                        Log.d(
                            TAG,
                            "UMP resolved: canRequestAds=${_canRequestAds.value}, privacyOptionsRequired=${_privacyOptionsRequired.value}"
                        )
                    }
                    onComplete?.invoke(_canRequestAds.value)
                }
            },
            { requestConsentError ->
                _isConsentFormShowing.value = false
                Log.w(
                    TAG,
                    "UMP consent update failed (${requestConsentError.errorCode}): ${requestConsentError.message}"
                )
                // Returning users who already resolved consent keep their valid cached decision;
                // new EEA users without cached consent stay safely blocked (canRequestAds == false).
                updateFromConsentInfo(consentInfo)
                isGatheringInFlight.set(false)
                onComplete?.invoke(_canRequestAds.value)
            }
        )
    }

    /**
     * Opens the official Google UMP Privacy Options form so EEA/UK/regulated users
     * can review or withdraw ad consent at any time from Settings.
     */
    fun showPrivacyOptionsForm(
        activity: Activity,
        onDismissed: ((errorMessage: String?) -> Unit)? = null
    ) {
        if (activity.isFinishing || activity.isDestroyed) {
            onDismissed?.invoke(null)
            return
        }
        val consentInfo = try {
            UserMessagingPlatform.getConsentInformation(activity.applicationContext)
        } catch (e: Exception) {
            Log.w(TAG, "UMP unavailable for privacy options: ${e.message}")
            onDismissed?.invoke(e.message)
            return
        }

        _isConsentFormShowing.value = true
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
            _isConsentFormShowing.value = false
            updateFromConsentInfo(consentInfo)
            if (formError != null) {
                Log.w(TAG, "UMP privacy options error (${formError.errorCode}): ${formError.message}")
            }
            onDismissed?.invoke(formError?.message)
        }
    }

    /**
     * Test-only helper for overriding consent state in unit/Robolectric tests without Play Services.
     */
    internal fun setStateForTest(
        canRequestAds: Boolean,
        privacyOptionsRequired: Boolean = false,
        isFormShowing: Boolean = false,
        isResolved: Boolean = false
    ) {
        _canRequestAds.value = canRequestAds
        _privacyOptionsRequired.value = privacyOptionsRequired
        _isConsentFormShowing.value = isFormShowing
        _isConsentResolvedThisSession.value = isResolved
    }
}
