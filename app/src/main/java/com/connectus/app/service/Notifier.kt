package com.connectus.app.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import com.connectus.app.MainActivity
import com.connectus.app.R
import com.connectus.app.core.Prefs
import com.connectus.app.data.Kind
import com.connectus.app.data.MessageEntity
import com.connectus.app.rtc.CallManager
import com.connectus.app.ui.call.CallActivity

class Notifier(context: Context, private val prefs: Prefs) {
    private val ctx = context.applicationContext
    private val nm = NotificationManagerCompat.from(ctx)

    fun createChannels() {
        val manager = ctx.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(CH_SERVICE, "Background connection", NotificationManager.IMPORTANCE_MIN).apply {
                    description = "The always-on notification. You can turn it off: messages and calls still arrive."
                    setShowBadge(false)
                },
                NotificationChannel(CH_MESSAGES, "Messages", NotificationManager.IMPORTANCE_HIGH).apply {
                    enableVibration(true)
                },
                NotificationChannel(CH_INCOMING, "Incoming calls", NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(null, null) // the app plays your ringtone itself
                    enableVibration(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
                NotificationChannel(CH_ONGOING, "Ongoing calls", NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                },
                NotificationChannel(CH_MISSED, "Missed calls", NotificationManager.IMPORTANCE_DEFAULT),
            )
        )
    }

    private fun canNotify(): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun post(id: Int, n: Notification) {
        if (!canNotify()) return
        try {
            nm.notify(id, n)
        } catch (_: SecurityException) {
        }
    }

    private fun partner(): Person {
        val b = Person.Builder().setName(prefs.partnerDisplayName).setKey("partner").setImportant(true)
        partnerBitmap()?.let { b.setIcon(IconCompat.createWithBitmap(it)) }
        return b.build()
    }

    private fun partnerBitmap(): Bitmap? = prefs.partnerPhotoPath?.let { path ->
        runCatching {
            val o = BitmapFactory.Options().apply { inSampleSize = 4 }
            BitmapFactory.decodeFile(path, o)
        }.getOrNull()
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        ctx, 10, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun openCall(accept: Boolean = false): PendingIntent = PendingIntent.getActivity(
        ctx, if (accept) 21 else 20,
        Intent(ctx, CallActivity::class.java)
            .setAction(if (accept) CallActivity.ACTION_ACCEPT else CallActivity.ACTION_SHOW)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun action(action: String, code: Int, mutable: Boolean = false): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, code,
            Intent(ctx, NotificationActionReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or
                (if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE)
        )

    // ------------------------------------------------------------------ service / calls

    /**
     * The always-on notification Android requires while we stay reachable in the background.
     * Deliberately discreet: no partner name, and never shown on the lock screen. Users can hide
     * it completely by turning off its channel (see [isServiceNotificationHidden]); the service
     * keeps running either way.
     */
    fun serviceNotification(): Notification =
        NotificationCompat.Builder(ctx, CH_SERVICE)
            .setSmallIcon(R.drawable.ic_stat_heart)
            .setContentTitle("Running in the background")
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openApp())
            .build()

    /** True when the user has hidden the always-on notification (or all notifications). */
    fun isServiceNotificationHidden(): Boolean {
        if (!nm.areNotificationsEnabled()) return true
        val channel = ctx.getSystemService(NotificationManager::class.java).getNotificationChannel(CH_SERVICE)
        return channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE
    }

    /** Opens the system screen with the on/off switch for just the always-on notification. */
    fun serviceChannelSettingsIntent(): Intent =
        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, CH_SERVICE)

    fun callNotification(ui: CallManager.Ui): Notification {
        val text = when (ui.phase) {
            CallManager.Phase.OUTGOING -> if (ui.ringing) "Ringing…" else "Calling…"
            CallManager.Phase.CONNECTING -> "Connecting…"
            CallManager.Phase.RECONNECTING -> "Reconnecting…"
            else -> if (ui.video) "Ongoing video call" else "Ongoing voice call"
        }
        val b = NotificationCompat.Builder(ctx, CH_ONGOING)
            .setSmallIcon(R.drawable.ic_stat_heart)
            .setContentTitle(prefs.partnerDisplayName)
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setContentIntent(openCall())
            .setStyle(NotificationCompat.CallStyle.forOngoingCall(partner(), action(NotificationActionReceiver.ACTION_HANGUP, 31)))
        if (ui.connectedAt > 0) b.setUsesChronometer(true).setWhen(ui.connectedAt).setShowWhen(true)
        return b.build()
    }

