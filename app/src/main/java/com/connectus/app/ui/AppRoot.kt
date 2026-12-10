package com.connectus.app.ui

import android.app.KeyguardManager
import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connectus.app.Engine
import com.connectus.app.Graph
import com.connectus.app.core.AppForeground
import com.connectus.app.ui.chat.ChatScreen
import com.connectus.app.ui.media.ImageViewer
import com.connectus.app.ui.onboarding.OnboardingScreen
import com.connectus.app.ui.settings.SettingsScreen

sealed interface Screen {
    data object Chat : Screen
    data object Settings : Screen
    data class Image(val path: String) : Screen
}

@Composable
fun AppRoot(activity: FragmentActivity) {
    val version by Graph.prefs.changes.collectAsStateWithLifecycle()
    val paired = remember(version) { Graph.prefs.isPaired }
    val appLock = remember(version) { Graph.prefs.appLock }
    val locked by AppForeground.locked.collectAsStateWithLifecycle()
    val erasing by Engine.erasing.collectAsStateWithLifecycle()

    if (erasing) {
        Erasing()
        return
    }
    if (!paired) {
        OnboardingScreen()
        return
    }
    if (appLock && locked) {
        LockScreen(activity)
        return
    }

    val stack = remember { mutableStateListOf<Screen>(Screen.Chat) }
    BackHandler(enabled = stack.size > 1) { stack.removeAt(stack.lastIndex) }
    when (val screen = stack.last()) {
        Screen.Chat -> ChatScreen(
            onOpenSettings = { stack.add(Screen.Settings) },
            onOpenImage = { stack.add(Screen.Image(it)) },
        )
        Screen.Settings -> SettingsScreen(onBack = { stack.removeAt(stack.lastIndex) })
        is Screen.Image -> ImageViewer(screen.path, onBack = { stack.removeAt(stack.lastIndex) })
    }
}

@Composable
private fun Erasing() {
    BackHandler { /* finish erasing first */ }
    Column(
        Modifier.fillMaxSize().background(Color(0xFF0B141A)),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(color = Color(0xFF00A884))
        Spacer(Modifier.height(20.dp))
        Text("Erasing…", color = Color.White, fontSize = 17.sp)
    }
}

@Composable
private fun LockScreen(activity: FragmentActivity) {
    LaunchedEffect(Unit) { promptUnlock(activity) }
    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF0B141A))
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Default.Lock, null, tint = Color(0xFF00A884), modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(16.dp))
        Text("Connect Us is locked", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = { promptUnlock(activity) },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00A884)),
        ) { Text("Unlock") }
    }
}

fun promptUnlock(activity: FragmentActivity) {
    val keyguard = activity.getSystemService(KeyguardManager::class.java)
    if (!keyguard.isDeviceSecure) {
        // No screen lock on this phone: nothing to verify against.
        AppForeground.unlock()
        return
    }
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle("Unlock Connect Us")
        .setSubtitle("Use your fingerprint, face or screen lock")
        .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
        .build()
    BiometricPrompt(
        activity,
        ContextCompat.getMainExecutor(activity),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                AppForeground.unlock()
            }
        },
    ).authenticate(info)
}
