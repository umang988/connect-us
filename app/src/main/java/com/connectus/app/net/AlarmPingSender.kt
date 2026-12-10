package com.connectus.app.net

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import org.eclipse.paho.client.mqttv3.IMqttActionListener
import org.eclipse.paho.client.mqttv3.IMqttToken
import org.eclipse.paho.client.mqttv3.MqttPingSender
import org.eclipse.paho.client.mqttv3.internal.ClientComms

/**
 * MQTT keep-alive driven by AlarmManager instead of a Java timer, so the doorbell
 * connection keeps pinging (and stays reachable for calls) while the phone dozes.
 */
class AlarmPingSender(context: Context) : MqttPingSender {
    private val ctx = context.applicationContext
    private val alarmManager = ctx.getSystemService(AlarmManager::class.java)
    private val wakeLock = ctx.getSystemService(PowerManager::class.java)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "connectus:mqtt-ping")
        .apply { setReferenceCounted(false) }
    private val action = "${ctx.packageName}.MQTT_PING.${System.identityHashCode(this)}"

    @Volatile private var comms: ClientComms? = null
    private var receiver: BroadcastReceiver? = null
    private var pending: PendingIntent? = null

    override fun init(comms: ClientComms) {
        this.comms = comms
    }

    override fun start() {
        val r = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) = ping()
        }
        ContextCompat.registerReceiver(ctx, r, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
        receiver = r
        pending = PendingIntent.getBroadcast(
            ctx, 0, Intent(action).setPackage(ctx.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        comms?.let { schedule(it.keepAlive) }
    }

    override fun stop() {
        pending?.let { alarmManager.cancel(it) }
        receiver?.let { runCatching { ctx.unregisterReceiver(it) } }
        receiver = null
        if (wakeLock.isHeld) wakeLock.release()
    }

    override fun schedule(delayInMilliseconds: Long) {
        val p = pending ?: return
        val at = SystemClock.elapsedRealtime() + delayInMilliseconds
        try {
            if (Build.VERSION.SDK_INT >= 31 && !alarmManager.canScheduleExactAlarms()) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, p)
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, p)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, p)
        }
    }

    private fun ping() {
        val c = comms ?: return
        wakeLock.acquire(15_000)
        val token = try {
            c.checkForActivity(object : IMqttActionListener {
                override fun onSuccess(asyncActionToken: IMqttToken?) = release()
                override fun onFailure(asyncActionToken: IMqttToken?, exception: Throwable?) = release()
            })
        } catch (_: Exception) {
            null
        }
        if (token == null) release()
    }

    private fun release() {
        if (wakeLock.isHeld) wakeLock.release()
    }
}
