# Extension Metadata Reference

```kotlin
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
```
