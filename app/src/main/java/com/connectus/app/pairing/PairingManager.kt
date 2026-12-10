package com.connectus.app.pairing

import android.graphics.Bitmap
import android.graphics.Color
import com.connectus.app.Engine
import com.connectus.app.core.Crypto
import com.connectus.app.core.PairCode
import com.connectus.app.core.Prefs
import com.connectus.app.core.Room
import com.connectus.app.core.Rooms
import com.connectus.app.core.b64
import com.connectus.app.core.unb64
import com.connectus.app.net.Envelope
import com.connectus.app.net.Signaling
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.security.KeyPair

/**
 * Pairing, done once with both phones together:
 *
 *  1. Phone A shows a QR code with a one-time random secret S.
 *  2. Phone B scans it; both now share a short-lived encrypted room derived from S.
 *  3. They exchange fresh ECDH (P-256) public keys inside that room and derive the
 *     long-term session secret = HKDF(ECDH, salt = S). S is then forgotten.
 *
 * Someone who later sees or photographs the QR code still cannot join: the session key also
 * depends on private keys that never left the two phones.
 */
class PairingManager(private val prefs: Prefs, private val signaling: Signaling) {
    sealed interface Status {
        data object Idle : Status
        data class ShowingCode(val code: String) : Status
        data object Joining : Status
        data object Done : Status
        data class Failed(val message: String) : Status
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _status = MutableStateFlow<Status>(Status.Idle)
    val status: StateFlow<Status> = _status

    private var room: Room? = null
    private var secret: ByteArray? = null
    private var myKeys: KeyPair? = null
    private var acceptedPartner: String? = null
    private var acceptPayload: JSONObject? = null
    private var listenJob: Job? = null
    private var helloJob: Job? = null

    /** Phone A: create the code to show. */
    fun createInvite() {
        reset()
        val s = Crypto.random(32)
        secret = s
        listen(Rooms.pairing(s))
        _status.value = Status.ShowingCode(PairCode(s, prefs.brokerUrl).encode())
    }

    /** Phone B: use a scanned or pasted code. Returns false if the code is not valid. */
    fun join(codeText: String): Boolean {
        val code = PairCode.decode(codeText) ?: return false
        reset()
        prefs.brokerUrl = code.broker
        secret = code.secret
        val keys = Crypto.newKeyPair()
        myKeys = keys
        val r = Rooms.pairing(code.secret)
        listen(r)
        _status.value = Status.Joining
        helloJob = scope.launch {
            repeat(40) {
                if (_status.value != Status.Joining) return@launch
                signaling.send(
                    r, "pair-hello",
                    JSONObject().put("name", prefs.myName).put("pub", keys.public.encoded.b64())
                )
                delay(3_000)
            }
            if (_status.value == Status.Joining) {
                _status.value = Status.Failed(
                    "Couldn't reach the other phone. Keep the code open on it, make sure both phones are online, and try again."
                )
            }
        }
        return true
    }

    fun reset() {
        listenJob?.cancel()
        helloJob?.cancel()
        room?.let { signaling.leave(it) }
        room = null
        secret = null
        myKeys = null
        acceptedPartner = null
        acceptPayload = null
        _status.value = Status.Idle
    }

    private fun listen(r: Room) {
        room = r
        signaling.connect()
        signaling.join(r)
        listenJob = scope.launch {
            signaling.incoming.collect { env -> if (env.room == r) runCatching { handle(r, env) } }
        }
    }

    private fun handle(r: Room, env: Envelope) {
        when (env.type) {
            "pair-hello" -> {
                val st = _status.value
                if (st !is Status.ShowingCode && !(st is Status.Done && env.from == acceptedPartner)) return
                if (acceptedPartner != null && env.from != acceptedPartner) return // only one phone
                if (acceptedPartner == null) {
                    val s = secret ?: return
                    val theirPub = env.data.getString("pub").unb64()
                    val keys = Crypto.newKeyPair()
                    val shared = Crypto.ecdh(keys.private, Crypto.publicKey(theirPub))
                    save(env.from, env.data.optString("name"), Rooms.deriveSession(shared, s), keys.public.encoded, theirPub)
                    acceptedPartner = env.from
                    acceptPayload = JSONObject().put("name", prefs.myName).put("pub", keys.public.encoded.b64())
                    _status.value = Status.Done
                    scope.launch {
                        // Stay a little longer to answer repeated hellos, then forget the QR secret.
                        delay(30_000)
                        signaling.leave(r)
                        secret = null
                    }
                }
                val payload = JSONObject(acceptPayload.toString()).put("to", env.from)
                signaling.send(r, "pair-accept", payload)
            }

            "pair-accept" -> {
                if (_status.value != Status.Joining) return
                if (env.data.optString("to") != prefs.deviceId) return
                val s = secret ?: return
                val keys = myKeys ?: return
                val theirPub = env.data.getString("pub").unb64()
                val shared = Crypto.ecdh(keys.private, Crypto.publicKey(theirPub))
                save(env.from, env.data.optString("name"), Rooms.deriveSession(shared, s), keys.public.encoded, theirPub)
                helloJob?.cancel()
                _status.value = Status.Done
                signaling.leave(r)
                secret = null
                myKeys = null
            }
        }
    }

    private fun save(partnerId: String, partnerName: String, session: ByteArray, myPub: ByteArray, theirPub: ByteArray) {
        prefs.sessionSecret = session
        prefs.myPublicKey = myPub
        prefs.partnerPublicKey = theirPub
        prefs.partnerSelfName = partnerName
        prefs.partnerUnpaired = false
        prefs.partnerDeviceId = partnerId // last: flips isPaired
        Engine.start()
    }

    companion object {
        fun qrBitmap(text: String, size: Int = 720): Bitmap {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 1,
            )
            val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints)
            val pixels = IntArray(size * size) { i ->
                if (m.get(i % size, i / size)) Color.BLACK else Color.WHITE
            }
            return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
        }
    }
}
