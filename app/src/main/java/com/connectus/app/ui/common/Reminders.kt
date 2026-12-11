package com.connectus.app.ui.common

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

/**
 * Something the phone doesn't allow yet that makes messages or calls less reliable. The chat shows a card for the
 * first one that applies. Closing a card (✕ or a swipe) hides that reminder for good; Settings shows whether each
 * one is allowed, opens the phone's own setting for it, and can bring hidden cards back.
 *
 * [id] is stored in [com.connectus.app.core.Prefs.hiddenReminders]: don't change it.
 */
enum class Reminder(val id: String, val label: String, val settingsSection: String) {
    Notifications("notifications", "Notifications", "Reliability"),
    FullScreen("full_screen", "Full-screen call alerts", "Reliability"),
    Background("battery", "Background activity", "Reliability"),
    Relay("relay", "TURN relay", "Calls");

    companion object {
        fun of(id: String): Reminder? = entries.firstOrNull { it.id == id }
    }
}

/** What the phone lets Connect Us do. Read it again on resume: it can change in the phone's settings. */
object PhoneAccess {
    fun notifications(ctx: Context): Boolean = NotificationManagerCompat.from(ctx).areNotificationsEnabled()

    /** Android 14 and later ask before an app may ring with a full-screen call screen. */
    fun fullScreenAlerts(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 34 || ctx.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    fun background(ctx: Context): Boolean =
        ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)

    fun openNotifications(ctx: Context) {
        runCatching {
            ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
        }
    }

    fun openFullScreenAlerts(ctx: Context) {
        if (Build.VERSION.SDK_INT < 34) return
        runCatching {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${ctx.packageName}")))
        }
    }

    /** Asks the phone to allow it; once allowed, opens the phone's list where it can be turned back off. */
    fun openBackground(ctx: Context) {
        runCatching {
            ctx.startActivity(
                if (background(ctx)) Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                else Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))
            )
        }
    }
}
