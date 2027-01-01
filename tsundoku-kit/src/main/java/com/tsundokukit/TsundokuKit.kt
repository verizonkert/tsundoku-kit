package com.tsundokukit

import android.app.Application
import com.tsundokukit.repo.ExtensionEntry
import com.tsundokukit.repo.ExtensionRepoIndex
import com.tsundokukit.repo.RepoClient
import eu.kanade.tachiyomi.AppInfo
import eu.kanade.tachiyomi.network.CloudflareChallengeSolver
import eu.kanade.tachiyomi.network.DEFAULT_USER_AGENT
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import okhttp3.OkHttp
import okhttp3.OkHttpClient
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addFactory
import uy.kohesive.injekt.api.addSingletonFactory
import uy.kohesive.injekt.api.fullType
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Main entry point for initializing the NovelSourcery / Tachiyomi-compatible extension runtime
 * in an Android application.
 */
object TsundokuKit {

    const val SUPPORTED_EXTENSION_LIB = "1.6"

    @Volatile
    private var initialized = false

    private val packageLocks = ConcurrentHashMap<String, Mutex>()

    lateinit var application: Application
        private set

    lateinit var networkHelper: NetworkHelper
        private set

    lateinit var repoClient: RepoClient
        private set

    lateinit var extensionLoader: ExtensionLoader
        private set

    /**
     * Initializes [TsundokuKit] and registers host dependencies (`Application`, `NetworkHelper`)
     * into [Injekt] for dynamically loaded NovelSourcery extensions.
     */
    @OptIn(ExperimentalSerializationApi::class)
    @Synchronized
    fun init(
        application: Application,
        appVersionCode: Int = 1,
        appVersionName: String = "1.0.0",
        defaultUserAgent: String = DEFAULT_USER_AGENT,
        cloudflareSolver: CloudflareChallengeSolver? = null,
        customClientBuilder: (OkHttpClient.Builder.() -> Unit)? = null,
    ) {
        AppInfo.versionCode = appVersionCode
        AppInfo.versionName = appVersionName
        runCatching { OkHttp.initialize(application) }

        this.application = application
        this.networkHelper = NetworkHelper(
            context = application,
            defaultUserAgent = defaultUserAgent,
            cloudflareSolver = cloudflareSolver,
            customClientBuilder = customClientBuilder,
        )
        this.repoClient = RepoClient(networkHelper.client)
        this.extensionLoader = ExtensionLoader(application)

        if (!initialized) {
            val sharedJson = Json {
                ignoreUnknownKeys = true
                explicitNulls = false
            }
            Injekt.addFactory(fullType<Application>()) { this.application }
            Injekt.addFactory(fullType<NetworkHelper>()) { this.networkHelper }
            Injekt.addSingletonFactory { sharedJson }
            initialized = true
        }
    }

    suspend fun fetchRepoIndex(
        indexUrl: String = RepoClient.DEFAULT_INDEX_URL,
        forceRefresh: Boolean = false,
    ): ExtensionRepoIndex {
        ensureInitialized()
        return repoClient.fetchIndex(indexUrl, forceRefresh)
    }

    suspend fun fetchRepoIndexes(
        repoUrls: List<String>,
        forceRefresh: Boolean = false,
    ): Map<String, ExtensionRepoIndex> {
        ensureInitialized()
        return coroutineScope {
            repoUrls.distinct().map { url ->
                async { url to runCatching { fetchRepoIndex(url, forceRefresh) }.getOrNull() }
            }.awaitAll().mapNotNull { (url, index) -> index?.let { url to it } }.toMap()
        }
    }

    suspend fun fetchUpdateMetadata(update: ExtensionUpdate): ArtifactMetadata {
        ensureInitialized()
        val apkUrl = update.available.resources.apkUrl
            ?: throw IllegalArgumentException("Extension '${update.packageName}' has no apkUrl")
        return repoClient.fetchArtifactMetadata(apkUrl)
    }

