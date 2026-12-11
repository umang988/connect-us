package com.connectus.app

import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        applySystemBars()
        super.onCreate(savedInstanceState)
        setContent {
            val version by Graph.prefs.changes.collectAsStateWithLifecycle()
            val palette = remember(version) { Palette.of(Graph.prefs.paletteId) }
            ConnectUsTheme(palette) { AppRoot(this) }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                Graph.prefs.changes.collect {
                    applyScreenshotBlock()
                    if (Graph.prefs.isPaired) LinkService.start(this@MainActivity)
                }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // The manifest lets this activity handle uiMode itself, so switching between dark and
        // light doesn't recreate it: apply the bar style again, or the icons keep the old colour.
        applySystemBars()
    }

    /** Light pages in light mode need dark status bar icons, so follow the system setting. */
    private fun applySystemBars() = enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
    )

    private fun applyScreenshotBlock() {
        if (Graph.prefs.blockScreenshots) {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}
