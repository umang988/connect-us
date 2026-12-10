package com.connectus.app.rtc

import android.util.Log
import com.connectus.app.core.Crypto
import com.connectus.app.core.Prefs
import com.connectus.app.core.Room
import com.connectus.app.net.Envelope
import com.connectus.app.net.Signaling
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.PeerConnection
import org.webrtc.SessionDescription
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import kotlin.math.min

/**
 * The direct phone-to-phone pipe for chat. A WebRTC data channel (DTLS-encrypted, SCTP,
 * ordered & reliable). Opened on demand; the doorbell (MQTT) is only used to exchange the
 * connection offer/answer, which are themselves encrypted with the couple's key.
 *
 * To avoid both phones offering at once, the phone with the smaller device id always
 * makes the offer; the other one just asks for it ("link-req").
 */
class DataLink(
    private val rtc: Rtc,
    private val signaling: Signaling,
    private val prefs: Prefs,
) {
    enum class State { IDLE, CONNECTING, CONNECTED }

    interface Listener {
        fun onLinkOpen()
        fun onLinkClosed()
        fun onText(text: String)
        fun onBinary(data: ByteArray)
    }

    private val dispatcher = Executors.newSingleThreadExecutor { Thread(it, "datalink") }.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    private val _state = MutableStateFlow(State.IDLE)
    val state: StateFlow<State> = _state

    /** Consecutive failed attempts (used to suggest a TURN relay). */
    private val _failures = MutableStateFlow(0)
    val failures: StateFlow<Int> = _failures

    @Volatile var listener: Listener? = null
    @Volatile var room: Room? = null
    /** Whether we should keep retrying (app open, or messages waiting to go out). */
    @Volatile var wantConnection: () -> Boolean = { false }
    @Volatile var foreground: () -> Boolean = { false }

    private var pc: PeerConnection? = null
    @Volatile private var dc: DataChannel? = null
    private var session: String? = null
    private var attemptStartedAt = 0L
    private var remoteDescSet = false
    private val pendingIce = mutableListOf<IceCandidate>()
    private var timeoutJob: Job? = null
    private var disconnectJob: Job? = null
    private var retryJob: Job? = null
    private var backoffMs = INITIAL_BACKOFF

    private val isOfferer: Boolean get() = prefs.deviceId < (prefs.partnerDeviceId ?: "")

    fun ensureConnected() {
        scope.launch { connectIfIdle() }
    }

    /** Partner just showed up: retry right away instead of waiting out the backoff. */
    fun partnerAppeared() {
        scope.launch {
            backoffMs = INITIAL_BACKOFF
            if (_state.value == State.IDLE && wantConnection()) {
                retryJob?.cancel()
                connectIfIdle()
            }
        }
    }

    fun close() {
        scope.launch {
            room?.let { signaling.send(it, "link-bye") }
            teardown(notify = true)
        }
    }

    fun onSignal(env: Envelope) {
        scope.launch {
            try {
                handleSignal(env)
            } catch (e: Exception) {
                Log.w(TAG, "signal ${env.type} failed: ${e.message}")
            }
        }
    }

    fun sendText(text: String): Boolean {
        val ch = dc ?: return false
        return try {
            ch.state() == DataChannel.State.OPEN &&
                ch.send(DataChannel.Buffer(ByteBuffer.wrap(text.toByteArray(Charsets.UTF_8)), false))
        } catch (e: IllegalStateException) {
            false
        }
    }

    /** Sends a binary frame, waiting while the channel's send buffer is full. */
    suspend fun sendBinary(bytes: ByteArray): Boolean {
        val ch = dc ?: return false
        try {
            while (ch.bufferedAmount() > HIGH_WATER_MARK) {
                delay(5)
                if (dc !== ch || ch.state() != DataChannel.State.OPEN) return false
            }
            return ch.state() == DataChannel.State.OPEN &&
                ch.send(DataChannel.Buffer(ByteBuffer.wrap(bytes), true))
        } catch (e: IllegalStateException) {
            return false
        }
    }

    // ---------------------------------------------------------------------------------------

    private fun connectIfIdle() {
        if (_state.value != State.IDLE) return
        val r = room ?: return
        if (prefs.partnerDeviceId == null) return
        if (isOfferer) {
            startOffer()
        } else {
            _state.value = State.CONNECTING
            attemptStartedAt = System.currentTimeMillis()
            signaling.send(r, "link-req")
            armTimeout()
        }
    }

    private fun startOffer() {
        val r = room ?: return
        teardown(notify = true)
        val sid = Crypto.randomHex(8)
        session = sid
        _state.value = State.CONNECTING
        attemptStartedAt = System.currentTimeMillis()
        val p = createPc(sid) ?: run { fail(); return }
        armTimeout()
        scope.launch {
            try {
                val offer = p.awaitCreateOffer()
                if (session != sid) return@launch
                p.awaitSetLocal(offer)
                if (session != sid) return@launch
                signaling.send(r, "sdp", JSONObject().put("s", sid).put("type", "offer").put("sdp", offer.description))
            } catch (e: Exception) {
                Log.w(TAG, "offer failed: ${e.message}")
                if (session == sid) fail()
            }
        }
    }

    private suspend fun handleSignal(env: Envelope) {
        val d = env.data
        when (env.type) {
            "link-req" -> if (isOfferer) {
                val recent = System.currentTimeMillis() - attemptStartedAt < 4_000
                if (_state.value == State.CONNECTING && pc != null && recent) return
                startOffer()
            }

            "sdp" -> {
                val sid = d.getString("s")
                val type = d.getString("type")
                val sdp = d.getString("sdp")
                if (type == "offer" && !isOfferer) handleOffer(sid, sdp)
                else if (type == "answer" && isOfferer && sid == session) {
                    val p = pc ?: return
                    p.awaitSetRemote(SessionDescription(SessionDescription.Type.ANSWER, sdp))
                    if (session != sid) return
                    remoteDescSet = true
                    flushIce(p)
                }
            }

            "ice" -> {
                if (d.getString("s") != session) return
                val c = IceCandidate(d.optString("mid"), d.optInt("idx"), d.getString("c"))
                val p = pc ?: return
                if (remoteDescSet) p.addIceCandidate(c) else pendingIce += c
            }

            "link-bye" -> teardown(notify = true)
        }
    }

    private suspend fun handleOffer(sid: String, sdp: String) {
        val r = room ?: return
        teardown(notify = true)
        session = sid
        _state.value = State.CONNECTING
        attemptStartedAt = System.currentTimeMillis()
        val p = createPc(sid) ?: run { fail(); return }
        armTimeout()
        try {
            p.awaitSetRemote(SessionDescription(SessionDescription.Type.OFFER, sdp))
            if (session != sid) return
            remoteDescSet = true
            flushIce(p)
            val answer = p.awaitCreateAnswer()
            if (session != sid) return
            p.awaitSetLocal(answer)
            if (session != sid) return
            signaling.send(r, "sdp", JSONObject().put("s", sid).put("type", "answer").put("sdp", answer.description))
        } catch (e: Exception) {
            Log.w(TAG, "answer failed: ${e.message}")
            if (session == sid) fail()
        }
    }

    private fun flushIce(p: PeerConnection) {
        pendingIce.forEach { p.addIceCandidate(it) }
        pendingIce.clear()
    }

    private fun createPc(sid: String): PeerConnection? {
        val p = rtc.factory.createPeerConnection(rtc.rtcConfig(), object : PcObserver() {
            override fun onIceCandidate(candidate: IceCandidate?) {
                val c = candidate ?: return
                scope.launch {
                    val r = room
                    if (session == sid && r != null) {
                        signaling.send(
                            r, "ice",
                            JSONObject().put("s", sid).put("mid", c.sdpMid).put("idx", c.sdpMLineIndex).put("c", c.sdp)
                        )
                    }
                }
            }

            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                val s = newState ?: return
                scope.launch { if (session == sid) onPcState(s) }
            }
        }) ?: return null
        pc = p
        remoteDescSet = false
        pendingIce.clear()

        val init = DataChannel.Init().apply {
            ordered = true
            negotiated = true
            id = 0
        }
        val ch = p.createDataChannel("chat", init)
        ch.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) = Unit

            override fun onStateChange() {
                val st = ch.state()
                scope.launch { if (dc === ch) onDcState(st) }
            }

            override fun onMessage(buffer: DataChannel.Buffer) {
                val bytes = ByteArray(buffer.data.remaining())
                buffer.data.get(bytes)
                val l = listener ?: return
                if (buffer.binary) l.onBinary(bytes) else l.onText(String(bytes, Charsets.UTF_8))
            }
        })
        dc = ch
        return p
    }

    private fun onDcState(st: DataChannel.State) {
        when (st) {
            DataChannel.State.OPEN -> {
                timeoutJob?.cancel()
                retryJob?.cancel()
                backoffMs = INITIAL_BACKOFF
                _failures.value = 0
                _state.value = State.CONNECTED
                Log.i(TAG, "direct link open")
                listener?.onLinkOpen()
            }

            DataChannel.State.CLOSED -> if (_state.value != State.IDLE) {
                teardown(notify = true)
                maybeRetry()
            }

            else -> Unit
        }
    }

    private fun onPcState(s: PeerConnection.PeerConnectionState) {
        when (s) {
            PeerConnection.PeerConnectionState.CONNECTED -> disconnectJob?.cancel()
            PeerConnection.PeerConnectionState.DISCONNECTED -> {
                disconnectJob?.cancel()
                disconnectJob = scope.launch {
                    delay(6_000)
                    if (pc?.connectionState() != PeerConnection.PeerConnectionState.CONNECTED) {
                        teardown(notify = true)
                        maybeRetry()
                    }
                }
            }

            PeerConnection.PeerConnectionState.FAILED -> {
                val neverOpened = _state.value == State.CONNECTING
                teardown(notify = true)
                if (neverOpened) _failures.value++
                maybeRetry()
            }

            else -> Unit
        }
    }

    private fun armTimeout() {
        timeoutJob?.cancel()
        timeoutJob = scope.launch {
            delay(CONNECT_TIMEOUT_MS)
            if (_state.value == State.CONNECTING) fail()
        }
    }

    private fun fail() {
        teardown(notify = false)
        _failures.value++
        maybeRetry()
    }

    private fun maybeRetry() {
        if (!wantConnection()) return
        retryJob?.cancel()
        val wait = backoffMs
        val cap = if (foreground()) 30_000L else 300_000L
        backoffMs = min(backoffMs * 2, cap)
        retryJob = scope.launch {
            delay(wait)
            if (wantConnection()) connectIfIdle()
        }
    }

    private fun teardown(notify: Boolean) {
        timeoutJob?.cancel()
        disconnectJob?.cancel()
        val wasConnected = _state.value == State.CONNECTED
        val oldDc = dc
        val oldPc = pc
        dc = null
        pc = null
        session = null
        remoteDescSet = false
        pendingIce.clear()
        oldDc?.let {
            runCatching { it.unregisterObserver() }
            runCatching { it.close() }
            runCatching { it.dispose() }
        }
        oldPc?.let { runCatching { it.dispose() } }
        _state.value = State.IDLE
        if (notify && wasConnected) listener?.onLinkClosed()
    }

    companion object {
        private const val TAG = "DataLink"
        private const val CONNECT_TIMEOUT_MS = 25_000L
        private const val INITIAL_BACKOFF = 2_000L
        private const val HIGH_WATER_MARK = 4L * 1024 * 1024
    }
}
