package com.slowbuild.hyperoscustom

import java.net.InetSocketAddress
import java.net.ServerSocket
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UpdateCheckerTest {
    @get:Rule val temp = TemporaryFolder()
    private val releaseUrl = "https://github.com/BuiHung1612/HyperOS-Custom/releases/tag/v1.2.0"
    private val apkUrl = "https://github.com/BuiHung1612/HyperOS-Custom/releases/download/v1.2.0/app.apk"
    private val payload = "test APK bytes".toByteArray()
    private val checksum = MessageDigest.getInstance("SHA-256").digest(payload).joinToString("") { "%02x".format(it) }

    private fun metadata(url: String = releaseUrl, assetUrl: String = apkUrl,
        name: String = "app.apk", digest: String? = "sha256:$checksum") =
        """{"tag_name":"v1.2.0","html_url":"$url","assets":[{"name":"$name","browser_download_url":"$assetUrl","size":${payload.size}${digest?.let { ",\"digest\":\"$it\"" }.orEmpty()}}]}"""

    private fun withServer(status: Int = 200, body: (String) -> Unit) {
        val server = ServerSocket().apply {
            bind(InetSocketAddress("127.0.0.1", 0))
            soTimeout = 5000
        }
        val executor = Executors.newSingleThreadExecutor()
        val response = executor.submit {
            server.accept().use { socket ->
                socket.soTimeout = 5000
                val input = socket.getInputStream().bufferedReader()
                while (!input.readLine().isNullOrEmpty()) { }
                socket.getOutputStream().apply {
                    write("HTTP/1.1 $status Test\r\nContent-Length: ${payload.size}\r\nConnection: close\r\n\r\n".toByteArray())
                    write(payload)
                    flush()
                }
            }
        }
        try {
            body("http://127.0.0.1:${server.localPort}/app.apk")
            response.get(10, TimeUnit.SECONDS)
        } finally {
            server.close()
            executor.shutdownNow()
        }
    }

    private fun assertFailure(reason: UpdateChecker.Failure, release: UpdateChecker.Release) {
        val dir = temp.newFolder()
        val result = UpdateChecker.download(release, dir) { }
        assertTrue(result is UpdateChecker.Download.Fail)
        assertEquals(reason, (result as UpdateChecker.Download.Fail).reason)
        assertTrue("Failed download must leave no APK", dir.listFiles()!!.isEmpty())
    }

    @Test fun parsesApkDigestAndSize() {
        assertEquals(UpdateChecker.Release("1.2.0", releaseUrl, apkUrl, checksum, payload.size.toLong()),
            UpdateChecker.parse(metadata(digest = "sha256:${checksum.uppercase()}")))
    }

    @Test fun missingApkOrDigestCannotBeDownloaded() {
        val noApk = UpdateChecker.parse(metadata(name = "app.aab"))!!
        assertNull(noApk.apkUrl)
        assertFailure(UpdateChecker.Failure.NO_APK, noApk)
        for (digest in listOf(null, "", "sha256:bad", "sha256:${"g".repeat(64)}")) {
            val noChecksum = UpdateChecker.parse(metadata(digest = digest))!!
            assertEquals(apkUrl, noChecksum.apkUrl)
            assertNull(noChecksum.sha256)
            assertFailure(UpdateChecker.Failure.NO_CHECKSUM, noChecksum)
        }
    }

    @Test fun requiresHttpsAndExactGithubHostForReleaseAndAsset() {
        for (url in listOf("http://github.com/x", "https://github.com.evil.example/x",
            "https://github.com@evil.example/x", "https://evil.example/github.com/x")) {
            assertNull(UpdateChecker.parse(metadata(url = url)))
            val release = UpdateChecker.parse(metadata(assetUrl = url))!!
            assertNull(release.apkUrl)
            assertFailure(UpdateChecker.Failure.NO_APK, release)
        }
    }

    @Test fun validChecksumReturnsExactDownloadedBytes() = withServer { url ->
        val progress = mutableListOf<Int>()
        val result = UpdateChecker.download(UpdateChecker.Release("1.2.0", releaseUrl, url, checksum),
            temp.newFolder(), progress::add)
        assertTrue(result is UpdateChecker.Download.Ok)
        assertArrayEquals(payload, (result as UpdateChecker.Download.Ok).file.readBytes())
        assertEquals(100, progress.last())
    }

    @Test fun checksumMismatchDeletesDownloadedApk() = withServer { url ->
        assertFailure(UpdateChecker.Failure.MISMATCH,
            UpdateChecker.Release("1.2.0", releaseUrl, url, "0".repeat(64)))
    }

    @Test fun httpErrorsLeaveNoApk() {
        for (status in listOf(404, 500)) withServer(status) { url ->
            assertFailure(UpdateChecker.Failure.NETWORK, UpdateChecker.Release("1.2.0", releaseUrl, url, checksum))
        }
    }

    @Test fun connectionFailureLeavesNoApk() {
        // A recently closed loopback port avoids external DNS and internet dependencies.
        ServerSocket().use { socket ->
            socket.bind(InetSocketAddress("127.0.0.1", 0))
            socket.close()
            assertFailure(UpdateChecker.Failure.NETWORK,
                UpdateChecker.Release("1.2.0", releaseUrl, "http://127.0.0.1:${socket.localPort}/app.apk", checksum))
        }
    }
    @Test fun newerComparesNumerically() {
        assertTrue(UpdateChecker.isNewer("1.10.0", "1.9.0"))
        assertTrue(UpdateChecker.isNewer("v1.0.1", "1.0.0"))
        assertFalse(UpdateChecker.isNewer("1.0.0", "1.0.0"))
        assertFalse(UpdateChecker.isNewer("1.0", "1.0.0"))
        assertFalse(UpdateChecker.isNewer("0.9.9", "1.0.0"))
        assertTrue(UpdateChecker.isNewer("2.0.0", "1.9.9-test.3"))
    }
    @Test fun parsesReleaseAndRejectsForeignHosts() {
        val ok = """{"tag_name":"v1.2.0","html_url":"https://github.com/BuiHung1612/HyperOS-Custom/releases/tag/v1.2.0"}"""
        assertEquals(UpdateChecker.Release("1.2.0", "https://github.com/BuiHung1612/HyperOS-Custom/releases/tag/v1.2.0"), UpdateChecker.parse(ok))
        assertNull(UpdateChecker.parse("""{"tag_name":"v1.2.0","html_url":"https://evil.example/x"}"""))
        assertNull(UpdateChecker.parse("not json"))
        assertNull(UpdateChecker.parse("""{"message":"Not Found"}"""))
    }
}
