package com.tsundokukit.repo

import com.tsundokukit.ArtifactMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

class ChecksumMismatchException(
    val expected: String,
    val actual: String,
) : IOException("CHECKSUM_MISMATCH: expected=$expected, actual=$actual")

class ArtifactSizeLimitException(message: String) : IOException(message)

/**
 * Fetches and parses NovelSourcery extension repository indexes (`index.json` or `index.pb`)
 * and downloads extension artifacts.
 */
@OptIn(ExperimentalSerializationApi::class)
class RepoClient(
    private val client: OkHttpClient,
    private val json: Json = defaultJson,
    private val protoBuf: ProtoBuf = defaultProtoBuf,
) {
    suspend fun fetchIndex(
        indexUrl: String = DEFAULT_INDEX_URL,
        forceRefresh: Boolean = false,
    ): ExtensionRepoIndex =
        withContext(Dispatchers.IO) {
            val bytes = executeGetBytes(indexUrl, forceRefresh)
            if (isProtobufPayload(indexUrl, bytes)) {
                parseIndexPb(bytes)
            } else {
                parseIndex(bytes.decodeToString())
            }
        }

    suspend fun fetchRepoDescriptor(repoJsonUrl: String = DEFAULT_REPO_JSON_URL): RepoDescriptor =
        withContext(Dispatchers.IO) {
            val body = executeGet(repoJsonUrl)
            json.decodeFromString(RepoDescriptor.serializer(), body)
        }

    fun parseIndex(rawJson: String): ExtensionRepoIndex =
        json.decodeFromString(ExtensionRepoIndex.serializer(), rawJson)

    fun parseIndexPb(rawBytes: ByteArray): ExtensionRepoIndex {
        val payload = if (isGzipped(rawBytes)) {
            GZIPInputStream(ByteArrayInputStream(rawBytes)).use { it.readBytes() }
        } else {
            rawBytes
        }
        return protoBuf.decodeFromByteArray(ProtoExtensionRepoIndex.serializer(), payload).toDomain()
    }

    suspend fun fetchArtifactMetadata(url: String): ArtifactMetadata =
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url(url).head().build()
            client.newCall(request).execute().use { response ->
                if (response.code == 405 || response.code == 501) {
                    return@withContext ArtifactMetadata(
                        url = url,
                        contentLengthBytes = null,
                        lastModified = null,
                        eTag = null,
                    )
                }
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code} fetching metadata for $url")
                }
                val length = response.header("Content-Length")?.toLongOrNull()
                ArtifactMetadata(
                    url = url,
                    contentLengthBytes = length,
                    lastModified = response.header("Last-Modified"),
                    eTag = response.header("ETag"),
                )
            }
        }

    suspend fun downloadArtifact(
        url: String,
        destination: File,
        maxBytes: Long = DEFAULT_MAX_ARTIFACT_BYTES,
        expectedSha256: String? = null,
        maxRetries: Int = DEFAULT_MAX_RETRIES,
        retryDelayMs: Long = DEFAULT_RETRY_DELAY_MS,
        onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)? = null,
    ): File =
        withContext(Dispatchers.IO) {
            destination.parentFile?.mkdirs()
            val temp = File(destination.parentFile, "${destination.name}.part")
            val rangeTagFile = File(destination.parentFile, "${destination.name}.part.ifrange")

            var attempt = 0
            while (true) {
                try {
                    downloadWithOptionalResume(
                        url = url,
                        temp = temp,
                        rangeTagFile = rangeTagFile,
                        maxBytes = maxBytes,
                        allowResume = true,
                        onProgress = onProgress,
                    )
                    break
                } catch (e: IOException) {
                    if (attempt >= maxRetries || e is ArtifactSizeLimitException) {
                        throw e
                    }
                    attempt++
                    if (retryDelayMs > 0L) delay(retryDelayMs * attempt)
                }
            }

            if (expectedSha256 != null) {
                val actual = sha256Hex(temp)
                val expected = expectedSha256.trim().lowercase()
                if (actual != expected) {
                    temp.delete()
                    rangeTagFile.delete()
                    throw ChecksumMismatchException(expected = expected, actual = actual)
                }
            }

            if (destination.exists()) {
                destination.setWritable(true)
                destination.delete()
            }
            if (!temp.renameTo(destination)) {
                temp.copyTo(destination, overwrite = true)
                temp.delete()
            }
            rangeTagFile.delete()
            destination
        }

    private fun downloadWithOptionalResume(
        url: String,
        temp: File,
        rangeTagFile: File,
        maxBytes: Long,
        allowResume: Boolean,
        onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)?,
    ) {
        val existingOffset = if (allowResume && temp.exists() && temp.length() > 0L) temp.length() else 0L
        if (maxBytes > 0L && existingOffset > maxBytes) {
            temp.delete()
            rangeTagFile.delete()
            throw ArtifactSizeLimitException("Partial artifact exceeds max allowed size ($existingOffset > $maxBytes bytes)")
        }

        val ifRange = if (existingOffset > 0L && rangeTagFile.exists()) {
            rangeTagFile.readText().trim().ifBlank { null }
        } else {
            null
        }

        val request = Request.Builder()
            .url(url)
            .apply {
                if (existingOffset > 0L) {
                    header("Range", "bytes=$existingOffset-")
                    if (ifRange != null) header("If-Range", ifRange)
                }
            }
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (response.code == 416 && existingOffset > 0L) {
                temp.delete()
                rangeTagFile.delete()
                response.close()
                downloadWithOptionalResume(url, temp, rangeTagFile, maxBytes, allowResume = false, onProgress = onProgress)
                return
            }
            if (!response.isSuccessful) {
                throw IOException("Failed to download $url: HTTP ${response.code}")
            }

            val isPartial = response.code == 206 && existingOffset > 0L
            val body = response.body ?: throw IOException("Empty response body for $url")
            val contentLength = body.contentLength()
            val initialBytes = if (isPartial) existingOffset else 0L
            val totalBytes = if (contentLength >= 0L) initialBytes + contentLength else -1L

            if (maxBytes > 0L && totalBytes > maxBytes) {
                temp.delete()
                rangeTagFile.delete()
                throw ArtifactSizeLimitException("Artifact $url exceeds max allowed size ($totalBytes > $maxBytes bytes)")
            }

            val rangeValidator = response.header("ETag") ?: response.header("Last-Modified")
            if (rangeValidator != null) {
                rangeTagFile.writeText(rangeValidator)
            }

            FileOutputStream(temp, isPartial).use { out ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(8 * 1024)
                    var bytesRead = initialBytes
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        bytesRead += read
                        if (maxBytes > 0L && bytesRead > maxBytes) {
                            temp.delete()
                            rangeTagFile.delete()
                            throw ArtifactSizeLimitException("Artifact $url exceeded max allowed size ($maxBytes bytes)")
                        }
                        out.write(buffer, 0, read)
                        onProgress?.invoke(bytesRead, totalBytes)
                    }
                }
            }
        }
    }

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read == -1) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun executeGet(url: String, forceRefresh: Boolean = false): String =
        executeGetBytes(url, forceRefresh).decodeToString()

    private fun executeGetBytes(url: String, forceRefresh: Boolean = false): ByteArray {
        val request = Request.Builder()
            .url(url)
            .apply { if (forceRefresh) cacheControl(CacheControl.FORCE_NETWORK) }
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} fetching $url")
            }
            return response.body?.bytes() ?: throw IOException("Empty response body from $url")
        }
    }

    private fun isGzipped(bytes: ByteArray): Boolean =
        bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()

    private fun isProtobufPayload(url: String, bytes: ByteArray): Boolean {
        if (isGzipped(bytes)) return true
        val lowerUrl = url.substringBefore('?').lowercase()
        if (lowerUrl.endsWith(".pb") || lowerUrl.endsWith(".pb.gz")) return true
        val firstNonWs = bytes.firstOrNull { it != ' '.code.toByte() && it != '\n'.code.toByte() && it != '\r'.code.toByte() && it != '\t'.code.toByte() }
        return firstNonWs != '{'.code.toByte() && firstNonWs != '['.code.toByte()
    }

    companion object {
        const val DEFAULT_INDEX_URL =
            "https://raw.githubusercontent.com/NovelSourcery/extensions/repo/index.pb"
        const val DEFAULT_JSON_INDEX_URL =
            "https://raw.githubusercontent.com/NovelSourcery/extensions/repo/index.json"
        const val DEFAULT_REPO_JSON_URL =
            "https://raw.githubusercontent.com/NovelSourcery/extensions/repo/repo.json"
        const val DEFAULT_MAX_ARTIFACT_BYTES = 64L * 1024L * 1024L
        const val DEFAULT_MAX_RETRIES = 2
        const val DEFAULT_RETRY_DELAY_MS = 500L

        internal val defaultJson: Json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

        internal val defaultProtoBuf: ProtoBuf = ProtoBuf {
            encodeDefaults = false
        }
    }
}
