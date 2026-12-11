package com.connectus.app.ui.call

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.connectus.app.Graph
import com.connectus.app.rtc.CallManager
import com.connectus.app.ui.theme.ConnectUsTheme
import com.connectus.app.ui.theme.Palette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class CallActivity : ComponentActivity() {
    private val inPip = mutableStateOf(false)
    private var seenCall = false

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (granted(Manifest.permission.RECORD_AUDIO)) {
            Graph.calls.accept()
        } else {
            Toast.makeText(this, "Calls need microphone permission", Toast.LENGTH_LONG).show()
            Graph.calls.decline()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Graph.prefs.blockScreenshots) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        setContent {
            ConnectUsTheme(Palette.of(Graph.prefs.paletteId), darkTheme = true) {
                CallScreen(
                    inPip = inPip.value,
                    onAccept = ::acceptWithPermissions,
                    onDecline = { Graph.calls.decline() },
                )
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                Graph.calls.ui.collect { ui ->
                    if (ui.phase != CallManager.Phase.IDLE) seenCall = true
                    else if (seenCall) finishAndRemoveTask()
                }
            }
        }
        lifecycleScope.launch {
            // Opened from a stale notification with no call going on.
            delay(2_500)
            if (!seenCall && Graph.calls.ui.value.phase == CallManager.Phase.IDLE) finishAndRemoveTask()
        }
        handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        if (intent?.action == ACTION_ACCEPT) acceptWithPermissions()
    }

    private fun granted(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    private fun acceptWithPermissions() {
        val needed = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Graph.calls.ui.value.video) add(Manifest.permission.CAMERA)
        }.filterNot { granted(it) }
        if (needed.isEmpty()) Graph.calls.accept() else permissions.launch(needed.toTypedArray())
    }

    private fun canPip(): Boolean {
        val ui = Graph.calls.ui.value
        return ui.video && (ui.phase == CallManager.Phase.ACTIVE || ui.phase == CallManager.Phase.RECONNECTING ||
            ui.phase == CallManager.Phase.CONNECTING) &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    private fun enterPip() {
        runCatching {
            enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(9, 16)).build())
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (canPip()) enterPip()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (canPip()) enterPip() else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip.value = isInPictureInPictureMode
    }

    companion object {
        const val ACTION_ACCEPT = "com.connectus.app.ACCEPT_CALL"
        const val ACTION_SHOW = "com.connectus.app.SHOW_CALL"
    }
}
