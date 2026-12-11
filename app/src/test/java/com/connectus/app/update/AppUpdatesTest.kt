package com.connectus.app.update

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/** Finding a newer version on GitHub, downloading it, and what Settings shows on the way. */
class AppUpdatesTest {
    @get:Rule val tmp = TemporaryFolder()

    /** Trimmed from a real api.github.com/repos/…/releases/latest answer. */
    private fun releaseJson(
        tag: String = "v1.1.0",
        assetName: String = "connect-us-1.1.0.apk",
        body: String? = "\"### Added\\r\\n- Update from Settings\\r\\n\\r\\n### Fixed\\r\\n- Camera flip\"",
    ) = """
        {
          "tag_name": "$tag",
          "name": "Connect Us 1.1.0",
          "draft": false,
          "prerelease": false,
          "body": $body,
          "assets": [
            {"name": "checksums.txt", "size": 80, "browser_download_url": "https://github.com/umang988/connect-us/releases/download/$tag/checksums.txt"},
            {"name": "$assetName", "size": 9682696, "content_type": "application/vnd.android.package-archive",
             "browser_download_url": "https://github.com/umang988/connect-us/releases/download/$tag/$assetName"}
          ]
        }
    """.trimIndent()

    @Test fun readsTheApkOfTheLatestRelease() {
        val release = parseRelease(releaseJson())!!
        assertEquals("1.1.0", release.version)
        assertEquals("https://github.com/umang988/connect-us/releases/download/v1.1.0/connect-us-1.1.0.apk", release.apkUrl)
        assertEquals(9682696L, release.apkSize)
        assertEquals("### Added\n- Update from Settings\n\n### Fixed\n- Camera flip", release.notes)
    }

    @Test fun releaseWithoutNotesOrApk() {
        assertEquals("", parseRelease(releaseJson(body = "null"))!!.notes)
        assertNull("no APK attached", parseRelease(releaseJson(assetName = "source.zip")))
        assertNull("not a version tag", parseRelease(releaseJson(tag = "latest")))
    }

    @Test fun comparesVersionsAsNumbers() {
        assertTrue(isNewer("1.1.0", "1.0.0"))
        assertTrue(isNewer("1.10.0", "1.9.0"))
        assertTrue(isNewer("1.0.1", "1.0.0"))
        assertTrue(isNewer("2.0.0", "1.12.4"))
        assertFalse(isNewer("1.0.0", "1.0.0"))
        assertFalse(isNewer("1.0", "1.0.0"))
        assertFalse(isNewer("1.0.0", "1.1.0"))
        assertFalse(isNewer("v1.0.0", "1.0.0"))
    }

    @Test fun majorUpgradeNeedsBothPhones() {
        assertTrue(isMajorUpgrade("2.0.0", "1.9.3"))
        assertFalse(isMajorUpgrade("1.9.0", "1.0.0"))
        assertFalse(isMajorUpgrade("1.0.1", "1.0.0"))
    }

    @Test fun notesReadAsPlainText() {
        val changelog = """
            ### Added
            - Seven color palettes in Settings › Colors: **Citrus glow** (the new default).
            - See [the docs](https://example.com) and `Settings`.



            ### Fixed
            * Flip camera
        """.trimIndent()
        assertEquals(
            "Added\n• Seven color palettes in Settings › Colors: Citrus glow (the new default).\n" +
                "• See the docs and Settings.\n\nFixed\n• Flip camera",
            readableNotes(changelog),
        )
    }

    private val v110 = Release("1.1.0", "https://example.invalid/connect-us-1.1.0.apk", 9_700_000)

    private class FakeReleases(var latest: Release?, var fail: Boolean = false) : Releases {
        var downloads = 0
        var cleared = false
        override suspend fun latest(): Release? = if (fail) throw IOException("offline") else latest
        override suspend fun download(release: Release, onProgress: (Float) -> Unit): File {
            downloads++
            if (fail) throw IOException("offline")
            onProgress(0.5f)
            return File("connect-us-${release.version}.apk")
        }
        override suspend fun clear() {
            cleared = true
        }
    }

    /** Work runs straight away on the calling thread, so each step is finished when the call returns. */
    private fun updater(releases: Releases, current: String = "1.0.0") =
        AppUpdater(releases, current, CoroutineScope(Dispatchers.Unconfined)).apply { refresh() }

