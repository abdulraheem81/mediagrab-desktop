import com.android.build.api.variant.FilterConfiguration

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Base version. Each per-CPU APK gets versionCode = base * 10 + the ABI's number below,
// so F-Droid (and Android) can tell the builds apart.
val baseVersionCode = 2
val abiCodes = mapOf("armeabi-v7a" to 1, "arm64-v8a" to 2, "x86" to 3, "x86_64" to 4)

// `-Pabi=arm64-v8a` builds just that one APK (F-Droid builds each ABI separately).
// Without it, all ABIs plus a universal APK are built (GitHub releases).
val singleAbi: String? = providers.gradleProperty("abi").orNull
// F-Droid signs APKs itself, so its builds (`-Pfdroid`) are left unsigned.
val isFdroidBuild = providers.gradleProperty("fdroid").isPresent

android {
    namespace = "com.transcode.app"
    compileSdk = 36

    defaultConfig {
        // Unique ID tied to the developer's GitHub domain, as F-Droid asks for.
        applicationId = "io.github.abdulraheem81.mediagrab"
        minSdk = 29
        targetSdk = 36
        versionCode = baseVersionCode
        versionName = "1.0.1"
    }

    splits {
        abi {
            isEnable = true
            reset()
            if (singleAbi != null) include(singleAbi) else include(*abiCodes.keys.toTypedArray())
            isUniversalApk = singleAbi == null
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (!isFdroidBuild) {
                // Signed with the debug key so GitHub release APKs install out of the box.
                signingConfig = signingConfigs.getByName("debug")
            }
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

    dependenciesInfo {
        // F-Droid can't read Google's encrypted dependency metadata block.
        includeInApk = false
        includeInBundle = false
    }
}

androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            val abi = output.filters.find { it.filterType == FilterConfiguration.FilterType.ABI }?.identifier
            output.versionCode.set(baseVersionCode * 10 + (abiCodes[abi] ?: 0))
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
}
