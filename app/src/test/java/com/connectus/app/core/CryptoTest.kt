package com.connectus.app.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CryptoTest {

    private fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun hkdf_matches_rfc5869_test_case_1() {
        val okm = Crypto.hkdf(
            ikm = hex("0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b"),
            salt = hex("000102030405060708090a0b0c"),
            info = hex("f0f1f2f3f4f5f6f7f8f9"),
            length = 42,
        )
        assertEquals(
            "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865",
            okm.toHex(),
        )
    }

    @Test
    fun seal_open_roundtrip_and_tamper_detection() {
        val key = Crypto.random(32)
        val aad = "cu1/s/topic".toByteArray()
        val msg = "call-invite ❤️".toByteArray()
        val sealed = Crypto.seal(key, msg, aad)
        assertArrayEquals(msg, Crypto.open(key, sealed, aad))

        // Same plaintext encrypts differently every time (fresh IV).
        assertFalse(sealed.contentEquals(Crypto.seal(key, msg, aad)))

        val tampered = sealed.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
        assertTrue(runCatching { Crypto.open(key, tampered, aad) }.isFailure)
        assertTrue(runCatching { Crypto.open(Crypto.random(32), sealed, aad) }.isFailure)
        assertTrue(runCatching { Crypto.open(key, sealed, "other/topic".toByteArray()) }.isFailure)
    }

    @Test
    fun both_phones_derive_the_same_session_room() {
        val qrSecret = Crypto.random(32)
        val a = Crypto.newKeyPair()
        val b = Crypto.newKeyPair()

        // Keys travel as X.509-encoded bytes.
        val sharedA = Crypto.ecdh(a.private, Crypto.publicKey(b.public.encoded))
        val sharedB = Crypto.ecdh(b.private, Crypto.publicKey(a.public.encoded))
        assertArrayEquals(sharedA, sharedB)

        val roomA = Rooms.session(Rooms.deriveSession(sharedA, qrSecret))
        val roomB = Rooms.session(Rooms.deriveSession(sharedB, qrSecret))
        assertEquals(roomA.topic, roomB.topic)
        assertArrayEquals(roomA.key, roomB.key)

        // Someone with only the QR secret ends up somewhere else entirely.
        val eve = Crypto.newKeyPair()
        val eveShared = Crypto.ecdh(eve.private, Crypto.publicKey(a.public.encoded))
        val eveRoom = Rooms.session(Rooms.deriveSession(eveShared, qrSecret))
        assertNotEquals(roomA.topic, eveRoom.topic)

        // Pairing room and session room never collide.
        assertNotEquals(Rooms.pairing(qrSecret).topic, roomA.topic)
        assertTrue(roomA.topic.startsWith("cu1/s/"))
    }

    @Test
    fun safety_number_is_symmetric_and_well_formed() {
        val a = Crypto.newKeyPair().public.encoded
        val b = Crypto.newKeyPair().public.encoded
        val ab = Crypto.safetyNumber(a, b)
        assertEquals(ab, Crypto.safetyNumber(b, a))
        val digits = ab.filter { it.isDigit() }
        assertEquals(60, digits.length)
        assertEquals(3, ab.lines().size)
        assertNotEquals(ab, Crypto.safetyNumber(a, Crypto.newKeyPair().public.encoded))
    }

    @Test
    fun pair_code_roundtrip_and_rejects_garbage() {
        val code = PairCode(Crypto.random(32), "ssl://broker.hivemq.com:8883")
        val text = code.encode()
        assertTrue(text.startsWith("CU1."))
        assertEquals(code, PairCode.decode(text))
        assertEquals(code, PairCode.decode("  $text\n"))

        assertNull(PairCode.decode("hello"))
        assertNull(PairCode.decode("CU1.abc.def"))
        assertNull(PairCode.decode(text.replace("CU1.", "CU2.")))
        val badBroker = "CU1." + Crypto.random(32).b64() + "." + "http://evil".toByteArray().b64()
        assertNull(PairCode.decode(badBroker))
    }
}