    suspend fun downloadAndLoad(
        entry: ExtensionEntry,
        cacheDir: File = defaultCacheDir(),
        expectedSigningKey: String? = null,
        expectedSha256: String? = null,
        onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)? = null,
    ): LoadedExtension {
        ensureInitialized()
        val apkUrl = entry.resources.apkUrl
            ?: throw IllegalArgumentException("Extension '${entry.packageName}' has no apkUrl")
        return lockFor(entry.packageName).withLock {
            val target = apkFileFor(entry, cacheDir)
            repoClient.downloadArtifact(
                url = apkUrl,
                destination = target,
                expectedSha256 = expectedSha256,
                onProgress = onProgress,
            )
            val loaded = try {
                extensionLoader.loadFromApk(target, expectedSigningKey)
            } catch (t: Throwable) {
                target.setWritable(true)
                target.delete()
                throw t
            }
            setActiveApkFile(entry.packageName, target, cacheDir)
            loaded
        }
    }

    /**
     * Downloads and loads [entry], keeping [keepPreviousVersions] older cached `.apk` files in
     * [cacheDir] for reversible [rollbackExtension] (when [cleanupOldVersions] is `true`, older
     * files beyond [keepPreviousVersions] are deleted). If loading or signature verification fails,
     * the new APK is deleted so the previous version remains intact. Serialized per `packageName`.
     */
    suspend fun updateExtension(
        entry: ExtensionEntry,
        cacheDir: File = defaultCacheDir(),
        cleanupOldVersions: Boolean = true,
        keepPreviousVersions: Int = 1,
        expectedSigningKey: String? = null,
        expectedSha256: String? = null,
        onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)? = null,
    ): LoadedExtension {
        ensureInitialized()
        val apkUrl = entry.resources.apkUrl
            ?: throw IllegalArgumentException("Extension '${entry.packageName}' has no apkUrl")
        return lockFor(entry.packageName).withLock {
            val currentFile = apkFileFor(entry, cacheDir)
            repoClient.downloadArtifact(
                url = apkUrl,
                destination = currentFile,
                expectedSha256 = expectedSha256,
                onProgress = onProgress,
            )
            val loaded = try {
                extensionLoader.loadFromApk(currentFile, expectedSigningKey)
            } catch (t: Throwable) {
                currentFile.setWritable(true)
                currentFile.delete()
                throw t
            }
            setActiveApkFile(entry.packageName, currentFile, cacheDir)
            if (cleanupOldVersions) {
                val olderFiles = cachedApkFilesFor(entry.packageName, cacheDir)
                    .filter { it.absolutePath != currentFile.absolutePath }
                    .sortedByDescending { extensionLoader.getApkMetadata(it)?.versionCode ?: it.lastModified() }
                olderFiles.drop(keepPreviousVersions.coerceAtLeast(0)).forEach { old ->
                    old.setWritable(true)
                    old.delete()
                }
            }
            loaded
        }
    }

    suspend fun updateExtension(
        update: ExtensionUpdate,
        cacheDir: File = defaultCacheDir(),
        cleanupOldVersions: Boolean = true,
        keepPreviousVersions: Int = 1,
        verifySigningKey: Boolean = false,
        expectedSha256: String? = null,
        onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)? = null,
    ): LoadedExtension = updateExtension(
        entry = update.available,
        cacheDir = cacheDir,
        cleanupOldVersions = cleanupOldVersions,
        keepPreviousVersions = keepPreviousVersions,
        expectedSigningKey = if (verifySigningKey) update.signingKey else null,
        expectedSha256 = expectedSha256,
        onProgress = onProgress,
    )

    suspend fun updateExtensions(
        updates: List<ExtensionUpdate>,
        cacheDir: File = defaultCacheDir(),
        cleanupOldVersions: Boolean = true,
        keepPreviousVersions: Int = 1,
        verifySigningKey: Boolean = false,
        onProgress: ((update: ExtensionUpdate, bytesRead: Long, totalBytes: Long) -> Unit)? = null,
    ): List<UpdateResult> {
        ensureInitialized()
        return updates.map { update ->
            try {
                val loaded = updateExtension(
                    update = update,
                    cacheDir = cacheDir,
                    cleanupOldVersions = cleanupOldVersions,
                    keepPreviousVersions = keepPreviousVersions,
                    verifySigningKey = verifySigningKey,
                    onProgress = onProgress?.let { cb ->
                        { read, total -> cb(update, read, total) }
                    },
                )
                UpdateResult.Success(update, loaded)
            } catch (t: Throwable) {
                UpdateResult.Failure(update, t)
            }
        }
    }

    suspend fun updateAll(
        indexUrl: String = RepoClient.DEFAULT_INDEX_URL,
        cacheDir: File = defaultCacheDir(),
        includeInstalledPackages: Boolean = true,
        maxExtensionLib: String? = SUPPORTED_EXTENSION_LIB,
        cleanupOldVersions: Boolean = true,
        keepPreviousVersions: Int = 1,
        verifySigningKey: Boolean = false,
        forceRefresh: Boolean = false,
        onProgress: ((update: ExtensionUpdate, bytesRead: Long, totalBytes: Long) -> Unit)? = null,
    ): List<UpdateResult> {
        val updates = checkUpdates(
            index = fetchRepoIndex(indexUrl, forceRefresh),
            cacheDir = cacheDir,
            includeInstalledPackages = includeInstalledPackages,
            maxExtensionLib = maxExtensionLib,
        )
        return updateExtensions(updates, cacheDir, cleanupOldVersions, keepPreviousVersions, verifySigningKey, onProgress)
    }

    suspend fun updateAll(
        repoUrls: List<String>,
        cacheDir: File = defaultCacheDir(),
        includeInstalledPackages: Boolean = true,
        maxExtensionLib: String? = SUPPORTED_EXTENSION_LIB,
        cleanupOldVersions: Boolean = true,
        keepPreviousVersions: Int = 1,
        verifySigningKey: Boolean = false,
        forceRefresh: Boolean = false,
        onProgress: ((update: ExtensionUpdate, bytesRead: Long, totalBytes: Long) -> Unit)? = null,
    ): List<UpdateResult> {
        val updates = checkUpdates(
            repoUrls = repoUrls,
            cacheDir = cacheDir,
            includeInstalledPackages = includeInstalledPackages,
            maxExtensionLib = maxExtensionLib,
            forceRefresh = forceRefresh,
        )
        return updateExtensions(updates, cacheDir, cleanupOldVersions, keepPreviousVersions, verifySigningKey, onProgress)
    }

    /**
     * Reversible rollback: toggles [packageName] between its latest cached APK and the previous
     * cached APK in [cacheDir] without deleting either file. Calling `rollbackExtension` a second
     * time swaps forward again. Returns `null` if fewer than 2 cached versions exist.
     */
    suspend fun rollbackExtension(
        packageName: String,
        cacheDir: File = defaultCacheDir(),
    ): LoadedExtension? {
        ensureInitialized()
        return lockFor(packageName).withLock {
            val versions = cachedApkFilesFor(packageName, cacheDir)
                .mapNotNull { file -> extensionLoader.getApkMetadata(file)?.let { file to it } }
                .sortedByDescending { (_, meta) -> meta.versionCode }
            if (versions.size < 2) return@withLock null

            val latestFile = versions[0].first
            val previousFile = versions[1].first
            val activeName = activeMarkerFile(packageName, cacheDir)
                .takeIf { it.exists() }
                ?.readText()
                ?.trim()

            val targetFile = if (activeName == previousFile.name) latestFile else previousFile
            val loaded = extensionLoader.loadFromApk(targetFile)
            setActiveApkFile(packageName, targetFile, cacheDir)
            loaded
        }
    }

    fun canRollback(
        packageName: String,
        cacheDir: File = defaultCacheDir(),
    ): Boolean {
        ensureInitialized()
        return cachedApkFilesFor(packageName, cacheDir).size >= 2
    }

    /**
     * Checks cached APKs in [cacheDir] (and optionally installed Android extension packages)
     * against [index] (or fetches the default repo index when `null`) and returns available updates.
     */
    suspend fun checkUpdates(
        index: ExtensionRepoIndex? = null,
        cacheDir: File = defaultCacheDir(),
        includeInstalledPackages: Boolean = true,
        maxExtensionLib: String? = SUPPORTED_EXTENSION_LIB,
        forceRefresh: Boolean = false,
    ): List<ExtensionUpdate> {
        ensureInitialized()
        val resolvedIndex = index ?: fetchRepoIndex(forceRefresh = forceRefresh)
        val local = collectLocalExtensions(cacheDir, includeInstalledPackages)
        return checkUpdates(local.values.map { it.first }, resolvedIndex, maxExtensionLib).map { update ->
            update.copy(cachedApk = local[update.packageName]?.second)
        }
    }

    /**
     * Multi-repo update check: fetches all [repoUrls] in parallel and picks the highest
     * compatible version per `packageName`.
     */
    suspend fun checkUpdates(
        repoUrls: List<String>,
        cacheDir: File = defaultCacheDir(),
        includeInstalledPackages: Boolean = true,
        maxExtensionLib: String? = SUPPORTED_EXTENSION_LIB,
        forceRefresh: Boolean = false,
    ): List<ExtensionUpdate> {
        ensureInitialized()
        val indexes = fetchRepoIndexes(repoUrls, forceRefresh)
        val local = collectLocalExtensions(cacheDir, includeInstalledPackages)
        return checkUpdatesMultiRepo(
            installed = local.values.map { it.first },
            repos = indexes.entries.map { it.key to it.value },
            maxExtensionLib = maxExtensionLib,
        ).map { update ->
            update.copy(cachedApk = local[update.packageName]?.second)
        }
    }

    fun checkUpdates(
        installed: List<ExtensionMetadata>,
        index: ExtensionRepoIndex,
        maxExtensionLib: String? = SUPPORTED_EXTENSION_LIB,
    ): List<ExtensionUpdate> = checkUpdatesMultiRepo(
        installed = installed,
        repos = listOf("" to index),
        maxExtensionLib = maxExtensionLib,
    ).map { it.copy(repoUrl = null) }

    fun checkUpdatesMultiRepo(
        installed: List<ExtensionMetadata>,
        repos: List<Pair<String, ExtensionRepoIndex>>,
        maxExtensionLib: String? = SUPPORTED_EXTENSION_LIB,
    ): List<ExtensionUpdate> {
        val bestByPkg = LinkedHashMap<String, Triple<String, ExtensionRepoIndex, ExtensionEntry>>()
        for ((repoUrl, index) in repos) {
            for (entry in index.extensions) {
                if (maxExtensionLib != null && !isCompatibleExtensionLib(entry.extensionLib, maxExtensionLib)) {
                    continue
                }
                val current = bestByPkg[entry.packageName]
                if (current == null || entry.versionCodeLong > current.third.versionCodeLong) {
                    bestByPkg[entry.packageName] = Triple(repoUrl, index, entry)
                }
            }
        }
        return installed.mapNotNull { meta ->
            val (repoUrl, index, entry) = bestByPkg[meta.packageName] ?: return@mapNotNull null
            if (hasUpdate(meta, entry)) {
                ExtensionUpdate(
                    installed = meta,
                    available = entry,
                    repoUrl = repoUrl.ifBlank { null },
                    signingKey = index.signingKey.ifBlank { null },
                )
            } else {
                null
            }
        }
    }

    fun hasUpdate(installed: ExtensionMetadata, available: ExtensionEntry): Boolean =
        available.versionCodeLong > installed.versionCode

    fun isCompatibleExtensionLib(
        extensionLib: String,
        maxSupported: String = SUPPORTED_EXTENSION_LIB,
    ): Boolean {
        if (extensionLib.isBlank()) return true
        val (extMaj, extMin) = parseMajorMinor(extensionLib) ?: return true
        val (maxMaj, maxMin) = parseMajorMinor(maxSupported) ?: return true
        return extMaj < maxMaj || (extMaj == maxMaj && extMin <= maxMin)
    }

    fun listCachedExtensions(cacheDir: File = defaultCacheDir()): List<Pair<File, ExtensionMetadata>> {
        ensureInitialized()
        return extensionLoader.listCachedExtensions(cacheDir).map { (file, meta) ->
            val activeFile = activeMarkerFile(meta.packageName, cacheDir)
                .takeIf { it.exists() }
                ?.readText()
                ?.trim()
                ?.let { name -> File(cacheDir, name) }
                ?.takeIf { it.exists() && it.isFile }
            if (activeFile != null && activeFile.absolutePath != file.absolutePath) {
                val activeMeta = extensionLoader.getApkMetadata(activeFile)
                if (activeMeta != null) return@map activeFile to activeMeta
            }
            file to meta
        }
    }

    fun listInstalledExtensions(): List<ExtensionMetadata> {
        ensureInitialized()
        return extensionLoader.listInstalledExtensions()
    }

    suspend fun removeCachedExtension(
        packageName: String,
        cacheDir: File = defaultCacheDir(),
    ): Int {
        ensureInitialized()
        return lockFor(packageName).withLock {
            if (!cacheDir.exists() || !cacheDir.isDirectory) return@withLock 0
            var deleted = 0
            cachedApkFilesFor(packageName, cacheDir).forEach { file ->
                file.setWritable(true)
                if (file.delete()) deleted++
            }
            activeMarkerFile(packageName, cacheDir).delete()
            deleted
        }
    }

    fun clearDownloadCache(cacheDir: File = defaultCacheDir()): Int {
        ensureInitialized()
        if (!cacheDir.exists() || !cacheDir.isDirectory) return 0
        var deleted = 0
        cacheDir.listFiles()?.forEach { file ->
            if (file.isFile) {
                file.setWritable(true)
                if (file.delete()) deleted++
            }
        }
        return deleted
    }

    fun clearNetworkCache() {
        ensureInitialized()
        runCatching { networkHelper.client.cache?.evictAll() }
    }

    fun loadApk(
        apkFile: File,
        expectedSigningKey: String? = null,
    ): LoadedExtension {
        ensureInitialized()
        return extensionLoader.loadFromApk(apkFile, expectedSigningKey)
    }

    fun loadInstalled(packageName: String): LoadedExtension {
        ensureInitialized()
        return extensionLoader.loadFromInstalledPackage(packageName)
    }

    fun defaultCacheDir(): File = File(application.filesDir, "tsundoku_extensions")

    private fun collectLocalExtensions(
        cacheDir: File,
        includeInstalledPackages: Boolean,
    ): Map<String, Pair<ExtensionMetadata, File?>> {
        val byPackage = LinkedHashMap<String, Pair<ExtensionMetadata, File?>>()
        listCachedExtensions(cacheDir).forEach { (file, meta) ->
            val existing = byPackage[meta.packageName]
            if (existing == null || meta.versionCode > existing.first.versionCode) {
                byPackage[meta.packageName] = meta to file
            }
        }
        if (includeInstalledPackages) {
            extensionLoader.listInstalledExtensions().forEach { meta ->
                val existing = byPackage[meta.packageName]
                if (existing == null || meta.versionCode > existing.first.versionCode) {
                    byPackage[meta.packageName] = meta to null
                }
            }
        }
        return byPackage
    }

    private fun setActiveApkFile(packageName: String, apkFile: File, cacheDir: File) {
        cacheDir.mkdirs()
        activeMarkerFile(packageName, cacheDir).writeText(apkFile.name)
    }

    private fun activeMarkerFile(packageName: String, cacheDir: File): File =
        File(cacheDir, "$packageName.active")

    private fun cachedApkFilesFor(packageName: String, cacheDir: File): List<File> {
        if (!cacheDir.exists() || !cacheDir.isDirectory) return emptyList()
        return cacheDir.listFiles { file ->
            file.isFile &&
                file.name.startsWith("$packageName-v") &&
                file.extension.equals("apk", ignoreCase = true)
        }?.toList().orEmpty()
    }

    private fun parseMajorMinor(version: String): Pair<Int, Int>? {
        val parts = version.trim().split(".")
        val maj = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val min = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return maj to min
    }

    private fun lockFor(packageName: String): Mutex =
        packageLocks.getOrPut(packageName) { Mutex() }

    private fun apkFileFor(entry: ExtensionEntry, cacheDir: File): File =
        File(cacheDir, "${entry.packageName}-v${entry.versionName}.apk")

    private fun ensureInitialized() {
        check(initialized) { "TsundokuKit.init(application) must be called before using TsundokuKit" }
    }
}
