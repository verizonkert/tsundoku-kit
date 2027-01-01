package com.tsundokukit

import android.app.Application
import com.tsundokukit.repo.ExtensionEntry
import com.tsundokukit.repo.ExtensionRepoIndex
import com.tsundokukit.repo.RepoClient
import eu.kanade.tachiyomi.AppInfo
import eu.kanade.tachiyomi.network.CloudflareChallengeSolver
import eu.kanade.tachiyomi.network.DEFAULT_USER_AGENT
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import okhttp3.OkHttp
import okhttp3.OkHttpClient
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addFactory
import uy.kohesive.injekt.api.addSingletonFactory
import uy.kohesive.injekt.api.fullType
import java.io.File

/**
 * Main entry point for initializing the NovelSourcery / Tachiyomi-compatible extension runtime
 * in an Android application.
 */
object TsundokuKit {

    @Volatile
    private var initialized = false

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
    ): ExtensionRepoIndex {
        ensureInitialized()
        return repoClient.fetchIndex(indexUrl)
    }

    suspend fun downloadAndLoad(
        entry: ExtensionEntry,
        cacheDir: File = defaultCacheDir(),
    ): LoadedExtension {
        ensureInitialized()
        val apkUrl = entry.resources.apkUrl
            ?: throw IllegalArgumentException("Extension '${entry.packageName}' has no apkUrl")
        val target = apkFileFor(entry, cacheDir)
        repoClient.downloadArtifact(apkUrl, target)
        return extensionLoader.loadFromApk(target)
    }

    /**
     * Downloads and loads [entry], optionally removing older cached `.apk` files for the same
     * `packageName` in [cacheDir].
     */
    suspend fun updateExtension(
        entry: ExtensionEntry,
        cacheDir: File = defaultCacheDir(),
        cleanupOldVersions: Boolean = true,
    ): LoadedExtension {
        val loaded = downloadAndLoad(entry, cacheDir)
        if (cleanupOldVersions) {
            val currentFile = apkFileFor(entry, cacheDir)
            cacheDir.listFiles { file ->
                file.isFile &&
                    file.name.startsWith("${entry.packageName}-v") &&
                    file.extension.equals("apk", ignoreCase = true) &&
                    file.absolutePath != currentFile.absolutePath
            }?.forEach { old ->
                old.setWritable(true)
                old.delete()
            }
        }
        return loaded
    }

    /**
     * Checks cached APKs in [cacheDir] (and optionally installed Android extension packages)
     * against [index] (or fetches the default repo index when `null`) and returns available updates.
     */
    suspend fun checkUpdates(
        index: ExtensionRepoIndex? = null,
        cacheDir: File = defaultCacheDir(),
        includeInstalledPackages: Boolean = true,
    ): List<ExtensionUpdate> {
        ensureInitialized()
        val resolvedIndex = index ?: fetchRepoIndex()
        val byPackage = LinkedHashMap<String, Pair<ExtensionMetadata, File?>>()

        extensionLoader.listCachedExtensions(cacheDir).forEach { (file, meta) ->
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

        return checkUpdates(byPackage.values.map { it.first }, resolvedIndex).map { update ->
            update.copy(cachedApk = byPackage[update.packageName]?.second)
        }
    }

    fun checkUpdates(
        installed: List<ExtensionMetadata>,
        index: ExtensionRepoIndex,
    ): List<ExtensionUpdate> {
        val availableByPkg = index.extensions.associateBy { it.packageName }
        return installed.mapNotNull { meta ->
            val entry = availableByPkg[meta.packageName] ?: return@mapNotNull null
            if (hasUpdate(meta, entry)) ExtensionUpdate(meta, entry) else null
        }
    }

    fun hasUpdate(installed: ExtensionMetadata, available: ExtensionEntry): Boolean =
        available.versionCodeLong > installed.versionCode

    fun listCachedExtensions(cacheDir: File = defaultCacheDir()): List<Pair<File, ExtensionMetadata>> {
        ensureInitialized()
        return extensionLoader.listCachedExtensions(cacheDir)
    }

    fun listInstalledExtensions(): List<ExtensionMetadata> {
        ensureInitialized()
        return extensionLoader.listInstalledExtensions()
    }

    fun removeCachedExtension(
        packageName: String,
        cacheDir: File = defaultCacheDir(),
    ): Int {
        ensureInitialized()
        if (!cacheDir.exists() || !cacheDir.isDirectory) return 0
        var deleted = 0
        cacheDir.listFiles { file ->
            file.isFile &&
                file.name.startsWith("$packageName-v") &&
                file.extension.equals("apk", ignoreCase = true)
        }?.forEach { file ->
            file.setWritable(true)
            if (file.delete()) deleted++
        }
        return deleted
    }

    fun defaultCacheDir(): File = File(application.filesDir, "tsundoku_extensions")

    private fun apkFileFor(entry: ExtensionEntry, cacheDir: File): File =
        File(cacheDir, "${entry.packageName}-v${entry.versionName}.apk")

    fun loadApk(apkFile: File): LoadedExtension {
        ensureInitialized()
        return extensionLoader.loadFromApk(apkFile)
    }

    fun loadInstalled(packageName: String): LoadedExtension {
        ensureInitialized()
        return extensionLoader.loadFromInstalledPackage(packageName)
    }

    private fun ensureInitialized() {
        check(initialized) { "TsundokuKit.init(application) must be called before using TsundokuKit" }
    }
}
