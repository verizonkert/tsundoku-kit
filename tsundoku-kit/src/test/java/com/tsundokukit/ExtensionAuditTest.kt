package com.tsundokukit

import android.app.Application
import com.tsundokukit.repo.ExtensionEntry
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.SourceFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.net.URLClassLoader
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExtensionAuditTest {

    data class SourceResult(
        val extensionPkg: String,
        val sourceName: String,
        val lang: String,
        val instantiated: Boolean,
        val popularOk: Boolean,
        val novelCount: Int,
        val error: String? = null,
    )

    @Test
    fun `audit all NovelSourcery extensions`() = runBlocking {
        assumeTrue(
            "Set -DrunExtensionAudit=true to run live extension audit",
            System.getProperty("runExtensionAudit") == "true",
        )

        val app: Application = RuntimeEnvironment.getApplication()
        TsundokuKit.init(app)

        val index = TsundokuKit.fetchRepoIndex("https://raw.githubusercontent.com/NovelSourcery/extensions/repo/index.pb")
        val extensions = index.extensions
        println("=== NovelSourcery index.pb: ${extensions.size} extensions ===")

        val cacheDir = File("build/extension-jars").apply { mkdirs() }
        val downloadSemaphore = Semaphore(12)
        val probeSemaphore = Semaphore(12)

        val downloadFailures = ConcurrentHashMap<String, String>()
        val downloaded = AtomicInteger(0)

        val jarFiles: List<Pair<ExtensionEntry, File?>> = extensions.map { entry ->
            async(Dispatchers.IO) {
                downloadSemaphore.withPermit {
                    val jarUrl = entry.resources.jarUrl
                    if (jarUrl.isNullOrBlank()) {
                        downloadFailures[entry.packageName] = "Missing jarUrl"
                        return@withPermit entry to null
                    }
                    val target = File(cacheDir, "${entry.packageName}-v${entry.versionName}.jar")
                    try {
                        if (!target.exists() || target.length() == 0L) {
                            TsundokuKit.repoClient.downloadArtifact(jarUrl, target)
                        }
                        downloaded.incrementAndGet()
                        entry to target
                    } catch (t: Throwable) {
                        downloadFailures[entry.packageName] = "${t.javaClass.simpleName}: ${t.message}"
                        entry to null
                    }
                }
            }
        }.awaitAll()

        println("Downloaded/cached JARs: ${downloaded.get()}/${extensions.size}, download failures: ${downloadFailures.size}")

        val results = jarFiles.mapNotNull { (entry, jarFile) ->
            if (jarFile == null) return@mapNotNull null
            async(Dispatchers.IO) {
                probeSemaphore.withPermit {
                    probeExtension(entry, jarFile)
                }
            }
        }.awaitAll().flatten()

        val instantiatedCount = results.count { it.instantiated }
        val instantiationFailed = results.filter { !it.instantiated }
        val popularOk = results.filter { it.popularOk }
        val popularWithResults = popularOk.filter { it.novelCount > 0 }
        val popularEmpty = popularOk.filter { it.novelCount == 0 }
        val popularFailed = results.filter { it.instantiated && !it.popularOk }

        println("\n================ AUDIT SUMMARY ================")
        println("Extensions in index:          ${extensions.size}")
        println("JAR download failures:        ${downloadFailures.size}")
        println("Total sources probed:         ${results.size}")
        println("Instantiated successfully:    $instantiatedCount / ${results.size}")
        println("Instantiation failures:       ${instantiationFailed.size}")
        println("getPopular(1) succeeded:      ${popularOk.size} / $instantiatedCount (${popularWithResults.size} with >0 novels, ${popularEmpty.size} empty)")
        println("getPopular(1) failed:         ${popularFailed.size}")

        if (instantiationFailed.isNotEmpty()) {
            println("\n--- Instantiation Failures (grouped) ---")
            instantiationFailed
                .groupBy { it.error?.substringBefore(":")?.trim() ?: "Unknown" }
                .entries
                .sortedByDescending { it.value.size }
                .forEach { (err, list) ->
                    println("  [$err] x${list.size} -> e.g. ${list.first().extensionPkg}: ${list.first().error}")
                }
        }

        if (popularFailed.isNotEmpty()) {
            println("\n--- getPopular(1) Failures (grouped) ---")
            popularFailed
                .groupBy { classifyError(it.error) }
                .entries
                .sortedByDescending { it.value.size }
                .forEach { (category, list) ->
                    println("  [$category] x${list.size}")
                    list.forEach { item ->
                        println("    - ${item.sourceName} (${item.lang}) [${item.extensionPkg}]: ${item.error}")
                    }
                }
        }

        println("================================================")
    }

    private suspend fun probeExtension(entry: ExtensionEntry, jarFile: File): List<SourceResult> {
        val loader = URLClassLoader(arrayOf(jarFile.toURI().toURL()), TsundokuKit::class.java.classLoader)
        val sources: List<Source> = try {
            val clazz = Class.forName("keiyoushi.source.Generated", true, loader)
            val instance = clazz.getDeclaredConstructor().newInstance()
            when (instance) {
                is Source -> listOf(instance)
                is SourceFactory -> instance.createSources()
                else -> return listOf(
                    SourceResult(
                        extensionPkg = entry.packageName,
                        sourceName = entry.name,
                        lang = "unknown",
                        instantiated = false,
                        popularOk = false,
                        novelCount = 0,
                        error = "Unexpected class type: ${instance.javaClass.name}",
                    ),
                )
            }
        } catch (t: Throwable) {
            val root = rootCause(t)
            return listOf(
                SourceResult(
                    extensionPkg = entry.packageName,
                    sourceName = entry.name,
                    lang = "unknown",
                    instantiated = false,
                    popularOk = false,
                    novelCount = 0,
                    error = "${root.javaClass.simpleName}: ${root.message}",
                ),
            )
        }

        return sources.map { src ->
            val handle = NovelSourceHandle(src)
            try {
                val page = withTimeout(45_000) { handle.getPopular(1) }
                SourceResult(
                    extensionPkg = entry.packageName,
                    sourceName = handle.name,
                    lang = handle.lang,
                    instantiated = true,
                    popularOk = true,
                    novelCount = page.mangas.size,
                )
            } catch (t: Throwable) {
                val root = rootCause(t)
                SourceResult(
                    extensionPkg = entry.packageName,
                    sourceName = handle.name,
                    lang = handle.lang,
                    instantiated = true,
                    popularOk = false,
                    novelCount = 0,
                    error = "${root.javaClass.simpleName}: ${root.message}",
                )
            }
        }
    }

    private fun rootCause(t: Throwable): Throwable {
        var cur = t
        while (cur.cause != null && cur.cause !== cur) {
            cur = cur.cause!!
        }
        return cur
    }

    private fun classifyError(error: String?): String {
        if (error == null) return "Unknown"
        return when {
            "HTTP error 403" in error -> "HTTP 403 (Cloudflare/Blocked)"
            "HTTP error 404" in error -> "HTTP 404"
            "HTTP error 5" in error -> "HTTP 5xx"
            "HTTP error" in error -> "HTTP Other"
            "Timeout" in error || "Timed out" in error -> "Timeout"
            "UnknownHostException" in error -> "DNS / Offline Domain"
            "SSLException" in error || "SSLHandshakeException" in error -> "SSL Error"
            "NoClassDefFoundError" in error || "NoSuchMethodError" in error || "NoSuchFieldError" in error -> "Runtime Compat Error"
            else -> error.substringBefore(":").ifBlank { "Other" }
        }
    }
}
