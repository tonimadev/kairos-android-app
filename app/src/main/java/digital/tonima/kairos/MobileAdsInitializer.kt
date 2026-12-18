package digital.tonima.kairos

import digital.tonima.core.analytics.CrashReporter
import digital.tonima.kairos.core.ads.consent.AdsConsent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * MobileAds reads the WebView user agent synchronously during initialization. Without a WebView
 * provider (Wear devices, or while the WebView package is being updated) that throws, and since
 * this runs from Application.onCreate it would crash the app on every launch.
 */
internal fun initializeMobileAds(
    crashReporter: CrashReporter,
    initialize: () -> Unit,
) {
    try {
        initialize()
    } catch (e: RuntimeException) {
        AdsConsent.markAdsDisabledForSession()
        crashReporter.recordNonFatal(e, "MobileAds initialization failed; ads are disabled for this session")
    }
}

/**
 * MobileAds.initialize does disk and WebView work; Google recommends calling it off the main
 * thread so it does not slow down app startup or cause ANRs. Ads requested before it finishes
 * are queued by the SDK. [awaitConsent] suspends until consent allows ad requests (UMP).
 */
internal fun CoroutineScope.launchMobileAdsInitialization(
    crashReporter: CrashReporter,
    awaitConsent: suspend () -> Unit = {},
    initialize: () -> Unit,
): Job =
    launch {
        // Ads must not be initialized before the user's consent allows requesting them.
        awaitConsent()
        initializeMobileAds(crashReporter, initialize)
    }
