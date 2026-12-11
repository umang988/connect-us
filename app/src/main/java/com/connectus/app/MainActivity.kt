package com.connectus.app

import android.app.UiModeManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.connectus.app.service.LinkService
import com.connectus.app.ui.AppRoot
import com.connectus.app.ui.theme.ConnectUsTheme
import com.connectus.app.ui.theme.Palette
import com.connectus.app.ui.theme.ThemeMode
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        applySystemBars(ThemeMode.of(Graph.prefs.themeModeId).isDark(systemDark))
        super.onCreate(savedInstanceState)
        setContent {
            val version by Graph.prefs.changes.collectAsStateWithLifecycle()
            val palette = remember(version) { Palette.of(Graph.prefs.paletteId) }
            val mode = remember(version) { ThemeMode.of(Graph.prefs.themeModeId) }
            // The manifest lets this activity handle uiMode itself, so the phone switching between dark and
            // light lands here as a new configuration rather than a new activity.
            val dark = mode.isDark(isSystemInDarkTheme())
            LaunchedEffect(dark) { applySystemBars(dark) }
            ConnectUsTheme(palette, dark) { AppRoot(this) }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                Graph.prefs.changes.collect {
                    applyScreenshotBlock()
                    applyNightMode(ThemeMode.of(Graph.prefs.themeModeId))
                    if (Graph.prefs.isPaired) LinkService.start(this@MainActivity)
                }
            }
        }
    }

    /** Light pages need dark status bar icons, so match the light or dark picked in Settings. */
    private fun applySystemBars(dark: Boolean) = enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
        navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
    )

    /**
     * Android 12 and later keep a light or dark choice for each app and paint the launch splash with it.
     * Pass ours on, or a phone in dark mode would open a light-mode choice on a dark splash and then flip.
     */
    private fun applyNightMode(mode: ThemeMode) {
        if (Build.VERSION.SDK_INT < 31 || mode == appliedNightMode) return
        appliedNightMode = mode
        getSystemService(UiModeManager::class.java)?.setApplicationNightMode(
            when (mode) {
                ThemeMode.System -> UiModeManager.MODE_NIGHT_AUTO
                ThemeMode.Light -> UiModeManager.MODE_NIGHT_NO
                ThemeMode.Dark -> UiModeManager.MODE_NIGHT_YES
            }
        )
    }

    private fun applyScreenshotBlock() {
        if (Graph.prefs.blockScreenshots) {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private companion object {
        /** What this process last told the system, so settings changes that aren't the theme skip the call. */
        var appliedNightMode: ThemeMode? = null
    }
}
