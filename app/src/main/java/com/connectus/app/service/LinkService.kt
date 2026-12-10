package com.connectus.app.service

import android.Manifest
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.RemoteInput
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.connectus.app.Engine
import com.connectus.app.Graph

/**
 * Keeps the app alive in the background (like any calling app) so the partner can reach
 * this phone at any time. It holds no data; it just keeps the doorbell connection open.
 */
class LinkService : Service() {

    override fun onCreate() {
        super.onCreate()
        instance = this
        updateForeground()
        Engine.start()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Graph.prefs.isPaired) {
            stopSelf()
            return START_NOT_STICKY
        }
        updateForeground()
        Engine.start()
        return START_STICKY
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun granted(p: String) =
        ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    fun updateForeground() {
        val ui = Graph.calls.ui.value
        val n = if (ui.inCall) Graph.notifier.callNotification(ui) else Graph.notifier.serviceNotification()
        val base = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING else 0
        var type = base
        if (ui.inCall && Build.VERSION.SDK_INT >= 30) {
            if (granted(Manifest.permission.RECORD_AUDIO)) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            if (ui.video && granted(Manifest.permission.CAMERA)) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
        }
        try {
            ServiceCompat.startForeground(this, Notifier.ID_SERVICE, n, type)
        } catch (e: Exception) {
            Log.w(TAG, "startForeground($type) refused: ${e.message}")
            runCatching { ServiceCompat.startForeground(this, Notifier.ID_SERVICE, n, base) }
        }
    }

    companion object {
        private const val TAG = "LinkService"
        @Volatile private var instance: LinkService? = null
        private val main = Handler(Looper.getMainLooper())

        fun start(context: Context) {
            if (!Graph.prefs.isPaired) return
            try {
                ContextCompat.startForegroundService(context, Intent(context, LinkService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "could not start service: ${e.message}")
                Engine.start()
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, LinkService::class.java))
        }

        /** Swap between the quiet "connected" notification and the call notification. */
        fun refresh() {
            main.post { instance?.updateForeground() }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            LinkService.start(context)
        }
    }
}

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_DECLINE -> Graph.calls.decline()
            ACTION_HANGUP -> Graph.calls.hangup()
            ACTION_MARK_READ -> Graph.chat.markSeen()
            ACTION_REPLY -> {
                val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_REPLY)?.toString()
                if (!text.isNullOrBlank()) {
                    Engine.start()
                    Graph.chat.sendText(text)
                    Graph.chat.markSeen()
                }
            }
        }
    }

    companion object {
        const val ACTION_DECLINE = "com.connectus.app.DECLINE"
        const val ACTION_HANGUP = "com.connectus.app.HANGUP"
        const val ACTION_REPLY = "com.connectus.app.REPLY"
        const val ACTION_MARK_READ = "com.connectus.app.MARK_READ"
        const val KEY_REPLY = "reply"
    }
}
