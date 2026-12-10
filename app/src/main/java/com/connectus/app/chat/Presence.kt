package com.connectus.app.chat

import com.connectus.app.core.Prefs
import com.connectus.app.core.Room
import com.connectus.app.net.Envelope
import com.connectus.app.net.Signaling
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

/** "online", "typing…" and "last seen" for the partner. */
class Presence(private val prefs: Prefs, private val signaling: Signaling) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _active = MutableStateFlow(false)
    val partnerActive: StateFlow<Boolean> = _active
    private val _typing = MutableStateFlow(false)
    val partnerTyping: StateFlow<Boolean> = _typing
    private val _lastSeen = MutableStateFlow(prefs.partnerLastSeen)
    val partnerLastSeen: StateFlow<Long> = _lastSeen

    @Volatile var room: Room? = null
    /** Called when the partner's phone shows up on the doorbell. */
    @Volatile var onPartnerSeen: () -> Unit = {}
    @Volatile var amForeground: () -> Boolean = { false }

    private var expireJob: Job? = null
    private var typingJob: Job? = null

    fun announce(active: Boolean, reply: Boolean = false) {
        val r = room ?: return
        signaling.send(
            r, "presence",
            JSONObject().put("a", active).put("r", reply).put("n", prefs.myName),
            qos = 0,
        )
    }

    fun onPresence(env: Envelope) {
        val active = env.data.optBoolean("a")
        env.data.optString("n").takeIf { it.isNotBlank() && it != prefs.partnerSelfName }?.let {
            prefs.partnerSelfName = it
        }
        setActive(active)
        if (!env.data.optBoolean("r")) announce(amForeground(), reply = true)
        onPartnerSeen()
    }

    fun onWill() = setActive(false)

    fun setTyping(on: Boolean) {
        _typing.value = on
        typingJob?.cancel()
        if (on) typingJob = scope.launch {
            delay(6_000)
            _typing.value = false
        }
    }

    private fun setActive(active: Boolean) {
        val now = System.currentTimeMillis()
        if (active || _active.value) {
            _lastSeen.value = now
            prefs.partnerLastSeen = now
        }
        _active.value = active
        if (!active) _typing.value = false
        expireJob?.cancel()
        if (active) expireJob = scope.launch {
            // No heartbeat for a while: treat as gone (app killed / no network).
            delay(110_000)
            setActive(false)
        }
    }
}
