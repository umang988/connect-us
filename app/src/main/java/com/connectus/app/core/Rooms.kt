package com.connectus.app.core

/**
 * A "room" is an MQTT topic plus the AES key that encrypts everything published to it.
 * The topic name is a hash, so the broker cannot link it to either person.
 */
class Room(val topic: String, val key: ByteArray) {
    override fun equals(other: Any?) = other is Room && other.topic == topic
    override fun hashCode() = topic.hashCode()
}

object Rooms {
    private val EMPTY = ByteArray(0)

    /** Long-term room for the paired couple (derived from the ECDH session secret). */
    fun session(secret: ByteArray) = Room(
        topic = "cu1/s/" + Crypto.hkdf(secret, EMPTY, "connectus-topic-v1", 16).toHex(),
        key = Crypto.hkdf(secret, EMPTY, "connectus-key-v1", 32),
    )

    /** Short-lived room used only while pairing (derived from the QR secret). */
    fun pairing(secret: ByteArray) = Room(
        topic = "cu1/p/" + Crypto.hkdf(secret, EMPTY, "connectus-pair-topic-v1", 16).toHex(),
        key = Crypto.hkdf(secret, EMPTY, "connectus-pair-key-v1", 32),
    )

    /** Session secret = HKDF(ECDH shared secret, salt = QR secret). */
    fun deriveSession(ecdhSecret: ByteArray, pairingSecret: ByteArray): ByteArray =
        Crypto.hkdf(ecdhSecret, pairingSecret, "connectus-session-v1", 32)
}

/** What the QR code carries: a one-time 256-bit secret and the doorbell server address. */
data class PairCode(val secret: ByteArray, val broker: String) {
    fun encode(): String = "CU1." + secret.b64() + "." + broker.toByteArray(Charsets.UTF_8).b64()

    companion object {
        fun decode(text: String): PairCode? = runCatching {
            val parts = text.trim().split('.')
            require(parts.size == 3 && parts[0] == "CU1")
            val secret = parts[1].unb64()
            require(secret.size == 32)
            val broker = String(parts[2].unb64(), Charsets.UTF_8)
            require(broker.startsWith("ssl://") || broker.startsWith("tcp://") ||
                broker.startsWith("wss://") || broker.startsWith("ws://"))
            PairCode(secret, broker)
        }.getOrNull()
    }

    override fun equals(other: Any?) =
        other is PairCode && other.secret.contentEquals(secret) && other.broker == broker

    override fun hashCode() = secret.contentHashCode() * 31 + broker.hashCode()
}
