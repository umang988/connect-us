package com.connectus.app.rtc

import android.content.Context
import com.connectus.app.core.Prefs
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Shared WebRTC engine: one factory, one EGL context, hardware codecs, hardware echo cancellation. */
class Rtc(context: Context, private val prefs: Prefs) {
    private val ctx = context.applicationContext

    val eglBase: EglBase by lazy { EglBase.create() }

    val factory: PeerConnectionFactory by lazy {
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(ctx)
                .setEnableInternalTracer(false)
                .createInitializationOptions()
        )
        val adm = JavaAudioDeviceModule.builder(ctx)
            .setUseHardwareAcousticEchoCanceler(JavaAudioDeviceModule.isBuiltInAcousticEchoCancelerSupported())
            .setUseHardwareNoiseSuppressor(JavaAudioDeviceModule.isBuiltInNoiseSuppressorSupported())
            .createAudioDeviceModule()
        PeerConnectionFactory.builder()
            .setOptions(PeerConnectionFactory.Options())
            .setAudioDeviceModule(adm)
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
            .createPeerConnectionFactory()
    }

    fun iceServers(): List<PeerConnection.IceServer> {
        val list = mutableListOf(
            PeerConnection.IceServer.builder(
                listOf(
                    "stun:stun.l.google.com:19302",
                    "stun:stun1.l.google.com:19302",
                    "stun:stun.cloudflare.com:3478",
                )
            ).createIceServer()
        )
        val turnUrls = prefs.turnUrl.split(',', ' ', '\n').map { it.trim() }.filter { it.isNotEmpty() }
        if (turnUrls.isNotEmpty()) {
            list += PeerConnection.IceServer.builder(turnUrls)
                .setUsername(prefs.turnUser)
                .setPassword(prefs.turnPass)
                .createIceServer()
        }
        return list
    }

    val hasTurn: Boolean get() = prefs.turnUrl.isNotBlank()

    fun rtcConfig(): PeerConnection.RTCConfiguration =
        PeerConnection.RTCConfiguration(iceServers()).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            keyType = PeerConnection.KeyType.ECDSA
            tcpCandidatePolicy = PeerConnection.TcpCandidatePolicy.ENABLED
            iceTransportsType = if (prefs.relayOnly && hasTurn) {
                PeerConnection.IceTransportsType.RELAY
            } else {
                PeerConnection.IceTransportsType.ALL
            }
        }
}

/** PeerConnection.Observer with no-op defaults. */
open class PcObserver : PeerConnection.Observer {
    override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
    override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) = Unit
    override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
    override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit
    override fun onIceCandidate(candidate: IceCandidate?) = Unit
    override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
    override fun onAddStream(stream: MediaStream?) = Unit
    override fun onRemoveStream(stream: MediaStream?) = Unit
    override fun onDataChannel(channel: DataChannel?) = Unit
    override fun onRenegotiationNeeded() = Unit
    override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) = Unit
    override fun onTrack(transceiver: RtpTransceiver?) = Unit
    override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) = Unit
}

private const val SDP_TIMEOUT_MS = 15_000L

private abstract class CreateObserver : SdpObserver {
    override fun onSetSuccess() = Unit
    override fun onSetFailure(error: String?) = Unit
}

private abstract class SetObserver : SdpObserver {
    override fun onCreateSuccess(sdp: SessionDescription?) = Unit
    override fun onCreateFailure(error: String?) = Unit
}

suspend fun PeerConnection.awaitCreateOffer(constraints: MediaConstraints = MediaConstraints()): SessionDescription =
    withTimeout(SDP_TIMEOUT_MS) {
        suspendCancellableCoroutine { cont ->
            createOffer(object : CreateObserver() {
                override fun onCreateSuccess(sdp: SessionDescription?) {
                    if (!cont.isActive) return
                    if (sdp != null) cont.resume(sdp) else cont.resumeWithException(IllegalStateException("null offer"))
                }

                override fun onCreateFailure(error: String?) {
                    if (cont.isActive) cont.resumeWithException(IllegalStateException("createOffer: $error"))
                }
            }, constraints)
        }
    }

suspend fun PeerConnection.awaitCreateAnswer(constraints: MediaConstraints = MediaConstraints()): SessionDescription =
    withTimeout(SDP_TIMEOUT_MS) {
        suspendCancellableCoroutine { cont ->
            createAnswer(object : CreateObserver() {
                override fun onCreateSuccess(sdp: SessionDescription?) {
                    if (!cont.isActive) return
                    if (sdp != null) cont.resume(sdp) else cont.resumeWithException(IllegalStateException("null answer"))
                }

                override fun onCreateFailure(error: String?) {
                    if (cont.isActive) cont.resumeWithException(IllegalStateException("createAnswer: $error"))
                }
            }, constraints)
        }
    }

suspend fun PeerConnection.awaitSetLocal(sdp: SessionDescription) = withTimeout(SDP_TIMEOUT_MS) {
    suspendCancellableCoroutine<Unit> { cont ->
        setLocalDescription(object : SetObserver() {
            override fun onSetSuccess() {
                if (cont.isActive) cont.resume(Unit)
            }

            override fun onSetFailure(error: String?) {
                if (cont.isActive) cont.resumeWithException(IllegalStateException("setLocal: $error"))
            }
        }, sdp)
    }
}

suspend fun PeerConnection.awaitSetRemote(sdp: SessionDescription) = withTimeout(SDP_TIMEOUT_MS) {
    suspendCancellableCoroutine<Unit> { cont ->
        setRemoteDescription(object : SetObserver() {
            override fun onSetSuccess() {
                if (cont.isActive) cont.resume(Unit)
            }

            override fun onSetFailure(error: String?) {
                if (cont.isActive) cont.resumeWithException(IllegalStateException("setRemote: $error"))
            }
        }, sdp)
    }
}

/** Ask the other side for higher-quality Opus voice (64 kbps, in-band FEC for lossy networks). */
fun tuneOpus(sdp: String): String {
    val pt = Regex("a=rtpmap:(\\d+) opus/48000").find(sdp)?.groupValues?.get(1) ?: return sdp
    val lines = sdp.split("\r\n").toMutableList()
    val i = lines.indexOfFirst { it.startsWith("a=fmtp:$pt ") }
    if (i < 0) return sdp
    var line = lines[i]
    if (!line.contains("maxaveragebitrate")) line += ";maxaveragebitrate=64000"
    if (!line.contains("useinbandfec")) line += ";useinbandfec=1"
    lines[i] = line
    return lines.joinToString("\r\n")
}

/** Set a (possibly tuned) local description, falling back to the original if the tweak is rejected. */
suspend fun PeerConnection.setLocalTuned(original: SessionDescription): SessionDescription {
    val tuned = SessionDescription(original.type, tuneOpus(original.description))
    return try {
        awaitSetLocal(tuned)
        tuned
    } catch (e: IllegalStateException) {
        awaitSetLocal(original)
        original
    }
}
