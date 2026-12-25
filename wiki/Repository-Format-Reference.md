# Repository Format Reference

Models in `com.tsundokukit.repo.RepoModels.kt`:

```kotlin
@Serializable
data class ExtensionRepoIndex(
    val name: String = "",
    val badgeLabel: String = "",
    val signingKey: String = "",
    val contact: RepoContact? = null,
    val iconUrl: String? = null,
    val extensionList: ExtensionList = ExtensionList(),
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
)
```

`ContentWarning` values: `CONTENT_WARNING_UNSPECIFIED`, `CONTENT_WARNING_SAFE`, `CONTENT_WARNING_MIXED`, `CONTENT_WARNING_NSFW`.
