package com.connectus.app.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.util.Log
import com.connectus.app.core.Crypto
import com.connectus.app.core.Prefs
import com.connectus.app.core.Room
import com.connectus.app.core.b64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.eclipse.paho.client.mqttv3.DisconnectedBufferOptions
import org.eclipse.paho.client.mqttv3.IMqttActionListener
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.IMqttToken
import org.eclipse.paho.client.mqttv3.MqttAsyncClient
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import org.json.JSONObject
import javax.net.ssl.SSLSocketFactory
import kotlin.math.abs
import kotlin.math.min

/** A decrypted, authenticated message from the other phone. */
class Envelope(val room: Room, val from: String, val type: String, val ts: Long, val data: JSONObject)

/**
 * The "doorbell". Connects to an MQTT broker and exchanges tiny encrypted envelopes
 * (call invites, WebRTC connection offers, presence). Chat messages, files and call
 * audio/video never pass through here: they go phone-to-phone over WebRTC.
 *
 * Everything published is AES-256-GCM encrypted with a key only the two phones know,
 * is never retained by the broker, and uses a clean session (nothing is queued server-side).
 */
class Signaling(context: Context, private val prefs: Prefs) {
    enum class State { DISCONNECTED, CONNECTING, CONNECTED }

    private val ctx = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(State.DISCONNECTED)
    val state: StateFlow<State> = _state

    private val _incoming = MutableSharedFlow<Envelope>(extraBufferCapacity = 256)
    val incoming: SharedFlow<Envelope> = _incoming

    private val lock = Any()
    private var client: MqttAsyncClient? = null
    private var clientBroker: String? = null
    private var everConnected = false
    private var wanted = false
    private var retryJob: Job? = null
    private var retryDelayMs = 2_000L
    private val rooms = LinkedHashSet<Room>()
    @Volatile private var willRoom: Room? = null

