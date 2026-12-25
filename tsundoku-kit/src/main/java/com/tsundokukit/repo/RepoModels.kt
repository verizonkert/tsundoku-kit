package com.tsundokukit.repo

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Top-level index returned by NovelSourcery's `index.json` (on the `repo` branch).
 */
@Serializable
data class ExtensionRepoIndex(
    val name: String = "",
    val badgeLabel: String = "",
    val signingKey: String = "",
    val contact: RepoContact? = null,
    val iconUrl: String? = null,
    val extensionList: ExtensionList = ExtensionList(),
) {
    val extensions: List<ExtensionEntry>
        get() = extensionList.extensions
}

@Serializable
data class RepoContact(
    val website: String? = null,
    val discord: String? = null,
)

@Serializable
data class ExtensionList(
    val extensions: List<ExtensionEntry> = emptyList(),
)

@Serializable
data class ExtensionEntry(
    val name: String,
    val packageName: String,
    val resources: ExtensionResources = ExtensionResources(),
    val extensionLib: String = "",
    val versionCode: String = "0",
    val versionName: String = "",
    val contentWarning: ContentWarning = ContentWarning.CONTENT_WARNING_UNSPECIFIED,
    val sources: List<ExtensionSourceEntry> = emptyList(),
    val isNovel: Boolean = true,
) {
    val versionCodeLong: Long
        get() = versionCode.toLongOrNull() ?: 0L

    val isNsfw: Boolean
        get() = contentWarning == ContentWarning.CONTENT_WARNING_NSFW ||
            contentWarning == ContentWarning.CONTENT_WARNING_MIXED
}

@Serializable
data class ExtensionResources(
    val apkUrl: String? = null,
    val iconUrl: String? = null,
    val jarUrl: String? = null,
)

@Serializable
data class ExtensionSourceEntry(
    val id: String,
    val name: String,
    val language: String,
    val homeUrl: String = "",
) {
    val idLong: Long
        get() = id.toLongOrNull() ?: 0L
}

@Serializable
enum class ContentWarning {
    @SerialName("CONTENT_WARNING_UNSPECIFIED")
    CONTENT_WARNING_UNSPECIFIED,

    @SerialName("CONTENT_WARNING_SAFE")
    CONTENT_WARNING_SAFE,

    @SerialName("CONTENT_WARNING_MIXED")
    CONTENT_WARNING_MIXED,

    @SerialName("CONTENT_WARNING_NSFW")
    CONTENT_WARNING_NSFW,
}

@Serializable
data class RepoDescriptor(
    @SerialName("index_v2")
    val indexV2: String? = null,
    val meta: RepoMeta? = null,
)

@Serializable
data class RepoMeta(
    val name: String = "",
    val website: String? = null,
    val signingKeyFingerprint: String? = null,
)
