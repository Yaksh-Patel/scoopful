package com.yaksh.thali.ui.theme

import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.yaksh.thali.Palette
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.hypot
import kotlin.math.pow

/**
 * Match wallpaper (chunk 39): the wallpaper's main colour, snapped to the nearest palette rather than used raw. A raw
 * wallpaper colour can fail contrast or look like a macro; every palette has been checked (tools/palette_check.py).
 */
object Wallpaper {
    /** Wallpaper colours exist from Android 8.1 (API 27). */
    val supported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1

    /** Below this OKLCH chroma a colour reads as grey: Mono. */
    private const val GREY = 0.04

    /** The palette nearest an ARGB colour: Mono for greys, else the palette whose fill hue is closest. */
    fun snap(argb: Int): Palette {
        val (chroma, hue) = chromaHue(argb)
        if (chroma < GREY) return Palette.MONO
        return PALETTE_HUES.entries.filter { it.value != null }.minBy { (_, h) -> abs(hue - h!!).let { minOf(it, 360 - it) } }.key
    }

    /** The snapped wallpaper palette, or null where there is none (old Android, a live wallpaper with no colours). */
    fun palette(context: Context): Palette? {
        if (!supported) return null
        val colors = runCatching { WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }.getOrNull()
        return colors?.primaryColor?.toArgb()?.let(::snap)
    }

    /** OKLCH chroma and hue (degrees) of an ARGB colour (Björn Ottosson's OKLab, as in tools/palette_check.py). */
    internal fun chromaHue(argb: Int): Pair<Double, Double> {
        fun lin(c: Int) = (c / 255.0).let { if (it <= 0.04045) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        val r = lin(argb shr 16 and 0xFF)
        val g = lin(argb shr 8 and 0xFF)
        val b = lin(argb and 0xFF)
        val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
        val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
        val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
        val a = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s
        val bb = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s
        return hypot(a, bb) to (Math.toDegrees(atan2(bb, a)) + 360) % 360
    }
}

/** The wallpaper's palette while [enabled], following wallpaper changes; null when off or unknown. */
@Composable
internal fun rememberWallpaperPalette(enabled: Boolean): Palette? {
    val context = LocalContext.current
    var palette by remember(enabled) { mutableStateOf(if (enabled) Wallpaper.palette(context) else null) }
    DisposableEffect(enabled, context) {
        if (!enabled || !Wallpaper.supported) return@DisposableEffect onDispose { }
        val manager = WallpaperManager.getInstance(context)
        val listener = WallpaperManager.OnColorsChangedListener { _, which ->
            if (which and WallpaperManager.FLAG_SYSTEM != 0) palette = Wallpaper.palette(context)
        }
        manager.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper()))
        onDispose { manager.removeOnColorsChangedListener(listener) }
    }
    return palette
}
