package com.tsundokukit

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import dalvik.system.PathClassLoader
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.SourceFactory
import java.io.File
import java.security.MessageDigest

class SignatureMismatchException(
    val packageName: String,
    val expected: String,
    val actual: Set<String>,
) : SecurityException("APK signature mismatch for $packageName: expected=$expected, actual=$actual")

/**
 * Dynamically loads NovelSourcery / Tachiyomi-compatible extension APKs on Android.
 */
class ExtensionLoader(private val context: Context) {

    fun loadFromApk(
        apkFile: File,
        expectedSigningKey: String? = null,
    ): LoadedExtension {
        require(apkFile.exists() && apkFile.isFile) {
            "Extension APK not found: ${apkFile.absolutePath}"
        }
        // Android 14+ requires dynamically loaded DEX/APK files to be read-only.
        apkFile.setReadOnly()

        val packageInfo = getArchivePackageInfo(
            apkFile.absolutePath,
            includeSignatures = !expectedSigningKey.isNullOrBlank(),
        ) ?: throw IllegalStateException("Failed to parse APK manifest: ${apkFile.absolutePath}")

        if (!expectedSigningKey.isNullOrBlank()) {
            val expected = expectedSigningKey.trim().lowercase()
            val actualKeys = extractSigningKeySha256(packageInfo)
            if (expected !in actualKeys) {
                throw SignatureMismatchException(packageInfo.packageName, expected, actualKeys)
            }
        }

        val metadata = extractMetadata(packageInfo)
        val classLoader = PathClassLoader(apkFile.absolutePath, context.classLoader)
        val sources = instantiateSources(classLoader, metadata.sourceClasses)
        return LoadedExtension(metadata, sources)
    }

    fun getApkSigningKeySha256(apkFile: File): Set<String> {
        if (!apkFile.exists() || !apkFile.isFile) return emptySet()
        val info = getArchivePackageInfo(apkFile.absolutePath, includeSignatures = true) ?: return emptySet()
        return extractSigningKeySha256(info)
    }

    fun verifyApkSignature(apkFile: File, expectedSigningKey: String): Boolean {
        val expected = expectedSigningKey.trim().lowercase()
        if (expected.isEmpty()) return true
        return expected in getApkSigningKeySha256(apkFile)
    }

