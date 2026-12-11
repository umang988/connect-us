package com.connectus.app.rtc

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log
import com.connectus.app.core.AppForeground
import com.connectus.app.core.Prefs
import com.connectus.app.core.Room
import com.connectus.app.data.AppDatabase
import com.connectus.app.data.Kind
import com.connectus.app.data.MessageEntity
import com.connectus.app.data.Status
import com.connectus.app.net.Envelope
import com.connectus.app.net.Signaling
import com.connectus.app.service.LinkService
import com.connectus.app.service.Notifier
import com.connectus.app.ui.call.CallActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraEnumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.PeerConnection
import org.webrtc.RtpParameters
import org.webrtc.RtpSender
import org.webrtc.RtpTransceiver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Voice and video calls, phone to phone. Call setup messages travel through the encrypted
 * doorbell; the audio/video itself is a direct WebRTC (DTLS-SRTP) stream between the phones.
 */
class CallManager(
    context: Context,
    private val rtc: Rtc,
    private val signaling: Signaling,
    private val prefs: Prefs,
    private val db: AppDatabase,
    private val notifier: Notifier,
) {
    enum class Phase { IDLE, OUTGOING, INCOMING, CONNECTING, ACTIVE, RECONNECTING, ENDED }

    data class Ui(
        val phase: Phase = Phase.IDLE,
        val callId: String? = null,
        val video: Boolean = false,
        val outgoing: Boolean = false,
        val ringing: Boolean = false,
        val connectedAt: Long = 0,
        val muted: Boolean = false,
        val speakerOn: Boolean = false,
        val cameraOn: Boolean = false,
        val frontCamera: Boolean = true,
        val remoteCameraOn: Boolean = true,
        val remoteMuted: Boolean = false,
        val endReason: String? = null,
    ) {
        val inCall: Boolean
            get() = phase == Phase.OUTGOING || phase == Phase.CONNECTING ||
                phase == Phase.ACTIVE || phase == Phase.RECONNECTING
    }

    private val ctx = context.applicationContext
    private val dispatcher = Executors.newSingleThreadExecutor { Thread(it, "calls") }.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    private val _ui = MutableStateFlow(Ui())
    val ui: StateFlow<Ui> = _ui
    private val _localVideo = MutableStateFlow<VideoTrack?>(null)
    val localVideo: StateFlow<VideoTrack?> = _localVideo
    private val _remoteVideo = MutableStateFlow<VideoTrack?>(null)
    val remoteVideo: StateFlow<VideoTrack?> = _remoteVideo

    @Volatile var room: Room? = null

    private val audio = AudioRouter(ctx)
    private val ringer = Ringer(ctx)
    private val power = ctx.getSystemService(PowerManager::class.java)
    private var proximityLock: PowerManager.WakeLock? = null

    private var callId: String? = null
    private var pc: PeerConnection? = null
    private var remoteDescSet = false
    private val pendingIce = mutableListOf<IceCandidate>()
    private var audioSource: AudioSource? = null
    private var audioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var videoTrack: VideoTrack? = null
    private var capturer: CameraVideoCapturer? = null
    private var surfaceHelper: SurfaceTextureHelper? = null
    private var videoSender: RtpSender? = null
    private var enumerator: CameraEnumerator? = null
    private var switchingCamera = false
    private var captureW = 1280
    private var captureH = 720
    private var captureFps = 30

    private var inviteJob: Job? = null
    private var timeoutJob: Job? = null
    private var reconnectJob: Job? = null
    private var idleJob: Job? = null
    private val endedCalls = object : LinkedHashSet<String>() {
        override fun add(element: String): Boolean {
            if (size > 50) remove(first())
            return super.add(element)
        }
    }

    private fun update(block: Ui.() -> Ui) {
        _ui.value = _ui.value.block()
    }

    // ------------------------------------------------------------------ UI actions

    fun startCall(video: Boolean) {
        scope.launch {
            val ui = _ui.value
            if (ui.inCall || ui.phase == Phase.INCOMING) return@launch
            val r = room ?: return@launch
            idleJob?.cancel()
            val cid = UUID.randomUUID().toString()
            callId = cid
            _ui.value = Ui(
                phase = Phase.OUTGOING, callId = cid, video = video, outgoing = true,
                speakerOn = video, cameraOn = video,
            )
            audio.start(speaker = video)
            createLocalMedia(video)
            phaseChanged()
            inviteJob = scope.launch {
                // Re-send until the other phone says it's ringing (it may be waking from sleep).
                repeat(12) {
                    if (callId != cid || _ui.value.ringing) return@launch
                    signaling.send(r, "call-invite", JSONObject().put("c", cid).put("v", video))
                    delay(4_000)
                }
            }
            timeoutJob = scope.launch {
                delay(RING_TIMEOUT_MS)
                if (callId == cid && _ui.value.phase == Phase.OUTGOING) {
                    signaling.send(r, "call-end", JSONObject().put("c", cid))
                    finish("no_answer", "No answer")
                }
            }
        }
    }

    fun accept() {
        scope.launch {
            if (_ui.value.phase != Phase.INCOMING) return@launch
            val cid = callId ?: return@launch
            val r = room ?: return@launch
            ringer.stop()
            timeoutJob?.cancel()
            notifier.cancelIncomingCall()
            val video = _ui.value.video
            update { copy(phase = Phase.CONNECTING) }
            audio.start(speaker = video)
            createLocalMedia(video)
            createPc(cid)
            signaling.send(r, "call-accept", JSONObject().put("c", cid))
            phaseChanged()
            armConnectTimeout(cid)
        }
    }

    fun decline() {
        scope.launch {
            val cid = callId ?: return@launch
            if (_ui.value.phase != Phase.INCOMING) return@launch
            room?.let { signaling.send(it, "call-decline", JSONObject().put("c", cid)) }
            finish("declined", "Call declined")
        }
    }

    fun hangup() {
        scope.launch {
            val cid = callId ?: return@launch
            val ui = _ui.value
            if (ui.phase == Phase.INCOMING) {
                room?.let { signaling.send(it, "call-decline", JSONObject().put("c", cid)) }
                finish("declined", "Call declined")
                return@launch
            }
            room?.let { signaling.send(it, "call-end", JSONObject().put("c", cid)) }
            val status = when {
                ui.connectedAt > 0 -> "answered"
                ui.outgoing -> "cancelled"
                else -> "missed"
            }
            finish(status, "Call ended")
        }
    }

    fun toggleMute() {
        scope.launch {
            val muted = !_ui.value.muted
            audioTrack?.setEnabled(!muted)
            update { copy(muted = muted) }
            sendMediaState()
        }
    }

    fun toggleSpeaker() {
        scope.launch {
            val on = !_ui.value.speakerOn
            audio.setSpeaker(on)
            update { copy(speakerOn = on) }
            updateProximity()
        }
    }

    fun toggleCamera() {
        scope.launch {
            if (!_ui.value.video) return@launch
            val on = !_ui.value.cameraOn
            if (on) {
                runCatching { capturer?.startCapture(captureW, captureH, captureFps) }
                videoTrack?.setEnabled(true)
            } else {
                videoTrack?.setEnabled(false)
                runCatching { capturer?.stopCapture() }
            }
            update { copy(cameraOn = on) }
            sendMediaState()
        }
    }

    /**
     * Flip straight to the main camera on the other side. The no-argument WebRTC switch steps
     * through every camera the phone lists, so on phones with extra back lenses (wide, macro…)
     * "front → back" lands on a secondary lens and needs more taps to come back to the front.
     */
    fun switchCamera() {
        scope.launch {
            val cap = capturer ?: return@launch
            if (switchingCamera || !_ui.value.cameraOn) return@launch
            val target = mainCamera(cameraEnumerator(), front = !_ui.value.frontCamera) ?: return@launch
            switchingCamera = true
            cap.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
                override fun onCameraSwitchDone(isFrontCamera: Boolean) {
                    scope.launch {
                        if (capturer !== cap) return@launch
                        switchingCamera = false
                        update { copy(frontCamera = isFrontCamera) }
                    }
                }

                override fun onCameraSwitchError(errorDescription: String?) {
                    Log.w(TAG, "camera switch failed: $errorDescription")
                    scope.launch { if (capturer === cap) switchingCamera = false }
                }
            }, target)
        }
    }

    // ------------------------------------------------------------------ signaling

    fun onSignal(env: Envelope) {
        scope.launch {
            try {
                handle(env)
            } catch (e: Exception) {
                Log.w(TAG, "signal ${env.type} failed: ${e.message}")
            }
        }
    }

    private suspend fun handle(env: Envelope) {
        val d = env.data
        val cid = d.optString("c")
        val r = room ?: return
        when (env.type) {
            "call-invite" -> onInvite(r, cid, d.optBoolean("v"), env.ts)

            "call-ringing" -> if (cid == callId && _ui.value.phase == Phase.OUTGOING && !_ui.value.ringing) {
                update { copy(ringing = true) }
                ringer.startRingback()
                phaseChanged()
            }

            "call-accept" -> if (cid == callId && _ui.value.outgoing && _ui.value.phase == Phase.OUTGOING) {
                inviteJob?.cancel()
                timeoutJob?.cancel()
                ringer.stop()
                update { copy(phase = Phase.CONNECTING) }
                phaseChanged()
                val p = createPc(cid)
                armConnectTimeout(cid)
                sendOffer(r, cid, p, iceRestart = false)
            }

            "call-decline" -> if (cid == callId) finish(
                if (_ui.value.outgoing) "declined" else "missed", "Call declined"
            )

            "call-busy" -> if (cid == callId && _ui.value.outgoing) finish("busy", "Busy on another call")

            "call-end" -> {
                endedCalls.add(cid)
                if (cid == callId) {
                    val ui = _ui.value
                    val status = when {
                        ui.connectedAt > 0 -> "answered"
                        ui.outgoing -> "no_answer"
                        else -> "missed"
                    }
                    finish(status, "Call ended")
                }
            }

            "call-sdp" -> if (cid == callId) {
                val p = pc ?: return
                val type = d.getString("type")
                val sdp = d.getString("sdp")
                remoteDescSet = false
                if (type == "offer") {
                    p.awaitSetRemote(SessionDescription(SessionDescription.Type.OFFER, sdp))
                    remoteDescSet = true
                    flushIce(p)
                    val answer = p.setLocalTuned(p.awaitCreateAnswer())
                    signaling.send(
                        r, "call-sdp",
                        JSONObject().put("c", cid).put("type", "answer").put("sdp", answer.description)
                    )
                } else {
                    p.awaitSetRemote(SessionDescription(SessionDescription.Type.ANSWER, sdp))
                    remoteDescSet = true
                    flushIce(p)
                }
            }

            "call-ice" -> if (cid == callId) {
                val c = IceCandidate(d.optString("mid"), d.optInt("idx"), d.getString("cand"))
                val p = pc
                if (p != null && remoteDescSet) p.addIceCandidate(c) else pendingIce += c
            }

            "call-media" -> if (cid == callId) {
                update { copy(remoteCameraOn = d.optBoolean("cam", true), remoteMuted = !d.optBoolean("mic", true)) }
            }
        }
    }

    private suspend fun onInvite(r: Room, cid: String, video: Boolean, ts: Long) {
        if (cid in endedCalls) return
        if (cid == callId) {
            if (_ui.value.phase == Phase.INCOMING) signaling.send(r, "call-ringing", JSONObject().put("c", cid))
            return
        }
        if (_ui.value.inCall || _ui.value.phase == Phase.INCOMING) {
            signaling.send(r, "call-busy", JSONObject().put("c", cid))
            logCall(cid, outgoing = false, video = video, status = "missed", durationMs = 0)
            notifier.showMissedCall(video)
            return
        }
        if (abs(System.currentTimeMillis() - ts) > STALE_INVITE_MS) return

        idleJob?.cancel()
        callId = cid
        _ui.value = Ui(
            phase = Phase.INCOMING, callId = cid, video = video, outgoing = false,
            speakerOn = video, cameraOn = video,
        )
        signaling.send(r, "call-ringing", JSONObject().put("c", cid))
        ringer.startIncoming()
        notifier.showIncomingCall(video)
        if (AppForeground.isForeground.value) {
            runCatching {
                ctx.startActivity(
                    Intent(ctx, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
        timeoutJob = scope.launch {
            delay(RING_TIMEOUT_MS + 5_000)
            if (callId == cid && _ui.value.phase == Phase.INCOMING) finish("missed", "Missed call")
        }
    }

    // ------------------------------------------------------------------ WebRTC

    private fun createPc(cid: String): PeerConnection {
        pc?.let { return it }
        val p = rtc.factory.createPeerConnection(rtc.rtcConfig(), object : PcObserver() {
            override fun onIceCandidate(candidate: IceCandidate?) {
                val c = candidate ?: return
                scope.launch {
                    val r = room ?: return@launch
                    if (callId == cid) {
                        signaling.send(
                            r, "call-ice",
                            JSONObject().put("c", cid).put("mid", c.sdpMid).put("idx", c.sdpMLineIndex).put("cand", c.sdp)
                        )
                    }
                }
            }

            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                val s = newState ?: return
                scope.launch { if (callId == cid) onPcState(cid, s) }
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track()
                if (track is VideoTrack) scope.launch { if (callId == cid) _remoteVideo.value = track }
            }
        }) ?: throw IllegalStateException("createPeerConnection failed")
        pc = p
        remoteDescSet = false
        audioTrack?.let { p.addTrack(it, listOf(STREAM_ID)) }
        videoTrack?.let { videoSender = p.addTrack(it, listOf(STREAM_ID)) }
        applyVideoEncoding()
        return p
    }

    private suspend fun sendOffer(r: Room, cid: String, p: PeerConnection, iceRestart: Boolean) {
        val constraints = MediaConstraints()
        if (iceRestart) constraints.mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
        val offer = p.setLocalTuned(p.awaitCreateOffer(constraints))
        if (callId != cid) return
        signaling.send(r, "call-sdp", JSONObject().put("c", cid).put("type", "offer").put("sdp", offer.description))
    }

    private fun flushIce(p: PeerConnection) {
        pendingIce.forEach { p.addIceCandidate(it) }
        pendingIce.clear()
    }

    private suspend fun onPcState(cid: String, s: PeerConnection.PeerConnectionState) {
        when (s) {
            PeerConnection.PeerConnectionState.CONNECTED -> {
                reconnectJob?.cancel()
                timeoutJob?.cancel()
                val first = _ui.value.connectedAt == 0L
                update {
                    copy(phase = Phase.ACTIVE, connectedAt = if (first) System.currentTimeMillis() else connectedAt)
                }
                if (first) {
                    applyVideoEncoding()
                    val maxBps = maxVideoBitrate()
                    pc?.setBitrate(150_000, if (_ui.value.video) maxBps / 2 else 64_000, maxBps)
                    sendMediaState()
                }
                updateProximity()
                phaseChanged()
            }

            PeerConnection.PeerConnectionState.DISCONNECTED,
            PeerConnection.PeerConnectionState.FAILED -> {
                if (_ui.value.connectedAt == 0L) {
                    if (s == PeerConnection.PeerConnectionState.FAILED) {
                        room?.let { signaling.send(it, "call-end", JSONObject().put("c", cid)) }
                        finish("failed", if (rtc.hasTurn) "Couldn't connect" else "Couldn't connect directly. A TURN relay may be needed (Settings).")
                    }
                    return
                }
                if (_ui.value.phase != Phase.RECONNECTING) {
                    update { copy(phase = Phase.RECONNECTING) }
                    phaseChanged()
                }
                if (reconnectJob?.isActive == true) return
                reconnectJob = scope.launch {
                    // Network changed (e.g. Wi-Fi -> mobile data): the caller restarts ICE.
                    delay(if (s == PeerConnection.PeerConnectionState.FAILED) 0 else 2_500)
                    val r = room
                    val p = pc
                    if (_ui.value.outgoing && r != null && p != null &&
                        p.connectionState() != PeerConnection.PeerConnectionState.CONNECTED
                    ) {
                        runCatching { sendOffer(r, cid, p, iceRestart = true) }
                    }
                    delay(RECONNECT_GIVE_UP_MS)
                    if (callId == cid && _ui.value.phase == Phase.RECONNECTING) {
                        room?.let { signaling.send(it, "call-end", JSONObject().put("c", cid)) }
                        finish("answered", "Connection lost")
                    }
                }
            }

            else -> Unit
        }
    }

    private fun armConnectTimeout(cid: String) {
        timeoutJob?.cancel()
        timeoutJob = scope.launch {
            delay(CONNECT_TIMEOUT_MS)
            if (callId == cid && _ui.value.phase == Phase.CONNECTING) {
                room?.let { signaling.send(it, "call-end", JSONObject().put("c", cid)) }
                finish("failed", "Couldn't connect")
            }
        }
    }

    private fun createLocalMedia(video: Boolean) {
        if (audioTrack == null) {
            val constraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
            }
            val src = rtc.factory.createAudioSource(constraints)
            audioSource = src
            audioTrack = rtc.factory.createAudioTrack("cu-audio", src).apply { setEnabled(true) }
        }
        if (video && videoTrack == null) startCamera(front = true)
    }

    private fun cameraEnumerator(): CameraEnumerator =
        enumerator ?: (if (Camera2Enumerator.isSupported(ctx)) Camera2Enumerator(ctx) else Camera1Enumerator(true))
            .also { enumerator = it }

    /** The phone's main camera facing that way: it is listed before any extra lenses on the same side. */
    private fun mainCamera(e: CameraEnumerator, front: Boolean): String? =
        e.deviceNames.firstOrNull { if (front) e.isFrontFacing(it) else e.isBackFacing(it) }

    private fun startCamera(front: Boolean) {
        val enumerator = cameraEnumerator()
        val name = mainCamera(enumerator, front) ?: enumerator.deviceNames.firstOrNull() ?: return
        val cap = enumerator.createCapturer(name, null) ?: return
        pickFormat(enumerator, name)
        val helper = SurfaceTextureHelper.create("cu-capture", rtc.eglBase.eglBaseContext)
        val src = rtc.factory.createVideoSource(false)
        cap.initialize(helper, ctx, src.capturerObserver)
        runCatching { cap.startCapture(captureW, captureH, captureFps) }
        val track = rtc.factory.createVideoTrack("cu-video", src).apply { setEnabled(true) }
        capturer = cap
        surfaceHelper = helper
        videoSource = src
        videoTrack = track
        _localVideo.value = track
        update { copy(frontCamera = enumerator.isFrontFacing(name)) }
    }

    /** Highest camera mode up to the chosen quality (1080p by default), at up to 30 fps. */
    private fun pickFormat(enumerator: CameraEnumerator, name: String) {
        val target = prefs.videoQuality
        val formats = runCatching { enumerator.getSupportedFormats(name) }.getOrNull().orEmpty()
        val best = formats
            .filter { min(it.width, it.height) <= target }
            .filter {
                val ratio = max(it.width, it.height).toDouble() / min(it.width, it.height)
                ratio in 1.3..1.8
            }
            .filter { it.framerate.max >= 15_000 }
            .maxWithOrNull(compareBy({ it.width * it.height }, { it.framerate.max }))
        if (best != null) {
            captureW = best.width
            captureH = best.height
            captureFps = min(30, best.framerate.max / 1000)
        } else {
            captureW = if (target >= 720) 1280 else 640
            captureH = if (target >= 720) 720 else 480
            captureFps = 30
        }
    }

    private fun maxVideoBitrate(): Int = when {
        prefs.videoQuality >= 1080 -> 4_500_000
        prefs.videoQuality >= 720 -> 2_500_000
        else -> 1_000_000
    }

    private fun applyVideoEncoding() {
        val sender = videoSender ?: return
        runCatching {
            val params = sender.parameters
            params.degradationPreference = RtpParameters.DegradationPreference.BALANCED
            for (e in params.encodings) {
                e.maxBitrateBps = maxVideoBitrate()
                e.maxFramerate = captureFps
            }
            sender.setParameters(params)
        }.onFailure { Log.w(TAG, "encoding params: ${it.message}") }
    }

    private fun sendMediaState() {
        val r = room ?: return
        val cid = callId ?: return
        val ui = _ui.value
        signaling.send(
            r, "call-media",
            JSONObject().put("c", cid).put("cam", ui.video && ui.cameraOn).put("mic", !ui.muted)
        )
    }

    private fun updateProximity() {
        val ui = _ui.value
        val want = ui.inCall && !ui.video && !ui.speakerOn
        if (want && proximityLock == null &&
            power.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)
        ) {
            proximityLock = power.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "connectus:proximity")
                .apply { acquire(4 * 60 * 60_000L) }
        } else if (!want) {
            proximityLock?.let { if (it.isHeld) it.release() }
            proximityLock = null
        }
    }

    private suspend fun finish(status: String, reason: String) {
        val cid = callId ?: return
        endedCalls.add(cid)
        val ui = _ui.value
        val duration = if (ui.connectedAt > 0) System.currentTimeMillis() - ui.connectedAt else 0
        inviteJob?.cancel()
        timeoutJob?.cancel()
        reconnectJob?.cancel()
        ringer.stop()
        notifier.cancelIncomingCall()
        releaseMedia()
        audio.stop()
        callId = null
        update { copy(phase = Phase.ENDED, endReason = reason, ringing = false) }
        updateProximity()
        phaseChanged()
        logCall(cid, ui.outgoing, ui.video, status, duration)
        if (!ui.outgoing && status == "missed") notifier.showMissedCall(ui.video)
        idleJob = scope.launch {
            delay(1_800)
            if (callId == null) _ui.value = Ui()
        }
    }

    private fun releaseMedia() {
        _localVideo.value = null
        _remoteVideo.value = null
        val p = pc
        pc = null
        runCatching { capturer?.stopCapture() }
        runCatching { p?.dispose() }
        runCatching { videoTrack?.dispose() }
        runCatching { audioTrack?.dispose() }
        runCatching { videoSource?.dispose() }
        runCatching { audioSource?.dispose() }
        runCatching { capturer?.dispose() }
        runCatching { surfaceHelper?.dispose() }
        videoTrack = null
        audioTrack = null
        videoSource = null
        audioSource = null
        capturer = null
        surfaceHelper = null
        videoSender = null
        switchingCamera = false
        remoteDescSet = false
        pendingIce.clear()
    }

    private suspend fun logCall(cid: String, outgoing: Boolean, video: Boolean, status: String, durationMs: Long) {
        val now = System.currentTimeMillis()
        db.messages().upsert(
            MessageEntity(
                id = "call-$cid-${if (outgoing) "o" else "i"}",
                fromMe = outgoing,
                kind = Kind.CALL,
                ts = now,
                sortTs = now,
                status = if (!outgoing && status == "missed") Status.UNSEEN else Status.SEEN,
                durationMs = durationMs,
                callVideo = video,
                callStatus = status,
            )
        )
    }

    private fun phaseChanged() = LinkService.refresh()

    companion object {
        private const val TAG = "Calls"
        private const val STREAM_ID = "connectus"
        private const val RING_TIMEOUT_MS = 45_000L
        private const val CONNECT_TIMEOUT_MS = 30_000L
        private const val RECONNECT_GIVE_UP_MS = 25_000L
        private const val STALE_INVITE_MS = 90_000L
    }
}
