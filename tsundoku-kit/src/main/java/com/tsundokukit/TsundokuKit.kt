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
        cacheDir: File = File(application.filesDir, "tsundoku_extensions"),
    ): LoadedExtension {
        ensureInitialized()
        val apkUrl = entry.resources.apkUrl
            ?: throw IllegalArgumentException("Extension '${entry.packageName}' has no apkUrl")
        val target = File(cacheDir, "${entry.packageName}-v${entry.versionName}.apk")
        repoClient.downloadArtifact(apkUrl, target)
        return extensionLoader.loadFromApk(target)
    }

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
