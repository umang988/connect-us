package com.connectus.app

import android.content.Context
import com.connectus.app.core.AppForeground
import com.connectus.app.core.Room
import com.connectus.app.core.Rooms
import com.connectus.app.net.Envelope
import com.connectus.app.net.Signaling
import com.connectus.app.service.LinkService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File

/** Starts the paired session: joins the couple's room and routes doorbell messages. */
object Engine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val jobs = mutableListOf<Job>()
    private var room: Room? = null
    private val LINK_TYPES = setOf("link-req", "sdp", "ice", "link-bye")

    @Synchronized
    fun start() {
        if (room != null) return
        val prefs = Graph.prefs
        if (!prefs.isPaired) return
        val secret = prefs.sessionSecret ?: return
        val r = Rooms.session(secret)
        room = r

        val signaling = Graph.signaling
        val link = Graph.link
        val chat = Graph.chat
        val presence = Graph.presence
        val calls = Graph.calls

        presence.room = r
        link.room = r
        calls.room = r
        link.listener = chat
        link.foreground = { AppForeground.isForeground.value }
        link.wantConnection = { AppForeground.isForeground.value || chat.hasOutbox }
        presence.amForeground = { AppForeground.isForeground.value }
        presence.onPartnerSeen = { link.partnerAppeared() }

        signaling.setWillRoom(r)
        signaling.join(r)
        signaling.connect()

        jobs += scope.launch {
            signaling.incoming.collect { env -> if (env.room == r) route(env) }
        }
        jobs += scope.launch {
            signaling.state.collect {
                if (it == Signaling.State.CONNECTED) {
                    presence.announce(AppForeground.isForeground.value)
                    chat.kick()
                }
            }
        }
        jobs += scope.launch {
            AppForeground.isForeground.collectLatest { fg ->
                presence.announce(fg)
                if (fg) {
                    link.ensureConnected()
                    while (true) {
                        delay(45_000)
                        presence.announce(true)
                    }
                }
            }
        }
    }

    private fun route(env: Envelope) {
        // One person only: anything not from the paired phone is dropped.
        if (env.from != Graph.prefs.partnerDeviceId) return
        when {
            env.type == "presence" -> Graph.presence.onPresence(env)
            env.type == "will" -> Graph.presence.onWill()
            env.type in LINK_TYPES -> Graph.link.onSignal(env)
            env.type.startsWith("call-") -> Graph.calls.onSignal(env)
            env.type == "unpair" -> Graph.prefs.partnerUnpaired = true
        }
    }

    @Synchronized
    private fun stop() {
        jobs.forEach { it.cancel() }
        jobs.clear()
        room?.let { Graph.signaling.leave(it) }
        Graph.signaling.setWillRoom(null)
        room = null
    }

    private val _erasing = MutableStateFlow(false)
    /** True while [unpairAndWipe] runs, so the UI can show progress instead of a frozen screen. */
    val erasing: StateFlow<Boolean> = _erasing

    /**
     * Remove the pairing and erase every message, photo and key from this phone. Runs in the
     * app-wide scope so leaving the screen can't cancel it half way.
     */
    fun unpairAndWipe(context: Context) {
        if (_erasing.value) return
        _erasing.value = true
        val app = context.applicationContext
        scope.launch {
            try {
                wipeNow(app)
            } finally {
                _erasing.value = false
            }
        }
    }

    private suspend fun wipeNow(context: Context) {
        // Tell the partner over every path we have: the direct link if it is open, and the
        // doorbell (waiting briefly for it to reconnect, e.g. right after coming back from the
        // background) so their app can show that the connection was removed.
        runCatching { Graph.link.sendText(JSONObject().put("t", "unpair").toString()) }
        withTimeoutOrNull(5_000) { Graph.signaling.state.first { it == Signaling.State.CONNECTED } }
        room?.let { Graph.signaling.send(it, "unpair") }
        delay(1_500)
        Graph.calls.hangup()
        Graph.link.close()
        stop()
        Graph.signaling.disconnect()
        LinkService.stop(context)
        withContext(Dispatchers.IO) {
            Graph.db.clearAllTables()
            File(context.filesDir, "media").deleteRecursively()
            File(context.filesDir, "profile").deleteRecursively()
            File(context.cacheDir, "camera").deleteRecursively()
        }
        Graph.notifier.cancelMessages()
        Graph.notifier.cancelMissedCalls()
        Graph.pairing.reset() // otherwise onboarding still shows "Paired!" from this session
        Graph.prefs.wipe()
    }
}
