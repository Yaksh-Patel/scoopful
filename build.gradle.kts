plugins {
    id("com.android.application") version "8.13.2" apply false
    id("com.android.test") version "8.13.2" apply false
    id("org.jetbrains.kotlin.android") version "2.2.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21" apply false
    id("com.google.devtools.ksp") version "2.3.12" apply false
    // 1.5.x supports AGP 8.0 up to (not including) 10.0, so it fits the AGP 8.13 ceiling.
    id("androidx.baselineprofile") version "1.5.0" apply false
}
