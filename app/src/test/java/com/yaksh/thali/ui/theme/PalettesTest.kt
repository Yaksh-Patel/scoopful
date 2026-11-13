package com.yaksh.thali.ui.theme

import androidx.compose.ui.graphics.Color
import com.yaksh.thali.Appearance
import com.yaksh.thali.Palette
import com.yaksh.thali.SurfaceStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** The generated colour tables (chunk 39) against what shipped before them, and the wallpaper's snap. */
class PalettesTest {

    /** Chunk 11's hand-written tokens, as they were until chunk 39: today's look must not move a shade. */
    private val before = mapOf(
        false to ThaliColors(
            surface = Color(0xFFFAF8F4), surfaceRaised = Color(0xFFF1EDE6), surfaceEdge = Color(0xFFE6E1D8),
            textPrimary = Color(0xFF1C1A17), textSecondary = Color(0xFF625D55), accent = Color(0xFFB06900),
            accentText = Color(0xFF8F5200), accentFill = Color(0xFFFFA424), onAccentFill = Color(0xFF1C1A17),
            accentDim = Color(0xFFE08C00), accentWash = Color(0xFFFBE7C6), error = Color(0xFFB3261E),
            protein = Color(0xFF6250D6), carbs = Color(0xFF006300), fat = Color(0xFFD55181), dark = false,
        ),
        true to ThaliColors(
            surface = Color(0xFF0B0B0D), surfaceRaised = Color(0xFF16161A), surfaceEdge = Color(0xFF26262C),
            textPrimary = Color(0xFFF2F0EC), textSecondary = Color(0xFF9A9790), accent = Color(0xFFFFA424),
            accentText = Color(0xFFFFA424), accentFill = Color(0xFFFFA424), onAccentFill = Color(0xFF0B0B0D),
            accentDim = Color(0xFFC97A12), accentWash = Color(0xFF2A1E0C), error = Color(0xFFFF6B6B),
            protein = Color(0xFF9085E9), carbs = Color(0xFF008300), fat = Color(0xFFD55181), dark = true,
        ),
    )

    @Test fun `today's look is exactly the colours that shipped`() {
        assertEquals(before[false], LightThali)
        assertEquals(before[true], DarkThali)
        assertEquals(before[false], Appearance().colors(dark = false, wallpaper = null))
        assertEquals(before[true], Appearance().colors(dark = true, wallpaper = null))
    }

    @Test fun `every palette, surface and contrast builds, macros fixed, high contrast has no tinted wash`() {
        for (p in Palette.entries) for (s in SurfaceStyle.entries) for (high in listOf(false, true)) {
            val c = thaliColors(p, s, high)
            assertEquals(s.dark, c.dark)
            assertEquals(before[s.dark]!!.protein, c.protein)
            assertEquals(before[s.dark]!!.carbs, c.carbs)
            if (high) assertEquals(c.surfaceEdge, c.accentWash)
        }
    }

    @Test fun `the wallpaper only counts while matched`() {
        val a = Appearance(palette = Palette.NEEL)
        assertEquals(thaliColors(Palette.NEEL, SurfaceStyle.WARM, false), a.colors(false, wallpaper = Palette.GERU))
        assertEquals(thaliColors(Palette.GERU, SurfaceStyle.WARM, false), a.copy(matchWallpaper = true).colors(false, Palette.GERU))
        // Matched but no colour to read (a live wallpaper, old Android): the chosen palette.
        assertEquals(thaliColors(Palette.NEEL, SurfaceStyle.WARM, false), a.copy(matchWallpaper = true).colors(false, null))
    }

    @Test fun `a wallpaper snaps to the nearest palette, greys to Mono`() {
        assertEquals(Palette.MONO, Wallpaper.snap(0xFF808080.toInt()))
        assertEquals(Palette.MONO, Wallpaper.snap(0xFF2A2C30.toInt()))
        assertEquals(Palette.NEEL, Wallpaper.snap(0xFF2060E0.toInt()))     // blue sky
        assertEquals(Palette.NEEL, Wallpaper.snap(0xFF7040C0.toInt()))     // violet: blue is nearer than clay
        assertEquals(Palette.SAFFRON, Wallpaper.snap(0xFFFF8800.toInt()))
        assertEquals(Palette.HALDI, Wallpaper.snap(0xFFFFD000.toInt()))
        assertEquals(Palette.GERU, Wallpaper.snap(0xFFC0402A.toInt()))     // brick red
        assertNotEquals(Palette.MONO, Wallpaper.snap(0xFF2E8B57.toInt()))  // green has a colour, just not ours
    }
}
