import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.2.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21"
    id("org.jetbrains.compose") version "1.9.3"
}

group = "com.transcode"
version = "1.0.0"

kotlin {
    jvmToolchain(17)
}

dependencies {
    // Pulls in the Skia/AWT runtime for whichever OS is doing the build.
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    implementation("org.json:json:20240303")
}

compose.desktop {
    application {
        mainClass = "com.transcode.app.MainKt"
        jvmArgs += listOf("-Xmx512m", "-Dfile.encoding=UTF-8")

        nativeDistributions {
            // jpackage can only build installers for the OS it's running on:
            // build the .dmg on a Mac, the .msi/.exe on Windows and the .deb/.rpm on Linux
            // (or let the GitHub Actions workflow in .github/workflows build all of them).
            targetFormats(
                TargetFormat.Dmg,
                TargetFormat.Msi,
                TargetFormat.Exe,
                TargetFormat.Deb,
                TargetFormat.Rpm,
            )
            packageName = "MediaGrab"
            packageVersion = "1.0.0"
            description = "Save video and audio from YouTube and 1,800 other sites as MP4 or MP3"
            vendor = "MediaGrab"
            copyright = "GPL-3.0"
            // Modules the trimmed bundled Java runtime needs (HTTP client + TLS + Swing).
            modules("java.net.http", "jdk.crypto.ec", "java.desktop", "jdk.unsupported")

            macOS {
                bundleID = "com.transcode.mediagrab"
                iconFile.set(project.file("icons/icon.icns"))
            }
            windows {
                iconFile.set(project.file("icons/icon.ico"))
                menuGroup = "MediaGrab"
                shortcut = true
                dirChooser = true
                perUserInstall = true
                // Keep this constant so new versions upgrade the old install in place.
                upgradeUuid = "8b6a3c1e-4f2d-4a5b-9c7e-2d1f0e9a6b53"
            }
            linux {
                iconFile.set(project.file("icons/icon.png"))
                shortcut = true
                menuGroup = "AudioVideo"
                debMaintainer = "mediagrab@example.com"
            }
        }

        buildTypes.release.proguard {
            isEnabled.set(false)
        }
    }
}
