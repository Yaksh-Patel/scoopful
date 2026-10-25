package com.yaksh.thali.ui

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

/**
 * The system's "Remove animations" (Accessibility), which sets the animator duration scale to 0.
 * Compose already reads that scale for its own animations, so springs, tweens and the shared
 * transitions snap to their end by themselves. This is for what it can't see: endless loops
 * (shimmer, steam) and sequences timed with `delay` (the onboarding demo), which show their
 * resting state instead.
 */
val LocalReduceMotion = staticCompositionLocalOf { false }

/** Reads the setting and follows changes to it while the screen is up. Provided once, in MainActivity. */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    var off by remember { mutableStateOf(animationsOff(context)) }
    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { off = animationsOff(context) }
        }
        val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
        context.contentResolver.registerContentObserver(uri, false, observer)
        off = animationsOff(context)
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    return off
}

private fun animationsOff(context: Context) =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
