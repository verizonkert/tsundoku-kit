package com.tsundokukit.repo

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

/**
 * Fetches and parses NovelSourcery extension repository indexes and downloads extension artifacts.
 */
class RepoClient(
    private val client: OkHttpClient,
    private val json: Json = defaultJson,
) {
    suspend fun fetchIndex(indexUrl: String = DEFAULT_INDEX_URL): ExtensionRepoIndex =
        withContext(Dispatchers.IO) {
            val body = executeGet(indexUrl)
            parseIndex(body)
        }

    suspend fun fetchRepoDescriptor(repoJsonUrl: String = DEFAULT_REPO_JSON_URL): RepoDescriptor =
        withContext(Dispatchers.IO) {
            val body = executeGet(repoJsonUrl)
            json.decodeFromString(RepoDescriptor.serializer(), body)
        }

    fun parseIndex(rawJson: String): ExtensionRepoIndex =
        json.decodeFromString(ExtensionRepoIndex.serializer(), rawJson)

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
                    destination.delete()
                }
                if (!temp.renameTo(destination)) {
                    temp.copyTo(destination, overwrite = true)
                    temp.delete()
                }
            }
            destination
        }

    private fun executeGet(url: String): String {
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} fetching $url")
            }
            return response.body?.string() ?: throw IOException("Empty response body from $url")
        }
    }

    companion object {
        const val DEFAULT_INDEX_URL =
            "https://raw.githubusercontent.com/NovelSourcery/extensions/repo/index.json"
        const val DEFAULT_REPO_JSON_URL =
            "https://raw.githubusercontent.com/NovelSourcery/extensions/repo/repo.json"

        internal val defaultJson: Json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }
    }
}
