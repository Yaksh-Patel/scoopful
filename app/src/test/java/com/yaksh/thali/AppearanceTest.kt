package com.yaksh.thali

import com.yaksh.thali.Headline
import com.yaksh.thali.Preset
import com.yaksh.thali.TodayCard
import com.yaksh.thali.TodayLayout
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
                today = TodayLayout(listOf(TodayCard.NEXT, TodayCard.MEALS, TodayCard.HERO, TodayCard.WATER), setOf(TodayCard.WATER)),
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
        // Look knobs first, then what's shown.
        assertEquals(listOf("Big number tracker", "Soft corners", "Counts down", "Macro bar", "No fibre row"), a.changes())
        assertEquals(listOf("Macros hidden", "No protein track"), Appearance(macros = MacroStyle.HIDDEN, proteinTrack = false).changes())
    }

    @Test fun `bars, calculator, rings and thali draw their own macros, ring, big number and timeline don't`() {
        assertEquals(setOf(Tracker.BARS, Tracker.CALCULATOR, Tracker.CONCENTRIC, Tracker.PLATE), Tracker.entries.filter { it.macros }.toSet())
    }
}

class LooksTest {
    @Test fun `the defaults are the Thali look, and say nothing`() {
        assertEquals(Preset.THALI, Appearance().preset)
        assertEquals(Appearance(), Preset.THALI.applyTo(Appearance()))
    }

    @Test fun `each look is recognised as itself, and one changed knob makes it Custom`() {
        Preset.entries.forEach { p -> assertEquals(p, p.applyTo(Appearance()).preset) }
        val minimal = Preset.MINIMAL.applyTo(Appearance())
        assertEquals(null, minimal.copy(corners = Corners.ROUND).preset)
        assertEquals(listOf("Minimal look"), minimal.changes())
    }

    @Test fun `a look keeps what's personal`() {
        val mine = Appearance(highContrast = true, motion = MotionChoice.CALM, haptics = false, headline = Headline.LEFT,
            macros = MacroStyle.BAR, today = TodayLayout().showing(TodayCard.WATER, false))
        val data = Preset.DATA.applyTo(mine)
        assertEquals(Preset.DATA, data.preset)
        assertEquals(mine.copy(tracker = data.tracker, palette = data.palette, light = data.light, dark = data.dark, corners = data.corners,
            cards = data.cards, buttons = data.buttons, density = data.density, font = data.font), data)
        assertEquals(listOf("Data look", "Counts down", "Macro bar", "High contrast", "Calm motion", "No haptics", "Today rearranged"), data.changes())
    }

    @Test fun `picking a look turns Match wallpaper off`() {
        assertEquals(false, Preset.PLATE.applyTo(Appearance(matchWallpaper = true)).matchWallpaper)
    }

    @Test fun `no two looks are the same`() {
        assertEquals(Preset.entries.size, Preset.entries.map { it.applyTo(Appearance()) }.toSet().size)
    }
}

class TodayLayoutTest {
    @Test fun `it reads back what it wrote`() {
        val l = TodayLayout().moved(TodayCard.NEXT, 0).showing(TodayCard.WATER, false)
        assertEquals("NEXT,HERO,-WATER,MEALS", l.encode())
        assertEquals(l, TodayLayout.decode(l.encode()))
        assertEquals(listOf(TodayCard.NEXT, TodayCard.HERO, TodayCard.MEALS), l.shown)
    }

    @Test fun `reading forgives unknown cards, repeats and missing ones, and never hides the meals`() {
        val l = TodayLayout.decode("WATER, STREAK ,-MEALS,WATER")
        assertEquals(listOf(TodayCard.WATER, TodayCard.MEALS, TodayCard.HERO, TodayCard.NEXT), l.order)
        assertEquals(emptySet<TodayCard>(), l.hidden)
        assertEquals(TodayLayout(), TodayLayout.decode(null))
        assertEquals(TodayLayout(), TodayLayout.decode(""))
    }

    @Test fun `the meal list can't be hidden, and moving clamps to the ends`() {
        assertEquals(TodayLayout(), TodayLayout().showing(TodayCard.MEALS, false))
        assertEquals(TodayCard.HERO, TodayLayout().moved(TodayCard.HERO, 99).order.last())
        assertEquals(TodayCard.MEALS, TodayLayout().moved(TodayCard.MEALS, -3).order.first())
    }
}