    fun showIncomingCall(video: Boolean) {
        val n = NotificationCompat.Builder(ctx, CH_INCOMING)
            .setSmallIcon(R.drawable.ic_stat_heart)
            .setContentTitle(prefs.partnerDisplayName)
            .setContentText(if (video) "Incoming video call" else "Incoming voice call")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setOngoing(true)
            .setAutoCancel(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setTimeoutAfter(60_000)
            .setContentIntent(openCall())
            .setFullScreenIntent(openCall(), true)
            .setStyle(
                NotificationCompat.CallStyle.forIncomingCall(
                    partner(),
                    action(NotificationActionReceiver.ACTION_DECLINE, 30),
                    openCall(accept = true),
                ).setIsVideo(video)
            )
            .build()
        post(ID_INCOMING, n)
    }

    fun cancelIncomingCall() = nm.cancel(ID_INCOMING)

    fun showMissedCall(video: Boolean) {
        val n = NotificationCompat.Builder(ctx, CH_MISSED)
            .setSmallIcon(R.drawable.ic_stat_heart)
            .setContentTitle(if (video) "Missed video call" else "Missed voice call")
            .setContentText("from ${prefs.partnerDisplayName}")
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
            .setContentIntent(openApp())
            .build()
        post(ID_MISSED, n)
    }

    fun cancelMissedCalls() = nm.cancel(ID_MISSED)

    // ------------------------------------------------------------------ messages

    fun showMessages(unseen: List<MessageEntity>) {
        if (unseen.isEmpty()) {
            cancelMessages()
            return
        }
        val me = Person.Builder().setName("You").setKey("me").build()
        val partner = partner()
        val style = NotificationCompat.MessagingStyle(me)
        if (prefs.hideNotificationContent) {
            style.addMessage(
                if (unseen.size == 1) "New message" else "${unseen.size} new messages",
                unseen.last().sortTs, partner
            )
        } else {
            unseen.takeLast(8).forEach { style.addMessage(preview(it), it.sortTs, partner) }
        }
        val reply = NotificationCompat.Action.Builder(
            0, "Reply", action(NotificationActionReceiver.ACTION_REPLY, 40, mutable = true)
        )
            .addRemoteInput(RemoteInput.Builder(NotificationActionReceiver.KEY_REPLY).setLabel("Message").build())
            .setAllowGeneratedReplies(false)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .build()
        val markRead = NotificationCompat.Action.Builder(
            0, "Mark as read", action(NotificationActionReceiver.ACTION_MARK_READ, 41)
        ).setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ).build()

        val n = NotificationCompat.Builder(ctx, CH_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_heart)
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setNumber(unseen.size)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(openApp())
            .addAction(reply)
            .addAction(markRead)
            .build()
        post(ID_MESSAGES, n)
    }

    fun cancelMessages() = nm.cancel(ID_MESSAGES)

    private fun preview(m: MessageEntity): String = when {
        m.deleted -> "This message was deleted"
        m.kind == Kind.TEXT -> m.text.orEmpty()
        m.kind == Kind.IMAGE -> "📷 Photo" + (m.text?.let { " · $it" } ?: "")
        m.kind == Kind.VIDEO -> "🎥 Video" + (m.text?.let { " · $it" } ?: "")
        m.kind == Kind.AUDIO -> if (m.fileName?.startsWith("Voice") == true) "🎤 Voice message" else "🎵 Audio"
        m.kind == Kind.FILE -> "📄 ${m.fileName ?: "File"}"
        else -> "New message"
    }

    companion object {
        const val CH_SERVICE = "link"
        const val CH_MESSAGES = "messages"
        const val CH_INCOMING = "calls_incoming"
        const val CH_ONGOING = "calls_ongoing"
        const val CH_MISSED = "calls_missed"

        const val ID_SERVICE = 1
        const val ID_MESSAGES = 2
        const val ID_INCOMING = 3
        const val ID_MISSED = 4
    }
}
