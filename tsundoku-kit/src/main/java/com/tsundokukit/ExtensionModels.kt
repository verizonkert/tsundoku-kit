package com.tsundokukit

import com.tsundokukit.repo.ExtensionEntry
import java.io.File

data class ExtensionMetadata(
    val packageName: String,
    val name: String,
    val versionName: String,
    val versionCode: Long,
    val isNovel: Boolean,
    val isNsfw: Boolean,
    val extensionLib: String?,
    val sourceClasses: List<String>,
)

data class LoadedExtension(
    val metadata: ExtensionMetadata,
    val sources: List<NovelSourceHandle>,
)

data class ExtensionUpdate(
    val installed: ExtensionMetadata,
    val available: ExtensionEntry,
    val cachedApk: File? = null,
) {
    val packageName: String get() = available.packageName
    val currentVersionCode: Long get() = installed.versionCode
    val newVersionCode: Long get() = available.versionCodeLong
    val currentVersionName: String get() = installed.versionName
    val newVersionName: String get() = available.versionName
}
