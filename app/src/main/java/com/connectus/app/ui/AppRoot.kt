package com.connectus.app.ui

import android.app.KeyguardManager
import android.content.ActivityNotFoundException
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.connectus.app.BuildConfig
import com.connectus.app.Engine
import com.connectus.app.Graph
import com.connectus.app.core.AppForeground
import com.connectus.app.ui.chat.ChatScreen
import com.connectus.app.ui.common.AccentButton
import com.connectus.app.ui.common.IconTile
import com.connectus.app.ui.common.toast
import com.connectus.app.update.installIntent
import com.connectus.app.ui.theme.LocalChatColors
import com.connectus.app.ui.theme.page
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
    if (BuildConfig.SELF_UPDATE) InstallDownloadedUpdate(activity)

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

/**
 * Settings › About › updates: a downloaded update goes straight to Android's installer, which asks before replacing
 * the app. Runs on any screen once unlocked, and waits while the app is in the background.
 */
@Composable
private fun InstallDownloadedUpdate(activity: FragmentActivity) {
    val updates = Graph.updates
    val apk by updates.install.collectAsStateWithLifecycle()
    LaunchedEffect(apk) {
        val file = apk ?: return@LaunchedEffect
        try {
            activity.startActivity(installIntent(activity, file))
        } catch (_: ActivityNotFoundException) {
            activity.toast("No app on this phone can install updates")
        }
        updates.installerOpened()
    }
}

@Composable
private fun Erasing() {
    BackHandler { /* finish erasing first */ }
    val c = LocalChatColors.current
    Column(
        Modifier.fillMaxSize().page(c),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(color = c.primary)
        Spacer(Modifier.height(20.dp))
        Text("Erasing…", color = c.text, fontSize = 17.sp)
    }
}

@Composable
private fun LockScreen(activity: FragmentActivity) {
    LaunchedEffect(Unit) { promptUnlock(activity) }
    val c = LocalChatColors.current
    Column(
        Modifier
            .fillMaxSize()
            .page(c)
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconTile(Icons.Default.Lock, size = 88.dp, shape = RoundedCornerShape(28.dp))
        Spacer(Modifier.height(20.dp))
        Text("Connect Us is locked", color = c.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(28.dp))
        AccentButton("Unlock", onClick = { promptUnlock(activity) }, modifier = Modifier.widthIn(min = 180.dp))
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
