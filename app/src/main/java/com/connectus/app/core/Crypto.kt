package com.connectus.app.core

import java.io.ByteArrayOutputStream
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Small, dependency-free crypto toolbox (pure JVM, unit-testable). */
object Crypto {
    private val rng = SecureRandom()
    const val IV_LEN = 12

    fun random(n: Int): ByteArray = ByteArray(n).also { rng.nextBytes(it) }

    fun randomHex(nBytes: Int): String = random(nBytes).toHex()

    fun sha256(vararg parts: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").run { parts.forEach { update(it) }; digest() }

    fun hmac(key: ByteArray, data: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(key, "HmacSHA256"))
            doFinal(data)
        }

    /** RFC 5869 HKDF-SHA256. */
    fun hkdf(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val prk = hmac(if (salt.isEmpty()) ByteArray(32) else salt, ikm)
        val out = ByteArrayOutputStream()
        var t = ByteArray(0)
        var counter = 1
        while (out.size() < length) {
            t = hmac(prk, t + info + byteArrayOf(counter.toByte()))
            out.write(t)
            counter++
        }
        return out.toByteArray().copyOf(length)
    }

    fun hkdf(ikm: ByteArray, salt: ByteArray, info: String, length: Int): ByteArray =
        hkdf(ikm, salt, info.toByteArray(Charsets.UTF_8), length)

    /** AES-256-GCM. Output = iv(12) || ciphertext+tag. */
    fun seal(key: ByteArray, plain: ByteArray, aad: ByteArray? = null): ByteArray {
        val iv = random(IV_LEN)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        if (aad != null) c.updateAAD(aad)
        return iv + c.doFinal(plain)
    }

    /** Throws on tampering or wrong key. */
    fun open(key: ByteArray, sealed: ByteArray, aad: ByteArray? = null): ByteArray {
        require(sealed.size > IV_LEN + 16) { "ciphertext too short" }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, sealed, 0, IV_LEN))
        if (aad != null) c.updateAAD(aad)
        return c.doFinal(sealed, IV_LEN, sealed.size - IV_LEN)
    }

    // ---- ECDH (P-256) ----

    fun newKeyPair(): KeyPair =
        KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1"), rng) }
            .generateKeyPair()

    fun publicKey(encoded: ByteArray): PublicKey =
        KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(encoded))

    fun privateKey(encoded: ByteArray): PrivateKey =
        KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(encoded))

    fun ecdh(priv: PrivateKey, pub: PublicKey): ByteArray =
        KeyAgreement.getInstance("ECDH").run {
            init(priv)
            doPhase(pub, true)
            generateSecret()
        }

    /**
     * 60-digit security code both partners can compare (like a safety number).
     * Order-independent: both phones compute the same digits.
     */
    fun safetyNumber(pubA: ByteArray, pubB: ByteArray): String {
        val (first, second) = if (compare(pubA, pubB) <= 0) pubA to pubB else pubB to pubA
        var digest = MessageDigest.getInstance("SHA-512").digest(first + second)
        repeat(1024) { digest = MessageDigest.getInstance("SHA-512").digest(digest + first) }
        val sb = StringBuilder()
        for (i in 0 until 12) {
            var v = 0L
            for (j in 0 until 5) v = (v shl 8) or (digest[i * 5 + j].toLong() and 0xff)
            sb.append((v % 100000).toString().padStart(5, '0'))
            if (i != 11) sb.append(if (i % 4 == 3) '\n' else ' ')
        }
        return sb.toString()
    }

    private fun compare(a: ByteArray, b: ByteArray): Int {
        for (i in 0 until minOf(a.size, b.size)) {
            val d = (a[i].toInt() and 0xff) - (b[i].toInt() and 0xff)
            if (d != 0) return d
        }
        return a.size - b.size
    }
}

fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
fun ByteArray.b64(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(this)
fun String.unb64(): ByteArray = Base64.getUrlDecoder().decode(this)
