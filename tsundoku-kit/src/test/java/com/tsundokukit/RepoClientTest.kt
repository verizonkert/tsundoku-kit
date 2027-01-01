package com.tsundokukit

import com.tsundokukit.repo.ChecksumMismatchException
import com.tsundokukit.repo.ContentWarning
import com.tsundokukit.repo.ProtoExtensionEntry
import com.tsundokukit.repo.ProtoExtensionList
import com.tsundokukit.repo.ProtoExtensionRepoIndex
import com.tsundokukit.repo.ProtoExtensionResources
import com.tsundokukit.repo.ProtoExtensionSourceEntry
import com.tsundokukit.repo.RepoClient
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.protobuf.ProtoBuf
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream

class RepoClientTest {

    private val client = RepoClient(OkHttpClient())

    @Test
    fun `parses NovelSourcery index json`() {
        val sampleJson = """
            {
              "name": "NovelSourcery",
              "badgeLabel": "NS",
              "signingKey": "4281820d4866bb71bed3dec5224aad9cf4633d44a113682cfb0c3b1cfd71702d",
              "contact": {
                "website": "https://novelsourcery.github.io",
                "discord": "https://discord.gg/JG2K2jTjd6"
              },
              "iconUrl": "https://novelsourcery.github.io/android-chrome-192x192.png",
              "extensionList": {
                "extensions": [
                  {
                    "name": "Asianfanfics",
                    "packageName": "eu.kanade.tachiyomi.novelextension.all.asianfanfics",
                    "resources": {
                      "apkUrl": "https://github.com/NovelSourcery/extensions/releases/download/838a38c/tachiyomi-all.asianfanfics-v1.6.1.apk",
                      "iconUrl": "https://cdn.jsdelivr.net/gh/novelsourcery/extensions-source@main/src/all/asianfanfics/res/mipmap-xhdpi/ic_launcher.png",
                      "jarUrl": "https://github.com/NovelSourcery/extensions/releases/download/838a38c/tachiyomi-all.asianfanfics-v1.6.1.jar"
                    },
                    "extensionLib": "1.6",
                    "versionCode": "106001",
                    "versionName": "1.6.1",
                    "contentWarning": "CONTENT_WARNING_MIXED",
                    "sources": [
                      {
                        "id": "1209875535310282845",
                        "name": "Asianfanfics",
                        "language": "all",
                        "homeUrl": "https://www.asianfanfics.com"
                      }
                    ],
                    "isNovel": true
                  }
                ]
              }
            }
        """.trimIndent()

        val index = client.parseIndex(sampleJson)
        assertEquals("NovelSourcery", index.name)
        assertEquals("NS", index.badgeLabel)
        assertEquals(1, index.extensions.size)

        val ext = index.extensions.first()
        assertEquals("Asianfanfics", ext.name)
        assertEquals("eu.kanade.tachiyomi.novelextension.all.asianfanfics", ext.packageName)
        assertEquals(106001L, ext.versionCodeLong)
        assertEquals("1.6", ext.extensionLib)
        assertEquals(ContentWarning.CONTENT_WARNING_MIXED, ext.contentWarning)
        assertTrue(ext.isNsfw)
        assertTrue(ext.isNovel)
        assertFalse(ext.resources.apkUrl.isNullOrBlank())
        assertEquals(1, ext.sources.size)
        assertEquals(1209875535310282845L, ext.sources.first().idLong)
    }

    @OptIn(ExperimentalSerializationApi::class)
    @Test
    fun `parses gzipped NovelSourcery index pb`() {
        val proto = ProtoExtensionRepoIndex(
            name = "NovelSourcery",
            badgeLabel = "NS",
            signingKey = "abc123",
            extensionList = ProtoExtensionList(
                extensions = listOf(
                    ProtoExtensionEntry(
                        name = "Asianfanfics",
                        packageName = "eu.kanade.tachiyomi.novelextension.all.asianfanfics",
                        resources = ProtoExtensionResources(
                            apkUrl = "https://example.com/app.apk",
                            iconUrl = "https://example.com/icon.png",
                            jarUrl = "https://example.com/app.jar",
                        ),
                        extensionLib = "1.6",
                        versionCode = 106001L,
                        versionName = "1.6.1",
                        contentWarning = 2,
                        sources = listOf(
                            ProtoExtensionSourceEntry(
                                id = 1209875535310282845L,
                                name = "Asianfanfics",
                                language = "all",
                                homeUrl = "https://www.asianfanfics.com",
                            ),
                        ),
                        isNovel = true,
                    ),
                ),
            ),
        )
        val raw = ProtoBuf.encodeToByteArray(ProtoExtensionRepoIndex.serializer(), proto)
        val gzipped = ByteArrayOutputStream().use { bos ->
            GZIPOutputStream(bos).use { it.write(raw) }
            bos.toByteArray()
        }

        val parsed = client.parseIndexPb(gzipped)
        assertEquals("NovelSourcery", parsed.name)
        assertEquals("NS", parsed.badgeLabel)
        assertEquals(1, parsed.extensions.size)
        val ext = parsed.extensions.first()
        assertEquals("Asianfanfics", ext.name)
        assertEquals(106001L, ext.versionCodeLong)
        assertEquals(ContentWarning.CONTENT_WARNING_MIXED, ext.contentWarning)
        assertTrue(ext.isNsfw)
        assertTrue(ext.isNovel)
        assertEquals("https://example.com/app.jar", ext.resources.jarUrl)
        assertEquals(1209875535310282845L, ext.sources.first().idLong)
    }

