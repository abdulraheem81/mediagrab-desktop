plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Your AdMob app ID (AdMob console > Apps > View all apps > App ID).
val releaseAdmobAppId = "ca-app-pub-4164230951252828~5515241666"

// The ads SDK crashes the app at launch on a malformed app ID, so refuse to package a
// release with one. Debug builds use Google's test ID and are unaffected.
val checkAdmobAppId by tasks.registering {
    doLast {
        require(Regex("""ca-app-pub-\d{16}~\d{10}""").matches(releaseAdmobAppId)) {
            "AdMob app ID '$releaseAdmobAppId' is malformed: it needs 16 digits, '~', then 10 digits. " +
                "Copy the exact value from the AdMob console."
        }
    }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(checkAdmobAppId) }

android {
    namespace = "com.transcode.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.transcode.app"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
            isUniversalApk = true
        }
    }

    buildTypes {
        debug {
            // Google's official test app ID: always serves test ads, safe to tap.
            manifestPlaceholders["admobAppId"] = "ca-app-pub-3940256099942544~3347511713"
        }
        release {
            // Your AdMob app ID (AdMob console > Apps > View all apps > App ID).
            manifestPlaceholders["admobAppId"] = releaseAdmobAppId
            isMinifyEnabled = false
            // Signed with the debug key so the release APK is installable out of the box.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        jniLibs {
            // The yt-dlp/python/ffmpeg binaries are executed from disk, so they must be extracted.
            useLegacyPackaging = true
        }
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    val ytdl = "0.19.0"
    // deniscerri's fork bundles a QuickJS JavaScript runtime (libqjs.so), which yt-dlp
    // now requires to extract YouTube. Package names are unchanged from the upstream lib.
    implementation("io.github.deniscerri.youtubedl-android:library:$ytdl")
    implementation("io.github.deniscerri.youtubedl-android:ffmpeg:$ytdl")

    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.work:work-runtime-ktx:2.10.5")

    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("io.coil-kt:coil-compose:2.7.0")

    // AdMob + Google's consent (UMP) SDK, which play-services-ads 25.x pulls in.
    implementation("com.google.android.gms:play-services-ads:25.5.0")
    implementation("com.google.android.ump:user-messaging-platform:4.0.0")
}
