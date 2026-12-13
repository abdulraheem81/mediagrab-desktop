package com.transcode.app.ads

import com.transcode.app.BuildConfig

/**
 * Ad unit IDs.
 *
 * The app ID lives in `app/build.gradle.kts` (one per build type); these are the *ad unit* IDs,
 * which are separate.
 *
 * Debug builds always use Google's test units so you can tap them freely. Release builds use
 * the live units. Never tap your own live ads: AdMob counts it as invalid traffic and can
 * suspend the account.
 */
object AdIds {

    /** Google's always-test units, safe to click. Used automatically in debug builds. */
    private const val BANNER_TEST = "ca-app-pub-3940256099942544/9214589741"
    private const val INTERSTITIAL_TEST = "ca-app-pub-3940256099942544/1033173712"

    /** Your live units from the AdMob console. */
    private const val BANNER_REAL = "ca-app-pub-4164230951252828/4339936968"
    private const val INTERSTITIAL_REAL = "ca-app-pub-4164230951252828/1955270602"

    val banner: String
        get() = if (BuildConfig.DEBUG || BANNER_REAL.isBlank()) BANNER_TEST else BANNER_REAL

    val interstitial: String
        get() = if (BuildConfig.DEBUG || INTERSTITIAL_REAL.isBlank()) INTERSTITIAL_TEST else INTERSTITIAL_REAL

    /** True while placeholder test units are in use, so the UI can say so. */
    val usingTestUnits: Boolean
        get() = BuildConfig.DEBUG || BANNER_REAL.isBlank()
}
