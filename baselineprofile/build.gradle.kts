import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Drives the app on a connected device to record its baseline profile (and, optionally, to measure
// startup). Not part of the app. Generate with, from the repo root, the AVD running:
//   ./gradlew :app:generateReleaseBaselineProfile
plugins {
    id("com.android.test")
    id("org.jetbrains.kotlin.android")
    id("androidx.baselineprofile")
}

android {
    namespace = "com.yaksh.thali.baselineprofile"
    compileSdk = 36

    defaultConfig {
        // Baseline profiles are collected without root only on API 33+; 28 is the macrobenchmark floor.
        minSdk = 28
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    targetProjectPath = ":app"
    // The test APK instruments itself and drives the app through UiAutomator.
    experimentalProperties["android.experimental.self-instrumenting"] = true
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

baselineProfile {
    // The already-running AVD (emulator-5554), not a Gradle managed device (which downloads an image).
    useConnectedDevices = true
}

dependencies {
    implementation("androidx.test.ext:junit:1.3.0")
    implementation("androidx.test:runner:1.7.0")
    implementation("androidx.test.uiautomator:uiautomator:2.4.0")
    implementation("androidx.benchmark:benchmark-macro-junit4:1.5.0")
}
