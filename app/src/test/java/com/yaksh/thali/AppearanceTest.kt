package com.yaksh.thali

import com.yaksh.thali.Headline
import com.yaksh.thali.MacroStyle
import com.yaksh.thali.Tracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The look's settings (chunk 38): stored per knob, read back the same, anything unknown falls back to today's look. */
class AppearanceTest {

    private fun roundTrip(a: Appearance): Appearance {
        val stored = Appearance.write(a)
        return Appearance.read({ stored[it] as String? }, { stored[it] as Boolean? })
    }

    @Test fun `nothing stored is today's look`() {
        assertEquals(Appearance(), Appearance.read({ null }, { null }))
        assertTrue(Appearance().changes().isEmpty())
    }

    @Test fun `every choice survives a round trip`() {
        val all = listOf(
            Appearance(
                Corners.SHARP, CardStyle.FLAT, ButtonStyle.OUTLINED, Density.COMPACT, FontChoice.DIGITAL, MotionChoice.CALM,
                haptics = false, palette = Palette.GERU, matchWallpaper = true, light = SurfaceStyle.COOL,
                dark = SurfaceStyle.BLACK, highContrast = true, tracker = Tracker.CALCULATOR, headline = Headline.LEFT,
                macros = MacroStyle.HIDDEN, proteinTrack = false, extras = false,
            ),
            Appearance(tracker = Tracker.BARS, macros = MacroStyle.BAR),
            Appearance(tracker = Tracker.NUMBER),
            Appearance(Corners.SOFT, CardStyle.OUTLINED, ButtonStyle.TONAL, Density.COMFORTABLE, FontChoice.PLAIN, MotionChoice.FULL, haptics = true),
            Appearance(),
        )
        all.forEach { assertEquals(it, roundTrip(it)) }
    }

    @Test fun `a value this version doesn't know is the default, the rest still read`() {
        // A backup from a later version, say, with a corner style that doesn't exist yet.
        val stored = mapOf(Appearance.CORNERS to "SQUIRCLE", Appearance.FONT to "PLAIN")
        val a = Appearance.read({ stored[it] }, { null })
        assertEquals(Corners.ROUND, a.corners)
        assertEquals(FontChoice.PLAIN, a.font)
    }

    @Test fun `a dark style stored as the light theme (or the other way) is ignored`() {
        val stored = mapOf(Appearance.LIGHT to "BLACK", Appearance.DARK to "COOL")
        val a = Appearance.read({ stored[it] }, { null })
        assertEquals(SurfaceStyle.WARM, a.light)
        assertEquals(SurfaceStyle.DARK, a.dark)
    }

    @Test fun `the summary names only what changed`() {
        val a = Appearance(corners = Corners.SHARP, font = FontChoice.PLAIN, haptics = false)
        assertEquals(listOf("Sharp corners", "Plain font", "No haptics"), a.changes())
    }
}

class AppearanceTrackerTest {
    @Test fun `tracker changes are named in the summary, first`() {
        val a = Appearance(tracker = Tracker.NUMBER, headline = Headline.LEFT, macros = MacroStyle.BAR, extras = false, corners = Corners.SOFT)
        assertEquals(listOf("Big number tracker", "Counts down", "Macro bar", "No fibre row", "Soft corners"), a.changes())
        assertEquals(listOf("Macros hidden", "No protein track"), Appearance(macros = MacroStyle.HIDDEN, proteinTrack = false).changes())
    }

    @Test fun `bars, calculator, rings and thali draw their own macros, ring, big number and timeline don't`() {
        assertEquals(setOf(Tracker.BARS, Tracker.CALCULATOR, Tracker.CONCENTRIC, Tracker.PLATE), Tracker.entries.filter { it.macros }.toSet())
    }
}
