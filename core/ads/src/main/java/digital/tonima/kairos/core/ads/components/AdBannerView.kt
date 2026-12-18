package digital.tonima.kairos.core.ads.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import digital.tonima.kairos.core.ads.consent.AdsConsent

@Composable
fun AdBannerView(
    modifier: Modifier = Modifier,
    adId: String,
    isProUser: Boolean,
    loadAd: Boolean = true,
) {
    if (isProUser) return

    val isInspectionMode = LocalInspectionMode.current
    val adsDisabled by AdsConsent.adsDisabledForSession.collectAsState()
    // No ad request may be made before the user's consent allows it (UMP); see AdsConsent.
    val canRequestAds by AdsConsent.canRequestAds.collectAsState()
    // containerSize is in pixels, but the adaptive banner API takes the width in dp. Passing pixels
    // requests a banner several times wider than the screen, which AdMob fails to fill.
    val containerWidthPx = LocalWindowInfo.current.containerSize.width
    val adWidth = with(LocalDensity.current) { containerWidthPx.toDp().value.toInt() }
    if ((!isInspectionMode && (adsDisabled || (loadAd && !canRequestAds))) || adWidth <= 0) return

    var activeAdView by remember { mutableStateOf<AdView?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, activeAdView) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_PAUSE -> activeAdView?.pause()
                    Lifecycle.Event.ON_RESUME -> activeAdView?.resume()
                    else -> Unit
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    key(adId, adWidth) {
        AndroidView(
            modifier =
                modifier
                    .fillMaxWidth()
                    .wrapContentHeight(),
            factory = { context ->
                AdView(context).apply {
                    setAdSize(AdSize.getLargeAnchoredAdaptiveBannerAdSize(context, adWidth))
                    adUnitId = adId

                    if (!isInspectionMode && loadAd) {
                        loadAd(AdRequest.Builder().build())
                    }
                    activeAdView = this
                }
            },
            onRelease = { adView ->
                if (activeAdView === adView) activeAdView = null
                adView.destroy()
            },
        )
    }
}

@Preview(showBackground = true)
@Composable
fun AdBannerViewPreview() {
    AdBannerView(
        adId = "ca-app-pub-xxxxxxxxxxxxxxxx/yyyyyyyyyyyyyy",
        isProUser = false,
        loadAd = false,
    )
}
