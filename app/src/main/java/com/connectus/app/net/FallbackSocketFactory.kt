package com.connectus.app.net

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.ConnectException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketAddress
import java.net.SocketException
import javax.net.SocketFactory
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Paho only tries the first address DNS returns. On IPv6-first networks (common on Indian
 * mobile and home broadband) that's often an IPv6 address the broker doesn't listen on, and
 * the connection fails. This factory tries every address (IPv4 first, then IPv6) and then
 * does TLS itself, with SNI and strict hostname verification.
 *
 * Used with a tcp:// URI so Paho treats the result as a plain socket.
 */
class FallbackSocketFactory(private val tls: Boolean) : SocketFactory() {
    override fun createSocket(): Socket = FallbackSocket(tls)

    override fun createSocket(host: String, port: Int): Socket =
        FallbackSocket(tls).apply { connect(InetSocketAddress.createUnresolved(host, port)) }

    override fun createSocket(host: String, port: Int, localHost: InetAddress?, localPort: Int): Socket =
        createSocket(host, port)

    override fun createSocket(host: InetAddress, port: Int): Socket =
        FallbackSocket(tls).apply { connect(InetSocketAddress(host, port)) }

    override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress?, localPort: Int): Socket =
        createSocket(address, port)
}

private class FallbackSocket(private val tls: Boolean) : Socket() {
    @Volatile private var inner: Socket? = null
    private var timeout = 0

    override fun connect(endpoint: SocketAddress) = connect(endpoint, 0)

    override fun connect(endpoint: SocketAddress, timeout: Int) {
        val ep = endpoint as InetSocketAddress
        val host = ep.hostString
        val port = ep.port
        val addresses = InetAddress.getAllByName(host).sortedBy { if (it is Inet4Address) 0 else 1 }
        val perAttempt = if (timeout in 1..8_000) timeout else 8_000
        var last: IOException? = null
        for (addr in addresses) {
            val s = Socket()
            try {
                s.connect(InetSocketAddress(addr, port), perAttempt)
                s.tcpNoDelay = true
                s.keepAlive = true
                val connected = if (tls) wrapTls(s, host, port) else s
                connected.soTimeout = this.timeout
                inner = connected
                return
            } catch (e: IOException) {
                last = e
                runCatching { s.close() }
            }
        }
        throw ConnectException("Could not connect to $host:$port (${addresses.size} addresses): ${last?.message}")
    }

    private fun wrapTls(plain: Socket, host: String, port: Int): Socket {
        val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
        val ssl = factory.createSocket(plain, host, port, true) as SSLSocket
        ssl.sslParameters = ssl.sslParameters.apply {
            endpointIdentificationAlgorithm = "HTTPS"
            serverNames = listOf(SNIHostName(host))
        }
        ssl.soTimeout = 15_000
        ssl.startHandshake()
        if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(host, ssl.session)) {
            runCatching { ssl.close() }
            throw SSLPeerUnverifiedException("Certificate does not match $host")
        }
        return ssl
    }

    private fun socket(): Socket = inner ?: throw SocketException("Socket is not connected")

    override fun getInputStream(): InputStream = socket().getInputStream()
    override fun getOutputStream(): OutputStream = socket().getOutputStream()

    override fun setSoTimeout(timeout: Int) {
        this.timeout = timeout
        inner?.soTimeout = timeout
    }

    override fun getSoTimeout(): Int = inner?.soTimeout ?: timeout
    override fun isConnected(): Boolean = inner?.isConnected == true
    override fun isClosed(): Boolean = inner?.isClosed ?: false
    override fun getInetAddress(): InetAddress? = inner?.inetAddress
    override fun getPort(): Int = inner?.port ?: 0
    override fun getLocalAddress(): InetAddress? = inner?.localAddress
    override fun getLocalPort(): Int = inner?.localPort ?: -1
    override fun getRemoteSocketAddress(): SocketAddress? = inner?.remoteSocketAddress
    override fun getLocalSocketAddress(): SocketAddress? = inner?.localSocketAddress

    override fun shutdownInput() {
        val s = inner ?: return
        if (s !is SSLSocket) runCatching { s.shutdownInput() }
    }

    override fun shutdownOutput() {
        val s = inner ?: return
        if (s !is SSLSocket) runCatching { s.shutdownOutput() }
    }

    override fun close() {
        runCatching { inner?.close() }
        runCatching { super.close() }
    }
}
