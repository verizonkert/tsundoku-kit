package com.tsundokukit.repo

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal data class ProtoExtensionRepoIndex(
    @ProtoNumber(1) val name: String = "",
    @ProtoNumber(2) val badgeLabel: String = "",
    @ProtoNumber(3) val signingKey: String = "",
    @ProtoNumber(4) val contact: ProtoRepoContact? = null,
    @ProtoNumber(5) val iconUrl: String? = null,
    @ProtoNumber(101) val extensionList: ProtoExtensionList = ProtoExtensionList(),
) {
    fun toDomain() = ExtensionRepoIndex(
        name = name,
        badgeLabel = badgeLabel,
        signingKey = signingKey,
        contact = contact?.toDomain(),
        iconUrl = iconUrl,
        extensionList = extensionList.toDomain(),
    )
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal data class ProtoRepoContact(
    @ProtoNumber(1) val website: String? = null,
    @ProtoNumber(2) val discord: String? = null,
) {
    fun toDomain() = RepoContact(website = website, discord = discord)
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal data class ProtoExtensionList(
    @ProtoNumber(1) val extensions: List<ProtoExtensionEntry> = emptyList(),
) {
    fun toDomain() = ExtensionList(extensions = extensions.map { it.toDomain() })
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal data class ProtoExtensionEntry(
    @ProtoNumber(1) val name: String = "",
    @ProtoNumber(2) val packageName: String = "",
    @ProtoNumber(3) val resources: ProtoExtensionResources = ProtoExtensionResources(),
    @ProtoNumber(4) val extensionLib: String = "",
    @ProtoNumber(5) val versionCode: Long = 0L,
    @ProtoNumber(6) val versionName: String = "",
    @ProtoNumber(7) val contentWarning: Int = 0,
    @ProtoNumber(8) val sources: List<ProtoExtensionSourceEntry> = emptyList(),
    @ProtoNumber(8000) val isNovel: Boolean = true,
) {
    fun toDomain() = ExtensionEntry(
        name = name,
        packageName = packageName,
        resources = resources.toDomain(),
        extensionLib = extensionLib,
        versionCode = versionCode.toString(),
        versionName = versionName,
        contentWarning = when (contentWarning) {
            1 -> ContentWarning.CONTENT_WARNING_SAFE
            2 -> ContentWarning.CONTENT_WARNING_MIXED
            3 -> ContentWarning.CONTENT_WARNING_NSFW
            else -> ContentWarning.CONTENT_WARNING_UNSPECIFIED
        },
        sources = sources.map { it.toDomain() },
        isNovel = isNovel,
    )
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal data class ProtoExtensionResources(
    @ProtoNumber(1) val apkUrl: String? = null,
    @ProtoNumber(2) val iconUrl: String? = null,
    @ProtoNumber(501) val jarUrl: String? = null,
) {
    fun toDomain() = ExtensionResources(
        apkUrl = apkUrl,
        iconUrl = iconUrl,
        jarUrl = jarUrl,
    )
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal data class ProtoExtensionSourceEntry(
    @ProtoNumber(1) val id: Long = 0L,
    @ProtoNumber(2) val name: String = "",
    @ProtoNumber(3) val language: String = "",
    @ProtoNumber(4) val homeUrl: String = "",
) {
    fun toDomain() = ExtensionSourceEntry(
        id = id.toString(),
        name = name,
        language = language,
        homeUrl = homeUrl,
    )
}
