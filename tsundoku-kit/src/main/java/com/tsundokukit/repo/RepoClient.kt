package com.tsundokukit.repo

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.util.zip.GZIPInputStream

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
    suspend fun fetchIndex(indexUrl: String = DEFAULT_INDEX_URL): ExtensionRepoIndex =
        withContext(Dispatchers.IO) {
            val bytes = executeGetBytes(indexUrl)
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

    suspend fun downloadArtifact(url: String, destination: File): File =
        withContext(Dispatchers.IO) {
            destination.parentFile?.mkdirs()
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Failed to download $url: HTTP ${response.code}")
                }
                val body = response.body ?: throw IOException("Empty response body for $url")
                val temp = File(destination.parentFile, "${destination.name}.part")
                temp.outputStream().use { out ->
                    body.byteStream().use { input ->
                        input.copyTo(out)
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
            }
            destination
        }

    private fun executeGet(url: String): String =
        executeGetBytes(url).decodeToString()

    private fun executeGetBytes(url: String): ByteArray {
        val request = Request.Builder().url(url).get().build()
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