    internal fun extractSigningKeySha256(packageInfo: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.signingInfo?.let { signingInfo ->
                if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo.signingCertificateHistory
                }
            } ?: @Suppress("DEPRECATION") packageInfo.signatures
        } else {
            @Suppress("DEPRECATION")
            packageInfo.signatures
        } ?: return emptySet()

        val digest = MessageDigest.getInstance("SHA-256")
        return signatures.map { sig ->
            digest.reset()
            digest.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    fun loadFromInstalledPackage(packageName: String): LoadedExtension {
        val packageInfo = getInstalledPackageInfo(packageName)
            ?: throw IllegalStateException("Installed extension package not found: $packageName")

        val appInfo = packageInfo.applicationInfo
            ?: throw IllegalStateException("Missing ApplicationInfo for $packageName")

        val metadata = extractMetadata(packageInfo)
        val classLoader = PathClassLoader(
            appInfo.sourceDir,
            appInfo.nativeLibraryDir,
            context.classLoader,
        )
        val sources = instantiateSources(classLoader, metadata.sourceClasses)
        return LoadedExtension(metadata, sources)
    }

    fun loadFromClass(apkFile: File, vararg classNames: String): List<NovelSourceHandle> {
        require(apkFile.exists() && apkFile.isFile) {
            "Extension APK not found: ${apkFile.absolutePath}"
        }
        apkFile.setReadOnly()
        val classLoader = PathClassLoader(apkFile.absolutePath, context.classLoader)
        return instantiateSources(classLoader, classNames.toList())
    }

    fun getApkMetadata(apkFile: File): ExtensionMetadata? {
        if (!apkFile.exists() || !apkFile.isFile) return null
        val packageInfo = getArchivePackageInfo(apkFile.absolutePath) ?: return null
        return extractMetadata(packageInfo)
    }

    fun getInstalledMetadata(packageName: String): ExtensionMetadata? {
        val packageInfo = getInstalledPackageInfo(packageName) ?: return null
        return extractMetadata(packageInfo)
    }

    /**
     * Scans [cacheDir] for `.apk` files and returns the latest version per `packageName`.
     */
    fun listCachedExtensions(cacheDir: File): List<Pair<File, ExtensionMetadata>> {
        if (!cacheDir.exists() || !cacheDir.isDirectory) return emptyList()
        val byPackage = LinkedHashMap<String, Pair<File, ExtensionMetadata>>()
        cacheDir.listFiles { file -> file.isFile && file.extension.equals("apk", ignoreCase = true) }
            ?.forEach { file ->
                val meta = getApkMetadata(file) ?: return@forEach
                val existing = byPackage[meta.packageName]
                if (existing == null || meta.versionCode > existing.second.versionCode) {
                    byPackage[meta.packageName] = file to meta
                }
            }
        return byPackage.values.toList()
    }

    /**
     * Lists all installed Android packages that declare NovelSourcery / Tachiyomi extension metadata.
     */
    fun listInstalledExtensions(): List<ExtensionMetadata> {
        val pm = context.packageManager
        val packages = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(PackageManager.GET_META_DATA.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledPackages(PackageManager.GET_META_DATA)
            }
        }.getOrNull().orEmpty()

        return packages.mapNotNull { pkgInfo ->
            val metaData = pkgInfo.applicationInfo?.metaData ?: return@mapNotNull null
            val hasExtensionClass = metaData.containsKey(META_NOVEL_EXTENSION_CLASS) ||
                metaData.containsKey(META_EXTENSION_CLASS)
            if (!hasExtensionClass) return@mapNotNull null
            extractMetadata(pkgInfo)
        }
    }

    internal fun extractMetadata(packageInfo: PackageInfo): ExtensionMetadata {
        val appInfo = packageInfo.applicationInfo
        val metaData: Bundle = appInfo?.metaData ?: Bundle.EMPTY
        val pkgName = packageInfo.packageName

        val rawClasses = metaData.getString(META_NOVEL_EXTENSION_CLASS)
            ?: metaData.getString(META_EXTENSION_CLASS)
            ?: ""

        val sourceClasses = rawClasses
            .split(";")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { cls -> if (cls.startsWith(".")) "$pkgName$cls" else cls }

        val nsfw = metaData.getInt(META_NOVEL_EXTENSION_NSFW, -1)
            .let { if (it >= 0) it else metaData.getInt(META_EXTENSION_NSFW, 0) } == 1

        val isNovel = metaData.getInt(META_NOVEL_EXTENSION_NOVEL, 0) == 1 ||
            metaData.containsKey(META_NOVEL_EXTENSION_CLASS)

        val displayName = metaData.getString(META_TACHIYOMIX_NAME)
            ?: appInfo?.nonLocalizedLabel?.toString()
            ?: pkgName

        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }

        return ExtensionMetadata(
            packageName = pkgName,
            name = displayName,
            versionName = packageInfo.versionName ?: "",
            versionCode = versionCode,
            isNovel = isNovel,
            isNsfw = nsfw,
            extensionLib = metaData.getString(META_TACHIYOMIX_EXTENSION_LIB),
            sourceClasses = sourceClasses,
        )
    }

    private fun instantiateSources(
        classLoader: ClassLoader,
        classNames: List<String>,
    ): List<NovelSourceHandle> {
        return classNames.flatMap { className ->
            val clazz = Class.forName(className, false, classLoader)
            val instance = clazz.getDeclaredConstructor().newInstance()
            when (instance) {
                is Source -> listOf(NovelSourceHandle(instance))
                is SourceFactory -> instance.createSources().map { NovelSourceHandle(it) }
                else -> throw IllegalStateException(
                    "Class $className does not implement Source or SourceFactory",
                )
            }
        }
    }

    private fun getArchivePackageInfo(
        apkPath: String,
        includeSignatures: Boolean = false,
    ): PackageInfo? {
        val pm = context.packageManager
        val flags = PackageManager.GET_META_DATA.let { base ->
            if (!includeSignatures) {
                base
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                base or PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                @Suppress("DEPRECATION")
                base or PackageManager.GET_SIGNATURES
            }
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(
                apkPath,
                PackageManager.PackageInfoFlags.of(flags.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkPath, flags)
        }
    }

    private fun getInstalledPackageInfo(packageName: String): PackageInfo? {
        val pm = context.packageManager
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_META_DATA.toLong()),
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, PackageManager.GET_META_DATA)
            }
        }.getOrNull()
    }

    companion object {
        const val META_NOVEL_EXTENSION_CLASS = "tachiyomi.novelextension.class"
        const val META_NOVEL_EXTENSION_NSFW = "tachiyomi.novelextension.nsfw"
        const val META_NOVEL_EXTENSION_NOVEL = "tachiyomi.novelextension.novel"
        const val META_EXTENSION_CLASS = "tachiyomi.extension.class"
        const val META_EXTENSION_NSFW = "tachiyomi.extension.nsfw"
        const val META_TACHIYOMIX_NAME = "tachiyomix.name"
        const val META_TACHIYOMIX_EXTENSION_LIB = "tachiyomix.extensionLib"
    }
}
