package com.yaksh.thali.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Records the release baseline profile: cold start, Today, typing and sending a meal, History and
 * You, each scrolled. Run through the plugin (it builds nonMinifiedRelease and copies the result
 * into app/src/release/generated/baselineProfiles/):
 *   ./gradlew :app:generateReleaseBaselineProfile
 * Needs API 33+ without root (the AVD is fine).
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(packageName = TARGET_PACKAGE) {
        pressHome()
        startActivityAndWait()
        passOnboarding()
        logAMeal()
        visitTab("History")
        visitTab("You")
        visitTab("Today")
    }
}
