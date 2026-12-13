package com.transcode.app.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback

/**
 * Interstitial shown after a download completes.
 *
 * Deliberately conservative: at most one every [MIN_GAP_MS], and never on the very first
 * download of a session. Interstitials that interrupt a user mid-task are the fastest way to
 * get an app uninstalled (and AdMob penalises accidental clicks), so the download itself is
 * never blocked waiting for an ad.
 */
object InterstitialAds {

    private const val TAG = "InterstitialAds"
    private const val MIN_GAP_MS = 3 * 60 * 1000L
    private const val SHOW_AFTER_N_DOWNLOADS = 2

    private var ad: InterstitialAd? = null
    private var loading = false
    private var lastShownAt = 0L
    private var completedDownloads = 0

    fun preload(context: Context) {
        if (!Ads.canRequestAds.value || loading || ad != null) return
        loading = true
        InterstitialAd.load(
            context.applicationContext,
            AdIds.interstitial,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(loaded: InterstitialAd) {
                    loading = false
                    ad = loaded
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    loading = false
                    ad = null
                    Log.w(TAG, "interstitial failed: ${error.message}")
                }
            },
        )
    }

    /** Called when a download finishes. Shows an ad only if the pacing rules allow it. */
    fun onDownloadFinished(activity: Activity) {
        completedDownloads++
        val now = System.currentTimeMillis()
        val readyToShow = completedDownloads >= SHOW_AFTER_N_DOWNLOADS &&
            now - lastShownAt > MIN_GAP_MS

        if (!readyToShow) {
            preload(activity)
            return
        }

        val current = ad
        if (current == null) {
            preload(activity)
            return
        }

        current.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                ad = null
                preload(activity)
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                Log.w(TAG, "interstitial show failed: ${error.message}")
                ad = null
                preload(activity)
            }
        }
        lastShownAt = now
        current.show(activity)
    }
}
