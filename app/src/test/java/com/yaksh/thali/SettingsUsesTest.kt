package com.yaksh.thali

import com.yaksh.thali.parse.CloudProvider
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsUsesTest {
    @Test fun usesRoundTripAndSkipUnknownProviders() {
        val m = mapOf(CloudProvider.GEMINI to 3, CloudProvider.CLAUDE to 1)
        assertEquals(m, Settings.decodeUses(Settings.encodeUses(m)))
        assertEquals(mapOf(CloudProvider.OPENAI to 2), Settings.decodeUses("GONE=4,OPENAI=2,bad"))
        assertEquals(emptyMap<CloudProvider, Int>(), Settings.decodeUses(null))
    }
}
