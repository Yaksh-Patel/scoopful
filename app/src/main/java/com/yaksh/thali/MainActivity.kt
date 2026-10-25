package com.yaksh.thali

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
import androidx.compose.ui.Modifier
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yaksh.thali.ui.theme.ThaliTheme
import com.yaksh.thali.ui.theme.isDark
import com.yaksh.thali.ui.ThaliApp
import com.yaksh.thali.ui.LocalReduceMotion
import com.yaksh.thali.ui.rememberReduceMotion
import com.yaksh.thali.ui.onboarding.OnboardingScreen
import com.yaksh.thali.ui.theme.Thali

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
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
            ThaliTheme(dark) {
                CompositionLocalProvider(LocalReduceMotion provides rememberReduceMotion()) {
                    // Null while settings load (a few ms): a plain surface, so neither screen flashes.
                    Crossfade(onboarding, label = "first run") { first ->
                        when (first) {
                            null -> Box(Modifier.fillMaxSize().background(Thali.surface))
                            true -> OnboardingScreen()
                            false -> ThaliApp()
                        }
                    }
                }
            }
        }
    }
}