    /** Replay protection: GCM IVs we've already accepted (bounded). */
    private val seenIvs = object : LinkedHashMap<String, Long>(512, 0.75f, false) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?) = size > 4000
    }

    init {
        runCatching {
            ctx.getSystemService(ConnectivityManager::class.java)
                .registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) = kick()
                })
        }
    }

    /** Room whose subscribers get an encrypted "went offline" notice if this phone drops off. */
    fun setWillRoom(room: Room?) {
        willRoom = room
    }

    fun join(room: Room) {
        synchronized(rooms) { if (!rooms.add(room)) return }
        subscribe(room)
    }

    fun leave(room: Room) {
        synchronized(rooms) { if (!rooms.remove(room)) return }
        runCatching { client?.unsubscribe(room.topic) }
    }

    fun connect() {
        synchronized(lock) {
            wanted = true
            val broker = prefs.brokerUrl
            if (client != null && clientBroker == broker) {
                if (_state.value == State.DISCONNECTED) startConnect()
                return
            }
            closeClientLocked()
            client = createClient(broker)
            clientBroker = broker
            everConnected = false
            startConnect()
        }
    }

    fun disconnect() {
        synchronized(lock) {
            wanted = false
            retryJob?.cancel()
            closeClientLocked()
            _state.value = State.DISCONNECTED
        }
    }

    /** Publish an encrypted envelope. Returns false if it could not be queued. */
    fun send(room: Room, type: String, data: JSONObject = JSONObject(), qos: Int = 1): Boolean {
        val c = client ?: return false
        return try {
            c.publish(room.topic, seal(room, type, data), qos, false)
            true
        } catch (e: Exception) {
            Log.w(TAG, "publish $type failed: ${e.message}")
            false
        }
    }

    // ---------------------------------------------------------------------------------------

    private fun createClient(broker: String): MqttAsyncClient {
        val clientId = "cu-" + Crypto.randomHex(10)
        // ssl:// is handled by FallbackSocketFactory (TLS done there), so Paho sees tcp://
        val uri = if (broker.startsWith("ssl://")) "tcp://" + broker.removePrefix("ssl://") else broker
        val c = MqttAsyncClient(uri, clientId, MemoryPersistence(), AlarmPingSender(ctx))
        c.setCallback(callback)
        c.setBufferOpts(DisconnectedBufferOptions().apply {
            isBufferEnabled = true
            bufferSize = 200
            isPersistBuffer = false
            isDeleteOldestMessages = true
        })
        return c
    }

    private fun options(broker: String) = MqttConnectOptions().apply {
        isCleanSession = true
        isAutomaticReconnect = true
        maxReconnectDelay = 30_000
        keepAliveInterval = KEEP_ALIVE_SECONDS
        connectionTimeout = 20
        mqttVersion = MqttConnectOptions.MQTT_VERSION_3_1_1
        when {
            broker.startsWith("ssl://") -> socketFactory = FallbackSocketFactory(tls = true)
            broker.startsWith("tcp://") -> socketFactory = FallbackSocketFactory(tls = false)
            broker.startsWith("wss://") -> {
                socketFactory = SSLSocketFactory.getDefault()
                isHttpsHostnameVerificationEnabled = true
            }
        }
        willRoom?.let { setWill(it.topic, seal(it, "will", JSONObject()), 1, false) }
    }

    private fun startConnect() {
        val c = client ?: return
        val broker = clientBroker ?: return
        if (_state.value != State.DISCONNECTED) return
        _state.value = State.CONNECTING
        try {
            c.connect(options(broker), null, object : IMqttActionListener {
                override fun onSuccess(asyncActionToken: IMqttToken?) {
                    retryDelayMs = 2_000L
                }

                override fun onFailure(asyncActionToken: IMqttToken?, exception: Throwable?) {
                    Log.w(TAG, "connect failed: ${exception?.message}", exception)
                    _state.value = State.DISCONNECTED
                    scheduleRetry()
                }
            })
        } catch (e: Exception) {
            Log.w(TAG, "connect threw: ${e.message}")
            _state.value = State.DISCONNECTED
            scheduleRetry()
        }
    }

    private fun scheduleRetry() {
        if (!wanted) return
        retryJob?.cancel()
        val wait = retryDelayMs
        retryDelayMs = min(retryDelayMs * 2, 60_000L)
        retryJob = scope.launch {
            delay(wait)
            synchronized(lock) { if (wanted && _state.value == State.DISCONNECTED) startConnect() }
        }
    }

    /** Network came back: reconnect now instead of waiting for the backoff. */
    private fun kick() {
        synchronized(lock) {
            if (!wanted || _state.value == State.CONNECTED) return
            val c = client ?: return
            if (everConnected) {
                runCatching { c.reconnect() }
            } else if (_state.value == State.DISCONNECTED) {
                retryJob?.cancel()
                retryDelayMs = 2_000L
                startConnect()
            }
        }
    }

    private fun closeClientLocked() {
        val c = client ?: return
        client = null
        clientBroker = null
        scope.launch {
            runCatching { if (c.isConnected) c.disconnect(1_000).waitForCompletion(1_500) }
            runCatching { c.close(true) }
        }
    }

    private fun subscribe(room: Room) {
        val c = client ?: return
        if (!c.isConnected) return // (re)subscribed in connectComplete
        runCatching { c.subscribe(room.topic, 1) }
            .onFailure { Log.w(TAG, "subscribe failed: ${it.message}") }
    }

    private val callback = object : MqttCallbackExtended {
        override fun connectComplete(reconnect: Boolean, serverURI: String?) {
            everConnected = true
            val toJoin = synchronized(rooms) { rooms.toList() }
            toJoin.forEach { subscribe(it) }
            _state.value = State.CONNECTED
        }

        override fun connectionLost(cause: Throwable?) {
            Log.w(TAG, "connection lost: ${cause?.message}")
            _state.value = State.CONNECTING // Paho auto-reconnects
        }

        override fun messageArrived(topic: String?, message: MqttMessage?) {
            try {
                if (topic != null && message != null) handle(topic, message.payload)
            } catch (e: Exception) {
                Log.w(TAG, "bad envelope: ${e.message}")
            }
        }

        override fun deliveryComplete(token: IMqttDeliveryToken?) = Unit
    }

    private fun handle(topic: String, payload: ByteArray) {
        val room = synchronized(rooms) { rooms.firstOrNull { it.topic == topic } } ?: return
        val plain = runCatching { Crypto.open(room.key, payload, topic.toByteArray()) }.getOrNull()
            ?: return // not ours / tampered
        val now = System.currentTimeMillis()
        val iv = payload.copyOf(Crypto.IV_LEN).b64()
        synchronized(seenIvs) {
            if (seenIvs.containsKey(iv)) return
            seenIvs[iv] = now
        }
        val json = JSONObject(String(plain, Charsets.UTF_8))
        val from = json.optString("f")
        if (from.isEmpty() || from == prefs.deviceId) return
        val type = json.optString("t")
        val ts = json.optLong("ts")
        if (type != "will" && abs(now - ts) > MAX_AGE_MS) return
        _incoming.tryEmit(Envelope(room, from, type, ts, json.optJSONObject("d") ?: JSONObject()))
    }

    private fun seal(room: Room, type: String, data: JSONObject): ByteArray {
        val body = JSONObject()
            .put("f", prefs.deviceId)
            .put("t", type)
            .put("ts", System.currentTimeMillis())
            .put("d", data)
        return Crypto.seal(room.key, body.toString().toByteArray(Charsets.UTF_8), room.topic.toByteArray())
    }

    companion object {
        private const val TAG = "Signaling"
        private const val KEEP_ALIVE_SECONDS = 120
        private const val MAX_AGE_MS = 60 * 60_000L
    }
}
