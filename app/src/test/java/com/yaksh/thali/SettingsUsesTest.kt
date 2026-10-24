package com.yaksh.thali

import com.yaksh.thali.parse.CloudModel
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsUsesTest {
    @Test fun usesRoundTripAndSkipUnknownModels() {
        val m = mapOf(CloudModel.GEMINI to 3, CloudModel.GEMINI_31_LITE to 1)
        assertEquals(m, Settings.decodeUses(Settings.encodeUses(m)))
        assertEquals(mapOf(CloudModel.OPENAI to 2), Settings.decodeUses("GONE=4,OPENAI=2,bad"))
        assertEquals(emptyMap<CloudModel, Int>(), Settings.decodeUses(null))
    }

    @Test fun freeModelsStartOnAndPaidOnesOff() {
        assertEquals(CloudModel.entries.filter { it.free }.toSet(), Settings.modelsOn(emptyMap()))
        val choices = Settings.decodeChoices(Settings.encodeChoices(mapOf(CloudModel.GEMINI_35_LITE to false, CloudModel.CLAUDE to true)))
        assertEquals(setOf(CloudModel.GEMINI, CloudModel.GEMINI_31_LITE, CloudModel.GROQ, CloudModel.CLAUDE), Settings.modelsOn(choices))
    }

    @Test fun chunk19SwitchesCarryOverButPaidOnesStayOff() {
        // Chunk 19 stored only the "off" set, e.g. Gemini switched off and Claude never touched.
        val carried = Settings.decodeChoices(setOf("GEMINI").joinToString(",") { "$it=0" })
        assertEquals(setOf(CloudModel.GEMINI_35_LITE, CloudModel.GEMINI_31_LITE, CloudModel.GROQ), Settings.modelsOn(carried))
    }

    @Test fun onboardingOnlyOnAFreshInstall() {
        assertEquals(Settings.STAGE_PENDING, Settings.onboardingStage(null, anyPrefs = false))
        // An install from before chunk 23 already has settings: never shown it.
        assertEquals(Settings.STAGE_EXISTING, Settings.onboardingStage(null, anyPrefs = true))
        // Killed halfway: the first load wrote "pending" (and more), so it shows again.
        assertEquals(Settings.STAGE_PENDING, Settings.onboardingStage(Settings.STAGE_PENDING, anyPrefs = true))
        assertEquals("done", Settings.onboardingStage("done", anyPrefs = true))
        assertEquals("skipped", Settings.onboardingStage("skipped", anyPrefs = true))
    }
}