    @Test
    fun `downloadArtifact reports progress, enforces maxBytes, and replaces read-only files`() = runTest {
        val payload = "hello-apk-payload".repeat(10)
        val mockHttp = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                if (req.method == "HEAD") {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .header("Content-Length", payload.length.toString())
                        .header("Last-Modified", "Wed, 30 Dec 2026 12:00:00 GMT")
                        .header("ETag", "\"v1\"")
                        .build()
                } else {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(payload.toResponseBody("application/octet-stream".toMediaType()))
                        .build()
                }
            }
            .build()

        val repo = RepoClient(mockHttp)
        val meta = repo.fetchArtifactMetadata("https://example.com/ext.apk")
        assertEquals(payload.length.toLong(), meta.contentLengthBytes)
        assertEquals("\"v1\"", meta.eTag)

        val tempDir = Files.createTempDirectory("repo_dl_test").toFile()
        try {
            val dest = File(tempDir, "ext.apk").apply {
                writeText("old")
                setReadOnly()
            }
            var lastBytes = 0L
            repo.downloadArtifact("https://example.com/ext.apk", dest) { read, _ ->
                lastBytes = read
            }
            assertEquals(payload.length.toLong(), lastBytes)
            assertEquals(payload, dest.readText())

            var threw = false
            try {
                repo.downloadArtifact("https://example.com/ext.apk", dest, maxBytes = 10L)
            } catch (_: IOException) {
                threw = true
            }
            assertTrue(threw)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `fetchArtifactMetadata falls back cleanly on 405 and 501`() = runTest {
        val mockHttp = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val code = if (req.url.encodedPath.endsWith("/405")) 405 else 501
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("Not Allowed")
                    .build()
            }
            .build()

        val repo = RepoClient(mockHttp)
        val m405 = repo.fetchArtifactMetadata("https://example.com/405")
        assertEquals(null, m405.contentLengthBytes)
        assertEquals(null, m405.eTag)

        val m501 = repo.fetchArtifactMetadata("https://example.com/501")
        assertEquals(null, m501.contentLengthBytes)
        assertEquals(null, m501.lastModified)
    }

    @Test
    fun `downloadArtifact resumes via 206 Partial Content and verifies sha256`() = runTest {
        val fullPayload = "0123456789ABCDEF-resumed-payload"
        val splitAt = 10
        var seenRange: String? = null
        var seenIfRange: String? = null

        val mockHttp = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                seenRange = req.header("Range")
                seenIfRange = req.header("If-Range")
                if (seenRange == "bytes=$splitAt-") {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(206)
                        .message("Partial Content")
                        .body(fullPayload.substring(splitAt).toResponseBody("application/octet-stream".toMediaType()))
                        .build()
                } else {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(fullPayload.toResponseBody("application/octet-stream".toMediaType()))
                        .build()
                }
            }
            .build()

        val repo = RepoClient(mockHttp)
        val tempDir = Files.createTempDirectory("repo_resume_test").toFile()
        try {
            val dest = File(tempDir, "ext.apk")
            File(tempDir, "ext.apk.part").writeText(fullPayload.substring(0, splitAt))
            File(tempDir, "ext.apk.part.ifrange").writeText("\"etag-123\"")

            val expectedSha = MessageDigest.getInstance("SHA-256")
                .digest(fullPayload.toByteArray())
                .joinToString("") { "%02x".format(it) }

            repo.downloadArtifact("https://example.com/ext.apk", dest, expectedSha256 = expectedSha)
            assertEquals("bytes=$splitAt-", seenRange)
            assertEquals("\"etag-123\"", seenIfRange)
            assertEquals(fullPayload, dest.readText())

            var mismatch = false
            try {
                repo.downloadArtifact("https://example.com/ext.apk", dest, expectedSha256 = "deadbeef")
            } catch (_: ChecksumMismatchException) {
                mismatch = true
            }
            assertTrue(mismatch)
            assertFalse(File(tempDir, "ext.apk.part").exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `downloadArtifact retries transient IOException and completes`() = runTest {
        val payload = "retry-success-payload"
        var attempts = 0
        val mockHttp = OkHttpClient.Builder()
            .addInterceptor { chain ->
                attempts++
                if (attempts == 1) {
                    throw IOException("Simulated transient drop")
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(payload.toResponseBody("application/octet-stream".toMediaType()))
                    .build()
            }
            .build()

        val repo = RepoClient(mockHttp)
        val tempDir = Files.createTempDirectory("repo_retry_test").toFile()
        try {
            val dest = File(tempDir, "ext.apk")
            repo.downloadArtifact(
                url = "https://example.com/ext.apk",
                destination = dest,
                maxRetries = 2,
                retryDelayMs = 1L,
            )
            assertEquals(2, attempts)
            assertEquals(payload, dest.readText())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
