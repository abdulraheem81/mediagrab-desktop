package com.transcode.app.ads

import android.widget.FrameLayout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError

/**
 * Anchored adaptive banner. Takes up zero space until an ad actually loads, so there's never an
 * empty strip — neither before consent, nor when a request returns "no fill" (common for new ad
 * units, and always the case on emulators, which only ever get test ads).
 */
@Composable
fun BannerAd(modifier: Modifier = Modifier) {
    val canRequest by Ads.canRequestAds.collectAsStateWithLifecycle()
    if (!canRequest) return

    val widthDp = LocalConfiguration.current.screenWidthDp
    var loaded by remember { mutableStateOf(false) }

    // Only occupy layout space once an ad has filled.
    val slot = if (loaded) modifier.fillMaxWidth() else Modifier

    AndroidView(
        modifier = slot,
        factory = { context ->
            FrameLayout(context).apply {
                addView(
                    AdView(context).apply {
                        adUnitId = AdIds.banner
                        setAdSize(AdSize.getLargeAnchoredAdaptiveBannerAdSize(context, widthDp))
                        adListener = object : AdListener() {
                            override fun onAdLoaded() { loaded = true }
                            override fun onAdFailedToLoad(error: LoadAdError) { loaded = false }
                        }
                        loadAd(AdRequest.Builder().build())
                    }
                )
            }
        },
        onRelease = { frame ->
            (frame.getChildAt(0) as? AdView)?.destroy()
            frame.removeAllViews()
        },
    )
}
