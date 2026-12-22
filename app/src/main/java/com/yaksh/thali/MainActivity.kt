package com.yaksh.thali

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yaksh.thali.ui.theme.ThaliTheme
import com.yaksh.thali.ui.theme.isDark
import com.yaksh.thali.ui.ThaliApp
import com.yaksh.thali.ui.LocalReduceMotion
import com.yaksh.thali.ui.Motion
import com.yaksh.thali.ui.rememberReduceMotion
import com.yaksh.thali.ui.onboarding.OnboardingScreen
import com.yaksh.thali.ui.theme.Thali
import com.yaksh.thali.widget.WidgetAction
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    /** A home-screen widget button that opened (or reopened) the app; ThaliApp acts on it once. */
    private val widgetAction = MutableStateFlow<WidgetAction?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        WidgetAction.of(intent.getStringExtra(WidgetAction.EXTRA))?.let { widgetAction.value = it }
    }

    /** Back to the app, perhaps after 04:00: the home-screen widget catches up (skipped in a cold start). */
    override fun onResume() {
        super.onResume()
        AppGraph.get(this).refreshWidget()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Not again after a rotation or process restore: the intent is the same one.
        if (savedInstanceState == null) widgetAction.value = WidgetAction.of(intent.getStringExtra(WidgetAction.EXTRA))
        val settings = AppGraph.get(this).settings
        setContent {
            val choice by settings.theme.collectAsStateWithLifecycle()
            val dark = isDark(choice)
            // Status- and nav-bar icons follow the app's theme, not the phone's.
            DisposableEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose { }
            }
            val onboarding by settings.onboarding.collectAsStateWithLifecycle()
            val look by settings.appearance.collectAsStateWithLifecycle()
            val calm = look.motion == MotionChoice.CALM
            SideEffect { Motion.calm = calm }
            ThaliTheme(dark, look) {
                // Calm also stops the loops (steam, shimmer) that the phone's Remove animations stops.
                CompositionLocalProvider(LocalReduceMotion provides (rememberReduceMotion() || calm)) {
                    // Null while settings load (a few ms): a plain surface, so neither screen flashes.
                    Crossfade(onboarding, label = "first run") { first ->
                        when (first) {
                            null -> Box(Modifier.fillMaxSize().background(Thali.surface))
                            true -> OnboardingScreen()
                            false -> {
                                val action by widgetAction.collectAsStateWithLifecycle()
                                ThaliApp(action, onWidgetAction = { widgetAction.value = null })
                            }
                        }
                    }
                }
            }
        }
    }
}
