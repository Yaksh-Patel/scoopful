pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Thali"
include(":app")
// Generates the release baseline profile (androidx.baselineprofile); see baselineprofile/build.gradle.kts.
include(":baselineprofile")