    @Test fun offersANewerVersionAndHandsItToTheInstaller() {
        val releases = FakeReleases(v110)
        val updates = updater(releases)
        assertEquals(UpdateState.Available(v110), updates.state.value)
        assertNull("nothing to install before the tap", updates.install.value)

        updates.onTap()
        val apk = File("connect-us-1.1.0.apk")
        assertEquals(UpdateState.Downloaded(v110, apk), updates.state.value)
        assertEquals(apk, updates.install.value)
        updates.installerOpened()
        assertNull(updates.install.value)

        // The installer was closed by mistake: tapping again reopens it without downloading again.
        updates.onTap()
        assertEquals(apk, updates.install.value)
        // Opening Settings again keeps the downloaded update instead of looking again.
        updates.refresh()
        assertEquals(UpdateState.Downloaded(v110, apk), updates.state.value)
        assertEquals(1, releases.downloads)
    }

    @Test fun sameOrOlderVersionIsUpToDate() {
        val releases = FakeReleases(Release("1.0.0", v110.apkUrl, 0))
        val updates = updater(releases)
        assertEquals(UpdateState.UpToDate, updates.state.value)
        assertTrue("the APK of an update already installed is deleted", releases.cleared)

        assertEquals(UpdateState.UpToDate, updater(FakeReleases(latest = null)).state.value)

        // A version published while the app was open shows up the next time Settings opens.
        releases.latest = v110
        updates.refresh()
        assertEquals(UpdateState.Available(v110), updates.state.value)
    }

    @Test fun offlineCheckAndDownloadCanBeTriedAgain() {
        val releases = FakeReleases(v110, fail = true)
        val updates = updater(releases)
        val failed = updates.state.value as UpdateState.Failed
        assertNull(failed.release)
        assertTrue(failed.message.startsWith("Couldn't reach GitHub"))

        releases.fail = false
        updates.onTap()
        assertEquals(UpdateState.Available(v110), updates.state.value)

        releases.fail = true
        updates.onTap()
        assertEquals("a failed download keeps the release, so the next tap downloads", v110, (updates.state.value as UpdateState.Failed).release)
        releases.fail = false
        updates.onTap()
        assertTrue(updates.state.value is UpdateState.Downloaded)
    }

    private var server: ServerSocket? = null

    @After fun stopServer() {
        server?.close()
    }

    /** A local stand-in for GitHub: [routes] maps a path to its status and body. Returns the base URL. */
    private fun serve(vararg routes: Pair<String, Pair<Int, ByteArray>>): String {
        val socket = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
        server = socket
        thread(isDaemon = true) {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                client.use {
                    val request = client.getInputStream().bufferedReader()
                    val path = request.readLine().orEmpty().split(' ').getOrElse(1) { "/" }
                    // Read the headers too: closing with them unread can reset the connection before the answer arrives.
                    while (!request.readLine().isNullOrEmpty()) Unit
                    val (code, body) = routes.toMap()[path] ?: (404 to ByteArray(0))
                    val out = client.getOutputStream()
                    out.write("HTTP/1.1 $code X\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                    out.write(body)
                    out.flush()
                }
            }
        }
        return "http://127.0.0.1:${socket.localPort}"
    }

    @Test fun downloadsTheApkIntoTheCache() = runBlocking {
        val apkBytes = ByteArray(200_000) { (it % 251).toByte() }
        val base = serve(
            "/latest" to (200 to releaseJson().toByteArray()),
            "/apk" to (200 to apkBytes),
        )
        val cache = tmp.newFolder("cache")
        val releases = GitHubReleases(cache, "test", latestUrl = "$base/latest", work = Dispatchers.Unconfined)
        assertEquals("1.1.0", releases.latest()!!.version)

        val progress = mutableListOf<Float>()
        val apk = releases.download(Release("1.1.0", "$base/apk", apkBytes.size.toLong())) { progress += it }
        assertArrayEquals(apkBytes, apk.readBytes())
        assertEquals(File(cache, "updates/connect-us-1.1.0.apk"), apk)
        assertEquals(1f, progress.last())
        assertEquals("no half-finished file is left", listOf(apk.name), apk.parentFile!!.list()!!.toList())

        releases.clear()
        assertFalse(apk.exists())
    }

    @Test fun nothingPublishedAndBrokenDownloads() = runBlocking {
        val base = serve("/missing" to (404 to ByteArray(0)), "/short" to (200 to ByteArray(1000)))
        val cache = tmp.newFolder("cache")
        assertNull(GitHubReleases(cache, "test", latestUrl = "$base/missing", work = Dispatchers.Unconfined).latest())

        val releases = GitHubReleases(cache, "test", work = Dispatchers.Unconfined)
        try {
            // GitHub said 5000 bytes but only 1000 came.
            releases.download(Release("1.1.0", "$base/short", 5000)) {}
            fail("a cut-off download is not kept")
        } catch (_: IOException) {
        }
        assertEquals(emptyList<String>(), File(cache, "updates").list()!!.toList())
    }
}
